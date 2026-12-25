package io.github.mirkanyorulmaz.todo.data

import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

object Labels {
    val days = listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So")

    private val time = DateTimeFormatter.ofPattern("HH:mm", Locale.GERMAN)
    private val date = DateTimeFormatter.ofPattern("d. MMM", Locale.GERMAN)
    private val dateYear = DateTimeFormatter.ofPattern("d. MMM yyyy", Locale.GERMAN)

    fun time(minuteOfDay: Int) = String.format(Locale.GERMAN, "%02d:%02d", minuteOfDay / 60, minuteOfDay % 60)

    fun time(at: Long, zone: ZoneId): String = Instant.ofEpochMilli(at).atZone(zone).format(time)

    fun day(at: Long, now: Long, zone: ZoneId): String {
        val d = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        return when (ChronoUnit.DAYS.between(today, d)) {
            -1L -> "Gestern"
            0L -> "Heute"
            1L -> "Morgen"
            in 2L..6L -> days[d.dayOfWeek.ordinal]
            else -> d.format(if (d.year == today.year) date else dateYear)
        }
    }

    fun due(at: Long, now: Long, zone: ZoneId) = "${day(at, now, zone)}, ${time(at, zone)}"

    fun weekdays(mask: Int): String = when (mask) {
        0b0011111 -> "Mo–Fr"
        0b1100000 -> "Sa, So"
        0b1111111 -> "jeden Tag"
        else -> DayOfWeek.entries.filter { mask and Schedule.bit(it) != 0 }.joinToString(", ") { days[it.ordinal] }
    }

    fun repeat(rule: RepeatRule): String {
        val n = rule.interval
        val base = when (rule.unit) {
            RepeatUnit.NONE -> return ""
            RepeatUnit.HOURS -> if (n == 1) "Stündlich" else "Alle $n Stunden"
            RepeatUnit.DAYS -> if (n == 1) "Täglich" else "Alle $n Tage"
            RepeatUnit.WEEKS -> if (n == 1) "Wöchentlich" else "Alle $n Wochen"
            RepeatUnit.MONTHS -> if (n == 1) "Monatlich" else "Alle $n Monate"
            RepeatUnit.YEARS -> if (n == 1) "Jährlich" else "Alle $n Jahre"
        }
        return if (rule.unit == RepeatUnit.WEEKS && rule.weekdays != 0) "$base (${weekdays(rule.weekdays)})" else base
    }

    fun lead(minutes: Int?): String = when (minutes) {
        null -> "Keine"
        0 -> "Pünktlich"
        60 -> "1 Std. vorher"
        1440 -> "1 Tag vorher"
        else -> "$minutes Min. vorher"
    }

    fun quick(q: QuickTime, now: Long, zone: ZoneId): String = when (q) {
        QuickTime.NONE -> "Ohne Zeit"
        QuickTime.MIN_15 -> "15 Min."
        QuickTime.HOUR_1 -> "1 Std."
        QuickTime.EVENING, QuickTime.TOMORROW -> due(q.resolve(now, zone)!!, now, zone)
        QuickTime.NEXT_WEEK -> "Nächster Mo, 09:00"
    }

    fun template(t: Template): String {
        val timing = when (t.timing) {
            TemplateTiming.NONE -> "Ohne Zeit"
            TemplateTiming.IN_MINUTES -> "In ${duration(t.minutes)}"
            TemplateTiming.AT_TIME -> "${time(t.minutes)} Uhr"
        }
        val rule = if (t.timing == TemplateTiming.NONE) "" else repeat(t.repeat)
        val day = if (rule.isNotEmpty() && t.repeat.unit == RepeatUnit.MONTHS) "am ${t.dayOfMonth}." else ""
        return listOf(rule, day, timing).filter { it.isNotEmpty() }.joinToString(" · ")
    }

    fun duration(minutes: Int): String = when {
        minutes < 60 -> "$minutes Min."
        minutes % 1440 == 0 -> if (minutes == 1440) "1 Tag" else "${minutes / 1440} Tagen"
        minutes % 60 == 0 -> "${minutes / 60} Std."
        else -> "${minutes / 60} Std. ${minutes % 60} Min."
    }
}
