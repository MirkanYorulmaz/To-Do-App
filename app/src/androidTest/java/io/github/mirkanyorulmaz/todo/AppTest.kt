package io.github.mirkanyorulmaz.todo

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import io.github.mirkanyorulmaz.todo.data.Area
import io.github.mirkanyorulmaz.todo.data.Care
import io.github.mirkanyorulmaz.todo.data.Look
import io.github.mirkanyorulmaz.todo.data.RepeatRule
import io.github.mirkanyorulmaz.todo.data.RepeatUnit
import io.github.mirkanyorulmaz.todo.data.Template
import io.github.mirkanyorulmaz.todo.data.ThemeColor
import io.github.mirkanyorulmaz.todo.data.ThemeMode
import io.github.mirkanyorulmaz.todo.data.Todo
import io.github.mirkanyorulmaz.todo.ui.MainActivity
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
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

    /**
     * Tippt erst, wenn das Element stillsteht: Die Tastatur schiebt die Eingabe hoch, und Widgets
     * zeichnen sich neu, während der Test sie schon gefunden hat.
     */
    private fun tap(selector: BySelector) {
        repeat(20) {
            try {
                val before = find(selector).visibleBounds
                Thread.sleep(300)
                val target = find(selector)
                if (target.visibleBounds == before) return target.click()
            } catch (_: StaleObjectException) {
                // Neu gezeichnet, also noch einmal suchen.
            }
        }
        throw AssertionError("Kommt nicht zur Ruhe: $selector")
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
        tap(By.desc("Neues Todo"))
        find(By.clazz("android.widget.EditText")).text = "Paket abholen"
        tap(By.text("1 Std."))
        shot("1-schnelleingabe")
        tap(By.text("Speichern"))
        until("gespeichert") { open().size == 1 }
        val due = open().single().dueAt!!
        assertTrue(due - System.currentTimeMillis() in 58 * 60_000L..60 * 60_000L)

        tap(By.desc("Paket abholen erledigen"))
        until("erledigt") { open().isEmpty() }
        tap(By.text("Rückgängig"))
        until("wieder offen") { open().size == 1 }
    }

    @Test fun appCustomTimer() {
        start(MainActivity::class.java)
        tap(By.desc("Neues Todo"))
        find(By.clazz("android.widget.EditText")).text = "Blumen gießen"
        tap(By.textStartsWith("Wiederholen, erinnern"))
        tap(By.text("Wöchentlich"))
        tap(By.text("Do"))
        tap(By.desc("Mehr"))
        shot("2-eigener-timer")
        tap(By.text("Speichern"))
        until("gespeichert") { open().size == 1 }
        val rule = open().single().repeat
        assertEquals(RepeatRule(RepeatUnit.WEEKS, 2, weekdays = 0b0001000), rule)
    }

    /** Füllt den Dauer-Dialog; seine drei Felder sind schmaler als das Textfeld dahinter. */
    private fun enterDuration(hours: Int, minutes: Int) {
        find(By.text("OK"))
        val fields = device.findObjects(By.clazz("android.widget.EditText"))
            .filter { it.visibleBounds.width() < device.displayWidth / 2 }.sortedBy { it.visibleBounds.left }
        assertEquals(3, fields.size)
        fields[1].text = "$hours"
        fields[2].text = "$minutes"
    }

    /** Vom Widget aus: krumme Dauer, getippte Uhrzeit, eigener Abstand und Vorlauf. */
    @Test fun widgetExactTimer() {
        start(WidgetHostActivity::class.java)
        tap(By.text("1 Std."))
        find(By.clazz("android.widget.EditText")).text = "Kuchen aus dem Ofen"
        tap(By.textStartsWith("Eigene Dauer"))
        enterDuration(hours = 2, minutes = 47)
        shot("10-eigene-dauer")
        tap(By.text("OK"))
        find(By.text("In 2 Std. 47 Min."))

        tap(By.textStartsWith("Wiederholen, erinnern"))
        tap(By.textStartsWith("Eigener Vorlauf"))
        enterDuration(hours = 0, minutes = 25)
        tap(By.text("OK"))
        find(By.text("25 Min. vorher"))
        tap(By.text("Täglich"))
        find(By.clazz("android.widget.EditText").text("1")).text = "12"
        shot("11-exakter-timer")
        tap(By.textStartsWith("Uhrzeit:"))
        tap(By.text("Eintippen"))
        find(By.text("Zifferblatt"))
        shot("12-uhrzeit-eintippen")
        tap(By.text("Abbrechen"))
        tap(By.text("Speichern"))

        until("gespeichert") { open().size == 1 }
        val todo = open().single()
        assertTrue(todo.dueAt!! - System.currentTimeMillis() in 164 * 60_000L..167 * 60_000L)
        assertEquals(RepeatRule(RepeatUnit.DAYS, 12), todo.repeat)
        assertEquals(25, todo.leadMinutes)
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
        tap(By.desc("Müll rausbringen erledigen"))
        until("erledigt") { runBlocking { repo.dao.doneFlow().first().size } == 1 }
        assertEquals(3, open().size)
        assertTrue(open().first { it.title == "Müll rausbringen" }.dueAt!! > now + 20 * 3_600_000)

        // Vorlage legt ohne Umweg ein Todo an.
        tap(By.text("Wasser"))
        until("Vorlage angelegt") { open().any { it.title == "Wasser trinken" } }
        find(By.desc("Wasser trinken erledigen"))

        // Eintragen über das einzeilige Widget.
        tap(By.text("1 Std."))
        find(By.clazz("android.widget.EditText")).text = "Vom Widget"
        shot("4-widget-eingabe")
        tap(By.text("Speichern"))
        until("gespeichert") { open().any { it.title == "Vom Widget" } }

        // Zeile antippen öffnet das Todo.
        tap(By.text("Rechnung bezahlen"))
        find(By.text("Todo bearbeiten"))
        device.pressBack()
        device.pressBack()

        start(MainActivity::class.java)
        find(By.text("Vom Widget"))
        shot("5-liste")
        tap(By.text("Vorlagen"))
        find(By.text("Wiederkehrende Todos"))
        shot("6-vorlagen")
        tap(By.desc("Wochenplanung bearbeiten"))
        find(By.text("Vorlage bearbeiten"))
        shot("7-vorlage-bearbeiten")
    }

    @Test fun careFromAppToCalendar() {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val yearly = RepeatRule(RepeatUnit.YEARS)
        runBlocking {
            repo.save(Care.blank(Area.HOUSE, today.minusYears(1).minusDays(4), zone).copy(title = "Rauchmelder prüfen"))
            repo.save(Care.blank(Area.HOUSE, today, zone).copy(title = "Heizung entlüften", dueAt = Care.at(today.plusMonths(9), zone)))
            repo.save(Care.blank(Area.CAR, today, zone).copy(title = "Inspektion", dueAt = Care.at(today.plusDays(5), zone), repeat = yearly))
            repo.save(Todo(title = "Müll rausbringen", dueAt = Care.at(today.plusDays(1), zone), repeat = RepeatRule(RepeatUnit.WEEKS)))
        }
        start(MainActivity::class.java)
        find(By.text("Rauchmelder prüfen"))
        // Fernes steht nicht in der normalen Liste.
        assertTrue(!device.hasObject(By.text("Heizung entlüften")))

        tap(By.text("Haus & Auto"))
        find(By.text("Heizung entlüften"))
        tap(By.desc("Neue Wartung"))
        tap(By.text("Auto"))
        tap(By.text("Reifen"))
        tap(By.text("Profiltiefe messen"))
        shot("26-vorschlaege-gruppe")
        val uses = { title: String -> context.app.settings.ideaUses()[title] ?: 0 }
        val before = uses("Profiltiefe messen")
        tap(By.text("Speichern"))
        until("gezählt") { uses("Profiltiefe messen") == before + 1 }

        // Eingetragenes steht beim nächsten Mal unter „Beliebt“.
        tap(By.desc("Neue Wartung"))
        tap(By.text("Auto"))
        find(By.text("Profiltiefe messen"))
        shot("27-beliebt-nach-nutzung")
        tap(By.text("TÜV (HU)"))
        shot("20-neue-wartung")
        tap(By.text("Speichern"))
        until("gespeichert") { open().any { it.title == "TÜV (HU)" && it.area == Area.CAR } }
        assertEquals(Care.at(today.plusYears(2), zone), open().single { it.title == "TÜV (HU)" }.dueAt)
        shot("21-haus-und-auto")

        tap(By.desc("Rauchmelder prüfen erledigen"))
        until("erledigt") { open().single { it.title == "Rauchmelder prüfen" }.dueAt == Care.at(today.plusYears(1), zone) }

        tap(By.text("Kalender"))
        find(By.textContains("Heute, "))
        shot("22-kalender")
        tap(By.desc("Nächster Monat"))
        find(By.desc("Neues Todo"))
        shot("23-kalender-naechster-monat")
    }

    @Test fun careWidget() {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        runBlocking {
            repo.save(Care.blank(Area.CAR, today, zone).copy(title = "TÜV (HU)", dueAt = Care.at(today.plusDays(3), zone)))
            repo.save(Care.blank(Area.HOUSE, today, zone).copy(title = "Filter wechseln"))
        }
        context.startActivity(
            Intent(context, WidgetHostActivity::class.java).putExtra("care", true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        )
        find(By.text("Filter wechseln"))
        shot("24-widget-haus-und-auto")
        tap(By.desc("Neue Wartung fürs Auto"))
        tap(By.text("Reifendruck prüfen"))
        tap(By.text("Speichern"))
        until("gespeichert") { open().any { it.title == "Reifendruck prüfen" } }
        find(By.text("Reifendruck prüfen"))
        tap(By.text("Filter wechseln"))
        find(By.text("Wartung bearbeiten"))
        shot("25-wartung-bearbeiten")
    }

    /** Sichert über die echte Dateiauswahl des Handys, löscht alles und holt es zurück. */
    @Test fun backupAndRestore() {
        runBlocking {
            repo.save(Todo(title = "Paket abholen"))
            repo.save(Care.blank(Area.CAR, LocalDate.now(), ZoneId.systemDefault()).copy(title = "TÜV (HU)"))
        }
        start(MainActivity::class.java)
        tap(By.desc("Einstellungen"))
        tap(By.text("Jetzt sichern"))
        find(By.text("Mit Passwort schützen?"))
        enterPasswords("Sommer 2026!")
        shot("40-passwort")
        tap(By.text("Weiter"))
        // Knopf der Android-Dateiauswahl
        tap(By.text(Pattern.compile("save|speichern", Pattern.CASE_INSENSITIVE)).pkg(Pattern.compile(".*documentsui")))
        find(By.text("Sicherung gespeichert"))

        runBlocking { repo.dao.open().forEach { repo.delete(it.id) } }
        tap(By.text("Sicherung wiederherstellen"))
        tap(By.textStartsWith("todo-sicherung-"))
        find(By.text("Passwort der Sicherung"))
        enterPasswords("falsches Passwort")
        tap(By.text("Öffnen"))
        find(By.textStartsWith("Falsches Passwort"))
        enterPasswords("Sommer 2026!")
        tap(By.text("Öffnen"))
        find(By.textContains("1 offene Todos, 1 Wartungen"))
        shot("41-wiederherstellen")
        tap(By.text("Alles ersetzen"))
        tap(By.text("Ersetzen"))
        until("wiederhergestellt") { open().map { it.title }.toSet() == setOf("Paket abholen", "TÜV (HU)") }
        shot("42-sicherung")
    }

    private fun enterPasswords(text: String) =
        device.findObjects(By.clazz("android.widget.EditText")).forEach { it.text = text }

    /** Wählt einen Ordner in der echten Ordnerauswahl und prüft die erste Sicherung. */
    @Test fun dailyBackup() {
        runBlocking { repo.save(Todo(title = "Paket abholen")) }
        device.executeShellCommand("mkdir -p /sdcard/Documents/Sicherung")
        start(MainActivity::class.java)
        tap(By.desc("Einstellungen"))
        try {
            tap(By.text("Täglich automatisch sichern"))
            tap(By.text("Ohne Passwort"))
            find(By.pkg(Pattern.compile(".*documentsui")))
            shot("43-ordnerauswahl")
            if (!device.hasObject(By.text("Sicherung"))) tap(By.text("Documents"))
            tap(By.text("Sicherung"))
            tap(By.text(Pattern.compile("use this folder", Pattern.CASE_INSENSITIVE)))
            tap(By.text(Pattern.compile("allow", Pattern.CASE_INSENSITIVE)))
            until("gesichert") { context.app.autoBackup.state.value.lastAt > 0 }
            assertTrue(!context.app.autoBackup.state.value.failed)
            shot("44-taegliche-sicherung")
            val files = { device.executeShellCommand("ls /sdcard/Documents/Sicherung").trim().lines() }
            assertEquals(1, files().size)
            // Am selben Tag wird dieselbe Datei überschrieben.
            runBlocking { context.app.autoBackup.run() }
            assertEquals(1, files().size)
        } finally {
            runBlocking { context.app.autoBackup.disable() }
            device.executeShellCommand("rm -r /sdcard/Documents/Sicherung")
        }
    }

    @Test fun themes() {
        runBlocking { repo.save(Todo(title = "Geschenkidee notieren")) }
        try {
            start(MainActivity::class.java)
            tap(By.desc("Einstellungen"))
            tap(By.text("Abendrot"))
            tap(By.text("Dunkel"))
            until("gemerkt") { context.app.settings.look.value == Look(ThemeColor.SUNSET, ThemeMode.DARK) }
            shot("30-einstellungen")
            start(WidgetHostActivity::class.java)
            find(By.text("Geschenkidee notieren"))
            shot("31-widgets-abendrot")
        } finally {
            context.app.settings.setLook(Look())
        }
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
            tap(By.desc("Todo einsprechen"))
            find(By.text("Milch und Brot kaufen"))
            shot("9-einsprechen")
            tap(By.text("Speichern"))
            until("gespeichert") { open().singleOrNull()?.title == "Milch und Brot kaufen" }

            start(MainActivity::class.java)
            tap(By.desc("Neues Todo"))
            tap(By.desc("Todo einsprechen"))
            find(By.text("Milch und Brot kaufen"))
            tap(By.text("Speichern"))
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
        if (!device.hasObject(done)) tap(By.res("android:id/expand_button"))
        tap(done)
        until("erledigt") { open().isEmpty() }
        device.pressBack()
    }
}
