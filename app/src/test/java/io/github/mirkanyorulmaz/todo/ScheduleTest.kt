package io.github.mirkanyorulmaz.todo

import io.github.mirkanyorulmaz.todo.data.Labels
import io.github.mirkanyorulmaz.todo.data.QuickTime
import io.github.mirkanyorulmaz.todo.data.RepeatRule
import io.github.mirkanyorulmaz.todo.data.RepeatUnit.DAYS
import io.github.mirkanyorulmaz.todo.data.RepeatUnit.HOURS
import io.github.mirkanyorulmaz.todo.data.RepeatUnit.MINUTES
import io.github.mirkanyorulmaz.todo.data.RepeatUnit.MONTHS
import io.github.mirkanyorulmaz.todo.data.RepeatUnit.WEEKS
import io.github.mirkanyorulmaz.todo.data.RepeatUnit.YEARS
import io.github.mirkanyorulmaz.todo.data.Schedule
import io.github.mirkanyorulmaz.todo.data.Schedule.anchored
import io.github.mirkanyorulmaz.todo.data.Template
import io.github.mirkanyorulmaz.todo.data.TemplateTiming
import io.github.mirkanyorulmaz.todo.data.Todo
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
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

    /** Erinnert wird an jeden Termin einzeln, auch wenn sich die Vorläufe überschneiden. */
    @Test fun leadLongerThanInterval() {
        val due = t("2027-01-08T09:00")
        val todo = Todo(
            title = "x", dueAt = due, seriesStart = due, repeat = RepeatRule(WEEKS), leadMinutes = 10 * 1440,
            updatedAt = t("2027-01-01T09:00"),
        )
        val reminders = generateSequence(todo.updatedAt) { Schedule.nextReminder(todo, it, zone) }.drop(1).take(4)
        assertEquals(
            listOf("2027-01-05T09:00", "2027-01-08T09:00", "2027-01-12T09:00", "2027-01-19T09:00"), reminders.map { s(it) }.toList(),
        )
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

    /** Der erste Termin fällt in den Februar, gemeint bleibt der 31. */
    @Test fun templateKeepsDayOfMonthWithLongerInterval() {
        fun dates(interval: Int, now: String): List<String?> {
            val template = Template(
                name = "x", text = "x", timing = TemplateTiming.AT_TIME, minutes = 9 * 60, repeat = RepeatRule(MONTHS, interval), dayOfMonth = 31,
            )
            val first = Schedule.fromTemplate(template, t(now), zone)
            return generateSequence(first) { todo -> Schedule.advanced(todo, Schedule.nextDue(todo, todo.dueAt!!, zone)!!) }
                .take(4).map { s(it.dueAt)?.take(10) }.toList()
        }
        assertEquals(listOf("2027-02-28", "2027-04-30", "2027-06-30", "2027-08-31"), dates(2, "2027-02-10T12:00"))
        assertEquals(listOf("2027-03-31", "2027-05-31", "2027-07-31", "2027-09-30"), dates(2, "2027-03-10T12:00"))
        assertEquals(listOf("2027-02-28", "2028-02-29", "2029-02-28", "2030-02-28"), dates(12, "2027-02-10T12:00"))
    }

    @Test fun quickTimes() {
        assertEquals("2026-12-25T18:00", s(QuickTime.EVENING.resolve(t("2026-12-25T08:54"), zone)))
        assertEquals("2026-12-25T21:00", s(QuickTime.EVENING.resolve(t("2026-12-25T18:30"), zone)))
        assertEquals("2026-12-25T09:54", s(QuickTime.HOUR_1.resolve(t("2026-12-25T08:54:40"), zone)))
        assertEquals("2026-12-28T09:00", s(QuickTime.NEXT_WEEK.resolve(t("2026-12-25T08:54"), zone)))
    }

    @Test fun everyFewMinutes() {
        val start = t("2026-12-25T10:00")
        assertEquals(
            listOf("2026-12-25T10:00", "2026-12-25T10:45", "2026-12-25T11:30"),
            list("2026-12-25T10:00", RepeatRule(MINUTES, 45), 3),
        )
        val rule = RepeatRule(MINUTES, 45, count = 3)
        assertEquals(
            listOf("2026-12-25T10:45", "2026-12-25T11:30"),
            Schedule.occurrences(start, rule, zone, from = t("2026-12-25T11:00")).map { s(it) }.toList(),
        )
        val todo = Todo(title = "x", dueAt = start, seriesStart = start, repeat = rule, leadMinutes = 30)
        assertEquals("2026-12-25T11:30", s(Schedule.nextDue(todo, t("2026-12-25T10:50"), zone)))
        assertNull(Schedule.nextDue(todo, t("2026-12-25T11:30"), zone))
        // Immer pünktlich, auch wenn von früher noch ein Vorlauf gespeichert ist.
        assertEquals("2026-12-25T10:45", s(Schedule.nextReminder(todo, start, zone)))
        assertNull(Schedule.nextReminder(todo, t("2026-12-25T12:00"), zone))
    }

    @Test fun longRunningMinuteSeriesStaysFast() {
        val start = t("2016-12-25T10:00")
        val todo = Todo(title = "x", dueAt = start, seriesStart = start, repeat = RepeatRule(MINUTES))
        val began = System.nanoTime()
        repeat(1000) { Schedule.nextReminder(todo, t("2026-12-25T10:00"), zone) }
        assertEquals("2026-12-25T10:01", s(Schedule.nextReminder(todo, t("2026-12-25T10:00"), zone)))
        assertTrue(System.nanoTime() - began < 5_000_000_000)
    }

    @Test fun skippingDaysFindsTheSameDates() {
        val start = t("2025-01-01T02:30")
        listOf(1, 2, 7).forEach { n ->
            val rule = RepeatRule(DAYS, n, count = 200)
            val all = Schedule.occurrences(start, rule, zone).toList()
            listOf("2024-12-01T00:00", "2025-03-30T03:00", "2025-10-26T02:30", "2026-06-01T00:00", "2030-01-01T00:00").map(::t).forEach { from ->
                assertEquals(all.filter { it >= from }, Schedule.occurrences(start, rule, zone, from).filter { it >= from }.toList())
            }
        }
    }

    @Test fun pickingDateOrTime() {
        val now = t("2026-12-25T10:00")
        val due = t("2026-12-27T14:37")
        assertEquals("2027-01-03T14:37", s(Schedule.withDate(due, LocalDate.parse("2027-01-03"), now, zone)))
        assertEquals("2027-01-03T09:00", s(Schedule.withDate(null, LocalDate.parse("2027-01-03"), now, zone)))
        assertEquals("2026-12-25T11:00", s(Schedule.withDate(null, LocalDate.parse("2026-12-25"), now, zone)))
        assertEquals("2026-12-27T07:03", s(Schedule.withTime(due, LocalTime.of(7, 3), now, zone)))
        assertEquals("2026-12-25T17:23", s(Schedule.withTime(null, LocalTime.of(17, 23), now, zone)))
        assertEquals("2026-12-26T07:03", s(Schedule.withTime(null, LocalTime.of(7, 3), now, zone)))
    }

    @Test fun labels() {
        val now = t("2026-12-25T08:54")
        assertEquals("Heute, 18:00", Labels.due(t("2026-12-25T18:00"), now, zone))
        assertEquals("Morgen, 09:00", Labels.due(t("2026-12-26T09:00"), now, zone))
        assertEquals("Alle 2 Wochen (Mo, Do)", Labels.repeat(RepeatRule(WEEKS, 2, weekdays = 0b0001001)))
        assertEquals("Alle 45 Minuten", Labels.repeat(RepeatRule(MINUTES, 45)))
        assertEquals("47 Min.", Labels.duration(47))
        assertEquals("1 Tag", Labels.duration(1440))
        assertEquals("2 Tagen 3 Std. 5 Min.", Labels.duration(2 * 1440 + 185))
        assertEquals("Pünktlich", Labels.lead(0))
        assertEquals("1 Std. 30 Min. vorher", Labels.lead(90))
        assertEquals("2 Tage vorher", Labels.lead(2880))
    }

    // 2026-12-27 ist ein Sonntag, „Morgen“ und „Nächster Mo“ sind derselbe Tag.
    @Test fun quickTilesShowTheirTime() {
        val now = t("2026-12-27T10:35")
        assertEquals(
            listOf(
                "Ohne Zeit" to "nur Notiz", "15 Min." to "10:50", "1 Std." to "11:35", "Heute" to "18:00",
                "Morgen" to "09:00", "Nächster Mo" to "09:00",
            ),
            QuickTime.entries.map { Labels.quickTile(it, now, zone) },
        )
        assertEquals("Morgen" to "18:00", Labels.quickTile(QuickTime.EVENING, t("2026-12-27T22:00"), zone))
    }

    @Test fun nextDatesInPlainWords() {
        val start = t("2026-12-30T09:00")
        assertEquals("Termine: Mi 30. Dez., Do 31. Dez., Fr 1. Jan., Sa 2. Jan.\u00a0…", Labels.next(start, RepeatRule(DAYS), zone))
        assertEquals("Termine: Mi 30. Dez., Fr 1. Jan.", Labels.next(start, RepeatRule(WEEKS, weekdays = 0b0010100, count = 2), zone))
        assertEquals("Termine: 09:00, 11:00, 13:00", Labels.next(start, RepeatRule(HOURS, 2, count = 3), zone))
        assertNull(Labels.next(start, RepeatRule(DAYS, until = t("2026-12-29T23:59")), zone))
    }

    @Test fun seriesIncludesItsLastDay() {
        val until = Schedule.endOf(LocalDate.parse("2026-12-31"), zone)
        assertEquals("2026-12-31T23:59:59.999", s(until))
        assertEquals(2, Schedule.occurrences(t("2026-12-30T09:00"), RepeatRule(DAYS, until = until), zone).count())
    }

    @Test fun pickedTimeHasNoSeconds() {
        val now = t("2026-12-25T10:00")
        assertEquals("2026-12-25T17:23", s(Schedule.withTime(null, LocalTime.of(17, 23, 41, 5), now, zone)))
        assertEquals("2026-12-27T07:03", s(Schedule.withTime(t("2026-12-27T14:37"), LocalTime.of(7, 3, 59), now, zone)))
    }

    /** Am 28.03.2027 springt die Uhr von 2 auf 3 Uhr. */
    @Test fun missingHourMovesForward() = assertEquals(
        "2027-03-28T03:30", s(Schedule.withTime(t("2027-03-28T09:00"), LocalTime.of(2, 30), t("2026-12-25T10:00"), zone)),
    )

    @Test fun onlyFixedQuickTimesAreRecognisedLater() = assertEquals(
        listOf(QuickTime.NONE, QuickTime.EVENING, QuickTime.TOMORROW, QuickTime.NEXT_WEEK), QuickTime.entries.filter { it.fixed },
    )

    @Test fun nextDatesForLongAndShortSeries() {
        val start = t("2026-01-31T08:00")
        assertEquals("Termine: Sa 31. Jan., Sa 28. Feb., Di 31. März", Labels.next(start, RepeatRule(MONTHS, count = 3), zone))
        assertEquals("Termine: 31. Jan. 2026, 31. Jan. 2028", Labels.next(start, RepeatRule(YEARS, 2, count = 2), zone))
        assertEquals("Termine: 08:00, 08:30", Labels.next(start, RepeatRule(MINUTES, 30, count = 2), zone))
        assertEquals("Termine: Sa 31. Jan.", Labels.next(start, RepeatRule(DAYS, until = Schedule.endOf(LocalDate.parse("2026-01-31"), zone)), zone))
        // Größter einstellbarer Abstand
        assertEquals("Termine: 31. Jan. 2026, 31. Jan. 3025", Labels.next(start, RepeatRule(YEARS, 999, count = 2), zone))
    }

    @Test fun everyUnitHasSingularAndPlural() {
        val units = listOf(MINUTES, HOURS, DAYS, WEEKS, MONTHS, YEARS)
        assertEquals(listOf("Minute", "Stunde", "Tag", "Woche", "Monat", "Jahr"), units.map { Labels.unit(RepeatRule(it)) })
        assertEquals(listOf("Minuten", "Stunden", "Tage", "Wochen", "Monate", "Jahre"), units.map { Labels.unit(RepeatRule(it, 3)) })
    }

    /** Kommt nur aus fremden Sicherungen, darf aber nie abstürzen. */
    @Test fun expiredTemplateIsUsedOnce() {
        val now = t("2026-12-29T12:00")
        listOf(DAYS, WEEKS, MONTHS, YEARS, HOURS, MINUTES).forEach { unit ->
            listOf(RepeatRule(unit, until = t("2020-01-01T00:00")), RepeatRule(unit, 3, until = t("2020-01-01T00:00")), RepeatRule(unit, count = 1)).forEach { rule ->
                val todo = Schedule.fromTemplate(
                    Template(name = "x", text = "x", timing = TemplateTiming.AT_TIME, minutes = 9 * 60, repeat = rule, dayOfMonth = 5), now, zone,
                )
                assertTrue("$rule", todo.dueAt!! > now)
                if (rule.until != null) assertEquals(RepeatRule(), todo.repeat)
            }
        }
    }
}
