package io.github.mirkanyorulmaz.todo

import android.app.AlarmManager
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import io.github.mirkanyorulmaz.todo.data.AppDatabase
import io.github.mirkanyorulmaz.todo.data.Area
import io.github.mirkanyorulmaz.todo.data.BackupFile
import io.github.mirkanyorulmaz.todo.data.Care
import io.github.mirkanyorulmaz.todo.data.Merge
import io.github.mirkanyorulmaz.todo.data.RepeatRule
import io.github.mirkanyorulmaz.todo.data.RepeatUnit
import io.github.mirkanyorulmaz.todo.data.Schedule
import io.github.mirkanyorulmaz.todo.data.Settings
import io.github.mirkanyorulmaz.todo.data.Snapshot
import io.github.mirkanyorulmaz.todo.data.Todo
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Der ganze Schreibweg samt Datenbank. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RepoTest {
    private val repo get() = ApplicationProvider.getApplicationContext<App>().repo
    private val zone = ZoneId.systemDefault()
    private val hour = 3_600_000L
    private fun run(block: suspend () -> Unit) = runBlocking { block() }
    private suspend fun done() = repo.dao.doneFlow().first()
    private suspend fun history() = repo.dao.careHistoryFlow().first()

    private suspend fun saveCare(title: String = "TÜV", lastDone: LocalDate = LocalDate.now(zone)) = repo.save(
        Care.blank(Area.CAR, lastDone, zone).copy(title = title),
    )

    @Before fun seeded() = run { repo.seed() }

    @Test fun examplesAreCreatedOnce() = run {
        val count = repo.dao.templateCount()
        assertTrue(count > 0)
        repo.dao.templates().forEach { repo.deleteTemplate(it.id) }
        repo.seed()
        assertEquals(0, repo.dao.templateCount())
    }

    @Test fun completeAndReopenSingleTodo() = run {
        repo.save(Todo(title = "Paket"))
        val todo = repo.dao.open().single()
        assertEquals(todo.id, repo.complete(todo.id, null))
        assertTrue(repo.dao.open().isEmpty())
        repo.reopen(todo.id)
        assertEquals("Paket", repo.dao.open().single().title)
    }

    /** Der nächste Termin läge außerhalb dessen, was eine Sicherung aufnimmt. */
    @Test fun seriesEndsBeforeTheDistantFuture() = run {
        repo.save(Todo(title = "x".repeat(20_000), dueAt = System.currentTimeMillis() + hour, repeat = RepeatRule(RepeatUnit.YEARS, 200)))
        val todo = repo.dao.open().single()
        assertEquals(10_000, todo.title.length)
        repo.complete(todo.id, todo.dueAt)
        assertTrue(repo.dao.open().isEmpty())
        assertEquals(1, BackupFile.read(BackupFile.write(repo.snapshot(), System.currentTimeMillis())).data.todos.size)
    }

    @Test fun usedIdeasAreCountedAndKept() {
        val app = ApplicationProvider.getApplicationContext<App>()
        val idea = Care.ideas.first()
        assertTrue(app.settings.ideaUses().isEmpty())
        repeat(2) { app.settings.countIdea(idea) }
        assertEquals(mapOf(idea.title to 2), Settings(app).ideaUses())
    }

    @Test fun doubleTapCompletesOnlyOnce() = run {
        val due = System.currentTimeMillis() + hour
        repo.save(Todo(title = "Müll", dueAt = due, repeat = RepeatRule(RepeatUnit.DAYS)))
        val id = repo.dao.open().single().id
        assertNotNull(repo.complete(id, due))
        assertNull(repo.complete(id, due))
        assertEquals(1, done().size)
    }

    /** Der Vorlauf des nächsten Termins ist beim Abhaken schon vorbei. */
    @Test fun lateCompletionStillRemindsOfTheNextDate() = run {
        val now = System.currentTimeMillis()
        val due = now - 6 * 24 * hour
        val id = repo.dao.insert(
            Todo(
                title = "Müll", dueAt = due, seriesStart = due, repeat = RepeatRule(RepeatUnit.WEEKS),
                leadMinutes = 2 * 1440, updatedAt = due - 24 * hour,
            ),
        )
        repo.complete(id, due)
        val next = repo.dao.get(id)!!
        assertEquals(next.dueAt, Schedule.nextReminder(next, System.currentTimeMillis(), zone))
    }

    @Test fun careMovesOnAndKeepsHistory() = run {
        saveCare(lastDone = LocalDate.now(zone).minusYears(2))
        val before = repo.dao.open().single()
        val doneId = repo.complete(before.id, before.dueAt)!!
        val after = repo.dao.open().single()
        assertEquals(Care.afterDone(LocalDate.now(zone), before.repeat, zone), after.dueAt)
        assertEquals(after.dueAt, after.seriesStart)
        assertEquals(before.id, history().single().seriesId)

        repo.reopen(doneId)
        assertEquals(before.dueAt, repo.dao.open().single().dueAt)
        assertTrue(history().isEmpty())
    }

    @Test fun clearingDoneKeepsCareHistory() = run {
        saveCare()
        val care = repo.dao.open().single()
        repo.complete(care.id, care.dueAt)
        repo.save(Todo(title = "Paket"))
        repo.complete(repo.dao.open().single { it.title == "Paket" }.id, null)
        repo.save(Todo(title = "Einmalig", area = Area.HOUSE))
        repo.complete(repo.dao.open().single { it.title == "Einmalig" }.id, null)
        assertEquals(3, done().size)

        repo.clearDone()
        assertEquals(listOf("TÜV"), done().map { it.title })
    }

    @Test fun clearingDoneRemovesHistoryOfEndedCare() = run {
        saveCare("Verkauftes Auto")
        saveCare("TÜV")
        repo.dao.open().forEach { repo.complete(it.id, it.dueAt) }
        val sold = repo.dao.open().single { it.title == "Verkauftes Auto" }
        repo.save(sold.copy(repeat = RepeatRule()))
        repo.complete(sold.id, sold.dueAt)
        assertEquals(3, done().size)

        repo.clearDone()
        assertEquals(listOf("TÜV"), done().map { it.title })
        assertEquals(2, repo.dao.tombstones().size)
    }

    @Test fun deletingCareRemovesOnlyItsHistory() = run {
        saveCare("TÜV")
        saveCare("Inspektion")
        repo.dao.open().forEach { repo.complete(it.id, it.dueAt) }
        repo.delete(repo.dao.open().single { it.title == "TÜV" }.id)
        assertEquals(listOf("Inspektion"), history().map { it.title })
        assertEquals(listOf("Inspektion"), repo.dao.open().map { it.title })
    }

    @Test fun deletingSeriesKeepsWhatWasDone() = run {
        repo.save(Todo(title = "Müll", dueAt = System.currentTimeMillis() + hour, repeat = RepeatRule(RepeatUnit.DAYS)))
        val todo = repo.dao.open().single()
        repo.complete(todo.id, todo.dueAt)
        repo.delete(todo.id)
        assertEquals(1, done().size)
        // Ohne laufende Serie wird daraus ein einzelnes Todo.
        repo.reopen(done().single().id)
        assertEquals(RepeatRule(), repo.dao.open().single().repeat)
    }

    @Test fun movingSeriesKeepsRemainingCount() = run {
        val due = System.currentTimeMillis() + hour
        repo.save(Todo(title = "Tabletten", dueAt = due, repeat = RepeatRule(RepeatUnit.DAYS, count = 5)))
        repeat(3) { repo.dao.open().single().let { repo.complete(it.id, it.dueAt) } }
        val before = repo.dao.open().single()
        repo.save(before.copy(dueAt = before.dueAt!! + hour))
        assertEquals(2, repo.dao.open().single().repeat.count)
        repeat(2) { repo.dao.open().single().let { repo.complete(it.id, it.dueAt) } }
        assertTrue(repo.dao.open().isEmpty())
    }

    @Test fun newCountStartsOver() = run {
        repo.save(Todo(title = "Tabletten", dueAt = System.currentTimeMillis() + hour, repeat = RepeatRule(RepeatUnit.DAYS, count = 5)))
        repo.dao.open().single().let { repo.complete(it.id, it.dueAt) }
        val before = repo.dao.open().single()
        repo.save(before.copy(repeat = before.repeat.copy(count = 3)))
        assertEquals(3, repo.dao.open().single().repeat.count)
    }

    @Test fun openListLeavesOutDistantCare() = run {
        saveCare("Fern")
        saveCare("Überfällig", LocalDate.now(zone).minusYears(2))
        repo.save(Todo(title = "Paket"))
        assertEquals(setOf("Überfällig", "Paket"), repo.openList().map { it.title }.toSet())
    }

    @Test fun snoozeSurvivesOnlyUntilDone() = run {
        repo.save(Todo(title = "Tee", dueAt = System.currentTimeMillis() + hour, repeat = RepeatRule(RepeatUnit.DAYS)))
        val todo = repo.dao.open().single()
        repo.snooze(todo.id, 10)
        assertNotNull(repo.dao.get(todo.id)!!.snoozedUntil)
        repo.complete(todo.id, todo.dueAt)
        assertNull(repo.dao.get(todo.id)!!.snoozedUntil)
    }

    // Während der Eingabe hat sich der Eintrag geändert, z. B. über die Benachrichtigung.

    @Test fun savingKeepsWhatWasDoneMeanwhile() = run {
        repo.save(Todo(title = "Paket"))
        val opened = repo.dao.open().single()
        repo.complete(opened.id, null)
        assertTrue(repo.save(opened.copy(title = "Paket abholen"), opened))
        assertTrue(repo.dao.open().isEmpty())
        assertEquals("Paket abholen", done().single().title)
    }

    @Test fun savingDoesNotRewindSeries() = run {
        val due = System.currentTimeMillis() + hour
        repo.save(Todo(title = "Müll", dueAt = due, repeat = RepeatRule(RepeatUnit.DAYS)))
        val opened = repo.dao.open().single()
        repo.complete(opened.id, due)
        val moved = repo.dao.open().single()
        repo.save(opened.copy(note = "blaue Tonne"), opened)
        val saved = repo.dao.open().single()
        assertEquals(moved.dueAt, saved.dueAt)
        assertEquals(moved.seriesStart, saved.seriesStart)
        assertEquals("blaue Tonne", saved.note)
    }

    @Test fun savingDoesNotReviveDeleted() = run {
        repo.save(Todo(title = "Paket"))
        val opened = repo.dao.open().single()
        repo.delete(opened.id)
        assertEquals(false, repo.save(opened.copy(note = "x"), opened))
        assertTrue(repo.dao.all().isEmpty())
    }

    @Test fun savingKeepsSnooze() = run {
        repo.save(Todo(title = "Tee", dueAt = System.currentTimeMillis() + hour))
        val opened = repo.dao.open().single()
        repo.snooze(opened.id, 10)
        repo.save(opened.copy(note = "grün"), opened)
        assertNotNull(repo.dao.open().single().snoozedUntil)
    }

    // Abgleich

    @Test fun everyChangeIsStamped() = run {
        repo.save(Todo(title = "Paket"))
        val first = repo.dao.open().single()
        assertTrue(first.modifiedAt > 0)
        Thread.sleep(5)
        repo.save(first.copy(title = "Paket abholen"))
        val second = repo.dao.open().single()
        assertTrue(second.modifiedAt > first.modifiedAt)
        assertEquals(first.uuid, second.uuid)
    }

    @Test fun doneOccurrenceGetsItsOwnUuid() = run {
        saveCare()
        val care = repo.dao.open().single()
        repo.complete(care.id, care.dueAt)
        assertEquals(2, repo.dao.all().map { it.uuid }.toSet().size)
    }

    @Test fun everyDeletionIsRecorded() = run {
        saveCare()
        val care = repo.dao.open().single()
        repo.complete(care.id, care.dueAt)
        repo.save(Todo(title = "Paket"))
        val paket = repo.dao.open().single { it.title == "Paket" }
        repo.complete(paket.id, null)
        repo.clearDone()
        assertEquals(listOf(paket.uuid), repo.dao.tombstones().map { it.uuid })

        val all = repo.dao.all().map { it.uuid }
        repo.delete(care.id)
        val template = repo.dao.templates().first()
        repo.deleteTemplate(template.id)
        assertEquals((all + paket.uuid + template.uuid).toSet(), repo.dao.tombstones().map { it.uuid }.toSet())
    }

    @Test fun mergedDataIsStoredCompletely() = run {
        saveCare()
        val care = repo.dao.open().single()
        repo.complete(care.id, care.dueAt)
        val other = Snapshot(listOf(Todo(id = care.id, title = "Vom anderen Gerät", modifiedAt = 5)))
        repo.merge { Merge.sync(it, other) }
        assertEquals(Merge.sync(repo.snapshot(), other), repo.snapshot())
        assertEquals(setOf("TÜV", "Vom anderen Gerät"), repo.dao.open().map { it.title }.toSet())
        assertEquals(care.id, history().single().seriesId)
    }

    @Test fun failedMergeChangesNothing() = run {
        repo.save(Todo(title = "Paket"))
        val before = repo.snapshot()
        val twin = Todo(id = 50, title = "x")
        // Doppelte Kennung: die Datenbank lehnt ab, nachdem schon gelöscht wurde.
        assertTrue(runCatching { repo.merge { Snapshot(listOf(twin, twin.copy(id = 51))) } }.isFailure)
        assertEquals(before, repo.snapshot())
    }

    /** Scheitert der Verlaufseintrag, darf auch die Serie nicht weiterrücken. */
    @Test fun completingIsAllOrNothing() = run {
        repo.save(Todo(title = "Müll", dueAt = System.currentTimeMillis() + hour, repeat = RepeatRule(RepeatUnit.DAYS)))
        val before = repo.snapshot()
        val file = ApplicationProvider.getApplicationContext<Context>().getDatabasePath(AppDatabase.NAME).path
        SQLiteDatabase.openDatabase(file, null, SQLiteDatabase.OPEN_READWRITE).use {
            it.execSQL("CREATE TRIGGER fail BEFORE INSERT ON todos WHEN NEW.doneAt IS NOT NULL BEGIN SELECT RAISE(ABORT, 'voll'); END")
        }
        val todo = before.todos.single()
        assertTrue(runCatching { repo.complete(todo.id, todo.dueAt) }.isFailure)
        assertEquals(before, repo.snapshot())
    }

    @Test fun closingTheScreenDoesNotStopSaving() = runBlocking {
        val alarms = shadowOf(ApplicationProvider.getApplicationContext<Context>().getSystemService(AlarmManager::class.java))
        val job = launch(start = CoroutineStart.UNDISPATCHED) { repo.save(Todo(title = "Tee", dueAt = System.currentTimeMillis() + hour)) }
        job.cancel()
        job.join()
        assertEquals(listOf("Tee"), repo.dao.open().map { it.title })
        assertNotNull(alarms.peekNextScheduledAlarm())
    }

    @Test fun vibrationChoiceStaysThroughEditAndSeries() = runBlocking {
        val due = System.currentTimeMillis() + 3_600_000
        repo.save(Todo(title = "Tabletten", dueAt = due, repeat = RepeatRule(RepeatUnit.DAYS)))
        val opened = repo.dao.open().single { it.title == "Tabletten" }
        assertNull(opened.vibrate)
        repo.save(opened.copy(vibrate = true), opened)
        // Eine zweite Eingabe mit älterem Stand ändert nur, was dort geändert wurde.
        repo.save(opened.copy(note = "mit Wasser"), opened)
        repo.complete(opened.id, due)
        val next = repo.dao.get(opened.id)!!
        assertEquals(true, next.vibrate)
        assertEquals("mit Wasser", next.note)
        assertTrue(next.dueAt!! > due)
    }
}
