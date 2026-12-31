package io.github.mirkanyorulmaz.todo.data

import java.time.DateTimeException
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.Year
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/** Erkennt Zeitangaben im normalen Satz, z. B. „Müll jeden Dienstag 18 Uhr“. Läuft nur auf dem Gerät. */
object Phrases {
    /** Stelle im Text; [repeat] unterscheidet Wiederholung und Termin. */
    data class Hit(val range: IntRange, val text: String, val repeat: Boolean)

    data class Found(
        val dueAt: Long? = null,
        val repeat: RepeatRule = RepeatRule(),
        val hits: List<Hit> = emptyList(),
        /** Der Text nennt einen Tag, nicht nur eine Uhrzeit. */
        val namesDay: Boolean = false,
    ) {
        /** Womit sich erkennen lässt, ob sich an den Angaben etwas geändert hat; der Termin selbst wandert bei „in 20 Min“ mit. */
        val phrases get() = hits.map { it.text }
    }

    private val dayNames = listOf("montag", "dienstag", "mittwoch", "donnerstag", "freitag", "samstag", "sonntag")
    private val shortNames = listOf("mo", "di", "mi", "do", "fr", "sa", "so")
    private val monthNames = listOf("jan", "feb", "mär", "apr", "mai", "jun", "jul", "aug", "sep", "okt", "nov", "dez")
    private val numbers = listOf("null", "ein", "zwei", "drei", "vier", "fünf", "sechs", "sieben", "acht", "neun", "zehn", "elf", "zwölf")

    private const val DAY = "(?:montag|dienstag|mittwoch|donnerstag|freitag|samstag|sonnabend|sonntag)"
    private const val DAY_LIST = "$DAY(?:s?(?:, | und | & | oder )$DAY)*"
    private const val NUMBER = "(\\d{1,4}|eine[rmn]?|ein|zwei|drei|vier|fünf|sechs|sieben|acht|neun|zehn|elf|zwölf)"
    private const val UNIT = "(minuten?|min|stunden?|std|tage?n?|wochen?|monate?n?|jahre?n?)"
    private const val PART = "(früh|morgen|vormittag|mittag|nachmittag|abend)s?"
    private const val MONTH =
        "(januar|februar|märz|april|mai|juni|juli|august|september|oktober|november|dezember|jan|feb|mär|apr|jun|jul|aug|sept?|okt|nov|dez)"
    private const val BY = "(?:bis (?:zum |spätestens )?|spätestens )?"
    private const val AT = "(?:bis (?:um )?|gegen |ab |um )?"

    private val patterns = HashMap<String, Regex>()

    /** Nur ganze Wörter: „Montagsanzug“ und „Mittagessen“ sind keine Zeitangaben. */
    private fun pattern(p: String) = synchronized(patterns) {
        patterns.getOrPut(p) { Regex("(?<![\\p{L}\\p{N}.:,\\-])(?:$p)(?![\\p{L}\\p{N}\\-]|[.:,]\\d)", RegexOption.IGNORE_CASE) }
    }

    private fun number(s: String): Int = s.toIntOrNull() ?: if (s.startsWith("ein", true)) 1 else numbers.indexOf(s.lowercase())

    private fun unit(s: String): RepeatUnit = s.lowercase().let {
        when {
            it.startsWith("min") -> RepeatUnit.MINUTES
            it.startsWith("st") -> RepeatUnit.HOURS
            it.startsWith("tag") -> RepeatUnit.DAYS
            it.startsWith("woche") -> RepeatUnit.WEEKS
            it.startsWith("monat") -> RepeatUnit.MONTHS
            else -> RepeatUnit.YEARS
        }
    }

    private fun weekday(s: String): DayOfWeek {
        val name = s.lowercase()
        val i = dayNames.indexOfFirst { name.startsWith(it) }
        return DayOfWeek.of(1 + if (i >= 0) i else if (name.startsWith("sonnabend")) 5 else shortNames.indexOf(name))
    }

    private fun part(s: String): LocalTime = when (s.lowercase()) {
        "vormittag" -> LocalTime.of(10, 0)
        "mittag" -> LocalTime.of(12, 0)
        "nachmittag" -> LocalTime.of(15, 0)
        "abend" -> LocalTime.of(18, 0)
        else -> LocalTime.of(8, 0)
    }

    /**
     * [fixedDay] ist ein schon gewählter Tag, für den dann auch eine Uhrzeit allein gilt.
     * Angaben in [ignored] (kleingeschrieben) bleiben gewöhnlicher Text.
     */
    fun parse(text: String, now: Long, zone: ZoneId, fixedDay: LocalDate? = null, ignored: Set<String> = emptySet()): Found =
        Parser(text, now, zone, fixedDay, ignored).run()

