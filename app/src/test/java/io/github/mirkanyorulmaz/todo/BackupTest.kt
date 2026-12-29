package io.github.mirkanyorulmaz.todo

import io.github.mirkanyorulmaz.todo.data.Area
import io.github.mirkanyorulmaz.todo.data.BackupError
import io.github.mirkanyorulmaz.todo.data.BackupException
import io.github.mirkanyorulmaz.todo.data.BackupFile
import io.github.mirkanyorulmaz.todo.data.BackupKey
import io.github.mirkanyorulmaz.todo.data.Limits
import io.github.mirkanyorulmaz.todo.data.Merge
import io.github.mirkanyorulmaz.todo.data.RepeatRule
import io.github.mirkanyorulmaz.todo.data.RepeatUnit
import io.github.mirkanyorulmaz.todo.data.Snapshot
import io.github.mirkanyorulmaz.todo.data.Template
import io.github.mirkanyorulmaz.todo.data.TemplateTiming
import io.github.mirkanyorulmaz.todo.data.Todo
import io.github.mirkanyorulmaz.todo.data.Tombstone
import io.github.mirkanyorulmaz.todo.data.newUuid
import java.io.InputStream
import java.util.Base64
import kotlin.random.Random
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class BackupTest {
    private val at = 1_798_291_318_233L
    private val data = Snapshot(
        todos = listOf(
            Todo(
                id = 1, title = "TÜV „Golf“ 🚗", note = "Zeile 1\nZeile 2 \\ \"x\"", dueAt = at + 5, seriesStart = at,
                repeat = RepeatRule(RepeatUnit.YEARS, 2), leadMinutes = 43_200, snoozedUntil = at + 1, updatedAt = at - 1,
                vibrate = false,
                area = Area.CAR, fromDone = true, modifiedAt = at,
            ),
            Todo(id = 2, title = "TÜV", dueAt = at, doneAt = at, seriesId = 1, area = Area.CAR, leadMinutes = null),
            Todo(id = 3, title = "verwaist", doneAt = at, seriesId = Merge.NO_SERIES),
            Todo(
                id = 4, title = "", dueAt = at, repeat = RepeatRule(RepeatUnit.WEEKS, 3, 0b1010101, until = at + 9),
            ),
        ),
        templates = listOf(
            Template(
                id = 1, name = "Müll", text = "Müll raus", note = "gelb", timing = TemplateTiming.AT_TIME, minutes = 1139,
                repeat = RepeatRule(RepeatUnit.MONTHS, count = 7), dayOfMonth = 31, leadMinutes = 10, instant = false, inWidget = false,
                modifiedAt = at,
            ),
        ),
        deleted = listOf(Tombstone(newUuid(), at)),
    )

    /** Wenige Runden, damit die Tests schnell bleiben. */
    private val key = BackupKey.create("Größe & Gewicht", iterations = 1_000)

    private fun error(text: String, password: String? = null): BackupError? = try {
        BackupFile.read(text, password)
        null
    } catch (e: BackupException) {
        e.error
    }

    /** Ändert die gültige Datei an einer Stelle. */
    private fun changed(edit: (JSONObject) -> Unit) = JSONObject(BackupFile.write(data, at)).also(edit).toString()
    private fun changedTodo(edit: (JSONObject) -> Unit) = changed { edit(it.getJSONArray("todos").getJSONObject(0)) }
    private fun changedTemplate(edit: (JSONObject) -> Unit) = changed { edit(it.getJSONArray("templates").getJSONObject(0)) }

    // Hin und zurück

    @Test fun everythingSurvives() {
        val backup = BackupFile.read(BackupFile.write(data, at))
        assertEquals(data, backup.data)
        assertEquals(at, backup.createdAt)
    }

    @Test fun everythingSurvivesEncrypted() =
        assertEquals(data, BackupFile.read(BackupFile.write(data, at, key), "Größe & Gewicht").data)

    @Test fun emptyDataSurvives() = assertEquals(Snapshot(), BackupFile.read(BackupFile.write(Snapshot(), at)).data)

    @Test fun ownIdsDoNotLeaveTheDevice() {
        val moved = data.copy(todos = data.todos.map { t -> t.copy(id = t.id + 100, seriesId = t.seriesId?.let { if (it > 0) it + 100 else it }) })
        assertEquals(data, BackupFile.read(BackupFile.write(moved, at)).data)
    }

    // Verschlüsselung

    @Test fun encryptedFileRevealsNothing() {
        val text = BackupFile.write(data, at, key)
        listOf("TÜV", "Golf", "Müll", "todos", data.todos[0].uuid, "Gewicht").forEach { assertFalse(it, text.contains(it)) }
        assertFalse(text.contains(Base64.getEncoder().encodeToString(key.bytes)))
    }

    @Test fun samePasswordNeverGivesTheSameFile() {
        assertNotEquals(BackupFile.write(data, at, key), BackupFile.write(data, at, key))
        val other = BackupKey.create("Größe & Gewicht", iterations = 1_000)
        assertFalse(key.salt.contentEquals(other.salt))
        assertFalse(key.bytes.contentEquals(other.bytes))
    }

    @Test fun passwordIsNeededAndChecked() {
        val text = BackupFile.write(data, at, key)
        assertEquals(BackupError.PASSWORD_NEEDED, error(text))
        assertEquals(BackupError.WRONG_PASSWORD, error(text, "größe & gewicht"))
        assertEquals(BackupError.WRONG_PASSWORD, error(text, ""))
    }

    @Test fun umlautsWorkInEveryEncoding() =
        assertEquals(data, BackupFile.read(BackupFile.write(data, at, key), "Gro\u0308ße & Gewicht").data)

    @Test fun anyManipulationIsNoticed() {
        val text = BackupFile.write(data, at, key)
        listOf("data", "iv", "salt").forEach { field ->
            val json = JSONObject(text)
            val bytes = Base64.getDecoder().decode(json.getString(field))
            bytes[bytes.size / 2] = (bytes[bytes.size / 2].toInt() xor 1).toByte()
            json.put(field, Base64.getEncoder().encodeToString(bytes))
            assertEquals(field, BackupError.WRONG_PASSWORD, error(json.toString(), "Größe & Gewicht"))
        }
        assertEquals(BackupError.WRONG_PASSWORD, error(JSONObject(text).put("iterations", 1_001).toString(), "Größe & Gewicht"))
    }

    @Test fun excessiveKeyDerivationIsRefused() {
        val text = BackupFile.write(data, at, key)
        listOf(0, -1, 999, Int.MAX_VALUE).forEach {
            assertEquals(BackupError.INVALID, error(JSONObject(text).put("iterations", it).toString(), "x"))
        }
    }

    @Test fun strongDefault() {
        assertTrue(BackupKey.ITERATIONS >= 600_000)
        assertEquals(32, key.bytes.size)
        assertEquals(16, key.salt.size)
    }

    // Fremde und beschädigte Dateien

    @Test fun otherFilesAreRefused() = listOf(
        "", " ", "{}", "[]", "null", "Hallo", "{\"format\":\"todo-backup\"}", "{\"format\":7}", "<html></html>", "\u0000\u0001",
    ).forEach { assertEquals(it, BackupError.INVALID, error(it)) }

    @Test fun newerVersionIsExplained() {
        assertEquals(BackupError.TOO_NEW, error(changed { it.put("version", 2) }))
        assertEquals(BackupError.TOO_NEW, error(JSONObject(BackupFile.write(data, at, key)).put("version", 2).toString(), "x"))
    }

    @Test fun wrongTodoValuesAreRefused() = listOf<(JSONObject) -> Unit>(
        { it.remove("uuid") }, { it.put("uuid", "../../etc/passwd") }, { it.put("uuid", "'; DROP TABLE todos; --'''''''''''") },
        { it.remove("title") }, { it.put("title", 5) }, { it.put("title", JSONObject.NULL) }, { it.put("title", "x".repeat(10_001)) },
        { it.put("note", "x".repeat(100_001)) }, { it.put("dueAt", "morgen") }, { it.put("dueAt", 1.5) },
        { it.put("dueAt", Long.MAX_VALUE) }, { it.put("dueAt", Long.MIN_VALUE) }, { it.put("dueAt", JSONObject.NULL) },
        { it.remove("dueAt") }, { it.put("leadMinutes", -1) }, { it.put("leadMinutes", Int.MAX_VALUE) },
        { it.put("area", "BOAT") }, { it.put("area", 1) }, { it.put("fromDone", "true") }, { it.put("vibrate", 1) }, { it.put("modifiedAt", Long.MAX_VALUE) },
        { it.remove("repeat") }, { it.put("repeat", JSONArray()) }, { it.put("series", 1) },
        { it.getJSONObject("repeat").put("interval", 0) }, { it.getJSONObject("repeat").put("interval", -5) },
        { it.getJSONObject("repeat").put("interval", 1000) }, { it.getJSONObject("repeat").put("weekdays", 128) },
        { it.getJSONObject("repeat").put("count", 0) }, { it.getJSONObject("repeat").put("unit", "SECONDS") },
    ).forEachIndexed { i, edit -> assertEquals("Fall $i", BackupError.INVALID, error(changedTodo(edit))) }

    @Test fun wrongTemplateValuesAreRefused() = listOf<(JSONObject) -> Unit>(
        { it.put("minutes", 1440) }, { it.put("minutes", -1) }, { it.put("dayOfMonth", 0) }, { it.put("dayOfMonth", 32) },
        { it.put("timing", "") }, { it.remove("name") }, { it.put("instant", 1) }, { it.put("uuid", "x") },
    ).forEachIndexed { i, edit -> assertEquals("Fall $i", BackupError.INVALID, error(changedTemplate(edit))) }

    @Test fun duplicatesAreRefused() {
        assertEquals(BackupError.INVALID, error(changed { it.getJSONArray("todos").apply { put(get(0)) } }))
        assertEquals(BackupError.INVALID, error(changed { it.getJSONArray("templates").apply { put(get(0)) } }))
    }

    @Test fun deeplyNestedFileDoesNotCrash() {
        assertEquals(BackupError.INVALID, error("[".repeat(200_000)))
        assertEquals(BackupError.INVALID, error("{\"a\":".repeat(200_000)))
    }

    @Test fun hugeFileIsStoppedEarly() {
        var served = 0L
        val endless = object : InputStream() {
            override fun read() = 'x'.code
            override fun read(b: ByteArray, off: Int, len: Int): Int = len.also { served += it }
        }
        try {
            BackupFile.load(endless)
            fail("zu groß")
        } catch (e: BackupException) {
            assertEquals(BackupError.TOO_BIG, e.error)
        }
        assertTrue(served < BackupFile.MAX_BYTES + 1_000_000L)
    }

    @Test fun loadReadsUtf8() = assertEquals("Grüße 🚗", BackupFile.load("Grüße 🚗".byteInputStream()))

    /** Zufällig beschädigte Dateien dürfen höchstens abgelehnt werden, nie abstürzen. */
    @Test fun randomDamageNeverCrashes() {
        val random = Random(7)
        val valid = BackupFile.write(data, at)
        repeat(20_000) {
            val text = StringBuilder(valid)
            repeat(random.nextInt(1, 4)) {
                val i = random.nextInt(text.length)
                when (random.nextInt(3)) {
                    0 -> text.setCharAt(i, "{}[]\",:0-9eE.x\u0000".random(random))
                    1 -> text.deleteCharAt(i)
                    else -> text.delete(i, minOf(text.length, i + random.nextInt(50)))
                }
            }
            error(text.toString())
        }
    }

    // Alles, was sich sichern lässt, muss sich auch einlesen lassen.

    @Test fun oversizedEntriesStayReadable() {
        val far = Limits.dates.last + 1_000_000
        val todo = Todo(
            id = 1, title = "x".repeat(10_001), note = "x".repeat(100_001), dueAt = far, seriesStart = far, snoozedUntil = far,
            repeat = RepeatRule(RepeatUnit.YEARS, 999, until = far), leadMinutes = Int.MAX_VALUE,
        )
        val template = Template(id = 1, name = "x".repeat(10_001), text = "x".repeat(10_001), note = "x".repeat(100_001), leadMinutes = Int.MAX_VALUE)
        val read = BackupFile.read(BackupFile.write(Snapshot(listOf(todo), listOf(template)), at)).data
        assertEquals(Limits.fit(todo), read.todos.single())
        assertEquals(Limits.fit(template), read.templates.single())
    }

    @Test fun longestLeadFromTheFormSurvives() {
        val todo = Todo(id = 1, title = "x", dueAt = at, leadMinutes = 999 * 1440 + 999 * 60 + 999)
        assertEquals(todo, BackupFile.read(BackupFile.write(Snapshot(listOf(todo)), at)).data.todos.single())
    }

    @Test fun tooMuchDataIsNoticedWhenSaving() {
        val full = Snapshot(List(220) { Todo(id = it + 1L, title = "x", note = "x".repeat(100_000)) })
        val many = Snapshot(deleted = List(50_001) { Tombstone(newUuid(), at) })
        listOf(full, many).forEach {
            try {
                BackupFile.write(it, at)
                fail("nicht wieder lesbar")
            } catch (e: BackupException) {
                assertEquals(BackupError.TOO_BIG, e.error)
            }
        }
    }
}
