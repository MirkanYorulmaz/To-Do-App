package io.github.mirkanyorulmaz.todo

import io.github.mirkanyorulmaz.todo.data.Area
import io.github.mirkanyorulmaz.todo.data.Care
import io.github.mirkanyorulmaz.todo.data.CareGroup
import io.github.mirkanyorulmaz.todo.data.CareState
import io.github.mirkanyorulmaz.todo.data.RepeatRule
import io.github.mirkanyorulmaz.todo.data.RepeatUnit
import io.github.mirkanyorulmaz.todo.data.Schedule
import io.github.mirkanyorulmaz.todo.data.Schedule.anchored
import io.github.mirkanyorulmaz.todo.data.Todo
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CareTest {
    private val zone = ZoneId.of("Europe/Berlin")
    private val today = LocalDate.parse("2026-12-26")
    private fun t(s: String) = LocalDateTime.parse(s).atZone(zone).toInstant().toEpochMilli()
    private fun s(at: Long?) = at?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDateTime().toString() }
    private val now = t("2026-12-26T12:00")
    private fun idea(name: String) = Care.fromIdea(Care.ideas.single { it.title.startsWith(name) }, today, zone)
    private fun care(due: String?, rule: RepeatRule = RepeatRule(RepeatUnit.YEARS), fromDone: Boolean = true, lead: Int? = 0) =
        Todo(title = "x", area = Area.CAR, dueAt = due?.let(::t), repeat = rule, fromDone = fromDone, leadMinutes = lead).anchored(zone)

    // Vorschläge

    @Test fun inspectionIsDueInTwoYears() = idea("TÜV").let {
        assertEquals("2028-12-26T09:00", s(it.dueAt))
        assertEquals(Area.CAR, it.area)
        assertEquals(30 * Care.DAY, it.leadMinutes)
    }

    @Test fun seasonalWorkStartsInItsMonth() {
        assertEquals("2027-10-01T09:00", s(idea("Heizung entlüften").dueAt))
        assertEquals("2027-04-01T09:00", s(idea("Sommerreifen").dueAt))
        val spring = Care.fromIdea(Care.ideas.single { it.title.startsWith("Winterreifen") }, LocalDate.parse("2027-03-05"), zone)
        assertEquals("2027-10-01T09:00", s(spring.dueAt))
    }

    @Test fun seasonalWorkOnFirstOfMonthWaitsForNextYear() {
        val idea = Care.ideas.single { it.title.startsWith("Sommerreifen") }
        assertEquals("2028-04-01T09:00", s(Care.fromIdea(idea, LocalDate.parse("2027-04-01"), zone).dueAt))
    }

    @Test fun allIdeasAreUsable() {
        assertEquals(Care.ideas.size, Care.ideas.map { it.title }.toSet().size)
        Care.ideas.forEach { idea ->
            val todo = Care.fromIdea(idea, today, zone)
            assertTrue(idea.title, todo.dueAt!! > now)
            assertTrue(idea.title, todo.repeat.repeats)
            assertTrue(idea.title, todo.area != Area.NONE)
            assertTrue(idea.title, idea.title.length <= 50)
            assertTrue(idea.title, idea.leadMinutes in Care.leads)
            assertEquals(idea.title, todo.dueAt, todo.anchored(zone).dueAt)
        }
        assertEquals(setOf(Area.HOUSE, Area.CAR), Care.ideas.map { it.area }.toSet())
    }

    @Test fun groupsStayManageable() {
        CareGroup.entries.forEach { group ->
            val ideas = Care.ideas(group.area, group)
            assertTrue(group.label, ideas.size in 5..12)
            assertTrue(group.label, ideas.all { it.area == group.area })
        }
        listOf(Area.HOUSE, Area.CAR).forEach { assertTrue(Care.ideas(it, null).size in 5..8) }
        // Jeder Vorschlag ist über seine Gruppe erreichbar.
        assertEquals(Care.ideas.toSet(), CareGroup.entries.flatMap { Care.ideas(it.area, it) }.toSet())
    }

    @Test fun oftenUsedIdeasComeFirst() {
        val fixed = Care.ideas(Area.CAR, null)
        assertEquals(fixed, Care.ideas(Area.CAR, null, mapOf("Rauchmelder prüfen" to 9, "Unbekannt" to 5)))
        val own = Care.ideas(Area.CAR, null, mapOf("Auto waschen" to 1, "Profiltiefe messen" to 4, "Reifendruck prüfen" to 2)).map { it.title }
        assertEquals(listOf("Profiltiefe messen", "Reifendruck prüfen", "Auto waschen"), own.take(3))
        assertEquals(own.distinct(), own)
        assertEquals(8, own.size)
        // Viel Genutztes verdrängt die feste Auswahl, die Liste wächst aber nicht.
        assertEquals(8, Care.ideas(Area.HOUSE, null, Care.ideas.associate { it.title to 1 }).size)
        // Die Gruppen selbst bleiben in fester Reihenfolge.
        val tires = Care.ideas(Area.CAR, CareGroup.TIRES)
        assertEquals(tires, Care.ideas(Area.CAR, CareGroup.TIRES, mapOf("Reifenalter prüfen" to 9)))
    }

    @Test fun ideaIsRecognisedFromTheSavedCare() {
        fun of(title: String, area: Area) = Care.ideaOf(Todo(title = title, area = area))?.title
        Care.ideas.forEach { assertEquals(it.title, of(it.title, it.area)) }
        assertEquals("TÜV (HU)", of("TÜV (HU) Golf", Area.CAR))
        assertNull(of("TÜV (HU)", Area.HOUSE))
        assertNull(of("Etwas Eigenes", Area.CAR))
    }

    @Test fun seasonalIdeasKeepTheirMonth() = Care.ideas.filter { it.month != null }.forEach {
        assertEquals(it.title, 1, it.repeat.interval)
        assertEquals(it.title, RepeatUnit.YEARS, it.repeat.unit)
    }

    @Test fun nextDateFromLastTime() {
        assertEquals("2027-06-10T09:00", s(Care.afterDone(LocalDate.parse("2025-06-10"), RepeatRule(RepeatUnit.YEARS, 2), zone)))
        assertEquals("2027-02-28T09:00", s(Care.afterDone(LocalDate.parse("2027-01-31"), RepeatRule(RepeatUnit.MONTHS), zone)))
        assertEquals("2026-12-26T09:00", s(Care.afterDone(today, RepeatRule(), zone)))
    }

    // Erledigen

    @Test fun lateFilterChangeCountsFromDone() {
        val filter = care("2026-10-01T09:00", RepeatRule(RepeatUnit.MONTHS, 6))
        assertEquals("2027-06-26T09:00", s(Schedule.nextDue(filter, now, zone)))
    }

    @Test fun earlyFilterChangeCountsFromDoneToo() {
        val filter = care("2027-03-01T09:00", RepeatRule(RepeatUnit.MONTHS, 6))
        assertEquals("2027-06-26T09:00", s(Schedule.nextDue(filter, now, zone)))
    }

    @Test fun fixedDateStaysInItsMonth() {
        val heating = care("2026-10-01T09:00", fromDone = false)
        assertEquals("2027-10-01T09:00", s(Schedule.nextDue(heating, now, zone)))
        // Vor dem Termin erledigt: dieser eine Termin gilt als erledigt.
        val early = care("2027-01-10T09:00", fromDone = false)
        assertEquals("2028-01-10T09:00", s(Schedule.nextDue(early, now, zone)))
    }

    @Test fun lateInTheEveningStillCountsWholeDays() {
        val todo = care("2026-12-26T09:00", RepeatRule(RepeatUnit.DAYS))
        assertEquals("2026-12-27T09:00", s(Schedule.nextDue(todo, t("2026-12-26T23:59"), zone)))
    }

    @Test fun fromDoneWorksWithinADay() {
        val todo = care("2026-12-26T09:00", RepeatRule(RepeatUnit.HOURS, 4))
        assertEquals("2026-12-26T16:00", s(Schedule.nextDue(todo, now, zone)))
    }

    @Test fun oneTimeCareEnds() = assertNull(Schedule.nextDue(care("2026-12-01T09:00", RepeatRule()), now, zone))

    @Test fun doneAndUndoRestoresTheOldDate() {
        listOf(true, false).forEach { fromDone ->
            // Zwei Monate zu früh erledigt, bei monatlichem Abstand liegt der neue Termin vor dem alten.
            val before = care("2027-02-20T09:00", RepeatRule(RepeatUnit.MONTHS), fromDone)
            val after = Schedule.advanced(before, Schedule.nextDue(before, now, zone)!!)
            assertEquals(before, Schedule.rewound(after, before))
        }
    }

    @Test fun nextReminderFollowsTheNewDate() {
        val before = care("2026-12-01T09:00", RepeatRule(RepeatUnit.YEARS), lead = Care.WEEK)
        val after = Schedule.advanced(before, Schedule.nextDue(before, now, zone)!!)
        assertEquals("2027-12-19T09:00", s(Schedule.nextReminder(after, now, zone)))
    }

    // Übersicht

    @Test fun states() {
        assertEquals(CareState.OVERDUE, Care.state(care("2026-12-26T11:59"), now))
        assertEquals(CareState.SOON, Care.state(care("2027-01-02T09:00"), now))
        assertEquals(CareState.LATER, Care.state(care("2027-01-03T09:00"), now))
        assertEquals(CareState.SOON, Care.state(care("2027-01-20T09:00", lead = 30 * Care.DAY), now))
        assertEquals(CareState.SOON, Care.state(care("2026-12-28T09:00", lead = null), now))
        assertEquals(CareState.SOON, Care.state(care(null), now))
    }

    @Test fun openListHidesOnlyDistantCare() {
        assertFalse(Care.inOpenList(care("2028-01-01T09:00"), now))
        assertTrue(Care.inOpenList(care("2026-12-30T09:00"), now))
        assertTrue(Care.inOpenList(care("2026-12-01T09:00"), now))
        assertTrue(Care.inOpenList(Todo(title = "x", dueAt = t("2028-01-01T09:00")), now))
    }

    @Test fun progressRunsFromZeroToOne() {
        assertEquals(0f, Care.progress(care("2027-12-26T12:00"), now, zone), 0.01f)
        assertEquals(0.5f, Care.progress(care("2027-06-26T12:00"), now, zone), 0.01f)
        assertEquals(1f, Care.progress(care("2026-12-01T09:00"), now, zone), 0f)
        assertEquals(0f, Care.progress(care("2040-01-01T09:00"), now, zone), 0f)
        assertEquals(0f, Care.progress(care(null), now, zone), 0f)
    }

    @Test fun remainingTimeInWords() {
        fun r(due: String) = Care.remaining(t(due), now, zone)
        assertEquals("heute", r("2026-12-26T09:00"))
        assertEquals("morgen", r("2026-12-27T09:00"))
        assertEquals("in 2 Tagen", r("2026-12-28T09:00"))
        assertEquals("in 2 Monaten", r("2027-02-27T09:00"))
        assertEquals("in 23 Monaten", r("2028-12-01T09:00"))
        assertEquals("in 2 Jahren", r("2028-12-26T09:00"))
        assertEquals("seit 1 Tag überfällig", r("2026-12-25T09:00"))
        assertEquals("seit 3 Monaten überfällig", r("2026-09-20T09:00"))
    }

    @Test fun widgetSummary() {
        val soon = care("2026-12-29T09:00").copy(title = "TÜV")
        val later = care("2027-10-01T09:00").copy(title = "Heizung")
        assertEquals("Noch nichts geplant", Care.summary(emptyList(), now, zone))
        assertEquals("1 bald fällig · TÜV, in 3 Tagen", Care.summary(listOf(later, soon), now, zone))
        assertEquals("Heizung, in 9 Monaten", Care.summary(listOf(later), now, zone))
    }

    @Test fun blankCareIsYearlyFromToday() {
        val blank = Care.blank(Area.CAR, today, zone)
        assertEquals("2027-12-26T09:00", s(blank.dueAt))
        assertEquals(Area.CAR, blank.area)
    }
}
