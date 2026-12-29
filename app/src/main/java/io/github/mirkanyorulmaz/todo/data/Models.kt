package io.github.mirkanyorulmaz.todo.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

enum class RepeatUnit { NONE, MINUTES, HOURS, DAYS, WEEKS, MONTHS, YEARS }

/**
 * [weekdays] ist eine Bitmaske (Bit 0 = Montag) und gilt nur für [RepeatUnit.WEEKS];
 * 0 bedeutet: der Wochentag des Starts.
 */
data class RepeatRule(
    val unit: RepeatUnit = RepeatUnit.NONE,
    val interval: Int = 1,
    val weekdays: Int = 0,
    val until: Long? = null,
    val count: Int? = null,
) {
    val repeats get() = unit != RepeatUnit.NONE

    /** Mehrmals am Tag möglich; dann wird immer zum Termin selbst erinnert. */
    val withinDay get() = unit == RepeatUnit.MINUTES || unit == RepeatUnit.HOURS
}

/** Bereich einer Wartung; [NONE] ist ein gewöhnliches Todo. */
enum class Area(val label: String) { NONE(""), HOUSE("Haus"), CAR("Auto") }

/** Kennung, die auf allen Geräten gilt; die ids der Datenbank gelten nur auf einem. */
fun newUuid() = UUID.randomUUID().toString()

@Entity(tableName = "todos", indices = [Index("uuid", unique = true)])
data class Todo(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val note: String = "",
    /** Nächster offener Termin, null = ohne Zeit. */
    val dueAt: Long? = null,
    /** Anker der Wiederholung; alle Termine werden von hier aus berechnet. */
    val seriesStart: Long? = null,
    @Embedded(prefix = "repeat_") val repeat: RepeatRule = RepeatRule(),
    /** Vorlauf der Erinnerung in Minuten, null = keine Erinnerung. */
    val leadMinutes: Int? = 0,
    /** Vibriert die Erinnerung? null = wie in den Einstellungen gewählt. */
    val vibrate: Boolean? = null,
    val snoozedUntil: Long? = null,
    val updatedAt: Long = 0,
    val doneAt: Long? = null,
    /** Bei erledigten Einzelterminen einer Serie: id der laufenden Serie. */
    val seriesId: Long? = null,
    val area: Area = Area.NONE,
    /** true = der nächste Termin zählt ab dem Erledigen statt ab dem festen Termin. */
    val fromDone: Boolean = false,
    val uuid: String = newUuid(),
    /** Letzte Änderung überhaupt, für den Abgleich; [updatedAt] steuert dagegen die Erinnerungen. */
    val modifiedAt: Long = 0,
)

enum class TemplateTiming { NONE, IN_MINUTES, AT_TIME }

@Entity(tableName = "templates", indices = [Index("uuid", unique = true)])
data class Template(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val text: String,
    val note: String = "",
    val timing: TemplateTiming = TemplateTiming.NONE,
    /** Minuten ab jetzt (IN_MINUTES) oder Minute des Tages (AT_TIME). */
    val minutes: Int = 0,
    @Embedded(prefix = "repeat_") val repeat: RepeatRule = RepeatRule(),
    /** Nur für monatliche Vorlagen. */
    val dayOfMonth: Int = 1,
    val leadMinutes: Int? = 0,
    /** true = Antippen legt das Todo sofort an, false = vorher bearbeiten. */
    val instant: Boolean = true,
    val inWidget: Boolean = true,
    val uuid: String = newUuid(),
    val modifiedAt: Long = 0,
)

/** Merkt sich nur, dass ein Eintrag gelöscht wurde, nicht seinen Inhalt. */
@Entity(tableName = "deleted")
data class Tombstone(@PrimaryKey val uuid: String, val deletedAt: Long)
