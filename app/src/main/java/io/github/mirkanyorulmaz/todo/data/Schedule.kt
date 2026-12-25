package io.github.mirkanyorulmaz.todo.data

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters

/** Reine Zeitlogik ohne Android-Abhängigkeiten, damit sie sich direkt testen lässt. */
object Schedule {

    private const val MINUTE = 60_000L

    /** Alle Termine einer Serie ab [start], aufsteigend. */
    fun occurrences(start: Long, rule: RepeatRule, zone: ZoneId): Sequence<Long> {
        val first = Instant.ofEpochMilli(start).atZone(zone)
        val step = rule.interval.coerceAtLeast(1).toLong()
        val steps = generateSequence(0L) { it + step }
        val all: Sequence<ZonedDateTime> = when (rule.unit) {
            RepeatUnit.NONE -> sequenceOf(first)
            RepeatUnit.HOURS -> steps.map { first.plusHours(it) }
            RepeatUnit.DAYS -> steps.map { first.plusDays(it) }
            RepeatUnit.MONTHS -> steps.map { first.plusMonths(it) }
            RepeatUnit.YEARS -> steps.map { first.plusYears(it) }
            RepeatUnit.WEEKS -> {
                val mask = if (rule.weekdays == 0) bit(first.dayOfWeek) else rule.weekdays
                val monday = first.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                steps.flatMap { week ->
                    DayOfWeek.entries.asSequence()
                        .filter { mask and bit(it) != 0 }
                        .map { monday.plusWeeks(week).plusDays(it.ordinal.toLong()) }
                }.filter { !it.isBefore(first) }
            }
        }
        var result = all.map { it.toInstant().toEpochMilli() }
        rule.until?.let { end -> result = result.takeWhile { it <= end } }
        if (rule.repeats) rule.count?.let { result = result.take(it) }
        return result
    }

    fun bit(day: DayOfWeek) = 1 shl day.ordinal

    /** Setzt den Serienanker und den ersten gültigen Termin nach einer Eingabe. */
    fun Todo.anchored(zone: ZoneId): Todo {
        val due = dueAt ?: return copy(seriesStart = null, repeat = RepeatRule(), snoozedUntil = null)
        if (!repeat.repeats) return copy(seriesStart = due)
        return copy(seriesStart = due, dueAt = occurrences(due, repeat, zone).firstOrNull() ?: due)
    }

    /** Termin nach dem Erledigen, null = Serie ist zu Ende. */
    fun nextDue(todo: Todo, now: Long, zone: ZoneId): Long? {
        val due = todo.dueAt ?: return null
        if (!todo.repeat.repeats) return null
        val after = maxOf(due, now)
        return occurrences(todo.seriesStart ?: due, todo.repeat, zone).firstOrNull { it > after }
    }

    /** Erinnerungszeiten aller noch offenen Termine, aufsteigend. */
    private fun reminders(todo: Todo, zone: ZoneId): Sequence<Long> {
        val due = todo.dueAt ?: return emptySequence()
        val lead = todo.leadMinutes ?: return emptySequence()
        if (todo.doneAt != null) return emptySequence()
        val leadMillis = if (todo.repeat.unit == RepeatUnit.HOURS) 0 else lead * MINUTE
        val dates =
            if (todo.repeat.repeats) {
                occurrences(todo.seriesStart ?: due, todo.repeat, zone).dropWhile { it < due }
            } else {
                sequenceOf(due)
            }
        return dates
            // Liegt der Vorlauf schon in der Vergangenheit, wird zum Termin selbst erinnert.
            .map { if (it - leadMillis > todo.updatedAt) it - leadMillis else it }
            .filter { it > todo.updatedAt }
    }

    fun nextReminder(todo: Todo, after: Long, zone: ZoneId): Long? {
        val snooze = todo.snoozedUntil?.takeIf { it > after && todo.doneAt == null }
        return listOfNotNull(snooze, reminders(todo, zone).firstOrNull { it > after }).minOrNull()
    }

