package io.github.mirkanyorulmaz.todo.data

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

enum class CareState { OVERDUE, SOON, LATER }

/** Vorschlag für eine übliche Wartung; Abstand und Termin lassen sich beim Anlegen ändern. */
data class CareIdea(
    val area: Area,
    val title: String,
    val repeat: RepeatRule,
    /** Monat für jahreszeitliche Arbeiten, sonst zählt der Abstand ab heute. */
    val month: Int? = null,
    /** false = fester Termin, z. B. immer im Oktober. */
    val fromDone: Boolean = true,
    val leadMinutes: Int = Care.WEEK,
)

/** Wartungen für Haus und Auto: Vorschläge und Fälligkeit, ohne Android-Abhängigkeiten. */
object Care {
    const val DAY = 1440
    const val WEEK = 7 * DAY
    val leads = listOf(null, 0, DAY, WEEK, 2 * WEEK, 30 * DAY)

    private val time = LocalTime.of(9, 0)
    private val yearly = RepeatRule(RepeatUnit.YEARS)
    private fun months(n: Int) = RepeatRule(RepeatUnit.MONTHS, n)

    val intervals = listOf(
        RepeatRule(), months(1), months(3), months(6), yearly, RepeatRule(RepeatUnit.YEARS, 2),
    )

    val ideas = listOf(
        CareIdea(Area.HOUSE, "Heizung entlüften", yearly, month = 10, fromDone = false),
        CareIdea(Area.HOUSE, "Heizung warten lassen", yearly, month = 9, leadMinutes = 30 * DAY),
        CareIdea(Area.HOUSE, "Lüftungsfilter wechseln", months(6)),
        CareIdea(Area.HOUSE, "Dunstabzugsfilter reinigen", months(3)),
        CareIdea(Area.HOUSE, "Hauswasserfilter spülen", months(6)),
        CareIdea(Area.HOUSE, "Rauchmelder prüfen", yearly),
        CareIdea(Area.HOUSE, "Waschmaschine reinigen", months(3)),
        CareIdea(Area.HOUSE, "Dachrinne reinigen", yearly, month = 11, fromDone = false),
        CareIdea(Area.CAR, "TÜV (HU)", RepeatRule(RepeatUnit.YEARS, 2), leadMinutes = 30 * DAY),
        CareIdea(Area.CAR, "Inspektion und Ölwechsel", yearly, leadMinutes = 2 * WEEK),
        CareIdea(Area.CAR, "Winterreifen aufziehen", yearly, month = 10, fromDone = false, leadMinutes = 2 * WEEK),
        CareIdea(Area.CAR, "Sommerreifen aufziehen", yearly, month = 4, fromDone = false, leadMinutes = 2 * WEEK),
        CareIdea(Area.CAR, "Reifendruck prüfen", months(1), leadMinutes = 0),
        CareIdea(Area.CAR, "Innenraumfilter wechseln", yearly),
        CareIdea(Area.CAR, "Frostschutz prüfen", yearly, month = 11, fromDone = false),
        CareIdea(Area.CAR, "Verbandskasten prüfen", yearly),
    )

    fun fromIdea(idea: CareIdea, today: LocalDate, zone: ZoneId): Todo {
        val due = idea.month?.let { month ->
            val first = LocalDate.of(today.year, month, 1)
            at(if (first.isAfter(today)) first else first.plusYears(1), zone)
        } ?: afterDone(today, idea.repeat, zone)
        return Todo(
            title = idea.title, area = idea.area, dueAt = due, repeat = idea.repeat,
            fromDone = idea.fromDone, leadMinutes = idea.leadMinutes,
        )
    }

    /** Leere Wartung; ohne andere Angaben jährlich. */
    fun blank(area: Area, today: LocalDate, zone: ZoneId) = Todo(
        title = "", area = area, dueAt = afterDone(today, yearly, zone), repeat = yearly, fromDone = true, leadMinutes = WEEK,
    )

    fun at(day: LocalDate, zone: ZoneId): Long = Schedule.millis(day.atTime(time).atZone(zone))

    /** Nächster Termin, wenn zuletzt am [done] erledigt; ohne Wiederholung derselbe Tag. */
    fun afterDone(done: LocalDate, rule: RepeatRule, zone: ZoneId): Long =
        if (rule.repeats) Schedule.following(at(done, zone), rule, zone) else at(done, zone)

    /** Eine Zeile für Widgets: „2 bald fällig · TÜV (HU), in 3 Tagen“. */
    fun summary(items: List<Todo>, now: Long, zone: ZoneId): String {
        val next = items.filter { it.dueAt != null }.minByOrNull { it.dueAt!! } ?: return "Noch nichts geplant"
        val urgent = items.count { state(it, now) != CareState.LATER }
        return listOfNotNull(
            "$urgent bald fällig".takeIf { urgent > 0 }, "${next.title}, ${remaining(next.dueAt!!, now, zone)}",
        ).joinToString(" · ")
    }

    /** Bald fällig: ab der Erinnerung, mindestens aber eine Woche vorher. */
    fun state(todo: Todo, now: Long): CareState {
        val due = todo.dueAt ?: return CareState.SOON
        val ahead = maxOf(todo.leadMinutes ?: 0, WEEK) * 60_000L
        return when {
            due < now -> CareState.OVERDUE
            due - ahead <= now -> CareState.SOON
            else -> CareState.LATER
        }
    }

    /** Wartungen, die erst in Monaten anstehen, sollen die normale Liste nicht füllen. */
    fun inOpenList(todo: Todo, now: Long) = todo.area == Area.NONE || state(todo, now) != CareState.LATER

    /** Verstrichener Anteil seit der letzten Fälligkeit, 0 bis 1. */
    fun progress(todo: Todo, now: Long, zone: ZoneId): Float {
        val due = todo.dueAt ?: return 0f
        if (due <= now) return 1f
        val rule = if (todo.repeat.repeats) todo.repeat else yearly
        val length = Schedule.following(due, rule.copy(until = null, count = null), zone) - due
        return (1 - (due - now).toFloat() / length).coerceIn(0f, 1f)
    }

    /** Zeit bis zur Fälligkeit, so grob wie nötig: „in 5 Tagen“, „in 3 Monaten“. */
    fun remaining(due: Long, now: Long, zone: ZoneId): String {
        val from = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val to = Instant.ofEpochMilli(due).atZone(zone).toLocalDate()
        val days = ChronoUnit.DAYS.between(from, to)
        val (n, unit) = rough(if (days < 0) to else from, if (days < 0) from else to)
        return when {
            days == 0L -> "heute"
            days == 1L -> "morgen"
            days < 0 -> "seit $n $unit überfällig"
            else -> "in $n $unit"
        }
    }

    private fun rough(from: LocalDate, to: LocalDate): Pair<Long, String> {
        val days = ChronoUnit.DAYS.between(from, to)
        val months = ChronoUnit.MONTHS.between(from, to)
        val years = ChronoUnit.YEARS.between(from, to)
        return when {
            days < 60 -> days to if (days == 1L) "Tag" else "Tagen"
            months < 24 -> months to if (months == 1L) "Monat" else "Monaten"
            else -> years to "Jahren"
        }
    }
}
