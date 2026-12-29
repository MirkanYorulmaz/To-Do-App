package io.github.mirkanyorulmaz.todo

import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import io.github.mirkanyorulmaz.todo.data.AppDatabase
import io.github.mirkanyorulmaz.todo.data.Area
import io.github.mirkanyorulmaz.todo.data.Examples
import io.github.mirkanyorulmaz.todo.data.RepeatRule
import io.github.mirkanyorulmaz.todo.data.RepeatUnit
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Vorhandene Todos müssen jedes Update überstehen. Room prüft beim Öffnen das ganze Schema. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class MigrationTest {
    private val context = ApplicationProvider.getApplicationContext<android.app.Application>()

    /** Datenbank, wie Version 1.1.17 sie angelegt hat. */
    private fun createVersion1() {
        val file = context.getDatabasePath(AppDatabase.NAME).apply { parentFile!!.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            val rule = "`repeat_unit` TEXT NOT NULL, `repeat_interval` INTEGER NOT NULL, `repeat_weekdays` INTEGER NOT NULL, " +
                "`repeat_until` INTEGER, `repeat_count` INTEGER"
            db.execSQL(
                "CREATE TABLE todos (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `note` TEXT NOT NULL, " +
                    "`dueAt` INTEGER, `seriesStart` INTEGER, `leadMinutes` INTEGER, `snoozedUntil` INTEGER, " +
                    "`updatedAt` INTEGER NOT NULL, `doneAt` INTEGER, `seriesId` INTEGER, $rule)",
            )
            db.execSQL(
                "CREATE TABLE templates (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `text` TEXT NOT NULL, " +
                    "`note` TEXT NOT NULL, `timing` TEXT NOT NULL, `minutes` INTEGER NOT NULL, `dayOfMonth` INTEGER NOT NULL, " +
                    "`leadMinutes` INTEGER, `instant` INTEGER NOT NULL, `inWidget` INTEGER NOT NULL, $rule)",
            )
            db.execSQL(
                "INSERT INTO todos VALUES (7, 'Müll', 'gelb', 1000, 500, 10, NULL, 400, NULL, NULL, 'WEEKS', 2, 3, NULL, 5)",
            )
            db.execSQL("INSERT INTO todos VALUES (8, 'Alt', '', NULL, NULL, NULL, NULL, 1, 900, 7, 'NONE', 1, 0, NULL, NULL)")
            db.execSQL("INSERT INTO templates VALUES (3, 'Idee', 'Idee: ', '', 'NONE', 0, 1, 0, 0, 1, 'NONE', 1, 0, NULL, NULL)")
            db.execSQL("INSERT INTO templates VALUES (4, 'Idee', 'Doppelt', '', 'NONE', 0, 1, 0, 0, 1, 'NONE', 1, 0, NULL, NULL)")
            db.version = 1
        }
    }

    @Test fun updateFromVersion1KeepsEverything() = runBlocking {
        createVersion1()
        val dao = AppDatabase.open(context).dao()

        val todo = dao.get(7)!!
        assertEquals("Müll", todo.title)
        assertEquals("gelb", todo.note)
        assertEquals(1000L, todo.dueAt)
        assertEquals(500L, todo.seriesStart)
        assertEquals(RepeatRule(RepeatUnit.WEEKS, 2, 3, null, 5), todo.repeat)
        assertEquals(10, todo.leadMinutes)
        assertEquals(Area.NONE, todo.area)
        assertFalse(todo.fromDone)
        assertNull(todo.vibrate)

        val done = dao.get(8)!!
        assertEquals(900L, done.doneAt)
        assertEquals(7L, done.seriesId)
        assertNull(done.leadMinutes)
        assertEquals(listOf("Idee: ", "Doppelt"), dao.templates().map { it.text })

        // Jeder Eintrag bekommt eine eigene Kennung, Beispielvorlagen die gemeinsame.
        val uuids = dao.all().map { it.uuid } + dao.templates().map { it.uuid }
        assertEquals(4, uuids.toSet().size)
        assertTrue(uuids.all { it.matches(Regex("[0-9a-f-]{32,36}")) })
        assertEquals(Examples.templates.single { it.name == "Idee" }.uuid, dao.templates().first().uuid)
        assertEquals(400L, todo.modifiedAt)
    }
}
