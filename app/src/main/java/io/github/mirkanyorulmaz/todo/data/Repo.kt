package io.github.mirkanyorulmaz.todo.data

import android.content.Context
import androidx.core.content.edit
import androidx.room.withTransaction
import io.github.mirkanyorulmaz.todo.data.Schedule.anchored
import io.github.mirkanyorulmaz.todo.reminder.Reminders
import io.github.mirkanyorulmaz.todo.widget.Widgets
import java.time.ZoneId
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Einziger Schreibweg für App, Widgets und Benachrichtigungen. */
class Repo(private val context: Context) {
    private val db = AppDatabase.open(context)
    val dao = db.dao()
    private val lock = Mutex()
    private val zone get() = ZoneId.systemDefault()
    private val now get() = System.currentTimeMillis()

    /** Legt die Beispielvorlagen genau einmal an. */
    suspend fun seed() = lock.withLock {
        val prefs = context.getSharedPreferences("app", Context.MODE_PRIVATE)
        if (prefs.getBoolean("seeded", false)) return@withLock
        if (dao.templateCount() == 0) Examples.templates.forEach { dao.upsertTemplate(it) }
        prefs.edit(commit = true) { putBoolean("seeded", true) }
        Widgets.refresh(context)
    }

    /**
     * Speichert [todo] und liefert false, wenn es inzwischen gelöscht wurde. [base] ist der Stand, mit dem die
     * Eingabe geöffnet wurde: Was dort nicht geändert wurde, bleibt, wie es inzwischen in der Datenbank steht.
     */
    suspend fun save(todo: Todo, base: Todo? = null): Boolean = change {
        val old = if (todo.id != 0L) dao.get(todo.id) ?: return@change false else null
        val wanted = if (old != null) edited(old, base ?: old, todo) else todo
        // Nur bei geändertem Termin neu verankern, sonst verliert z. B. der 31. seinen Monatstag.
        val same = old != null && old.dueAt == wanted.dueAt && old.repeat == wanted.repeat
        val ready = if (same) wanted else Schedule.moved(old, wanted, zone).anchored(zone).copy(snoozedUntil = null)
        put(ready.copy(updatedAt = now))
        if (!same) Reminders.cancel(context, todo.id)
        true
    }

    /** Überträgt die Änderungen von [base] zu [wanted] auf [current]. */
    private fun edited(current: Todo, base: Todo, wanted: Todo): Todo {
        fun <T> pick(field: (Todo) -> T) = field(if (field(wanted) != field(base)) wanted else current)
        return current.copy(
            title = pick { it.title }, note = pick { it.note }, dueAt = pick { it.dueAt }, repeat = pick { it.repeat },
            leadMinutes = pick { it.leadMinutes }, vibrate = pick { it.vibrate }, area = pick { it.area }, fromDone = pick { it.fromDone },
        )
    }

    /** Legt ein Todo aus einer Vorlage an; der Termin ist schon passend berechnet. */
    suspend fun use(template: Template) = change {
        dao.insert(Schedule.fromTemplate(template, now, zone).copy(updatedAt = now, modifiedAt = now))
    }

    /**
     * Erledigt ein Todo und liefert die id des erledigten Eintrags für „Rückgängig“.
     * [expectedDue] verhindert, dass ein Doppeltipp zwei Termine einer Serie abhakt.
     */
    suspend fun complete(id: Long, expectedDue: Long?): Long? = change {
        val todo = dao.get(id)
        if (todo == null || todo.doneAt != null || todo.dueAt != expectedDue) return@change null
        Reminders.cancel(context, id)
        val next = Schedule.nextDue(todo, now, zone)
        if (next == null) {
            put(todo.copy(doneAt = now, snoozedUntil = null))
            id
        } else {
            // Wie neu angelegt: Ist der Vorlauf schon vorbei, wird zum nächsten Termin selbst erinnert.
            put(Schedule.advanced(todo, next).copy(updatedAt = now))
            dao.insert(
                todo.copy(id = 0, uuid = newUuid(), doneAt = now, seriesId = id, snoozedUntil = null, modifiedAt = now),
            )
        }
    }

    suspend fun reopen(id: Long) = change {
        val done = dao.get(id) ?: return@change
        val series = done.seriesId?.let { dao.get(it) }?.takeIf { it.doneAt == null }
        if (series != null) {
            put(Schedule.rewound(series, done).copy(updatedAt = now))
            bury(listOf(done.uuid))
            dao.delete(id)
        } else {
            // Ohne laufende Serie wird aus dem Einzeltermin ein einfaches Todo.
            val single = if (done.seriesId != null) done.copy(repeat = RepeatRule(), seriesStart = done.dueAt) else done
            put(single.copy(doneAt = null, seriesId = null, updatedAt = now))
        }
    }

    suspend fun snooze(id: Long, minutes: Int) = change {
        val todo = dao.get(id)?.takeIf { it.doneAt == null } ?: return@change
        Reminders.cancel(context, id)
        put(todo.copy(snoozedUntil = now + minutes * 60_000L))
    }

    suspend fun delete(id: Long) = change {
        Reminders.cancel(context, id)
        // Der Verlauf einer Wartung gehört zu ihr und wäre sonst nicht mehr löschbar.
        val todo = dao.get(id) ?: return@change
        if (todo.area != Area.NONE) {
            bury(dao.historyUuids(id))
            dao.deleteHistory(id)
        }
        bury(listOf(todo.uuid))
        dao.delete(id)
    }

    /** Offenes ohne die Wartungen, die noch lange nicht anstehen. */
    suspend fun openList(): List<Todo> = dao.open().filter { Care.inOpenList(it, now) }

    suspend fun careList(): List<Todo> = dao.open().filter { it.area != Area.NONE }

    suspend fun clearDone() = change {
        bury(dao.clearableUuids())
        dao.clearDone()
    }

    suspend fun saveTemplate(template: Template) = change { dao.upsertTemplate(Limits.fit(template).copy(modifiedAt = now)) }

    suspend fun deleteTemplate(id: Long) = change {
        dao.template(id)?.let { bury(listOf(it.uuid)) }
        dao.deleteTemplate(id)
    }

    suspend fun snapshot(): Snapshot = lock.withLock { read() }

    /** Ersetzt den Bestand durch das Ergebnis von [combine], ganz oder gar nicht. */
    suspend fun merge(combine: (Snapshot) -> Snapshot) = change {
        val before = read()
        val after = combine(before)
        dao.deleteTodos()
        dao.deleteTemplates()
        dao.deleteTombstones()
        dao.insertTodos(after.todos)
        dao.insertTemplates(after.templates)
        dao.bury(after.deleted)
        before.todos.forEach { Reminders.cancel(context, it.id) }
    }

    private suspend fun read() = Snapshot(dao.all(), dao.templates(), dao.tombstones())

    private suspend fun put(todo: Todo) = dao.upsert(Limits.fit(todo).copy(modifiedAt = now))

    private suspend fun bury(uuids: List<String>) = dao.bury(uuids.map { Tombstone(it, now) })

    /** Meldet fällige Todos, plant den nächsten Alarm und zeichnet die Widgets neu. */
    suspend fun sync() = change { }

    /** Speichert [block] ganz oder gar nicht. Läuft zu Ende, auch wenn der Bildschirm inzwischen geschlossen wird. */
    private suspend fun <T> change(block: suspend () -> T): T = withContext(NonCancellable) {
        lock.withLock {
            val result = db.withTransaction { block() }
            Reminders.sweep(context, dao.open())
            Widgets.refresh(context)
            result
        }
    }
}
