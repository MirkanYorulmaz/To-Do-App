package io.github.mirkanyorulmaz.todo.data

import java.util.UUID

/** Beispielvorlagen mit fester Kennung, damit ein Abgleich sie nicht verdoppelt. */
object Examples {
    val templates = listOf(
        Template(name = "Einkaufen", text = "Einkaufen: ", instant = false),
        Template(name = "Idee", text = "Idee: ", instant = false),
        Template(
            name = "Anrufen", text = "Anrufen: ", instant = false,
            timing = TemplateTiming.IN_MINUTES, minutes = 60,
        ),
        Template(
            name = "Müll rausbringen", text = "Müll rausbringen", inWidget = false,
            timing = TemplateTiming.AT_TIME, minutes = 19 * 60,
            repeat = RepeatRule(RepeatUnit.WEEKS, weekdays = 1),
        ),
        Template(
            name = "Wochenplanung", text = "Woche planen", inWidget = false,
            timing = TemplateTiming.AT_TIME, minutes = 18 * 60,
            repeat = RepeatRule(RepeatUnit.WEEKS, weekdays = 1 shl 6),
        ),
    ).map { it.copy(uuid = UUID.nameUUIDFromBytes("vorlage:${it.name}".toByteArray()).toString()) }
}
