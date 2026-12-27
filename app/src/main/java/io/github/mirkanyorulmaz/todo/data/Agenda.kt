package io.github.mirkanyorulmaz.todo.data

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/** Eintrag an einem Kalendertag. */
data class AgendaItem(
    val todo: Todo,
    val at: Long,
    /** Spätere Wiederholung, noch nicht der nächste Termin. */
    val planned: Boolean = false,
    val done: Boolean = false,
)

/** Verteilt Todos und Wartungen auf Kalendertage, ohne Android-Abhängigkeiten. */
object Agenda {
    /** Ganze Wochen von Montag bis Sonntag, die den Monat enthalten. */
    fun days(month: YearMonth): List<LocalDate> {
        val start = month.atDay(1).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val end = month.atEndOfMonth().with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))
        return generateSequence(start) { it.plusDays(1) }.takeWhile { !it.isAfter(end) }.toList()
    }

    /** Vier ganze Wochen ab der laufenden, für die Terminwahl. */
    fun comingWeeks(today: LocalDate): List<LocalDate> {
        val start = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        return List(28) { start.plusDays(it.toLong()) }
    }

    /** Einträge von [first] bis [last], je Tag nach Uhrzeit; Tage ohne Einträge fehlen. */
    fun between(first: LocalDate, last: LocalDate, open: List<Todo>, done: List<Todo>, zone: ZoneId): Map<LocalDate, List<AgendaItem>> {
        val items = open.flatMap { upcoming(it, first, last, zone) } +
            done.mapNotNull { todo -> todo.doneAt?.let { AgendaItem(todo, it, done = true) } }
        return items.groupBy { Instant.ofEpochMilli(it.at).atZone(zone).toLocalDate() }
            .filterKeys { it in first..last }
            .mapValues { (_, day) -> day.sortedWith(compareBy({ it.done }, { it.at })) }
    }

    private fun upcoming(todo: Todo, first: LocalDate, last: LocalDate, zone: ZoneId): List<AgendaItem> {
        val due = todo.dueAt ?: return emptyList()
        val next = AgendaItem(todo, due)
        // Ab Erledigung gezählt steht nur der nächste Termin fest.
        if (!todo.repeat.repeats || todo.fromDone) return listOf(next)
        val from = maxOf(start(first, zone), due + 1)
        val end = start(last.plusDays(1), zone)
        val dates = if (todo.repeat.withinDay) {
            // Mehrmals am Tag: je Tag genügt der erste Termin.
            generateSequence(first) { it.plusDays(1) }.takeWhile { !it.isAfter(last) }.mapNotNull { day ->
                val dayStart = maxOf(start(day, zone), due + 1)
                occurrences(todo, due, zone, dayStart).firstOrNull()?.takeIf { it < start(day.plusDays(1), zone) }
            }.filter { !sameDay(it, due, zone) }
        } else {
            occurrences(todo, due, zone, from).takeWhile { it < end }
        }
        return listOf(next) + dates.map { AgendaItem(todo, it, planned = true) }
    }

    private fun occurrences(todo: Todo, due: Long, zone: ZoneId, from: Long) =
        Schedule.occurrences(todo.seriesStart ?: due, todo.repeat, zone, from = from).dropWhile { it < from }

    private fun sameDay(a: Long, b: Long, zone: ZoneId) =
        Instant.ofEpochMilli(a).atZone(zone).toLocalDate() == Instant.ofEpochMilli(b).atZone(zone).toLocalDate()

    private fun start(day: LocalDate, zone: ZoneId) = Schedule.millis(day.atStartOfDay(zone))
}
