package io.github.mirkanyorulmaz.todo

import io.github.mirkanyorulmaz.todo.data.Labels
import io.github.mirkanyorulmaz.todo.data.QuickTime
import io.github.mirkanyorulmaz.todo.data.RepeatRule
import io.github.mirkanyorulmaz.todo.data.RepeatUnit.DAYS
import io.github.mirkanyorulmaz.todo.data.RepeatUnit.HOURS
import io.github.mirkanyorulmaz.todo.data.RepeatUnit.MONTHS
import io.github.mirkanyorulmaz.todo.data.RepeatUnit.WEEKS
import io.github.mirkanyorulmaz.todo.data.Schedule
import io.github.mirkanyorulmaz.todo.data.Schedule.anchored
import io.github.mirkanyorulmaz.todo.data.Template
import io.github.mirkanyorulmaz.todo.data.TemplateTiming
import io.github.mirkanyorulmaz.todo.data.Todo
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScheduleTest {
    private val zone = ZoneId.of("Europe/Berlin")
    private fun t(s: String) = LocalDateTime.parse(s).atZone(zone).toInstant().toEpochMilli()
    private fun s(at: Long?) = at?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDateTime().toString() }
    private fun list(start: String, rule: RepeatRule, n: Int) =
        Schedule.occurrences(t(start), rule, zone).take(n).map { s(it) }.toList()

    @Test fun dailyKeepsWallClockAcrossDst() = assertEquals(
        listOf("2026-03-28T09:00", "2026-03-29T09:00", "2026-03-30T09:00"),
        list("2026-03-28T09:00", RepeatRule(DAYS), 3),
    )

    @Test fun monthlyKeeps31st() = assertEquals(
        listOf("2026-01-31T08:00", "2026-02-28T08:00", "2026-03-31T08:00"),
        list("2026-01-31T08:00", RepeatRule(MONTHS), 3),
    )

    // 2026-12-25 ist ein Freitag.
    @Test fun everySecondWeekOnTwoDays() = assertEquals(
        listOf("2026-12-25T10:00", "2027-01-04T10:00", "2027-01-08T10:00", "2027-01-18T10:00"),
        list("2026-12-25T10:00", RepeatRule(WEEKS, 2, weekdays = 0b0010001), 4),
    )

    @Test fun endsAfterCountOrDate() {
        assertEquals(3, Schedule.occurrences(t("2026-12-25T10:00"), RepeatRule(DAYS, count = 3), zone).count())
        assertEquals(
            2, Schedule.occurrences(t("2026-12-25T10:00"), RepeatRule(DAYS, until = t("2026-12-26T23:59")), zone).count(),
        )
    }

    @Test fun weeklyStartMovesToFirstChosenDay() {
        val todo = Todo(title = "x", dueAt = t("2026-12-25T10:00"), repeat = RepeatRule(WEEKS, weekdays = 1)).anchored(zone)
        assertEquals("2026-12-28T10:00", s(todo.dueAt))
    }

    @Test fun completingSkipsMissedOccurrences() {
        val todo = Todo(
            title = "x", dueAt = t("2026-12-20T09:00"), seriesStart = t("2026-12-20T09:00"), repeat = RepeatRule(DAYS),
        )
        assertEquals("2026-12-25T09:00", s(Schedule.nextDue(todo, t("2026-12-25T08:00"), zone)))
        // Zu früh erledigt: der noch kommende Termin gilt als erledigt.
        assertEquals("2026-12-21T09:00", s(Schedule.nextDue(todo, t("2026-12-19T08:00"), zone)))
        assertNull(Schedule.nextDue(todo.copy(repeat = RepeatRule(DAYS, count = 1)), t("2026-12-25T08:00"), zone))
    }

    @Test fun remindersUseLeadAndFallBackToDueTime() {
        val todo = Todo(title = "x", dueAt = t("2026-12-25T10:00"), leadMinutes = 30, updatedAt = t("2026-12-25T08:00"))
        assertEquals("2026-12-25T09:30", s(Schedule.nextReminder(todo, t("2026-12-25T08:00"), zone)))
        val late = todo.copy(updatedAt = t("2026-12-25T09:45"))
        assertEquals("2026-12-25T10:00", s(Schedule.nextReminder(late, t("2026-12-25T09:45"), zone)))
        assertNull(Schedule.nextReminder(todo.copy(leadMinutes = null), t("2026-12-25T08:00"), zone))
    }

    @Test fun uncompletedSeriesStillRemindsNextDay() {
        val todo = Todo(
            title = "x", dueAt = t("2026-12-24T09:00"), seriesStart = t("2026-12-24T09:00"),
            repeat = RepeatRule(DAYS), updatedAt = t("2026-12-23T09:00"),
        )
        assertEquals("2026-12-26T09:00", s(Schedule.nextReminder(todo, t("2026-12-25T09:00"), zone)))
        assertTrue(Schedule.reminderDue(todo, t("2026-12-25T08:59"), t("2026-12-25T09:00"), zone))
        assertFalse(Schedule.reminderDue(todo, t("2026-12-25T09:00"), t("2026-12-25T12:00"), zone))
    }

    @Test fun snoozeRemindsAgain() {
        val todo = Todo(title = "x", dueAt = t("2026-12-25T10:00"), snoozedUntil = t("2026-12-25T10:12"))
        assertEquals("2026-12-25T10:12", s(Schedule.nextReminder(todo, t("2026-12-25T10:02"), zone)))
    }

    @Test fun templates() {
        val now = t("2026-12-25T20:00")
        fun use(rule: RepeatRule, dayOfMonth: Int = 1) = Schedule.fromTemplate(
            Template(
                name = "x", text = "x", timing = TemplateTiming.AT_TIME, minutes = 19 * 60,
                repeat = rule, dayOfMonth = dayOfMonth,
            ),
            now, zone,
        )
        assertEquals("2026-12-26T19:00", s(use(RepeatRule()).dueAt))
        assertEquals("2026-12-26T19:00", s(use(RepeatRule(DAYS, 3)).dueAt))
        assertEquals("2026-12-28T19:00", s(use(RepeatRule(WEEKS, weekdays = 1)).dueAt))
        // Alle 2 Wochen zählt ab dem ersten Termin, nicht ab der laufenden Woche.
        val biweekly = use(RepeatRule(WEEKS, 2, weekdays = 1))
        assertEquals("2027-01-11T19:00", s(Schedule.nextDue(biweekly, biweekly.dueAt!!, zone)))

        val monthly = use(RepeatRule(MONTHS), dayOfMonth = 31)
        assertEquals("2026-12-31T19:00", s(monthly.dueAt))
        assertEquals("2027-02-28T19:00", s(Schedule.nextDue(monthly, t("2027-02-01T00:00"), zone)))
        assertEquals("2027-03-31T19:00", s(Schedule.nextDue(monthly, t("2027-03-01T00:00"), zone)))

        assertEquals("2026-12-26T19:00", s(use(RepeatRule(HOURS, 4)).dueAt))
        assertNull(Schedule.fromTemplate(Template(name = "x", text = "x"), now, zone).dueAt)
    }

    @Test fun quickTimes() {
        assertEquals("2026-12-25T18:00", s(QuickTime.EVENING.resolve(t("2026-12-25T08:54"), zone)))
        assertEquals("2026-12-25T21:00", s(QuickTime.EVENING.resolve(t("2026-12-25T18:30"), zone)))
        assertEquals("2026-12-25T09:54", s(QuickTime.HOUR_1.resolve(t("2026-12-25T08:54:40"), zone)))
        assertEquals("2026-12-28T09:00", s(QuickTime.NEXT_WEEK.resolve(t("2026-12-25T08:54"), zone)))
    }

    @Test fun labels() {
        val now = t("2026-12-25T08:54")
        assertEquals("Heute, 18:00", Labels.due(t("2026-12-25T18:00"), now, zone))
        assertEquals("Morgen, 09:00", Labels.due(t("2026-12-26T09:00"), now, zone))
        assertEquals("Alle 2 Wochen (Mo, Do)", Labels.repeat(RepeatRule(WEEKS, 2, weekdays = 0b0001001)))
    }
}
