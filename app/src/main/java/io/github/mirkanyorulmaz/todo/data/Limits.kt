package io.github.mirkanyorulmaz.todo.data

import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Grenzen für alle Einträge. Eingabe, Speichern und Sicherung benutzen dieselben, damit sich alles,
 * was in der App steht, auch wieder einlesen lässt.
 */
object Limits {
    const val TITLE = 10_000
    const val NOTE = 100_000
    val dates = start(1900)..start(2200)

    /** Deckt die größte Eingabe ab: 999 Tage, 999 Stunden und 999 Minuten. */
    const val LEAD = 1_500_000

    private fun start(year: Int) = LocalDate.of(year, 1, 1).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()

    fun fit(t: Todo) = t.copy(
        title = t.title.take(TITLE), note = t.note.take(NOTE), dueAt = t.dueAt?.coerceIn(dates),
        seriesStart = t.seriesStart?.coerceIn(dates), snoozedUntil = t.snoozedUntil?.coerceIn(dates),
        repeat = fit(t.repeat), leadMinutes = t.leadMinutes?.coerceIn(0, LEAD),
    )

    fun fit(t: Template) = t.copy(
        name = t.name.take(TITLE), text = t.text.take(TITLE), note = t.note.take(NOTE),
        repeat = fit(t.repeat), leadMinutes = t.leadMinutes?.coerceIn(0, LEAD),
    )

    private fun fit(r: RepeatRule) = r.copy(until = r.until?.coerceIn(dates))
}
