package io.github.mirkanyorulmaz.todo.data

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** Reine Zeitlogik ohne Android-Abhängigkeiten, damit sie sich direkt testen lässt. */
object Schedule {

    private const val MINUTE = 60_000L

    /**
     * Alle Termine einer Serie ab [start], aufsteigend. Bei Minuten, Stunden und Tagen werden Termine
     * vor [from] übersprungen, damit lange laufende Serien schnell bleiben.
     */
    fun occurrences(start: Long, rule: RepeatRule, zone: ZoneId, from: Long = start): Sequence<Long> {
        val first = Instant.ofEpochMilli(start).atZone(zone)
        val step = rule.interval.coerceAtLeast(1).toLong()
        val skipped = when (rule.unit) {
            RepeatUnit.MINUTES -> (from - start).coerceAtLeast(0) / (step * MINUTE)
            RepeatUnit.HOURS -> (from - start).coerceAtLeast(0) / (step * 60 * MINUTE)
            // Einen Schritt Reserve, weil Tage bei der Zeitumstellung 23 oder 25 Stunden haben.
            RepeatUnit.DAYS -> ((from - start) / (step * 1440 * MINUTE) - 1).coerceAtLeast(0)
            else -> 0
        }
        val steps = generateSequence(skipped * step) { it + step }
        val all: Sequence<ZonedDateTime> = when (rule.unit) {
            RepeatUnit.NONE -> sequenceOf(first)
            RepeatUnit.MINUTES -> steps.map { first.plusMinutes(it) }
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
        if (rule.repeats) rule.count?.let { result = result.take((it - skipped).coerceAtLeast(0).toInt()) }
        return result
    }

    fun bit(day: DayOfWeek) = 1 shl day.ordinal

    /** Setzt den Serienanker und den ersten gültigen Termin nach einer Eingabe. */
    fun Todo.anchored(zone: ZoneId): Todo {
        val due = dueAt ?: return copy(seriesStart = null, repeat = RepeatRule(), snoozedUntil = null)
        if (!repeat.repeats) return copy(seriesStart = due)
        return copy(seriesStart = due, dueAt = occurrences(due, repeat, zone).firstOrNull() ?: due)
    }

    /**
     * Serie nach einer Änderung an [old], die den Anker neu setzt. Die Anzahl zählt ab dem Anker,
     * deshalb gehen die bisherigen Termine ab, außer es wurde eine andere Anzahl gewählt.
     */
    fun moved(old: Todo?, todo: Todo, zone: ZoneId): Todo {
        val due = old?.dueAt ?: return todo
        val count = old.repeat.count?.takeIf { it == todo.repeat.count } ?: return todo
        val passed = occurrences(old.seriesStart ?: due, old.repeat, zone).takeWhile { it < due }.count()
        return todo.copy(repeat = todo.repeat.copy(count = (count - passed).coerceAtLeast(1)))
    }

    /** Erster Termin nach [start] im Abstand von [rule], ohne Rücksicht auf ein Ende. */
    fun following(start: Long, rule: RepeatRule, zone: ZoneId): Long =
        occurrences(start, rule.copy(until = null, count = null), zone).first { it > start }

    /** Serie, nach dem Erledigen, wenn als Nächstes [next] ansteht. */
    fun advanced(series: Todo, next: Long): Todo = series.copy(
        dueAt = next, snoozedUntil = null,
        // Ab Erledigung gezählt gibt es keinen festen Rhythmus, jeder Termin ist ein neuer Anfang.
        seriesStart = if (series.fromDone) next else series.seriesStart,
    )

    /** Serie, nachdem das Erledigen von [done] zurückgenommen wurde. */
    fun rewound(series: Todo, done: Todo): Todo =
        if (series.fromDone) {
            series.copy(dueAt = done.dueAt, seriesStart = done.dueAt)
        } else {
            series.copy(dueAt = listOfNotNull(series.dueAt, done.dueAt).minOrNull())
        }

    /** Termin nach dem Erledigen, null = Serie ist zu Ende. */
    fun nextDue(todo: Todo, now: Long, zone: ZoneId): Long? = upcoming(todo, now, zone)?.takeIf { it in Limits.dates }

    private fun upcoming(todo: Todo, now: Long, zone: ZoneId): Long? {
        val due = todo.dueAt ?: return null
        if (!todo.repeat.repeats) return null
        if (todo.fromDone) {
            if (todo.repeat.withinDay) return following(inMinutes(now, 0), todo.repeat, zone)
            val time = Instant.ofEpochMilli(due).atZone(zone).toLocalTime()
            val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
            return following(millis(today.atTime(time).atZone(zone)), todo.repeat, zone)
        }
        val after = maxOf(due, now)
        return occurrences(todo.seriesStart ?: due, todo.repeat, zone, from = after).firstOrNull { it > after }
    }

    /** Nächste Erinnerung an einen Termin nach [after], ohne die verschobene. */
    private fun nextPlanned(todo: Todo, after: Long, zone: ZoneId): Long? {
        val due = todo.dueAt ?: return null
        val minutes = todo.leadMinutes ?: return null
        val lead = if (todo.repeat.withinDay) 0 else minutes * MINUTE
        val dates =
            if (todo.repeat.repeats) {
                occurrences(todo.seriesStart ?: due, todo.repeat, zone, from = maxOf(due, after)).dropWhile { it < due }
            } else {
                sequenceOf(due)
            }
        val from = maxOf(after, todo.updatedAt)
        val ahead = dates.map { it - lead }.firstOrNull { it > from }
        // Liegt der Vorlauf schon in der Vergangenheit, wird zum Termin selbst erinnert.
        val atDue = dates.takeWhile { it - lead <= todo.updatedAt }.firstOrNull { it > from }
        // Bei langem Vorlauf kann ein späterer Termin zuerst an der Reihe sein.
        return listOfNotNull(ahead, atDue).minOrNull()
    }

    fun nextReminder(todo: Todo, after: Long, zone: ZoneId): Long? {
        if (todo.doneAt != null) return null
        return listOfNotNull(todo.snoozedUntil?.takeIf { it > after }, nextPlanned(todo, after, zone)).minOrNull()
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
                val every = t.repeat.copy(interval = 1)
                val first = occurrences(millis(start), every, zone).firstOrNull { it > now }
                    // Die Wiederholung ist schon zu Ende, z. B. in einer alten Sicherung: nur noch einmal eintragen.
                    ?: return occurrences(millis(start), every.copy(until = null, count = null), zone).first { it > now }
                        .let { base.copy(dueAt = it, seriesStart = it) }
                val anchor = when {
                    t.repeat.unit != RepeatUnit.MONTHS -> first
                    t.repeat.interval == 1 -> millis(start)
                    else -> millis(monthAnchor(first, t, zone).atTime(time).atZone(zone))
                }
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

    /**
     * Tag im Rhythmus von [t], der den gewählten Monatstag hat. Der erste Termin selbst taugt dafür nicht,
     * wenn er in einen kurzen Monat fällt: Aus dem 31. würde sonst für immer der 28.
     */
    private fun monthAnchor(first: Long, t: Template, zone: ZoneId): LocalDate {
        val months = generateSequence(YearMonth.from(Instant.ofEpochMilli(first).atZone(zone))) { it.minusMonths(t.repeat.interval.toLong()) }
            .takeWhile { it.year >= 1970 }
        // Gibt es den Tag in diesem Rhythmus nie, z. B. jährlich am 31. Februar, zählt der längste Monat.
        val month = months.firstOrNull { it.lengthOfMonth() >= t.dayOfMonth } ?: months.maxBy { it.lengthOfMonth() }
        return month.atDay(minOf(t.dayOfMonth, month.lengthOfMonth()))
    }

    /** In n Minuten, auf volle Minuten gerundet. */
    fun inMinutes(now: Long, minutes: Int): Long = (now + minutes * MINUTE) / MINUTE * MINUTE

    /** Termin nach Wahl eines Tages; ohne bisherige Uhrzeit 9 Uhr oder, falls vorbei, in einer Stunde. */
    fun withDate(due: Long?, day: LocalDate, now: Long, zone: ZoneId): Long {
        if (due != null) return millis(day.atTime(Instant.ofEpochMilli(due).atZone(zone).toLocalTime()).atZone(zone))
        val morning = millis(day.atTime(9, 0).atZone(zone))
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        return if (day == today && morning <= now) inMinutes(now, 60) else morning
    }

    /** Termin nach Wahl einer Uhrzeit; ohne bisherigen Tag der nächste, an dem sie noch kommt. */
    fun withTime(due: Long?, time: LocalTime, now: Long, zone: ZoneId): Long {
        val day = Instant.ofEpochMilli(due ?: now).atZone(zone).toLocalDate()
        // Erinnert wird zur vollen Minute, auch wenn die Vorgabe von der aktuellen Uhrzeit stammt.
        val minute = time.truncatedTo(ChronoUnit.MINUTES)
        val at = millis(day.atTime(minute).atZone(zone))
        return if (due == null && at <= now) millis(day.plusDays(1).atTime(minute).atZone(zone)) else at
    }

    /** Letzter Moment des Tages, damit eine Serie den gewählten Endtag noch enthält. */
    fun endOf(day: LocalDate, zone: ZoneId): Long = millis(day.plusDays(1).atStartOfDay(zone)) - 1

    fun millis(z: ZonedDateTime) = z.toInstant().toEpochMilli()
}

/** Schnellzeiten für einen Tipp in App und Widget. */
enum class QuickTime {
    NONE, MIN_15, HOUR_1, EVENING, TOMORROW, NEXT_WEEK;

    /** Hängt nicht davon ab, wann man tippt. */
    val fixed get() = this != MIN_15 && this != HOUR_1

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
