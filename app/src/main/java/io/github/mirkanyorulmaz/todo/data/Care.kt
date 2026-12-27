package io.github.mirkanyorulmaz.todo.data

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

enum class CareState { OVERDUE, SOON, LATER }

/** Gruppen halten die vielen Vorschläge überschaubar. */
enum class CareGroup(val area: Area, val label: String) {
    HEATING(Area.HOUSE, "Heizung & Luft"),
    WATER(Area.HOUSE, "Wasser & Bad"),
    SAFETY(Area.HOUSE, "Sicherheit"),
    APPLIANCES(Area.HOUSE, "Küche & Geräte"),
    OUTSIDE(Area.HOUSE, "Dach & Garten"),
    HOME(Area.HOUSE, "Haushalt"),
    SERVICE(Area.CAR, "Werkstatt"),
    TIRES(Area.CAR, "Reifen"),
    LEVELS(Area.CAR, "Flüssigkeiten"),
    CLEAN(Area.CAR, "Pflege"),
    PAPERS(Area.CAR, "Zubehör & Papiere"),
}

/** Vorschlag für eine übliche Wartung; Abstand und Termin lassen sich beim Anlegen ändern. */
data class CareIdea(
    val group: CareGroup,
    val title: String,
    val repeat: RepeatRule,
    /** Monat für jahreszeitliche Arbeiten, sonst zählt der Abstand ab heute. */
    val month: Int? = null,
    /** false = fester Termin, z. B. immer im Oktober. */
    val fromDone: Boolean = true,
    val leadMinutes: Int = Care.WEEK,
    val popular: Boolean = false,
) {
    val area get() = group.area
}

/** Wartungen für Haus und Auto: Vorschläge und Fälligkeit, ohne Android-Abhängigkeiten. */
object Care {
    const val DAY = 1440
    private const val MAX_POPULAR = 8
    const val WEEK = 7 * DAY
    val leads = listOf(null, 0, DAY, WEEK, 2 * WEEK, 30 * DAY)

    private val time = LocalTime.of(9, 0)
    private val yearly = RepeatRule(RepeatUnit.YEARS)
    private fun months(n: Int) = RepeatRule(RepeatUnit.MONTHS, n)
    private fun years(n: Int) = RepeatRule(RepeatUnit.YEARS, n)

    val intervals = listOf(
        RepeatRule(), months(1), months(3), months(6), yearly, years(2),
    )

