package io.github.mirkanyorulmaz.todo

import io.github.mirkanyorulmaz.todo.data.Agenda
import io.github.mirkanyorulmaz.todo.data.AgendaItem
import io.github.mirkanyorulmaz.todo.data.RepeatRule
import io.github.mirkanyorulmaz.todo.data.RepeatUnit
import io.github.mirkanyorulmaz.todo.data.Todo
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgendaTest {
    private val zone = ZoneId.of("Europe/Berlin")
    private fun t(s: String) = LocalDateTime.parse(s).atZone(zone).toInstant().toEpochMilli()
    private fun d(s: String) = LocalDate.parse(s)
    private fun todo(due: String?, rule: RepeatRule = RepeatRule(), start: String? = due, fromDone: Boolean = false) =
        Todo(title = "x", dueAt = due?.let(::t), seriesStart = start?.let(::t), repeat = rule, fromDone = fromDone)

    private fun january(vararg open: Todo, done: List<Todo> = emptyList()): Map<LocalDate, List<AgendaItem>> =
        Agenda.between(d("2027-01-01"), d("2027-01-31"), open.toList(), done, zone)

    @Test fun monthIsShownInWholeWeeks() {
        val days = Agenda.days(YearMonth.of(2027, 1))
        assertEquals(d("2026-12-28"), days.first())
        assertEquals(d("2027-01-31"), days.last())
        assertEquals(5 * 7, days.size)
        // Februar 2027 beginnt am Montag und passt genau in vier Wochen.
        assertEquals(28, Agenda.days(YearMonth.of(2027, 2)).size)
    }

    @Test fun everyMonthStartsMondayAndIsComplete() = (0L..60L).forEach {
        val month = YearMonth.of(2026, 1).plusMonths(it)
        val days = Agenda.days(month)
        assertEquals(DayOfWeek.MONDAY, days.first().dayOfWeek)
        assertEquals(0, days.size % 7)
        assertTrue(days.containsAll((1..month.lengthOfMonth()).map(month::atDay)))
    }

    @Test fun singleTodoAppearsOnItsDay() {
        val result = january(todo("2027-01-05T23:59"), todo("2027-02-01T00:00"), todo(null))
        assertEquals(setOf(d("2027-01-05")), result.keys)
        assertFalse(result.values.single().single().planned)
    }

    @Test fun repetitionsAreMarkedAsPlanned() {
        val result = january(todo("2027-01-04T10:00", RepeatRule(RepeatUnit.WEEKS)))
        assertEquals(listOf(4, 11, 18, 25), result.keys.map { it.dayOfMonth }.sorted())
        assertEquals(1, result.values.flatten().count { !it.planned })
    }

    @Test fun repetitionsReachIntoLaterMonths() {
        val result = january(todo("2026-12-28T10:00", RepeatRule(RepeatUnit.MONTHS), start = "2026-10-28T10:00"))
        assertEquals(setOf(d("2027-01-28")), result.keys)
    }

    @Test fun repetitionsRespectTheirEnd() {
        val byCount = january(todo("2027-01-01T10:00", RepeatRule(RepeatUnit.DAYS, count = 3)))
        assertEquals(3, byCount.size)
        val byDate = january(todo("2027-01-01T10:00", RepeatRule(RepeatUnit.DAYS, until = t("2027-01-05T23:59"))))
        assertEquals(5, byDate.size)
    }

    @Test fun skippedOccurrencesBeforeTheNextOneAreNotShown() {
        // Schon bis zum 20. abgehakt.
        val result = january(todo("2027-01-20T10:00", RepeatRule(RepeatUnit.DAYS), start = "2027-01-01T10:00"))
        assertEquals(d("2027-01-20"), result.keys.min())
        assertEquals(12, result.size)
    }

    @Test fun careCountedFromDoneShowsOnlyTheNextDate() {
        val result = january(todo("2027-01-04T09:00", RepeatRule(RepeatUnit.WEEKS), fromDone = true))
        assertEquals(1, result.size)
    }

    @Test fun manyTimesADayShowsOnePerDay() {
        val result = january(todo("2027-01-10T12:00", RepeatRule(RepeatUnit.MINUTES, 1), start = "2020-01-01T00:00"))
        assertEquals(22, result.size)
        assertTrue(result.values.all { it.size == 1 })
        assertEquals(t("2027-01-11T00:00"), result.getValue(d("2027-01-11")).single().at)
    }

    @Test fun rareHoursSkipDays() {
        val result = january(todo("2027-01-01T00:00", RepeatRule(RepeatUnit.HOURS, 48)))
        assertEquals((1..31 step 2).toList(), result.keys.map { it.dayOfMonth }.sorted())
    }

    @Test fun doneItemsComeLast() {
        val done = Todo(title = "fertig", dueAt = t("2027-02-10T08:00"), doneAt = t("2027-01-05T08:00"))
        val day = january(todo("2027-01-05T18:00"), todo("2027-01-05T09:00"), done = listOf(done)).getValue(d("2027-01-05"))
        assertEquals(listOf(t("2027-01-05T09:00"), t("2027-01-05T18:00"), t("2027-01-05T08:00")), day.map { it.at })
        assertEquals(listOf(false, false, true), day.map { it.done })
    }

    @Test fun clockChangeKeepsTheDay() {
        val result = Agenda.between(
            d("2027-03-01"), d("2027-03-31"), listOf(todo("2027-03-27T00:30", RepeatRule(RepeatUnit.DAYS))), emptyList(), zone,
        )
        assertEquals((27..31).toList(), result.keys.map { it.dayOfMonth }.sorted())
    }

    @Test fun comingWeeksStartWithThisWeek() {
        val days = Agenda.comingWeeks(LocalDate.parse("2026-12-27"))
        assertEquals(28, days.size)
        assertEquals(LocalDate.parse("2026-12-21"), days.first())
        assertEquals(LocalDate.parse("2027-01-17"), days.last())
        // Montags beginnt die Auswahl mit heute.
        assertEquals(LocalDate.parse("2026-12-28"), Agenda.comingWeeks(LocalDate.parse("2026-12-28")).first())
    }
}
