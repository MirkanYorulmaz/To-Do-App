package io.github.mirkanyorulmaz.todo

import android.app.Activity
import android.app.Instrumentation
import android.app.NotificationManager
import android.content.Intent
import android.os.Build
import android.speech.RecognizerIntent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import io.github.mirkanyorulmaz.todo.data.Area
import io.github.mirkanyorulmaz.todo.data.Care
import io.github.mirkanyorulmaz.todo.data.EntrySize
import io.github.mirkanyorulmaz.todo.data.Labels
import io.github.mirkanyorulmaz.todo.data.LastChoice
import io.github.mirkanyorulmaz.todo.data.Look
import io.github.mirkanyorulmaz.todo.data.RepeatRule
import io.github.mirkanyorulmaz.todo.data.RepeatUnit
import io.github.mirkanyorulmaz.todo.data.Schedule
import io.github.mirkanyorulmaz.todo.data.Template
import io.github.mirkanyorulmaz.todo.data.ThemeColor
import io.github.mirkanyorulmaz.todo.data.ThemeMode
import io.github.mirkanyorulmaz.todo.data.Todo
import io.github.mirkanyorulmaz.todo.ui.MainActivity
import io.github.mirkanyorulmaz.todo.ui.SettingsActivity
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.regex.Pattern
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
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

    /** Eigener Durchgang ohne Benachrichtigungen: Das Entziehen beendet die App, geht also nur vor dem Start. */
    private val blocked = InstrumentationRegistry.getArguments().getString("blocked") == "true"

    private fun allowNotifications() = device.executeShellCommand("pm grant $pkg android.permission.POST_NOTIFICATIONS")

    @Before fun setUp() {
        if (!blocked) allowNotifications()
        device.executeShellCommand("appwidget grantbind --package $pkg --user 0")
        runBlocking {
            repo.seed()
            repo.dao.open().forEach { repo.delete(it.id) }
            repo.clearDone()
        }
        // Jeder Test beginnt mit der Vorauswahl der ersten Benutzung.
        context.app.settings.last = LastChoice()
        device.pressHome()
    }

    private fun find(selector: BySelector): UiObject2 {
        val found = device.wait(Until.findObject(selector), 5_000) ?: run {
            // Auf ruhigen Bildschirmen kann der Test einen veralteten Stand der Oberfläche behalten.
            if (Build.VERSION.SDK_INT >= 34) InstrumentationRegistry.getInstrumentation().uiAutomation.clearCache()
            device.wait(Until.findObject(selector), 5_000)
        }
        if (found == null) {
            val name = "fehler-${System.currentTimeMillis()}"
            shot(name)
            device.dumpWindowHierarchy(File(context.getExternalFilesDir(null), "shots/$name.xml"))
        }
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

    /** Blättert in den Einstellungen nach unten, bis [selector] zu sehen ist. */
    private fun scrollTo(selector: BySelector) {
        find(By.text("Aussehen"))
        fun swipe() = device.swipe(device.displayWidth / 2, device.displayHeight * 3 / 4, device.displayWidth / 2, device.displayHeight / 2, 40)
        repeat(6) {
            // Einmal weiter, damit es nicht halb verdeckt am Rand steht.
            if (device.wait(Until.hasObject(selector), 1_000)) {
                swipe()
                return
            }
            swipe()
        }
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
        // Heute in einer Stunde ist vorausgewählt.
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
        tap(By.textStartsWith("Wiederholen"))
        tap(By.text("Wöchentlich"))
        // Der Wochentag des Termins ist vorgewählt, dazu kommt der übernächste.
        val first = LocalDateTime.now().plusHours(1).dayOfWeek
        val second = first.plus(2)
        tap(By.text(Labels.days[second.ordinal]))
        tap(By.desc("Mehr"))
        shot("2-eigener-timer")
        tap(By.text("Speichern"))
        until("gespeichert") { open().size == 1 }
        val rule = open().single().repeat
        assertEquals(RepeatRule(RepeatUnit.WEEKS, 2, weekdays = Schedule.bit(first) or Schedule.bit(second)), rule)
    }

    /** Ein bestehendes Todo ändern: Tag im Kalender, Uhrzeit am Rad, Ende, Vorlauf, Notiz und Löschen. */
    @Test fun editInTabs() {
        val zone = ZoneId.systemDefault()
        val day = LocalDate.now(zone).plusDays(3)
        fun at(d: LocalDate, hour: Int) = d.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()
        runBlocking { repo.save(Todo(title = "Zimmerschränke befestigen", dueAt = at(day, 9), repeat = RepeatRule(RepeatUnit.DAYS))) }
        start(MainActivity::class.java)
        tap(By.text("Zimmerschränke befestigen"))
        find(By.text("Todo bearbeiten"))
        shot("13-bearbeiten-wann")

        val title = DateTimeFormatter.ofPattern("EEEE, d. MMMM yyyy", Locale.GERMAN)
        tap(By.desc(day.plusDays(1).format(title)))
        tap(By.desc("10 Uhr"))
        find(By.textContains("10:00"))
        tap(By.textStartsWith("Wiederholen"))
        tap(By.text("Nach Anzahl"))
        shot("14-bearbeiten-wiederholen")
        tap(By.textStartsWith("Erinnern"))
        tap(By.text("30 Min. vorher"))
        shot("15-bearbeiten-erinnern")
        tap(By.textStartsWith("Notiz"))
        find(By.clazz("android.widget.EditText").text("")).text = "Dübel mitbringen"
        shot("16-bearbeiten-notiz")
        tap(By.text("Speichern"))
        until("geändert") { open().single().note == "Dübel mitbringen" }
        val saved = open().single()
        assertEquals(at(day.plusDays(1), 10), saved.dueAt)
        assertEquals(RepeatRule(RepeatUnit.DAYS, count = 5), saved.repeat)
        assertEquals(30, saved.leadMinutes)

        // Wischen am Rad ändert nur die Stunde und gilt auch, wenn sofort gespeichert wird.
        tap(By.text("Zimmerschränke befestigen"))
        val saveButton = find(By.text("Speichern"))
        find(By.desc("Stunde")).swipe(Direction.UP, 0.5f)
        saveButton.click()
        until("verschoben") { open().single().dueAt != saved.dueAt }
        val moved = Instant.ofEpochMilli(open().single().dueAt!!).atZone(zone)
        assertEquals(day.plusDays(1), moved.toLocalDate())
        assertEquals(0, moved.minute)
        assertTrue(moved.hour > 10)

        tap(By.text("Zimmerschränke befestigen"))
        tap(By.desc("Löschen"))
        find(By.text("Todo löschen?"))
        tap(By.text("Abbrechen"))
        find(By.text("Todo bearbeiten"))
        assertEquals(1, open().size)
        tap(By.desc("Löschen"))
        tap(By.text("Löschen"))
        until("gelöscht") { open().isEmpty() }
    }

    /** Ende an einem Datum, danach „Ohne Zeit“: Wiederholung und Ende verschwinden mit dem Termin. */
    @Test fun endDateAndBackToNote() {
        val zone = ZoneId.systemDefault()
        val day = LocalDate.now(zone).plusDays(2)
        val due = day.atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
        runBlocking { repo.save(Todo(title = "Tabletten nehmen", dueAt = due, repeat = RepeatRule(RepeatUnit.DAYS))) }
        start(MainActivity::class.java)
        tap(By.text("Tabletten nehmen"))
        tap(By.textStartsWith("Wiederholen"))
        tap(By.text("An Datum"))
        find(By.textStartsWith("Am "))
        shot("18-endet-an-datum")
        tap(By.text("Speichern"))
        until("Ende gesetzt") { open().single().repeat.until != null }
        assertEquals(RepeatRule(RepeatUnit.DAYS, until = Schedule.endOf(day.plusMonths(1), zone)), open().single().repeat)

        // Schließen verwirft Änderungen.
        tap(By.text("Tabletten nehmen"))
        tap(By.textStartsWith("Ohne Zeit"))
        tap(By.desc("Abbrechen"))
        find(By.desc("Neues Todo"))
        assertEquals(due, open().single().dueAt)

        tap(By.text("Tabletten nehmen"))
        tap(By.textStartsWith("Ohne Zeit"))
        tap(By.text("Speichern"))
        until("ohne Termin") { open().single().dueAt == null }
        assertEquals(RepeatRule(), open().single().repeat)
    }

    /** Vorlagen stehen nur bei leerer Eingabe bereit und füllen den Text vor. */
    @Test fun templateFromForm() {
        start(MainActivity::class.java)
        tap(By.desc("Neues Todo"))
        tap(By.text("Einkaufen"))
        find(By.clazz("android.widget.EditText").textStartsWith("Einkaufen:")).text = "Einkaufen: Milch"
        assertTrue(!device.hasObject(By.text("Einkaufen")))
        tap(By.text("Speichern"))
        until("gespeichert") { open().singleOrNull()?.title == "Einkaufen: Milch" }
        assertEquals(null, open().single().dueAt)
    }

    /** Füllt Tage, Stunden und Minuten; die drei Felder sind schmaler als das Textfeld darüber. */
    private fun enterDuration(hours: Int, minutes: Int) {
        find(By.text("Std."))
        val fields = device.findObjects(By.clazz("android.widget.EditText"))
            .filter { it.visibleBounds.width() < device.displayWidth / 2 }.sortedBy { it.visibleBounds.left }
        assertEquals(3, fields.size)
        fields[1].text = "$hours"
        fields[2].text = "$minutes"
    }

    /** Die Dauer steht unter Kalender und Uhrzeit und kann auf kleinen Bildschirmen verdeckt sein. */
    private fun revealDuration() {
        if (device.wait(Until.hasObject(By.text("Std.")), 2_000)) return
        find(By.desc(Pattern.compile(".*, \\d+\\. .* \\d{4}"))).parent.scroll(Direction.DOWN, 1f)
    }

    /** Vom Widget aus: krumme Dauer, getippte Uhrzeit, eigener Abstand und Vorlauf. */
    @Test fun widgetExactTimer() {
        start(WidgetHostActivity::class.java)
        tap(By.text("1 Std."))
        find(By.clazz("android.widget.EditText")).text = "Kuchen aus dem Ofen"
        device.pressBack() // Tastatur schließen
        revealDuration()
        enterDuration(hours = 2, minutes = 47)
        shot("10-eigene-dauer")

        tap(By.textStartsWith("Erinnern"))
        tap(By.text("Eigener Vorlauf"))
        enterDuration(hours = 0, minutes = 25)
        tap(By.textStartsWith("Wiederholen"))
        tap(By.text("Täglich"))
        find(By.clazz("android.widget.EditText").text("1")).text = "12"
        shot("11-exakter-timer")
        tap(By.textStartsWith("Wann"))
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
        scrollTo(By.text("Sicherung wiederherstellen"))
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

    private fun chooseBackupFolder() {
        if (!device.hasObject(By.text("Sicherung"))) tap(By.text("Documents"))
        tap(By.text("Sicherung"))
        tap(By.text(Pattern.compile("use this folder", Pattern.CASE_INSENSITIVE)))
        tap(By.text(Pattern.compile("allow", Pattern.CASE_INSENSITIVE)))
    }

    /** Wählt einen Ordner in der echten Ordnerauswahl und prüft die erste Sicherung. */
    @Test fun dailyBackup() {
        runBlocking { repo.save(Todo(title = "Paket abholen")) }
        device.executeShellCommand("mkdir -p /sdcard/Documents/Sicherung")
        start(MainActivity::class.java)
        tap(By.desc("Einstellungen"))
        try {
            scrollTo(By.text("Täglich automatisch sichern"))
            tap(By.text("Täglich automatisch sichern"))
            tap(By.text("Ohne Passwort"))
            find(By.pkg(Pattern.compile(".*documentsui")))
            shot("43-ordnerauswahl")
            chooseBackupFolder()
            until("gesichert") { context.app.autoBackup.state.value.lastAt > 0 }
            assertTrue(!context.app.autoBackup.state.value.failed)
            shot("44-taegliche-sicherung")
            val files = { device.executeShellCommand("ls /sdcard/Documents/Sicherung").trim().lines() }
            assertEquals(1, files().size)
            // Am selben Tag wird dieselbe Datei überschrieben.
            runBlocking { context.app.autoBackup.run() }
            assertEquals(1, files().size)

            // Später mit Passwort: Die alte, lesbare Datei bleibt liegen, und die App sagt das.
            tap(By.text("Täglich automatisch sichern"))
            until("ausgeschaltet") { context.app.autoBackup.state.value.folder == null }
            tap(By.text("Täglich automatisch sichern"))
            find(By.text("Mit Passwort schützen?"))
            enterPasswords("Sommer 2026!")
            tap(By.text("Weiter"))
            find(By.pkg(Pattern.compile(".*documentsui")))
            chooseBackupFolder()
            until("verschlüsselt gesichert") { context.app.autoBackup.state.value.run { encrypted && lastAt > 0 } }
            find(By.text("Ältere Sicherungen im Ordner"))
            shot("45-aeltere-sicherungen")
            tap(By.text("Verstanden"))
            assertEquals(2, files().size)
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

    /** Ein Satz genügt: Termin und Wiederholung kommen aus dem Text, das Kreuz nimmt sie zurück. */
    @Test fun sentenceSetsTime() {
        start(MainActivity::class.java)
        tap(By.desc("Neues Todo"))
        find(By.clazz("android.widget.EditText")).text = "Müll rausbringen jeden Dienstag 18 Uhr"
        find(By.desc("Wiederholung nicht übernehmen"))
        shot("60-zeit-im-satz")
        tap(By.text("Speichern"))
        until("gespeichert") { open().size == 1 }
        val todo = open().single()
        assertEquals("Müll rausbringen", todo.title)
        assertEquals(RepeatRule(RepeatUnit.WEEKS), todo.repeat)
        val due = Instant.ofEpochMilli(todo.dueAt!!).atZone(ZoneId.systemDefault())
        assertEquals("DI 18", "${Labels.days[due.dayOfWeek.ordinal].uppercase()} ${due.hour}")

        tap(By.desc("Neues Todo"))
        find(By.clazz("android.widget.EditText")).text = "Film Morgen"
        tap(By.desc("Zeit nicht übernehmen"))
        tap(By.text("Speichern"))
        until("Text bleibt") { open().any { it.title == "Film Morgen" } }
    }

    /** Die Größe aus den Einstellungen gilt sofort in Liste und Widgets. */
    @Test fun entrySize() {
        runBlocking {
            repo.save(Todo(title = "Geschenkidee notieren", dueAt = System.currentTimeMillis() + 3_600_000))
            repo.save(Care.blank(Area.HOUSE, LocalDate.now(), ZoneId.systemDefault()).copy(title = "Filter wechseln"))
        }
        val heights = mutableListOf<Int>()
        try {
            listOf("Sehr klein", "Klein", "Groß").forEachIndexed { i, name ->
                start(MainActivity::class.java)
                tap(By.desc("Einstellungen"))
                tap(By.text(name))
                until("gemerkt") { context.app.settings.size.value == listOf(EntrySize.TINY, EntrySize.SMALL, EntrySize.LARGE)[i] }
                device.pressBack()
                heights += find(By.desc("Geschenkidee notieren erledigen")).visibleBounds.height()
                shot("6${i + 1}-liste-$i")
                start(WidgetHostActivity::class.java)
                find(By.text("Geschenkidee notieren"))
                shot("6${i + 1}-widgets-$i")
            }
            assertTrue("$heights", heights[0] < heights[1] && heights[1] < heights[2])
        } finally {
            context.app.settings.setSize(EntrySize.SMALL)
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
            assertTrue(open().all { it.dueAt != null })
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

    /** Standard in den Einstellungen, eigene Wahl am Todo, und Android bekommt den passenden Kanal. */
    @Test fun vibrationPerTodo() {
        val manager = context.getSystemService(NotificationManager::class.java)
        try {
            start(SettingsActivity::class.java)
            scrollTo(By.text("Vibrieren"))
            tap(By.text("Vibrieren"))
            until("Standard an") { context.app.settings.vibrate.value }
            shot("55-vibrieren-standard")

            runBlocking { repo.save(Todo(title = "Tee abgießen", dueAt = System.currentTimeMillis() + 3_600_000)) }
            start(MainActivity::class.java)
            tap(By.text("Tee abgießen"))
            // Gleich auf dem ersten Reiter, unter „Eintippen“.
            tap(By.text("Vibrieren"))
            shot("56-vibrieren-todo")
            tap(By.text("Speichern"))
            until("eigene Wahl") { open().singleOrNull()?.vibrate == false }

            runBlocking {
                val still = open().single()
                repo.save(still.copy(dueAt = System.currentTimeMillis() + 3_000))
                repo.save(Todo(title = "Herd ausschalten", dueAt = System.currentTimeMillis() + 3_000))
            }
            // Zur Sammlung von Android gehört noch eine eigene Benachrichtigung.
            fun shown() = manager.activeNotifications.filter { n -> open().any { it.id.toInt() == n.id } }
            until("erinnert") { shown().size == 2 }
            shown().forEach { n ->
                val todo = open().single { it.id.toInt() == n.id }
                assertEquals(todo.title, todo.vibrate ?: true, manager.getNotificationChannel(n.notification.channelId).shouldVibrate())
            }
        } finally {
            context.app.settings.setVibrate(false)
        }
    }

    /** Zeit, Vorlauf und Vibration des letzten neuen Todos sind beim nächsten wieder ausgewählt, die Wiederholung nicht. */
    @Test fun lastChoiceIsSuggested() {
        start(MainActivity::class.java)
        tap(By.desc("Neues Todo"))
        find(By.clazz("android.widget.EditText")).text = "Paket abholen"
        tap(By.textStartsWith("15 Min."))
        // Der Wechsel des Reiters schließt die Tastatur, die sonst „Vibrieren“ verdeckt.
        tap(By.textStartsWith("Wiederholen"))
        tap(By.text("Täglich"))
        tap(By.textStartsWith("Erinnern"))
        tap(By.text("10 Min. vorher"))
        tap(By.text("Vibrieren"))
        tap(By.text("Speichern"))
        until("gespeichert") { open().size == 1 }

        tap(By.desc("Neues Todo"))
        find(By.clazz("android.widget.EditText")).text = "Brief einwerfen"
        shot("57-zuletzt-gewaehlt")
        tap(By.text("Speichern"))
        until("gespeichert") { open().size == 2 }
        val next = open().single { it.title == "Brief einwerfen" }
        assertTrue(next.dueAt!! - System.currentTimeMillis() in 13 * 60_000L..15 * 60_000L)
        assertEquals(true, next.vibrate)
        assertEquals(10, next.leadMinutes)
        assertEquals(RepeatRule(), next.repeat)

        // Dieselbe Vorauswahl über das Eingabefeld im Widget.
        start(WidgetHostActivity::class.java)
        tap(By.res(pkg, "add"))
        find(By.clazz("android.widget.EditText")).text = "Vom Widget"
        shot("58-zuletzt-gewaehlt-widget")
        tap(By.text("Speichern"))
        until("gespeichert") { open().size == 3 }
        val widget = open().single { it.title == "Vom Widget" }
        assertTrue(widget.dueAt!! - System.currentTimeMillis() in 13 * 60_000L..15 * 60_000L)
        assertEquals(true, widget.vibrate)
        assertEquals(10, widget.leadMinutes)
    }

    /** Tippt in den Dialog mit [title]; das Formular dahinter hat oft gleichnamige Knöpfe. */
    private fun tapInDialog(title: String, button: String) {
        var root = find(By.text(title))
        while (true) root = root.parent ?: break
        val target = root.findObject(By.text(button))
        assertNotNull("Nicht im Dialog: $button", target)
        target.click()
        assertTrue("Dialog bleibt offen: $title", device.wait(Until.gone(By.text(title)), 5_000))
    }

    @Test fun unsavedInputIsNotLostByAccident() {
        start(MainActivity::class.java)
        tap(By.desc("Neues Todo"))
        find(By.clazz("android.widget.EditText")).text = "Paket abholen"
        device.pressBack() // Tastatur schließen
        Thread.sleep(1_000)
        // Links neben die Eingabe tippen; darüber liegt fast nur die Statusleiste.
        device.click(10, device.displayHeight / 2)
        find(By.text("Änderungen verwerfen?"))
        shot("50-verwerfen")
        tapInDialog("Änderungen verwerfen?", "Weiter bearbeiten")
        find(By.text("Paket abholen"))

        // Der Reiter schließt die Tastatur, sonst ginge „Zurück“ an sie.
        tap(By.textStartsWith("Wiederholen"))
        Thread.sleep(1_000)
        device.pressBack()
        tapInDialog("Änderungen verwerfen?", "Verwerfen")
        find(By.desc("Neues Todo"))
        assertTrue(open().isEmpty())
    }

    @Test fun doneTodayKeepsChanges() {
        val zone = ZoneId.systemDefault()
        runBlocking { repo.save(Care.blank(Area.HOUSE, LocalDate.now(zone), zone).copy(title = "Filter wechseln")) }
        start(MainActivity::class.java)
        tap(By.text("Haus & Auto"))
        tap(By.text("Filter wechseln"))
        find(By.text("Wartung bearbeiten"))
        find(By.clazz("android.widget.EditText")).text = "Filter in der Küche wechseln"
        repeat(8) {
            if (!device.hasObject(By.text("Heute erledigt"))) {
                device.swipe(device.displayWidth / 2, device.displayHeight * 7 / 10, device.displayWidth / 2, device.displayHeight * 4 / 10, 30)
            }
        }
        shot("51-heute-erledigt")
        tap(By.text("Heute erledigt"))
        val history = { runBlocking { repo.dao.careHistoryFlow().first() } }
        until("erledigt") { history().size == 1 }
        assertEquals("Filter in der Küche wechseln", history().single().title)
        assertEquals("Filter in der Küche wechseln", open().single().title)
    }

    @Test fun deletingTemplateAsks() {
        runBlocking { repo.saveTemplate(Template(name = "Testvorlage", text = "x", inWidget = false)) }
        val exists = { runBlocking { repo.dao.templates().any { it.name == "Testvorlage" } } }
        start(MainActivity::class.java)
        tap(By.text("Vorlagen"))
        tap(By.desc("Testvorlage bearbeiten"))
        tap(By.text("Löschen"))
        find(By.text("Vorlage löschen?"))
        shot("52-vorlage-loeschen")
        tapInDialog("Vorlage löschen?", "Abbrechen")
        assertTrue(exists())
        tap(By.text("Löschen"))
        tapInDialog("Vorlage löschen?", "Löschen")
        until("gelöscht") { !exists() }
    }

    /** Lehnt die Frage von Android ab und kommt über den Hinweis in die Einstellungen. */
    @Test fun blockedNotificationsAreMentioned() {
        assumeTrue("Braucht den Durchgang ohne Benachrichtigungen", blocked)
        val hint = By.text("Benachrichtigungen sind aus, du wirst nicht erinnert.")
        runBlocking { repo.save(Todo(title = "Paket abholen")) }
        start(MainActivity::class.java)
        tap(By.res(Pattern.compile(".*:id/permission_deny.*")))
        find(By.text("Paket abholen"))
        // Ohne Todo mit Erinnerung fehlt nichts.
        assertTrue(!device.hasObject(hint))
        runBlocking { repo.save(Todo(title = "Tee abgießen", dueAt = System.currentTimeMillis() + 3_600_000)) }
        find(hint)
        shot("53-benachrichtigungen-aus")
        tap(By.text("Einschalten"))
        find(By.pkg("com.android.settings"))
        shot("54-einstellungen")

        allowNotifications()
        device.pressBack()
        find(By.text("Tee abgießen"))
        assertTrue(device.wait(Until.gone(hint), 5_000))
    }
}
