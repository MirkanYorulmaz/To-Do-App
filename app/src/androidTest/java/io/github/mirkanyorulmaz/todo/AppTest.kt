package io.github.mirkanyorulmaz.todo

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import io.github.mirkanyorulmaz.todo.data.RepeatRule
import io.github.mirkanyorulmaz.todo.data.RepeatUnit
import io.github.mirkanyorulmaz.todo.data.Template
import io.github.mirkanyorulmaz.todo.data.Todo
import io.github.mirkanyorulmaz.todo.ui.MainActivity
import java.io.File
import java.util.regex.Pattern
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Durchläuft die echten Wege: App, beide Widgets und Benachrichtigung. */
@RunWith(AndroidJUnit4::class)
class AppTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    private val repo get() = context.app.repo
    private val pkg = context.packageName

    @Before fun setUp() {
        device.executeShellCommand("pm grant $pkg android.permission.POST_NOTIFICATIONS")
        device.executeShellCommand("appwidget grantbind --package $pkg --user 0")
        runBlocking {
            repo.seed()
            repo.dao.open().forEach { repo.delete(it.id) }
            repo.clearDone()
        }
        device.pressHome()
    }

    private fun find(selector: BySelector): UiObject2 {
        val found = device.wait(Until.findObject(selector), 10_000)
        if (found == null) shot("fehler-${System.currentTimeMillis()}")
        assertNotNull("Nicht gefunden: $selector", found)
        return found
    }

    private fun shot(name: String) {
        Thread.sleep(1200)
        val dir = File(context.getExternalFilesDir(null), "shots").apply { mkdirs() }
        device.takeScreenshot(File(dir, "$name.png"))
    }

    private fun open() = runBlocking { repo.dao.open() }

    private fun until(what: String, condition: () -> Boolean) {
        repeat(50) {
            if (condition()) return
            Thread.sleep(200)
        }
        shot("fehler-${System.currentTimeMillis()}")
        throw AssertionError("Nicht eingetreten: $what")
    }

    private fun start(activity: Class<*>) =
        context.startActivity(Intent(context, activity).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))

    @Test fun appQuickEntryCompleteAndUndo() {
        start(MainActivity::class.java)
        find(By.desc("Neues Todo")).click()
        find(By.clazz("android.widget.EditText")).text = "Paket abholen"
        find(By.text("1 Std.")).click()
        shot("1-schnelleingabe")
        find(By.text("Speichern")).click()
        until("gespeichert") { open().size == 1 }
        val due = open().single().dueAt!!
        assertTrue(due - System.currentTimeMillis() in 58 * 60_000L..60 * 60_000L)

        find(By.desc("Paket abholen erledigen")).click()
        until("erledigt") { open().isEmpty() }
        find(By.text("Rückgängig")).click()
        until("wieder offen") { open().size == 1 }
    }

    @Test fun appCustomTimer() {
        start(MainActivity::class.java)
        find(By.desc("Neues Todo")).click()
        find(By.clazz("android.widget.EditText")).text = "Blumen gießen"
        find(By.textStartsWith("Eigener Timer")).click()
        find(By.text("Wöchentlich")).click()
        find(By.text("Do")).click()
        find(By.desc("Mehr")).click()
        shot("2-eigener-timer")
        find(By.text("Speichern")).click()
        until("gespeichert") { open().size == 1 }
        val rule = open().single().repeat
        assertEquals(RepeatRule(RepeatUnit.WEEKS, 2, weekdays = 0b0001000), rule)
    }

    @Test fun widgets() {
        val now = System.currentTimeMillis()
        runBlocking {
            repo.save(Todo(title = "Müll rausbringen", dueAt = now + 3_600_000, repeat = RepeatRule(RepeatUnit.DAYS)))
            repo.save(Todo(title = "Rechnung bezahlen", dueAt = now - 3_600_000))
            repo.save(Todo(title = "Geschenkidee notieren"))
            repo.saveTemplate(Template(name = "Wasser", text = "Wasser trinken"))
            // Nur drei Vorlagen passen ins Widget: Platz für „Wasser“ schaffen.
            repo.dao.templates().filter { it.name == "Anrufen" }.forEach { repo.saveTemplate(it.copy(inWidget = false)) }
        }
        start(WidgetHostActivity::class.java)
        find(By.desc("Müll rausbringen erledigen"))
        shot("3-widgets")

        // Abhaken einer Serie: der nächste Termin rückt nach.
        find(By.desc("Müll rausbringen erledigen")).click()
        until("erledigt") { runBlocking { repo.dao.doneFlow().first().size } == 1 }
        assertEquals(3, open().size)
        assertTrue(open().first { it.title == "Müll rausbringen" }.dueAt!! > now + 20 * 3_600_000)

        // Vorlage legt ohne Umweg ein Todo an.
        find(By.text("Wasser")).click()
        until("Vorlage angelegt") { open().any { it.title == "Wasser trinken" } }
        find(By.desc("Wasser trinken erledigen"))

        // Eintragen über das einzeilige Widget.
        find(By.text("1 Std.")).click()
        find(By.clazz("android.widget.EditText")).text = "Vom Widget"
        shot("4-widget-eingabe")
        find(By.text("Speichern")).click()
        until("gespeichert") { open().any { it.title == "Vom Widget" } }

        // Zeile antippen öffnet das Todo.
        find(By.text("Rechnung bezahlen")).click()
        find(By.text("Todo bearbeiten"))
        device.pressBack()
        device.pressBack()

        start(MainActivity::class.java)
        find(By.text("Vom Widget"))
        shot("5-liste")
        find(By.text("Vorlagen")).click()
        find(By.text("Wiederkehrende Todos"))
        shot("6-vorlagen")
        find(By.desc("Wochenplanung bearbeiten")).click()
        find(By.text("Vorlage bearbeiten"))
        shot("7-vorlage-bearbeiten")
    }

    /** Die Spracherkennung selbst gehört zum Handy und wird hier durch eine feste Antwort ersetzt. */
    @Test fun voiceFromWidgetAndApp() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val answer = Intent().putStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS, arrayListOf("milch und Brot kaufen"))
        var asked = 0
        // Kein IntentFilter: der würde auch Starts ohne Action abfangen, also die eigenen Bildschirme.
        val monitor = object : Instrumentation.ActivityMonitor() {
            override fun onStartActivity(intent: Intent): Instrumentation.ActivityResult? {
                if (intent.action != RecognizerIntent.ACTION_RECOGNIZE_SPEECH) return null
                asked++
                return Instrumentation.ActivityResult(Activity.RESULT_OK, answer)
            }
        }
        instrumentation.addMonitor(monitor)
        try {
            start(WidgetHostActivity::class.java)
            find(By.desc("Todo einsprechen")).click()
            find(By.text("Milch und Brot kaufen"))
            shot("9-einsprechen")
            find(By.text("Speichern")).click()
            until("gespeichert") { open().singleOrNull()?.title == "Milch und Brot kaufen" }

            start(MainActivity::class.java)
            find(By.desc("Neues Todo")).click()
            find(By.desc("Todo einsprechen")).click()
            find(By.text("Milch und Brot kaufen"))
            find(By.text("Speichern")).click()
            until("gespeichert") { open().size == 2 }
            assertEquals(2, asked)
        } finally {
            instrumentation.removeMonitor(monitor)
        }
    }

    @Test fun reminderFiresAndCanBeCompleted() {
        runBlocking { repo.save(Todo(title = "Tee abgießen", dueAt = System.currentTimeMillis() + 6_000)) }
        device.openNotification()
        assertNotNull(device.wait(Until.findObject(By.text("Tee abgießen")), 60_000))
        shot("8-erinnerung")
        // Android zeigt die Aktionen je nach Version in Großbuchstaben.
        val done = By.text(Pattern.compile("erledigt", Pattern.CASE_INSENSITIVE))
        if (!device.hasObject(done)) find(By.res("android:id/expand_button")).click()
        find(done).click()
        until("erledigt") { open().isEmpty() }
        device.pressBack()
    }
}
