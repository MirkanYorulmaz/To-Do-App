package io.github.mirkanyorulmaz.todo

import android.app.Activity
import android.content.Intent
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import io.github.mirkanyorulmaz.todo.data.LastChoice
import io.github.mirkanyorulmaz.todo.data.QuickTime
import io.github.mirkanyorulmaz.todo.data.RepeatRule
import io.github.mirkanyorulmaz.todo.data.RepeatUnit
import io.github.mirkanyorulmaz.todo.data.Template
import io.github.mirkanyorulmaz.todo.data.Todo
import io.github.mirkanyorulmaz.todo.ui.EditorActivity
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Die Eingabe übernimmt Zeitangaben aus dem Text, ohne eine Wahl von Hand zu überfahren. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w393dp-h1200dp")
class TodoFormTest {
    @get:Rule val compose = createEmptyComposeRule()

    private val app get() = ApplicationProvider.getApplicationContext<App>()
    private val zone = ZoneId.systemDefault()
    private val tomorrow = LocalDate.now(zone).plusDays(1)

    @Before fun setUp() {
        app.settings.last = LastChoice()
    }

    private fun type(text: String) = compose.onAllNodes(hasSetTextAction()).onFirst().performTextReplacement(text)

    private fun Todo.at(): LocalDateTime? = dueAt?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDateTime() }

    /** Öffnet [intent], führt [act] aus, speichert und liefert das neue Todo. */
    private fun saved(intent: Intent = EditorActivity.new(app), act: () -> Unit): Todo {
        val before = runBlocking { app.repo.dao.open() }.map { it.id }.toSet()
        fun new() = runBlocking { app.repo.dao.open() }.filter { it.id !in before }
        return ActivityScenario.launch<Activity>(intent).use {
            compose.waitUntil(5_000) { compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }
            act()
            compose.onNodeWithText("Speichern").performClick()
            compose.waitUntil(5_000) { new().isNotEmpty() }
            new().single()
        }
    }

    @Test fun sentenceBecomesDateAndRepetition() {
        val todo = saved { type("Müll rausbringen jeden Dienstag 18 Uhr") }
        assertEquals("Müll rausbringen", todo.title)
        assertEquals(RepeatRule(RepeatUnit.WEEKS), todo.repeat)
        assertEquals(DayOfWeek.TUESDAY, todo.at()!!.dayOfWeek)
        assertEquals(18, todo.at()!!.hour)
        // Der Satz sagt nichts über die gewohnte Zeit.
        assertEquals(QuickTime.HOUR_1, app.settings.last.quick)
    }

    @Test fun crossKeepsTheText() {
        val todo = saved {
            type("Film Morgen")
            compose.onNodeWithContentDescription("Zeit nicht übernehmen", useUnmergedTree = true).performClick()
            compose.onAllNodesWithText("Zeit nicht übernehmen").assertCountEquals(0)
        }
        assertEquals("Film Morgen", todo.title)
        assertEquals(LocalDate.now(zone), todo.at()!!.minusHours(1).toLocalDate())
    }

    @Test fun manualChoiceAfterTypingWins() {
        val todo = saved {
            type("Zahnarzt morgen")
            compose.onNodeWithText("Nächster Mo").performClick()
            type("Zahnarzt morgen!")
        }
        assertEquals("Zahnarzt!", todo.title)
        assertEquals(LocalDate.now(zone).with(TemporalAdjusters.next(DayOfWeek.MONDAY)).atTime(9, 0), todo.at())
    }

    @Test fun deletedPhraseBringsBackTheSuggestion() {
        app.settings.last = LastChoice(quick = QuickTime.NONE)
        val todo = saved {
            type("Tabletten täglich 8 Uhr")
            type("Tabletten")
        }
        assertEquals(null, todo.dueAt)
        assertEquals(RepeatRule(), todo.repeat)
        assertEquals("Tabletten", todo.title)
    }

    @Test fun calendarDayStaysWithTimeOnly() {
        val day = tomorrow.plusDays(9)
        val todo = saved(EditorActivity.on(app, day)) { type("Kino 20 Uhr") }
        assertEquals("Kino", todo.title)
        assertEquals(day.atTime(20, 0), todo.at())
    }

    /** Was die Vorlage schon sagt, zählt nicht als neue Angabe. */
    @Test fun templateTextIsNotReadAgain() {
        val id = runBlocking {
            app.repo.saveTemplate(Template(name = "Montag planen", text = "Montag planen"))
            app.repo.dao.templates().single { it.name == "Montag planen" }.id
        }
        val todo = saved(EditorActivity.fromTemplate(app, id)) { type("Montag planen: Sport") }
        assertEquals("Montag planen: Sport", todo.title)
        assertEquals(null, todo.dueAt)
    }

    @Test fun existingTodoIsNotReadAgain() {
        val due = tomorrow.atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
        val id = runBlocking {
            app.repo.save(Todo(title = "Bericht", dueAt = due))
            app.repo.dao.open().single { it.title == "Bericht" }.id
        }
        ActivityScenario.launch<Activity>(EditorActivity.edit(app, id)).use {
            compose.waitUntil(5_000) { compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }
            type("Bericht Freitag 18 Uhr")
            compose.onNodeWithText("Speichern").performClick()
            compose.waitUntil(5_000) { runBlocking { app.repo.dao.get(id) }!!.title != "Bericht" }
        }
        val todo = runBlocking { app.repo.dao.get(id) }!!
        assertEquals("Bericht Freitag 18 Uhr", todo.title)
        assertEquals(due, todo.dueAt)
    }
}