    /** Abstände sind übliche Richtwerte; Vorgaben von Hersteller oder Fachbetrieb gehen vor. */
    val ideas = listOf(
        CareIdea(CareGroup.HEATING, "Heizung entlüften", yearly, month = 10, fromDone = false, popular = true),
        CareIdea(CareGroup.HEATING, "Heizung warten lassen", yearly, month = 9, leadMinutes = 30 * DAY, popular = true),
        CareIdea(CareGroup.HEATING, "Heizungsdruck prüfen", months(3), leadMinutes = 0),
        CareIdea(CareGroup.HEATING, "Heizkörper entstauben", yearly, month = 9, fromDone = false),
        CareIdea(CareGroup.HEATING, "Wärmepumpe warten lassen", yearly, leadMinutes = 30 * DAY),
        CareIdea(CareGroup.HEATING, "Lüftungsfilter wechseln", months(6), popular = true),
        CareIdea(CareGroup.HEATING, "Lüftungsanlage warten lassen", yearly, leadMinutes = 30 * DAY),
        CareIdea(CareGroup.HEATING, "Klimagerät reinigen", yearly, month = 5, fromDone = false),
        CareIdea(CareGroup.HEATING, "Kaminofen reinigen", yearly, month = 9, fromDone = false),
        CareIdea(CareGroup.HEATING, "Heizöl oder Pellets bestellen", yearly, month = 8, fromDone = false, leadMinutes = 2 * WEEK),
        CareIdea(CareGroup.WATER, "Hauswasserfilter spülen", months(6)),
        CareIdea(CareGroup.WATER, "Entkalkungsanlage: Salz nachfüllen", months(2), leadMinutes = 0),
        CareIdea(CareGroup.WATER, "Duschkopf und Perlatoren entkalken", months(6), leadMinutes = 0),
        CareIdea(CareGroup.WATER, "Abflüsse reinigen", months(3), leadMinutes = 0),
        CareIdea(CareGroup.WATER, "Silikonfugen prüfen", yearly),
        CareIdea(CareGroup.WATER, "Absperrventile bewegen", months(6), leadMinutes = 0),
        CareIdea(CareGroup.WATER, "Rückstauklappe prüfen", months(6)),
        CareIdea(CareGroup.WATER, "Warmwasserspeicher warten lassen", years(2), leadMinutes = 30 * DAY),
        CareIdea(CareGroup.WATER, "Außenwasserhahn abstellen", yearly, month = 11, fromDone = false),
        CareIdea(CareGroup.SAFETY, "Rauchmelder prüfen", yearly, popular = true),
        CareIdea(CareGroup.SAFETY, "Rauchmelder austauschen", years(10), leadMinutes = 30 * DAY),
        CareIdea(CareGroup.SAFETY, "FI-Schalter testen", months(6), leadMinutes = 0),
        CareIdea(CareGroup.SAFETY, "Feuerlöscher prüfen lassen", years(2), leadMinutes = 30 * DAY),
        CareIdea(CareGroup.SAFETY, "Fenster und Türen prüfen und ölen", yearly),
        CareIdea(CareGroup.SAFETY, "Garagentor warten", yearly),
        CareIdea(CareGroup.SAFETY, "Hausapotheke prüfen", yearly),
        CareIdea(CareGroup.SAFETY, "Photovoltaikanlage prüfen lassen", years(2), leadMinutes = 30 * DAY),
        CareIdea(CareGroup.APPLIANCES, "Dunstabzugsfilter reinigen", months(3), leadMinutes = 0, popular = true),
        CareIdea(CareGroup.APPLIANCES, "Aktivkohlefilter der Dunstabzugshaube wechseln", months(6)),
        CareIdea(CareGroup.APPLIANCES, "Waschmaschine reinigen", months(3), leadMinutes = 0, popular = true),
        CareIdea(CareGroup.APPLIANCES, "Trockner: Wärmetauscher reinigen", months(3), leadMinutes = 0),
        CareIdea(CareGroup.APPLIANCES, "Geschirrspüler reinigen", months(3), leadMinutes = 0),
        CareIdea(CareGroup.APPLIANCES, "Kaffeemaschine entkalken", months(2), leadMinutes = 0),
        CareIdea(CareGroup.APPLIANCES, "Kühlschrank reinigen", months(3), leadMinutes = 0),
        CareIdea(CareGroup.APPLIANCES, "Gefrierschrank abtauen", yearly, month = 1, fromDone = false),
        CareIdea(CareGroup.APPLIANCES, "Backofen reinigen", months(3), leadMinutes = 0),
        CareIdea(CareGroup.APPLIANCES, "Staubsaugerfilter wechseln", months(6), leadMinutes = 0),
        CareIdea(CareGroup.APPLIANCES, "Wasserfilter-Kartusche wechseln", months(1), leadMinutes = 0),
        CareIdea(CareGroup.OUTSIDE, "Dachrinne reinigen", yearly, month = 11, fromDone = false, popular = true),
        CareIdea(CareGroup.OUTSIDE, "Dach prüfen", yearly, month = 4, fromDone = false, leadMinutes = 2 * WEEK),
        CareIdea(CareGroup.OUTSIDE, "Fassade auf Risse prüfen", yearly, month = 5, fromDone = false),
        CareIdea(CareGroup.OUTSIDE, "Holzterrasse ölen", yearly, month = 4, fromDone = false, leadMinutes = 2 * WEEK),
        CareIdea(CareGroup.OUTSIDE, "Rasenmäher warten", yearly, month = 3, fromDone = false),
        CareIdea(CareGroup.OUTSIDE, "Rasen vertikutieren", yearly, month = 4, fromDone = false),
        CareIdea(CareGroup.OUTSIDE, "Hecke schneiden", yearly, month = 6, fromDone = false),
        CareIdea(CareGroup.OUTSIDE, "Gartenmöbel einwintern", yearly, month = 10, fromDone = false),
        CareIdea(CareGroup.OUTSIDE, "Streusalz und Schneeschaufel bereitlegen", yearly, month = 11, fromDone = false),
        CareIdea(CareGroup.OUTSIDE, "Regentonne leeren", yearly, month = 11, fromDone = false),
        CareIdea(CareGroup.HOME, "Matratzen wenden", months(6), leadMinutes = 0),
        CareIdea(CareGroup.HOME, "Fenster putzen", months(3), leadMinutes = 0),
        CareIdea(CareGroup.HOME, "Zählerstände ablesen", months(1), leadMinutes = 0),
        CareIdea(CareGroup.HOME, "Versicherungen prüfen", yearly),
        CareIdea(CareGroup.HOME, "Strom- und Gastarif vergleichen", yearly, leadMinutes = 30 * DAY),
        CareIdea(CareGroup.HOME, "Keller auf Feuchtigkeit prüfen", months(6), leadMinutes = 0),
        CareIdea(CareGroup.SERVICE, "TÜV (HU)", years(2), leadMinutes = 30 * DAY, popular = true),
        CareIdea(CareGroup.SERVICE, "Inspektion und Ölwechsel", yearly, leadMinutes = 2 * WEEK, popular = true),
        CareIdea(CareGroup.SERVICE, "Bremsflüssigkeit wechseln", years(2), leadMinutes = 2 * WEEK),
        CareIdea(CareGroup.SERVICE, "Bremsen prüfen lassen", yearly, leadMinutes = 2 * WEEK),
        CareIdea(CareGroup.SERVICE, "Klimaanlage warten lassen", years(2), leadMinutes = 2 * WEEK),
        CareIdea(CareGroup.SERVICE, "Innenraumfilter wechseln", yearly, popular = true),
        CareIdea(CareGroup.SERVICE, "Motorluftfilter prüfen", years(2)),
        CareIdea(CareGroup.SERVICE, "Batterie prüfen", yearly, month = 10, fromDone = false),
        CareIdea(CareGroup.SERVICE, "Achsvermessung prüfen lassen", years(2), leadMinutes = 2 * WEEK),
        CareIdea(CareGroup.TIRES, "Winterreifen aufziehen", yearly, month = 10, fromDone = false, leadMinutes = 2 * WEEK, popular = true),
        CareIdea(CareGroup.TIRES, "Sommerreifen aufziehen", yearly, month = 4, fromDone = false, leadMinutes = 2 * WEEK, popular = true),
        CareIdea(CareGroup.TIRES, "Reifendruck prüfen", months(1), leadMinutes = 0, popular = true),
        CareIdea(CareGroup.TIRES, "Profiltiefe messen", months(6), leadMinutes = 0),
        CareIdea(CareGroup.TIRES, "Reifenalter prüfen", yearly),
        CareIdea(CareGroup.TIRES, "Reservereifen oder Pannenset prüfen", yearly),
        CareIdea(CareGroup.LEVELS, "Ölstand prüfen", months(1), leadMinutes = 0),
        CareIdea(CareGroup.LEVELS, "Kühlmittelstand prüfen", months(3), leadMinutes = 0),
        CareIdea(CareGroup.LEVELS, "Scheibenwischwasser nachfüllen", months(1), leadMinutes = 0),
        CareIdea(CareGroup.LEVELS, "Frostschutz prüfen", yearly, month = 11, fromDone = false),
        CareIdea(CareGroup.LEVELS, "AdBlue nachfüllen", months(6), leadMinutes = 0),
        CareIdea(CareGroup.CLEAN, "Auto waschen", months(1), leadMinutes = 0),
        CareIdea(CareGroup.CLEAN, "Innenraum reinigen", months(3), leadMinutes = 0),
        CareIdea(CareGroup.CLEAN, "Lack wachsen", months(6), leadMinutes = 0),
        CareIdea(CareGroup.CLEAN, "Unterboden nach dem Winter waschen", yearly, month = 3, fromDone = false),
        CareIdea(CareGroup.CLEAN, "Scheibenwischer wechseln", yearly, month = 10, fromDone = false),
        CareIdea(CareGroup.CLEAN, "Türdichtungen pflegen", yearly, month = 11, fromDone = false),
        CareIdea(CareGroup.CLEAN, "Licht prüfen", yearly, month = 10, fromDone = false),
        CareIdea(CareGroup.PAPERS, "Kfz-Versicherung vergleichen", yearly, month = 11, fromDone = false),
        CareIdea(CareGroup.PAPERS, "Verbandskasten prüfen", yearly),
        CareIdea(CareGroup.PAPERS, "Warnwesten und Warndreieck prüfen", yearly),
        CareIdea(CareGroup.PAPERS, "Schlüsselbatterie wechseln", years(2)),
        CareIdea(CareGroup.PAPERS, "Auslandsschutzbrief prüfen", yearly, month = 5, fromDone = false),
        CareIdea(CareGroup.PAPERS, "Vignette besorgen", yearly, month = 1, fromDone = false, leadMinutes = 2 * WEEK),
    )

    /**
     * Vorschläge einer Gruppe; ohne Gruppe die beliebtesten des Bereichs: zuerst die laut [uses]
     * am häufigsten eingetragenen, dahinter die feste Auswahl für den Anfang.
     */
    fun ideas(area: Area, group: CareGroup?, uses: Map<String, Int> = emptyMap()): List<CareIdea> {
        val all = ideas.filter { it.area == area }
        if (group != null) return all.filter { it.group == group }
        val used = all.filter { (uses[it.title] ?: 0) > 0 }.sortedByDescending { uses[it.title] }
        return (used + all.filter { it.popular }).distinct().take(MAX_POPULAR)
    }

    /** Vorschlag, aus dem [todo] entstanden ist, auch wenn der Titel ergänzt wurde, z. B. „TÜV (HU) Golf“. */
    fun ideaOf(todo: Todo): CareIdea? = ideas.find { it.area == todo.area && todo.title.contains(it.title, ignoreCase = true) }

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