    /** War im Zeitraum ([from], [to]] eine Erinnerung fällig? */
    fun reminderDue(todo: Todo, from: Long, to: Long, zone: ZoneId): Boolean =
        nextReminder(todo, from, zone)?.let { it <= to } ?: false

    fun fromTemplate(t: Template, now: Long, zone: ZoneId): Todo {
        val base = Todo(title = t.text, note = t.note, leadMinutes = t.leadMinutes)
        val current = Instant.ofEpochMilli(now).atZone(zone)
        return when (t.timing) {
            TemplateTiming.NONE -> base
            TemplateTiming.IN_MINUTES -> {
                val due = inMinutes(now, t.minutes)
                base.copy(dueAt = due, seriesStart = due, repeat = t.repeat).anchored(zone)
            }
            TemplateTiming.AT_TIME -> {
                val time = LocalTime.of(t.minutes / 60 % 24, t.minutes % 60)
                val today = current.toLocalDate()
                if (!t.repeat.repeats) {
                    val at = today.atTime(time).atZone(zone)
                    val due = millis(if (at.isAfter(current)) at else today.plusDays(1).atTime(time).atZone(zone))
                    return base.copy(dueAt = due, seriesStart = due)
                }
                val startDay = if (t.repeat.unit == RepeatUnit.MONTHS) lastMonthDay(today, t.dayOfMonth) else today
                var start = startDay.atTime(time).atZone(zone)
                // Ist die Uhrzeit heute vorbei, beginnt ein täglicher Rhythmus morgen.
                if (t.repeat.unit != RepeatUnit.MONTHS && t.repeat.unit != RepeatUnit.WEEKS && !start.isAfter(current)) {
                    start = startDay.plusDays(1).atTime(time).atZone(zone)
                }
                // Bei „alle n Wochen/Monate“ zählt der Abstand ab dem ersten Termin.
                val first = occurrences(millis(start), t.repeat.copy(interval = 1), zone).first { it > now }
                val anchor = if (t.repeat.unit == RepeatUnit.MONTHS && t.repeat.interval == 1) millis(start) else first
                base.copy(dueAt = first, seriesStart = anchor, repeat = t.repeat)
            }
        }
    }

    /** Letzter Tag mit genau dieser Nummer, damit z. B. der 31. als Anker erhalten bleibt. */
    private fun lastMonthDay(today: LocalDate, day: Int): LocalDate {
        var month = today.withDayOfMonth(1)
        while (month.lengthOfMonth() < day || month.withDayOfMonth(day).isAfter(today)) {
            month = month.minusMonths(1)
        }
        return month.withDayOfMonth(day)
    }

    /** In n Minuten, auf volle Minuten gerundet. */
    fun inMinutes(now: Long, minutes: Int): Long = (now + minutes * MINUTE) / MINUTE * MINUTE

    fun millis(z: ZonedDateTime) = z.toInstant().toEpochMilli()
}

/** Schnellzeiten für einen Tipp in App und Widget. */
enum class QuickTime {
    NONE, MIN_15, HOUR_1, EVENING, TOMORROW, NEXT_WEEK;

    /** null = kein Termin (bei [NONE]). */
    fun resolve(now: Long, zone: ZoneId): Long? {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        fun at(day: LocalDate, hour: Int) = Schedule.millis(day.atTime(hour, 0).atZone(zone))
        return when (this) {
            NONE -> null
            MIN_15 -> Schedule.inMinutes(now, 15)
            HOUR_1 -> Schedule.inMinutes(now, 60)
            EVENING -> at(today, 18).takeIf { it > now } ?: at(today, 21).takeIf { it > now } ?: at(today.plusDays(1), 18)
            TOMORROW -> at(today.plusDays(1), 9)
            NEXT_WEEK -> at(today.with(TemporalAdjusters.next(DayOfWeek.MONDAY)), 9)
        }
    }
}
