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

    /** Tag mit Monat und Jahr, für Termine in weiter Ferne. */
    fun date(at: Long, zone: ZoneId): String = Instant.ofEpochMilli(at).atZone(zone).format(dateYear)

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
            RepeatUnit.MINUTES -> if (n == 1) "Jede Minute" else "Alle $n Minuten"
            RepeatUnit.HOURS -> if (n == 1) "Stündlich" else "Alle $n Stunden"
            RepeatUnit.DAYS -> if (n == 1) "Täglich" else "Alle $n Tage"
            RepeatUnit.WEEKS -> if (n == 1) "Wöchentlich" else "Alle $n Wochen"
            RepeatUnit.MONTHS -> if (n == 1) "Monatlich" else "Alle $n Monate"
            RepeatUnit.YEARS -> if (n == 1) "Jährlich" else "Alle $n Jahre"
        }
        return if (rule.unit == RepeatUnit.WEEKS && rule.weekdays != 0) "$base (${weekdays(rule.weekdays)})" else base
    }

    /** Einheit hinter „Alle n“, passend zur Zahl. */
    fun unit(rule: RepeatRule): String {
        val one = rule.interval == 1
        return when (rule.unit) {
            RepeatUnit.NONE -> ""
            RepeatUnit.MINUTES -> if (one) "Minute" else "Minuten"
            RepeatUnit.HOURS -> if (one) "Stunde" else "Stunden"
            RepeatUnit.DAYS -> if (one) "Tag" else "Tage"
            RepeatUnit.WEEKS -> if (one) "Woche" else "Wochen"
            RepeatUnit.MONTHS -> if (one) "Monat" else "Monate"
            RepeatUnit.YEARS -> if (one) "Jahr" else "Jahre"
        }
    }

    /** Die ersten vier Termine einer Serie; null, wenn sie vor dem ersten Termin endet. */
    fun next(start: Long, rule: RepeatRule, zone: ZoneId): String? {
        val dates = Schedule.occurrences(start, rule, zone).take(5).toList()
        if (dates.isEmpty()) return null
        val shown = dates.take(4).map { at ->
            val d = Instant.ofEpochMilli(at).atZone(zone)
            when {
                rule.withinDay -> d.format(time)
                rule.unit == RepeatUnit.YEARS -> d.format(dateYear)
                else -> "${days[d.dayOfWeek.ordinal]} ${d.format(date)}"
            }
        }
        return "Termine: " + shown.joinToString(", ") + if (dates.size > 4) "\u00a0…" else ""
    }

    fun lead(minutes: Int?): String = when (minutes) {
        null -> "Keine"
        0 -> "Pünktlich"
        else -> "${duration(minutes, "Tage")} vorher"
    }

    /** Schnellzeit in zwei Zeilen: Name und Uhrzeit. */
    fun quickTile(q: QuickTime, now: Long, zone: ZoneId): Pair<String, String> {
        val at = q.resolve(now, zone) ?: return "Ohne Zeit" to "nur Notiz"
        val name = when (q) {
            QuickTime.MIN_15 -> "15 Min."
            QuickTime.HOUR_1 -> "1 Std."
            QuickTime.NEXT_WEEK -> "Nächster Mo"
            else -> day(at, now, zone)
        }
        return name to time(at, zone)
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

    /** [days] ist die Mehrzahl passend zum Satz: „in 2 Tagen“, aber „2 Tage vorher“. */
    fun duration(minutes: Int, days: String = "Tagen"): String {
        val d = minutes / 1440
        val h = minutes % 1440 / 60
        val m = minutes % 60
        return listOfNotNull(
            if (d == 1) "1 Tag" else "$d $days".takeIf { d > 0 },
            "$h Std.".takeIf { h > 0 },
            "$m Min.".takeIf { m > 0 || minutes == 0 },
        ).joinToString(" ")
    }
}
