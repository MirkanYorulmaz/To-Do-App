package io.github.mirkanyorulmaz.todo.data

/** Vollständiger Datenbestand; [Todo.seriesId] verweist auf eine id im selben Bestand. */
data class Snapshot(
    val todos: List<Todo> = emptyList(),
    val templates: List<Template> = emptyList(),
    val deleted: List<Tombstone> = emptyList(),
)

/**
 * Führt zwei Datenbestände zusammen. Verglichen wird nur über [Todo.uuid]; die ids gelten je Gerät,
 * deshalb behält das Ergebnis die ids von `local` und vergibt für alles Neue frische.
 */
object Merge {
    /**
     * Abgleich zweier Geräte: Je Eintrag gewinnt die jüngere Änderung, auch wenn sie ein Löschen ist.
     * Beide Geräte kommen unabhängig von der Reihenfolge zum selben Inhalt.
     */
    fun sync(local: Snapshot, remote: Snapshot): Snapshot {
        val deleted = (local.deleted + remote.deleted).groupBy { it.uuid }.mapValues { (_, all) -> all.maxOf { it.deletedAt } }
        fun alive(uuid: String, modifiedAt: Long) = (deleted[uuid] ?: Long.MIN_VALUE) < modifiedAt
        val todos = newest(linked(local) + linked(remote)).filter { alive(it.uuid, it.modifiedAt) }
        val templates = newest(local.templates.map(::Item) + remote.templates.map(::Item)).filter { alive(it.uuid, it.modifiedAt) }
        val kept = (todos + templates).map { it.uuid }.toSet()
        return build(local, todos, templates, deleted.filterKeys { it !in kept })
    }

    /** Ergänzt [backup]: Fehlendes kommt zurück, auch Gelöschtes; bei Doppeltem bleibt das Neuere. */
    fun restore(local: Snapshot, backup: Snapshot, now: Long): Snapshot {
        val present = (local.todos.map { it.uuid } + local.templates.map { it.uuid }).toSet()
        val fresh = revived(backup, now) { it !in present }
        val todos = newest(linked(local) + linked(fresh))
        val templates = newest(local.templates.map(::Item) + fresh.templates.map(::Item))
        return build(local, todos, templates, remaining(local, todos + templates))
    }

    /** Ersetzt den Bestand durch [backup]; was dabei wegfällt, gilt als jetzt gelöscht. */
    fun replace(local: Snapshot, backup: Snapshot, now: Long): Snapshot {
        val fresh = revived(backup, now) { true }
        val todos = newest(linked(fresh))
        val templates = newest(fresh.templates.map(::Item))
        val kept = (todos + templates).map { it.uuid }.toSet()
        val dropped = (local.todos.map { it.uuid } + local.templates.map { it.uuid }).filter { it !in kept }.associateWith { now }
        return build(local, todos, templates, remaining(local, todos + templates) + dropped)
    }

    /** Wiederhergestelltes gilt als jetzt geändert, sonst löschte der nächste Abgleich es wieder. */
    private fun revived(backup: Snapshot, now: Long, which: (String) -> Boolean) = backup.copy(
        todos = backup.todos.map { if (which(it.uuid)) it.copy(modifiedAt = now) else it },
        templates = backup.templates.map { if (which(it.uuid)) it.copy(modifiedAt = now) else it },
    )

    private fun remaining(local: Snapshot, kept: List<Item<*>>): Map<String, Long> {
        val uuids = kept.map { it.uuid }.toSet()
        return local.deleted.filter { it.uuid !in uuids }.associate { it.uuid to it.deletedAt }
    }

    /** Eintrag ohne gerätebezogene ids; [series] ist die uuid der Serie oder [GONE]. */
    private data class Item<T>(val value: T, val uuid: String, val modifiedAt: Long, val series: String? = null)

    private fun Item(t: Template) = Item(t.copy(id = 0), t.uuid, t.modifiedAt)

    private fun linked(s: Snapshot): List<Item<Todo>> {
        val uuids = s.todos.associate { it.id to it.uuid }
        return s.todos.map { todo ->
            Item(todo.copy(id = 0, seriesId = null), todo.uuid, todo.modifiedAt, todo.seriesId?.let { uuids[it] ?: GONE })
        }
    }

    private fun <T> newest(items: List<Item<T>>): List<Item<T>> = items.groupBy { it.uuid }.values.map { same ->
        // Bei gleicher Zeit entscheidet der Inhalt, damit beide Geräte dieselbe Wahl treffen.
        same.maxWith(compareBy({ it.modifiedAt }, { "${it.value}${it.series}" }))
    }

    private fun build(local: Snapshot, todos: List<Item<Todo>>, templates: List<Item<Template>>, deleted: Map<String, Long>): Snapshot {
        val ids = ids(todos.map { it.uuid }, local.todos.associate { it.uuid to it.id })
        val templateIds = ids(templates.map { it.uuid }, local.templates.associate { it.uuid to it.id })
        return Snapshot(
            todos.map { it.value.copy(id = ids.getValue(it.uuid), seriesId = it.series?.let { s -> ids[s] ?: NO_SERIES }) }
                .sortedBy { it.id },
            templates.map { it.value.copy(id = templateIds.getValue(it.uuid)) }.sortedBy { it.id },
            deleted.map { Tombstone(it.key, it.value) }.sortedBy { it.uuid },
        )
    }

    private fun ids(uuids: List<String>, known: Map<String, Long>): Map<String, Long> {
        var next = (known.values.maxOrNull() ?: 0) + 1
        return uuids.associateWith { known[it] ?: next++ }
    }

    private const val GONE = ""

    /** Verweis eines erledigten Termins, dessen Serie es nicht mehr gibt. */
    const val NO_SERIES = -1L
}