    /** Text ohne die erkannten Angaben; besteht er nur daraus, bleibt er ganz. */
    fun strip(text: String, hits: List<Hit>): String {
        val rest = hits.sortedByDescending { it.range.first }.fold(text) { t, h -> t.replaceRange(h.range, " ") }
            .replace(Regex("\\s+"), " ").replace(Regex(" (?=[,.;:!?])"), "").trim { it.isWhitespace() || it in ",;-–" }
        return if (rest.none(Char::isLetterOrDigit)) text.trim() else rest.replaceFirstChar { it.uppercase() }
    }

    private class Parser(
        text: String, private val now: Long, private val zone: ZoneId, private val fixedDay: LocalDate?, private val ignored: Set<String>,
    ) {
        private val current = Instant.ofEpochMilli(now).atZone(zone)
        private val today = current.toLocalDate()

        /** Erkanntes wird geschwärzt, damit es nicht doppelt zählt. */
        private var left = text
        private val hits = mutableListOf<Hit>()

        private var rule = RepeatRule()
        private var day: LocalDate? = null
        private var weekdays = emptyList<DayOfWeek>()
        private var time: LocalTime? = null
        private var part: LocalTime? = null
        private var minutes: Int? = null

        /** [take] liefert false, wenn die Angabe doch nicht passt, z. B. „25 Uhr“. */
        private fun find(p: String, repeat: Boolean = false, take: (List<String>) -> Boolean) {
            val match = pattern(p).find(left) ?: return
            val phrase = match.value.lowercase()
            if (phrase !in ignored) {
                if (!take(match.groupValues.drop(1))) return
                hits += Hit(match.range, phrase, repeat)
            }
            left = left.replaceRange(match.range, "\u0001".repeat(match.value.length))
        }

        private fun every(unit: RepeatUnit, interval: Int = 1): Boolean {
            if (interval !in 1..999 || rule.repeats) return false
            rule = RepeatRule(unit, interval)
            return true
        }

        private fun on(list: String): Boolean {
            if (weekdays.isNotEmpty() || day != null) return false
            weekdays = pattern("$DAY(?=s?\\b)").findAll(list.replace(Regex("s(?=\\W|$)", RegexOption.IGNORE_CASE), "")).map { weekday(it.value) }.toList()
            return weekdays.isNotEmpty()
        }

        private fun date(make: () -> LocalDate): Boolean {
            if (day != null || weekdays.isNotEmpty()) return false
            day = try {
                make()
            } catch (_: DateTimeException) {
                return false
            }
            return true
        }

        private fun clock(h: String, m: String = ""): Boolean {
            val hour = h.toInt()
            val minute = m.ifEmpty { "0" }.toInt()
            if (time != null || hour > 24 || minute > 59) return false
            time = LocalTime.of(hour % 24, minute)
            return true
        }

        private fun inMinutes(n: Int): Boolean {
            if (n <= 0 || minutes != null) return false
            minutes = n
            return true
        }

        /** Ohne Jahr der nächste solche Tag. */
        private fun monthDay(d: Int, m: Int, year: String): LocalDate {
            if (year.isNotEmpty()) return LocalDate.of(year.toInt().let { if (it < 100) 2000 + it else it }, m, d)
            // 29. Februar: das nächste Jahr, in dem es ihn gibt.
            if (d == 29 && m == 2) {
                return generateSequence(today.year) { it + 1 }.filter { Year.isLeap(it.toLong()) }
                    .map { LocalDate.of(it, 2, 29) }.first { !it.isBefore(today) }
            }
            val at = LocalDate.of(today.year, m, d)
            return if (at.isBefore(today)) at.plusYears(1) else at
        }

        private fun repeats() {
            find("(?:jeden|jede) (?:werktag|wochentag)|werktags|wochentags", true) {
                every(RepeatUnit.WEEKS).also { ok -> if (ok) weekdays = DayOfWeek.entries.take(5) }
            }
            find("jeden ($DAY_LIST) ?(früh|vormittag|mittag|nachmittag|abend)?", true) { (days, p) ->
                on(days) && every(RepeatUnit.WEEKS).also { if (p.isNotEmpty()) part = part(p) }
            }
            find("(${DAY}s(?:(?:, | und | & )${DAY}s)*)", true) { (days) ->
                // „dienstags“ allein heißt jede Woche, „alle 2 Wochen dienstags“ nicht.
                on(days) && (rule.repeats || Regex("alle ", RegexOption.IGNORE_CASE).containsMatchIn(left) || every(RepeatUnit.WEEKS))
            }
            find("jeden (morgen|vormittag|mittag|nachmittag|abend)", true) { (p) ->
                every(RepeatUnit.DAYS).also { if (it) part = part(p) }
            }
            find("(?:jeden (\\d{1,2})\\.|monatlich am (\\d{1,2})\\.)(?: (?:im|des|jeden) monats?)?", true) { (a, b) ->
                val d = (a + b).toInt()
                d in 1..31 && day == null && every(RepeatUnit.MONTHS).also {
                    if (it) day = generateSequence(today.withDayOfMonth(1)) { m -> m.plusMonths(1) }
                        .first { m -> d <= m.lengthOfMonth() && !m.withDayOfMonth(d).isBefore(today) }.withDayOfMonth(d)
                }
            }
            find("(?:alle|aller) $NUMBER $UNIT\\.?", true) { (n, u) -> every(unit(u), number(n)) }
            find("jede[nrs]? (?:zweite[nrs]?|2\\.) $UNIT", true) { (u) -> every(unit(u), 2) }
            find("jede[ns]? (minute|stunde|tag|woche|monat|jahr)", true) { (u) -> every(unit(u)) }
            find("(stündlich|täglich|wöchentlich|monatlich|jährlich)", true) { (u) ->
                every(
                    when (u.lowercase().first()) {
                        's' -> RepeatUnit.HOURS
                        't' -> RepeatUnit.DAYS
                        'w' -> RepeatUnit.WEEKS
                        'm' -> RepeatUnit.MONTHS
                        else -> RepeatUnit.YEARS
                    },
                )
            }
        }

        private fun days() {
            find("in einer (viertelstunde|halben stunde|dreiviertelstunde)") { (n) ->
                inMinutes(when (n.lowercase().first()) { 'v' -> 15; 'h' -> 30; else -> 45 })
            }
            find("in (?:anderthalb|eineinhalb|1,5) (?:stunden|std\\.?)") { inMinutes(90) }
            find("in $NUMBER $UNIT\\.?") { (n, u) ->
                val count = number(n)
                when (unit(u)) {
                    RepeatUnit.MINUTES -> inMinutes(count)
                    RepeatUnit.HOURS -> inMinutes(count * 60)
                    RepeatUnit.DAYS -> date { today.plusDays(count.toLong()) }
                    RepeatUnit.WEEKS -> date { today.plusWeeks(count.toLong()) }
                    RepeatUnit.MONTHS -> date { today.plusMonths(count.toLong()) }
                    else -> count <= 100 && date { today.plusYears(count.toLong()) }
                }
            }
            find("$BY(?:am |den )?(\\d{1,2})\\. ?$MONTH\\.?(?: (20\\d{2}))?") { (d, m, y) ->
                date { monthDay(d.toInt(), 1 + monthNames.indexOf(m.lowercase().take(3)), y) }
            }
            // Ohne „am“ nur mit Punkt am Ende, sonst wäre auch „Version 1.2“ ein Datum.
            find("$BY(?:am |den |zum )(\\d{1,2})\\.(\\d{1,2})(?:\\.(20\\d{2}|\\d{2})?)?") { (d, m, y) -> date { monthDay(d.toInt(), m.toInt(), y) } }
            find("$BY(\\d{1,2})\\.(\\d{1,2})\\.(20\\d{2}|\\d{2})?") { (d, m, y) -> date { monthDay(d.toInt(), m.toInt(), y) } }
            find("${BY}nächste woche(?: (?:am )?($DAY))?") { (d) ->
                date {
                    val monday = today.with(TemporalAdjusters.next(DayOfWeek.MONDAY))
                    if (d.isEmpty()) monday else monday.with(weekday(d))
                }
            }
            find("(?:am |dieses |nächstes )wochenende") { date { today.with(TemporalAdjusters.nextOrSame(DayOfWeek.SATURDAY)) } }
            find("$BY(heute|übermorgen|morgen)(?: $PART)?") { (d, p) ->
                date { today.plusDays(when (d.lowercase()) { "heute" -> 0; "morgen" -> 1; else -> 2 }) }.also { if (it && p.isNotEmpty()) part = part(p) }
            }
            find("$BY(?:am |diesen |nächsten |kommenden |den )?($DAY_LIST)(?: ?$PART)?") { (d, p) ->
                on(d).also { if (it && p.isNotEmpty()) part = part(p) }
            }
            // Kürzel nur vor einer Uhrzeit, denn „so“ und „do“ kommen auch sonst vor.
            find("$BY(?:am )?(mo|di|mi|do|fr|sa|so)\\.?(?=,? (?:um )?\\d{1,2}(?::\\d{2}| uhr))") { (d) ->
                (weekdays.isEmpty() && day == null).also { if (it) weekdays = listOf(weekday(d)) }
            }
        }

        private fun times() {
            // Das Ende geht nicht mit in den Termin, deshalb bleibt „von 9 bis 10 Uhr“ im Text stehen.
            val span = pattern("(?:von )?(\\d{1,2})(?::(\\d{2}))?(?: uhr)? ?(?:bis|-|–) ?(\\d{1,2})(?::(\\d{2}))? uhr").find(left)
            if (span != null) {
                clock(span.groupValues[1], span.groupValues[2])
                left = left.replaceRange(span.range, "\u0001".repeat(span.value.length))
            }
            find("$AT(\\d{1,2}):(\\d{2})(?: uhr)?") { (h, m) -> clock(h, m) }
            find("$AT(\\d{1,2})\\.(\\d{2}) uhr") { (h, m) -> clock(h, m) }
            find("$AT(\\d{1,2}) uhr(?: ([0-5]\\d))?") { (h, m) -> clock(h, m) }
            find("$AT(halb|viertel nach|viertel vor) $NUMBER(?: uhr)?") { (what, n) ->
                val hour = number(n)
                hour in 1..24 && when (what.lowercase()) {
                    "halb" -> clock("${hour - 1}", "30")
                    "viertel vor" -> clock("${hour - 1}", "45")
                    else -> clock("$hour", "15")
                }
            }
            find("um (\\d{1,2})(?= *(?:$|[,.!?\u0001]| (?:früh|morgens|mittags|abends|nachmittags)))") { (h) -> clock(h) }
            find("(?:am )?(vormittag|nachmittag|abend)|am (morgen|mittag)|(früh)|(morgen|vormittag|mittag|nachmittag|abend)s") { (a, b, c, d) ->
                // „Abend“ allein ist zu oft Teil eines Titels, außer ein Tag steht dabei.
                val alone = a.isNotEmpty() && !Regex("am $a", RegexOption.IGNORE_CASE).containsMatchIn(left)
                if (part != null || alone && day == null && weekdays.isEmpty()) return@find false
                part = part(a + b + c + d)
                true
            }
        }

        private fun wallTime(): LocalTime? {
            val clock = time ?: return part
            // „abends um 8“ meint 20 Uhr.
            return if (part != null && part!!.hour >= 15 && clock.hour in 1..11) clock.plusHours(12) else clock
        }

        private fun due(): Long? {
            minutes?.let { return Schedule.inMinutes(now, it) }
            val at = wallTime()
            fun on(d: LocalDate) = if (at == null) Schedule.withDate(null, d, now, zone) else Schedule.millis(d.atTime(at).atZone(zone))
            if (weekdays.isNotEmpty()) {
                return (0L..7L).map { today.plusDays(it) }.filter { it.dayOfWeek in weekdays }
                    .map { Schedule.millis(it.atTime(at ?: LocalTime.of(9, 0)).atZone(zone)) }.first { it > now }
            }
            day?.let { d ->
                val due = on(d)
                // Der Monatstag oder Jahrestag ist heute, die Uhrzeit aber vorbei.
                return if (due <= now && rule.repeats) Schedule.following(due, rule, zone) else due
            }
            if (at == null && !rule.repeats) return null
            if (at == null && rule.withinDay) return Schedule.inMinutes(now, rule.interval * if (rule.unit == RepeatUnit.HOURS) 60 else 1)
            fixedDay?.let { return on(it) }
            return Schedule.withTime(null, at ?: LocalTime.of(9, 0), now, zone)
        }

        fun run(): Found {
            repeats()
            days()
            times()
            val at = due() ?: return Found()
            if (at !in Limits.dates) return Found()
            // Ein einzelner Wochentag folgt aus dem Termin und wandert so mit, wenn man ihn verschiebt.
            if (weekdays.size > 1) rule = rule.copy(unit = RepeatUnit.WEEKS, weekdays = weekdays.fold(0) { mask, d -> mask or Schedule.bit(d) })
            return Found(at, rule, hits.sortedBy { it.range.first }, namesDay = day != null || weekdays.isNotEmpty() || minutes != null)
        }
    }
}
