package io.github.mirkanyorulmaz.todo

import io.github.mirkanyorulmaz.todo.data.Area
import io.github.mirkanyorulmaz.todo.data.Examples
import io.github.mirkanyorulmaz.todo.data.Merge
import io.github.mirkanyorulmaz.todo.data.Snapshot
import io.github.mirkanyorulmaz.todo.data.Template
import io.github.mirkanyorulmaz.todo.data.Todo
import io.github.mirkanyorulmaz.todo.data.Tombstone
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MergeTest {
    private fun todo(id: Long, uuid: String, title: String = uuid, at: Long = 1, series: Long? = null) =
        Todo(id = id, uuid = uuid, title = title, modifiedAt = at, seriesId = series, doneAt = series)

    /** Inhalt ohne gerätebezogene ids. */
    private fun content(s: Snapshot): Any {
        val uuids = s.todos.associate { it.id to it.uuid }
        return Triple(
            s.todos.map { it.copy(id = 0, seriesId = null) to it.seriesId?.let { id -> uuids[id] ?: "weg" } }.toSet(),
            s.templates.map { it.copy(id = 0) }.toSet(), s.deleted.toSet(),
        )
    }

    // Abgleich

    @Test fun newEntriesFromBothSidesAreKept() {
        val result = Merge.sync(Snapshot(listOf(todo(1, "a"))), Snapshot(listOf(todo(1, "b"))))
        assertEquals(listOf(1L to "a", 2L to "b"), result.todos.map { it.id to it.uuid })
    }

    @Test fun newerChangeWins() {
        val old = Snapshot(listOf(todo(1, "a", "alt", 10)))
        val new = Snapshot(listOf(todo(5, "a", "neu", 20)))
        assertEquals(todo(1, "a", "neu", 20), Merge.sync(old, new).todos.single())
        assertEquals(todo(5, "a", "neu", 20), Merge.sync(new, old).todos.single())
    }

    @Test fun simultaneousChangesEndTheSameOnBothDevices() {
        val a = Snapshot(listOf(todo(1, "x", "eins", 10)))
        val b = Snapshot(listOf(todo(2, "x", "zwei", 10)))
        assertEquals(content(Merge.sync(a, b)), content(Merge.sync(b, a)))
    }

    @Test fun deletionWinsOverOlderChange() {
        val result = Merge.sync(Snapshot(listOf(todo(1, "a", at = 10))), Snapshot(deleted = listOf(Tombstone("a", 20))))
        assertTrue(result.todos.isEmpty())
        assertEquals(listOf(Tombstone("a", 20)), result.deleted)
    }

    @Test fun laterChangeWinsOverDeletion() {
        val result = Merge.sync(Snapshot(listOf(todo(1, "a", at = 30))), Snapshot(deleted = listOf(Tombstone("a", 20))))
        assertEquals("a", result.todos.single().uuid)
        assertTrue(result.deleted.isEmpty())
    }

    @Test fun seriesLinksFollowTheNewIds() {
        val local = Snapshot(listOf(todo(1, "lokal")))
        val remote = Snapshot(listOf(todo(1, "serie"), todo(2, "erledigt", series = 1)))
        val result = Merge.sync(local, remote).todos.associateBy { it.uuid }
        assertEquals(result.getValue("serie").id, result.getValue("erledigt").seriesId)
        assertNull(result.getValue("lokal").seriesId)
    }

    @Test fun linkToDeletedSeriesStaysBroken() {
        val remote = Snapshot(listOf(todo(3, "erledigt", series = 99)))
        assertEquals(Merge.NO_SERIES, Merge.sync(Snapshot(listOf(todo(99, "fremd"))), remote).todos.last().seriesId)
    }

    @Test fun templatesAreMergedToo() {
        val local = Snapshot(templates = listOf(Template(1, "alt", "", uuid = "t", modifiedAt = 1)))
        val remote = Snapshot(templates = listOf(Template(9, "neu", "", uuid = "t", modifiedAt = 2), Template(1, "b", "", uuid = "u")))
        assertEquals(listOf(1L to "neu", 2L to "b"), Merge.sync(local, remote).templates.map { it.id to it.name })
    }

    @Test fun examplesAreNotDoubled() {
        assertEquals(Examples.templates.map { it.uuid }, Examples.templates.map { it.uuid }.distinct())
        val phone = Snapshot(templates = Examples.templates.mapIndexed { i, t -> t.copy(id = i + 1L) })
        assertEquals(phone, Merge.sync(phone, phone))
    }

    @Test fun syncWithItselfChangesNothing() {
        val s = Snapshot(listOf(todo(3, "a"), todo(7, "b", series = 3)), deleted = listOf(Tombstone("c", 5)))
        assertEquals(s, Merge.sync(s, s))
    }

    /** Viele zufällige Bestände: gleiche Reihenfolge, gleiche Gruppierung, gleiches Ergebnis. */
    @Test fun randomDevicesAlwaysAgree() {
        val random = Random(42)
        fun device(): Snapshot {
            val uuids = ('a'..'h').map { "$it" }.shuffled(random)
            val todos = uuids.take(random.nextInt(6)).mapIndexed { i, uuid ->
                todo(i + 1L, uuid, "t${random.nextInt(3)}", random.nextLong(5), if (random.nextInt(4) == 0) random.nextLong(1, 9) else null)
            }
            return Snapshot(todos, deleted = uuids.takeLast(2).map { Tombstone(it, random.nextLong(5)) })
        }
        repeat(2_000) {
            val (a, b, c) = List(3) { device() }
            val ab = Merge.sync(a, b)
            assertEquals(content(ab), content(Merge.sync(b, a)))
            assertEquals("zweiter Abgleich", ab, Merge.sync(ab, b))
            assertEquals(ab.todos.size, ab.todos.map { it.id }.toSet().size)
            // Die Verknüpfung einer gelöschten Serie kann je nach Reihenfolge wegfallen, der Rest nicht.
            fun plain(s: Snapshot) = s.todos.map { it.uuid }.toSet() to s.deleted.toSet()
            assertEquals(plain(Merge.sync(ab, c)), plain(Merge.sync(a, Merge.sync(b, c))))
        }
    }

    // Wiederherstellen

    private val now = 1_000L
    private val backup = Snapshot(listOf(todo(1, "a", "gesichert", 10), todo(2, "b", at = 10)), listOf(Template(1, "v", "", uuid = "t")))

    @Test fun restoreBringsBackDeletedEntries() {
        val local = Snapshot(listOf(todo(4, "c", at = 50)), deleted = listOf(Tombstone("a", 40), Tombstone("z", 40)))
        val result = Merge.restore(local, backup, now)
        assertEquals(setOf("a", "b", "c"), result.todos.map { it.uuid }.toSet())
        assertEquals(listOf(Tombstone("z", 40)), result.deleted)
        // Auch das andere Gerät, das die Löschung kennt, übernimmt den Eintrag wieder.
        assertTrue(Merge.sync(result, local).todos.any { it.uuid == "a" })
        assertEquals("v", result.templates.single().name)
    }

    @Test fun restoreKeepsNewerLocalChange() {
        val local = Snapshot(listOf(todo(4, "a", "neuer", 50)))
        assertEquals("neuer", Merge.restore(local, backup, now).todos.single { it.uuid == "a" }.title)
        val older = Snapshot(listOf(todo(4, "a", "älter", 5)))
        assertEquals("gesichert", Merge.restore(older, backup, now).todos.single { it.uuid == "a" }.title)
    }

    @Test fun restoreTwiceAddsNothing() {
        val once = Merge.restore(Snapshot(), backup, now)
        assertEquals(once, Merge.restore(once, backup, now + 1))
    }

    @Test fun replaceLeavesOnlyTheBackup() {
        val local = Snapshot(listOf(todo(4, "a", "neuer", 50), todo(5, "c")), listOf(Template(3, "x", "", uuid = "x")))
        val result = Merge.replace(local, backup, now)
        assertEquals(mapOf("a" to "gesichert", "b" to "b"), result.todos.associate { it.uuid to it.title })
        assertEquals(listOf("v"), result.templates.map { it.name })
        assertEquals(setOf(Tombstone("c", now), Tombstone("x", now)), result.deleted.toSet())
        // Neue ids überschneiden sich nicht mit alten, auf die noch ein Widget zeigen könnte.
        assertEquals(setOf(4L, 6L), result.todos.map { it.id }.toSet())
    }

    @Test fun careFieldsSurvive() {
        val care = todo(1, "a").copy(area = Area.CAR, fromDone = true, note = "Werkstatt")
        assertEquals(care.copy(modifiedAt = now), Merge.replace(Snapshot(), Snapshot(listOf(care)), now).todos.single())
    }
}
