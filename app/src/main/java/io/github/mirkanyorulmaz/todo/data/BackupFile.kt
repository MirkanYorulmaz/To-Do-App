package io.github.mirkanyorulmaz.todo.data

import java.io.ByteArrayOutputStream
import java.io.InputStream
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

enum class BackupError(val text: String) {
    INVALID("Das ist keine gültige Sicherung oder die Datei ist beschädigt."),
    TOO_NEW("Diese Sicherung stammt aus einer neueren Version der App. Bitte zuerst die App aktualisieren."),
    TOO_BIG("Die Datei ist zu groß für eine Sicherung."),
    PASSWORD_NEEDED("Diese Sicherung ist mit einem Passwort geschützt."),
    WRONG_PASSWORD("Falsches Passwort oder beschädigte Datei."),
}

class BackupException(val error: BackupError) : Exception(error.text)

data class Backup(val createdAt: Long, val data: Snapshot)

/**
 * Sicherungsdatei als JSON. Beim Lesen gilt die Datei als fremd: Alles wird auf Typ, Länge und
 * Wertebereich geprüft, und ein einziger Verstoß verwirft die ganze Datei.
 */
object BackupFile {
    private const val FORMAT = "todo-backup"
    private const val VERSION = 1
    const val MAX_BYTES = 20 * 1024 * 1024
    private const val MAX_ITEMS = 50_000
    private val uuidPattern = Regex("[0-9a-f-]{32,36}")
    private val dates = Limits.dates
    private val leads = 0L..Limits.LEAD

    /** @throws BackupException mit [BackupError.TOO_BIG], wenn sich die Datei nicht wieder einlesen ließe. */
    fun write(data: Snapshot, createdAt: Long, key: BackupKey? = null): String {
        if (maxOf(data.todos.size, data.templates.size, data.deleted.size) > MAX_ITEMS) throw BackupException(BackupError.TOO_BIG)
        val uuids = data.todos.associate { it.id to it.uuid }
        val json = JSONObject()
            .put("format", FORMAT).put("version", VERSION).put("createdAt", createdAt)
            .put("todos", JSONArray(data.todos.map { write(Limits.fit(it), uuids) }))
            .put("templates", JSONArray(data.templates.map { write(Limits.fit(it)) }))
            .put("deleted", JSONArray(data.deleted.map { JSONObject().put("uuid", it.uuid).put("deletedAt", it.deletedAt) }))
            .toString()
        val text = if (key == null) json else BackupCrypto.seal(json, key)
        if (text.toByteArray().size > MAX_BYTES) throw BackupException(BackupError.TOO_BIG)
        return text
    }

    // put lässt Angaben ohne Wert weg.
    private fun write(t: Todo, uuids: Map<Long, String>) = JSONObject()
        .put("uuid", t.uuid).put("title", t.title).put("note", t.note).put("dueAt", t.dueAt).put("seriesStart", t.seriesStart)
        .put("repeat", write(t.repeat)).put("leadMinutes", t.leadMinutes).put("vibrate", t.vibrate)
        .put("snoozedUntil", t.snoozedUntil).put("updatedAt", t.updatedAt).put("doneAt", t.doneAt).put("series", t.seriesId?.let { uuids[it].orEmpty() })
        .put("area", t.area.name).put("fromDone", t.fromDone).put("modifiedAt", t.modifiedAt)

    private fun write(t: Template) = JSONObject()
        .put("uuid", t.uuid).put("name", t.name).put("text", t.text).put("note", t.note).put("timing", t.timing.name)
        .put("minutes", t.minutes).put("repeat", write(t.repeat)).put("dayOfMonth", t.dayOfMonth)
        .put("leadMinutes", t.leadMinutes).put("instant", t.instant).put("inWidget", t.inWidget).put("modifiedAt", t.modifiedAt)

    private fun write(r: RepeatRule) = JSONObject()
        .put("unit", r.unit.name).put("interval", r.interval).put("weekdays", r.weekdays).put("until", r.until).put("count", r.count)

