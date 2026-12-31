package io.github.mirkanyorulmaz.todo

import io.github.mirkanyorulmaz.todo.data.Labels
import io.github.mirkanyorulmaz.todo.data.Phrases
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class PhrasesTest {
    private val zone = ZoneId.of("Europe/Berlin")

    // Ein Donnerstag.
    private val now = LocalDateTime.parse("2026-12-31T10:07:30").atZone(zone).toInstant().toEpochMilli()

    /** Termin, Wiederholung und übrig gebliebener Text in einer Zeile. */
    private fun read(text: String, day: LocalDate? = null, ignored: Set<String> = emptySet()): String {
        val f = Phrases.parse(text, now, zone, day, ignored)
        val at = f.dueAt?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDateTime().toString() } ?: "–"
        return listOf(at, Labels.repeat(f.repeat), Phrases.strip(text, f.hits)).filter { it.isNotEmpty() }.joinToString(" | ")
    }

    private fun check(vararg cases: Pair<String, String>) =
        assertEquals(cases.joinToString("\n") { "${it.first} → ${it.second}" }, cases.joinToString("\n") { "${it.first} → ${read(it.first)}" })

    @Test fun daysAndTimes() = check(
        "Milch kaufen morgen" to "2027-01-01T09:00 | Milch kaufen",
        "Morgen Milch kaufen" to "2027-01-01T09:00 | Milch kaufen",
        "Übermorgen um 14 Uhr Friseur" to "2027-01-02T14:00 | Friseur",
        "Zahnarzt Montag 9:30" to "2027-01-04T09:30 | Zahnarzt",
        "Zahnarzt am Montag um 9.30 Uhr" to "2027-01-04T09:30 | Zahnarzt",
        "Zahnarzt am Donnerstag 18 Uhr" to "2026-12-31T18:00 | Zahnarzt",
        "Zahnarzt Donnerstag 8 Uhr" to "2027-01-07T08:00 | Zahnarzt",
        "Heute Wäsche aufhängen" to "2026-12-31T11:07 | Wäsche aufhängen",
        "Oma anrufen heute Abend" to "2026-12-31T18:00 | Oma anrufen",
        "Oma anrufen Dienstagabend" to "2027-01-05T18:00 | Oma anrufen",
        "Oma anrufen abends um 8" to "2026-12-31T20:00 | Oma anrufen",
        "Tee trinken um 9" to "2027-01-01T09:00 | Tee trinken",
        "Tee trinken um 16 Uhr 45" to "2026-12-31T16:45 | Tee trinken",
        "Tee trinken halb 5 morgen" to "2027-01-01T04:30 | Tee trinken",
        "Steuer bis Freitag" to "2027-01-01T09:00 | Steuer",
        "Nächste Woche Dienstag Paket abholen" to "2027-01-05T09:00 | Paket abholen",
        "Garage aufräumen am Wochenende" to "2027-01-02T09:00 | Garage aufräumen",
        "Mi 17 Uhr Training" to "2027-01-06T17:00 | Training",
    )

    @Test fun dates() = check(
        "Geschenk am 5.2." to "2027-02-05T09:00 | Geschenk",
        "Geschenk am 5.2" to "2027-02-05T09:00 | Geschenk",
        "Geschenk 24.12.2027 18 Uhr" to "2027-12-24T18:00 | Geschenk",
        "Reifen am 3. März um 8 Uhr" to "2027-03-03T08:00 | Reifen",
        "Feuerwerk am 31.12. um 23 Uhr" to "2026-12-31T23:00 | Feuerwerk",
        "Geschenk am 31.2." to "– | Geschenk am 31.2.",
    )

    @Test fun durations() = check(
        "Pizza in 20 Min" to "2026-12-31T10:27 | Pizza",
        "Pizza in 20 Min." to "2026-12-31T10:27 | Pizza",
        "In zwei Stunden Herd aus" to "2026-12-31T12:07 | Herd aus",
        "Herd aus in einer halben Stunde" to "2026-12-31T10:37 | Herd aus",
        "Paket in 3 Tagen um 17 Uhr" to "2027-01-03T17:00 | Paket",
    )

    @Test fun repetitions() = check(
        "Müll rausbringen jeden Dienstag 18 Uhr" to "2027-01-05T18:00 | Wöchentlich | Müll rausbringen",
        "Training jeden Montag und Donnerstag um 19 Uhr" to "2026-12-31T19:00 | Wöchentlich (Mo, Do) | Training",
        "Training montags und mittwochs 19 Uhr" to "2027-01-04T19:00 | Wöchentlich (Mo, Mi) | Training",
        "Altpapier alle 2 Wochen dienstags" to "2027-01-05T09:00 | Alle 2 Wochen | Altpapier",
        "Blumen gießen alle 3 Tage" to "2027-01-01T09:00 | Alle 3 Tage | Blumen gießen",
        "Blumen gießen jeden zweiten Tag" to "2027-01-01T09:00 | Alle 2 Tage | Blumen gießen",
        "Tabletten jeden Abend" to "2026-12-31T18:00 | Täglich | Tabletten",
        "Tabletten täglich 8 Uhr" to "2027-01-01T08:00 | Täglich | Tabletten",
        "Wecker werktags 6:30" to "2027-01-01T06:30 | Wöchentlich (Mo–Fr) | Wecker",
        "Miete jeden 1. im Monat" to "2027-01-01T09:00 | Monatlich | Miete",
        "Bericht jeden Monat" to "2027-01-01T09:00 | Monatlich | Bericht",
        "Geburtstag Eva jährlich am 5.2." to "2027-02-05T09:00 | Jährlich | Geburtstag Eva",
        "Trinken alle 30 Minuten" to "2026-12-31T10:37 | Alle 30 Minuten | Trinken",
        "Lüften stündlich" to "2026-12-31T11:07 | Stündlich | Lüften",
    )

    /** Wörter, die nur so aussehen, und Zahlen ohne Zeitbezug. */
    @Test fun ordinaryTextStays() = check(
        "Montagsanzug kaufen" to "– | Montagsanzug kaufen",
        "Mittagessen kochen" to "– | Mittagessen kochen",
        "Version 1.2 testen" to "– | Version 1.2 testen",
        "2 Liter Milch, 3 Eier" to "– | 2 Liter Milch, 3 Eier",
        "Schöner Abend planen" to "– | Schöner Abend planen",
        "Wir treffen uns so 3 mal" to "– | Wir treffen uns so 3 mal",
        "Uhr um 25 Uhr stellen" to "– | Uhr um 25 Uhr stellen",
        "Alle Fenster putzen" to "– | Alle Fenster putzen",
        "" to "–",
    )

    @Test fun onlyTimeKeepsTheText() = check("Morgen 9 Uhr" to "2027-01-01T09:00 | Morgen 9 Uhr")

    /** Das Ende hat keinen Platz im Termin und darf deshalb nicht verloren gehen. */
    @Test fun timeSpanStaysInText() = check("Besuch morgen von 9 bis 11 Uhr" to "2027-01-01T09:00 | Besuch von 9 bis 11 Uhr")

    @Test fun chosenDayCountsForTimeOnly() {
        val day = LocalDate.parse("2027-01-10")
        assertEquals("2027-01-10T18:00 | Kino", read("Kino 18 Uhr", day))
        assertEquals("2027-01-01T18:00 | Kino", read("Kino morgen 18 Uhr", day))
        assertEquals("2027-01-10T09:00 | Wöchentlich | Kino", read("Kino jede Woche", day))
    }

    @Test fun ignoredStaysText() {
        assertEquals("– | Film Morgen", read("Film Morgen", ignored = setOf("morgen")))
        assertEquals("2026-12-31T20:00 | Film Morgen", read("Film Morgen 20 Uhr", ignored = setOf("morgen")))
    }
}
