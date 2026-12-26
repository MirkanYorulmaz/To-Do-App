package io.github.mirkanyorulmaz.todo.data

import android.content.Context
import androidx.core.content.edit
import io.github.mirkanyorulmaz.todo.data.Schedule.anchored
import io.github.mirkanyorulmaz.todo.reminder.Reminders
import io.github.mirkanyorulmaz.todo.widget.Widgets
import java.time.ZoneId
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Einziger Schreibweg für App, Widgets und Benachrichtigungen. */
class Repo(private val context: Context) {
    val dao = AppDatabase.open(context).dao()
    private val lock = Mutex()
    private val zone get() = ZoneId.systemDefault()
    private val now get() = System.currentTimeMillis()

    /** Legt die Beispielvorlagen genau einmal an. */
    suspend fun seed() = lock.withLock {
        val prefs = context.getSharedPreferences("app", Context.MODE_PRIVATE)
        if (prefs.getBoolean("seeded", false)) return@withLock
        if (dao.templateCount() == 0) defaultTemplates.forEach { dao.upsertTemplate(it) }
        prefs.edit(commit = true) { putBoolean("seeded", true) }
        Widgets.refresh(context)
    }

    suspend fun save(todo: Todo) = change {
        // Nur bei geändertem Termin neu verankern, sonst verliert z. B. der 31. seinen Monatstag.
        val old = if (todo.id != 0L) dao.get(todo.id) else null
        val same = old != null && old.dueAt == todo.dueAt && old.repeat == todo.repeat
        val ready = if (same) todo.copy(seriesStart = old.seriesStart) else todo.anchored(zone).copy(snoozedUntil = null)
        dao.upsert(ready.copy(updatedAt = now))
        if (!same) Reminders.cancel(context, todo.id)
    }

    /** Legt ein Todo aus einer Vorlage an; der Termin ist schon passend berechnet. */
    suspend fun use(template: Template) = change {
        dao.insert(Schedule.fromTemplate(template, now, zone).copy(updatedAt = now))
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
            dao.upsert(todo.copy(doneAt = now, snoozedUntil = null))
            id
        } else {
            dao.upsert(Schedule.advanced(todo, next))
            dao.insert(todo.copy(id = 0, doneAt = now, seriesId = id, snoozedUntil = null))
        }
    }

    suspend fun reopen(id: Long) = change {
        val done = dao.get(id) ?: return@change
        val series = done.seriesId?.let { dao.get(it) }?.takeIf { it.doneAt == null }
        if (series != null) {
            dao.upsert(Schedule.rewound(series, done).copy(updatedAt = now))
            dao.delete(id)
        } else {
            // Ohne laufende Serie wird aus dem Einzeltermin ein einfaches Todo.
            val single = if (done.seriesId != null) done.copy(repeat = RepeatRule(), seriesStart = done.dueAt) else done
            dao.upsert(single.copy(doneAt = null, seriesId = null, updatedAt = now))
        }
    }

    suspend fun snooze(id: Long, minutes: Int) = change {
        val todo = dao.get(id)?.takeIf { it.doneAt == null } ?: return@change
        Reminders.cancel(context, id)
        dao.upsert(todo.copy(snoozedUntil = now + minutes * 60_000L))
    }

    suspend fun delete(id: Long) = change {
        Reminders.cancel(context, id)
        // Der Verlauf einer Wartung gehört zu ihr und wäre sonst nicht mehr löschbar.
        if (dao.get(id)?.area != Area.NONE) dao.deleteHistory(id)
        dao.delete(id)
    }

    /** Offenes ohne die Wartungen, die noch lange nicht anstehen. */
    suspend fun openList(): List<Todo> = dao.open().filter { Care.inOpenList(it, now) }

    suspend fun careList(): List<Todo> = dao.open().filter { it.area != Area.NONE }

    suspend fun clearDone() = change { dao.clearDone() }

    suspend fun saveTemplate(template: Template) = change { dao.upsertTemplate(template) }

    suspend fun deleteTemplate(id: Long) = change { dao.deleteTemplate(id) }

    /** Meldet fällige Todos, plant den nächsten Alarm und zeichnet die Widgets neu. */
    suspend fun sync() = change { }

    private suspend fun <T> change(block: suspend () -> T): T = lock.withLock {
        val result = block()
        Reminders.sweep(context, dao.open())
        Widgets.refresh(context)
        result
    }

    private val defaultTemplates = listOf(
        Template(name = "Einkaufen", text = "Einkaufen: ", instant = false),
        Template(name = "Idee", text = "Idee: ", instant = false),
        Template(
            name = "Anrufen", text = "Anrufen: ", instant = false,
            timing = TemplateTiming.IN_MINUTES, minutes = 60,
        ),
        Template(
            name = "Müll rausbringen", text = "Müll rausbringen", inWidget = false,
            timing = TemplateTiming.AT_TIME, minutes = 19 * 60,
            repeat = RepeatRule(RepeatUnit.WEEKS, weekdays = 1),
        ),
        Template(
            name = "Wochenplanung", text = "Woche planen", inWidget = false,
            timing = TemplateTiming.AT_TIME, minutes = 18 * 60,
            repeat = RepeatRule(RepeatUnit.WEEKS, weekdays = 1 shl 6),
        ),
    )
}