    /** Liest höchstens [MAX_BYTES], egal welche Größe die Datei angibt. */
    fun load(input: InputStream): String {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) return out.toString("UTF-8")
            if (out.size() + n > MAX_BYTES) throw BackupException(BackupError.TOO_BIG)
            out.write(buffer, 0, n)
        }
    }

    /** @throws BackupException mit [BackupError.PASSWORD_NEEDED], wenn [password] fehlt. */
    fun read(text: String, password: String? = null): Backup = try {
        val json = JSONObject(text)
        when (json.opt("format")) {
            FORMAT -> read(json)
            BackupCrypto.FORMAT ->
                if (password == null) throw BackupException(BackupError.PASSWORD_NEEDED)
                else read(JSONObject(BackupCrypto.open(json, password)))
            else -> invalid()
        }
    } catch (_: JSONException) {
        invalid()
    } catch (_: StackOverflowError) {
        // Absichtlich tief verschachtelte Datei.
        invalid()
    } catch (_: OutOfMemoryError) {
        throw BackupException(BackupError.TOO_BIG)
    }

    private fun read(json: JSONObject): Backup {
        if (json.opt("format") != FORMAT) invalid()
        if (json.number("version", 1L..Int.MAX_VALUE) > VERSION) throw BackupException(BackupError.TOO_NEW)
        val raw = json.objects("todos")
        val ids = raw.withIndex().associate { (i, t) -> t.uuid() to i + 1L }
        val todos = raw.mapIndexed { i, t -> todo(t, i + 1L, ids) }
        val templates = json.objects("templates").mapIndexed { i, t -> template(t, i + 1L) }
        val deleted = json.objects("deleted").map { Tombstone(it.uuid(), it.number("deletedAt", dates)) }
        if (ids.size != raw.size || templates.distinctBy { it.uuid }.size != templates.size) invalid()
        return Backup(json.number("createdAt", dates), Snapshot(todos, templates, deleted.distinctBy { it.uuid }))
    }

    private fun todo(t: JSONObject, id: Long, ids: Map<String, Long>): Todo {
        val dueAt = t.numberOrNull("dueAt", dates)
        val repeat = rule(t)
        // Ohne Termin gibt es nichts zu wiederholen.
        if (dueAt == null && repeat.repeats) invalid()
        return Todo(
            id = id, uuid = t.uuid(), title = t.text("title", Limits.TITLE), note = t.text("note", Limits.NOTE), dueAt = dueAt,
            seriesStart = t.numberOrNull("seriesStart", dates), repeat = repeat,
            leadMinutes = t.numberOrNull("leadMinutes", leads)?.toInt(),
            // Fehlt auch in Sicherungen älterer Versionen.
            vibrate = if (t.has("vibrate")) t.flag("vibrate") else null,
            snoozedUntil = t.numberOrNull("snoozedUntil", dates),
            updatedAt = t.number("updatedAt", dates), doneAt = t.numberOrNull("doneAt", dates),
            seriesId = if (t.has("series")) ids[t.text("series", 36)] ?: Merge.NO_SERIES else null,
            area = t.choice<Area>("area"), fromDone = t.flag("fromDone"), modifiedAt = t.number("modifiedAt", dates),
        )
    }

    private fun template(t: JSONObject, id: Long): Template {
        val timing = t.choice<TemplateTiming>("timing")
        return Template(
            id = id, uuid = t.uuid(), name = t.text("name", Limits.TITLE), text = t.text("text", Limits.TITLE),
            note = t.text("note", Limits.NOTE), timing = timing,
            minutes = t.number("minutes", if (timing == TemplateTiming.AT_TIME) 0L..1439 else leads.first..2 * leads.last).toInt(),
            repeat = rule(t), dayOfMonth = t.number("dayOfMonth", 1L..31).toInt(),
            leadMinutes = t.numberOrNull("leadMinutes", leads)?.toInt(), instant = t.flag("instant"),
            inWidget = t.flag("inWidget"), modifiedAt = t.number("modifiedAt", dates),
        )
    }

    private fun rule(parent: JSONObject): RepeatRule {
        val r = parent.opt("repeat") as? JSONObject ?: invalid()
        return RepeatRule(
            unit = r.choice("unit"), interval = r.number("interval", 1L..999).toInt(),
            weekdays = r.number("weekdays", 0L..127).toInt(), until = r.numberOrNull("until", dates),
            count = r.numberOrNull("count", 1L..999)?.toInt(),
        )
    }

    private fun invalid(): Nothing = throw BackupException(BackupError.INVALID)

    private fun JSONObject.objects(key: String): List<JSONObject> {
        val array = opt(key) as? JSONArray ?: invalid()
        if (array.length() > MAX_ITEMS) invalid()
        return List(array.length()) { array.opt(it) as? JSONObject ?: invalid() }
    }

    private fun JSONObject.text(key: String, max: Int): String =
        (opt(key) as? String)?.takeIf { it.length <= max } ?: invalid()

    private fun JSONObject.uuid(): String = text("uuid", 36).takeIf { it.matches(uuidPattern) } ?: invalid()

    private fun JSONObject.flag(key: String): Boolean = opt(key) as? Boolean ?: invalid()

    /** Nur ganze Zahlen; Kommazahlen und Zahlen als Text gelten als Fehler. */
    private fun JSONObject.numberOrNull(key: String, range: LongRange): Long? {
        if (!has(key)) return null
        val value = when (val v = opt(key)) {
            is Int -> v.toLong()
            is Long -> v
            else -> invalid()
        }
        return value.takeIf { it in range } ?: invalid()
    }

    private fun JSONObject.number(key: String, range: LongRange): Long = numberOrNull(key, range) ?: invalid()

    private inline fun <reified E : Enum<E>> JSONObject.choice(key: String): E {
        val name = opt(key)
        return enumValues<E>().find { it.name == name } ?: invalid()
    }
}
