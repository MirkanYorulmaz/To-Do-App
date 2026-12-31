package io.github.mirkanyorulmaz.todo.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import io.github.mirkanyorulmaz.todo.app
import io.github.mirkanyorulmaz.todo.data.Area
import io.github.mirkanyorulmaz.todo.data.Care
import io.github.mirkanyorulmaz.todo.data.Labels
import io.github.mirkanyorulmaz.todo.data.LastChoice
import io.github.mirkanyorulmaz.todo.data.Limits
import io.github.mirkanyorulmaz.todo.data.QuickTime
import io.github.mirkanyorulmaz.todo.data.RepeatRule
import io.github.mirkanyorulmaz.todo.data.RepeatUnit
import io.github.mirkanyorulmaz.todo.data.Schedule
import io.github.mirkanyorulmaz.todo.data.Template
import io.github.mirkanyorulmaz.todo.data.TemplateTiming
import io.github.mirkanyorulmaz.todo.data.Todo
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.launch

/**
 * Eingabefeld am unteren Rand, das sich über App oder Startbildschirm legt.
 * App und Widgets benutzen dieselbe Eingabe.
 */
class EditorActivity : ComponentActivity() {
    private val zone = ZoneId.systemDefault()

    /** Die Eingabe enthält etwas, das noch nicht gespeichert ist. */
    private var unsaved by mutableStateOf(false)
    private var askDiscard by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AppTheme {
                Sheet {
                    when (intent.getStringExtra(MODE)) {
                        MODE_PICK -> TemplatePicker()
                        MODE_TEMPLATE -> EditTemplate()
                        else -> EditTodo()
                    }
                }
            }
        }
    }

    /** Ein neues, leeres Todo, also weder ein vorhandenes noch eines aus einer Vorlage. */
    private val blank get() = intent.getLongExtra(ID, 0) == 0L && intent.getLongExtra(TEMPLATE_ID, 0) == 0L

    /** Der Termin ist ein Vorschlag und kein fester Tag aus dem Kalender. */
    private val suggestsTime get() = blank && !intent.hasExtra(DAY)

    /** Wie beim letzten neuen Todo, außer der Knopf im Widget gibt die Zeit vor. */
    private val suggested by lazy {
        val last = app.settings.last
        intent.getStringExtra(QUICK)?.let { last.copy(quick = QuickTime.valueOf(it), minutes = null, time = null) } ?: last
    }

    /** Führt die Änderung aus und schließt erst danach, damit nichts verloren geht. */
    private fun closeAfter(message: String? = null, block: suspend () -> Unit) {
        lifecycleScope.launch {
            block()
            message?.let { Toast.makeText(applicationContext, it, Toast.LENGTH_SHORT).show() }
            finish()
        }
    }

    /** Für Zurück und Tipps daneben, die leicht aus Versehen passieren; „Abbrechen“ schließt ohne Rückfrage. */
    private fun leave() {
        if (unsaved) askDiscard = true else finish()
    }

    private fun choose(template: Template) {
        if (template.instant) {
            closeAfter("„${template.name}“ angelegt") { app.repo.use(template) }
        } else {
            startActivity(fromTemplate(this, template.id))
            finish()
        }
    }

    private suspend fun save(todo: Todo, initial: Todo) {
        if (!app.repo.save(todo, initial)) Toast.makeText(applicationContext, "Der Eintrag wurde inzwischen gelöscht", Toast.LENGTH_LONG).show()
    }

    @Composable
    private fun Sheet(content: @Composable ColumnScope.() -> Unit) {
        BackHandler(unsaved) { leave() }
        if (askDiscard) {
            AlertDialog(
                onDismissRequest = { askDiscard = false },
                title = { Text("Änderungen verwerfen?") },
                text = { Text("Deine Eingabe ist noch nicht gespeichert.") },
                confirmButton = { TextButton(onClick = ::finish) { Text("Verwerfen", color = MaterialTheme.colorScheme.error) } },
                dismissButton = { TextButton(onClick = { askDiscard = false }) { Text("Weiter bearbeiten") } },
            )
        }
        Box(
            Modifier.fillMaxSize()
                .clickable(remember { MutableInteractionSource() }, indication = null) { leave() }
                .safeDrawingPadding(),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 6.dp,
                modifier = Modifier.padding(8.dp).widthIn(max = 640.dp).fillMaxWidth()
                    .clickable(remember { MutableInteractionSource() }, indication = null) { },
            ) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), content = content)
            }
        }
    }

    @Composable
    private fun ColumnScope.TemplatePicker() {
        val templates by app.repo.dao.templatesFlow().collectAsStateWithLifecycle(emptyList())
        Text("Vorlage verwenden", style = MaterialTheme.typography.titleMedium)
        FormFields {
            templates.forEach { t ->
                Column(Modifier.fillMaxWidth().clickable { choose(t) }.padding(vertical = 10.dp)) {
                    Text(t.name)
                    Text(
                        Labels.template(t), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (templates.isEmpty()) Text("Noch keine Vorlagen. Lege sie in der App unter „Vorlagen“ an.")
        }
        TextButton(onClick = ::finish, modifier = Modifier.align(Alignment.End)) { Text("Abbrechen") }
    }

    @Composable
    private fun ColumnScope.EditTodo() {
        val initial by produceState<Todo?>(null) {
            val now = System.currentTimeMillis()
            val id = intent.getLongExtra(ID, 0)
            val templateId = intent.getLongExtra(TEMPLATE_ID, 0)
            val day = intent.getLongExtra(DAY, NO_DAY).takeIf { it != NO_DAY }?.let(LocalDate::ofEpochDay)
            value = (if (id != 0L) app.repo.dao.get(id) else null)
                ?: (if (templateId != 0L) app.repo.dao.template(templateId) else null)
                    ?.let { Schedule.fromTemplate(it, now, zone) }
                ?: intent.getStringExtra(CARE)?.let { Care.blank(Area.valueOf(it), LocalDate.now(zone), zone) }
                ?: suggested.let {
                    val due = if (day != null) Schedule.withDate(null, day, now, zone) else it.due(now, zone)
                    Todo(title = "", dueAt = due, leadMinutes = it.leadMinutes, vibrate = it.vibrate)
                }
        }
        initial?.let {
            if (it.area == Area.NONE) NormalTodo(it) else EditCare(it)
        }
    }

    @Composable
    private fun ColumnScope.NormalTodo(initial: Todo) {
        val templates by app.repo.dao.templatesFlow().collectAsStateWithLifecycle(emptyList())
        TodoForm(
            initial, suggested.quick.takeIf { suggestsTime }, suggested.minutes.takeIf { suggestsTime }, dayChosen = !suggestsTime,
            intent.getBooleanExtra(VOICE, false), templates, zone,
            onTemplate = ::choose, onCancel = ::finish, onUnsaved = { unsaved = it },
            onDelete = { closeAfter("Gelöscht") { app.repo.delete(initial.id) } },
            onSave = { todo, quick, minutes, fromText ->
                if (blank) remember(todo, quick, minutes, fromText)
                closeAfter { save(todo, initial) }
            },
        )
    }

    /** Für das nächste neue Todo. Wiederholung und Notiz gehören nur zu diesem einen. */
    private fun remember(todo: Todo, quick: QuickTime?, minutes: Int?, fromText: Boolean) {
        val time = todo.dueAt?.let { Instant.ofEpochMilli(it).atZone(zone).run { hour * 60 + minute } }
        val chosen = LastChoice(quick, minutes, time.takeIf { quick == null && minutes == null }, todo.leadMinutes, todo.vibrate)
        // Vom Kalender vorgegeben oder im Text genannt: Das sagt nichts über die gewohnte Zeit.
        app.settings.last =
            if (suggestsTime && !fromText) chosen else app.settings.last.copy(leadMinutes = todo.leadMinutes, vibrate = todo.vibrate)
    }

    @Composable
    private fun ColumnScope.EditCare(initial: Todo) {
        val history by remember { app.repo.dao.careHistoryFlow() }.collectAsStateWithLifecycle(emptyList())
        CareForm(
            initial, history.filter { it.seriesId == initial.id && initial.id != 0L }, zone,
            onCancel = ::finish,
            onDelete = { closeAfter("Gelöscht") { app.repo.delete(initial.id) } },
            onUnsaved = { unsaved = it },
            onDone = { edited ->
                closeAfter("Erledigt") {
                    // Inzwischen schon abgehakt, z. B. über die Benachrichtigung? Dann nicht noch einmal.
                    val current = app.repo.dao.get(initial.id) ?: return@closeAfter
                    val pending = current.dueAt == initial.dueAt
                    if (edited != initial) app.repo.save(if (pending) edited else edited.copy(dueAt = current.dueAt))
                    if (pending) app.repo.complete(initial.id, app.repo.dao.get(initial.id)?.dueAt)
                }
            },
            uses = remember { app.settings.ideaUses() },
            onSave = {
                closeAfter {
                    save(it, initial)
                    // Nur Eingetragenes zählt, nicht jedes Antippen beim Stöbern.
                    if (it.id == 0L) Care.ideaOf(it)?.let(app.settings::countIdea)
                }
            },
        )
    }

    @Composable
    private fun ColumnScope.EditTemplate() {
        val initial by produceState<Template?>(null) {
            val id = intent.getLongExtra(ID, 0)
            value = (if (id != 0L) app.repo.dao.template(id) else null) ?: Template(name = "", text = "")
        }
        initial?.let { TemplateForm(it) }
    }

    @Composable
    private fun ColumnScope.TemplateForm(initial: Template) {
        var t by remember { mutableStateOf(initial) }
        var pickTime by remember { mutableStateOf(false) }
        var saving by remember { mutableStateOf(false) }
        var confirmDelete by remember { mutableStateOf(false) }
        SideEffect { unsaved = t != initial }

        Text(if (t.id == 0L) "Neue Vorlage" else "Vorlage bearbeiten", style = MaterialTheme.typography.titleMedium)
        FormFields {
            OutlinedTextField(
                value = t.name, onValueChange = { t = t.copy(name = it.take(Limits.TITLE)) }, singleLine = true,
                label = { Text("Name der Vorlage") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = t.text, onValueChange = { t = t.copy(text = it.take(Limits.TITLE)) },
                label = { Text("Text des Todos") }, placeholder = { Text(t.name) },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )

            SectionLabel("Wann")
            ChipRow {
                Choice("Ohne Zeit (Notiz)", t.timing == TemplateTiming.NONE) {
                    t = t.copy(timing = TemplateTiming.NONE, repeat = RepeatRule())
                }
                Choice("Ab jetzt in …", t.timing == TemplateTiming.IN_MINUTES) {
                    if (t.timing != TemplateTiming.IN_MINUTES) {
                        t = t.copy(timing = TemplateTiming.IN_MINUTES, minutes = 60, repeat = RepeatRule())
                    }
                }
                Choice("Feste Uhrzeit", t.timing == TemplateTiming.AT_TIME) {
                    if (t.timing != TemplateTiming.AT_TIME) t = t.copy(timing = TemplateTiming.AT_TIME, minutes = 9 * 60)
                }
            }
            when (t.timing) {
                TemplateTiming.NONE -> Unit
                TemplateTiming.IN_MINUTES -> ChipRow {
                    val presets = listOf(5, 15, 30, 60, 120, 240, 1440)
                    presets.forEach { m ->
                        Choice(Labels.duration(m), t.minutes == m) { t = t.copy(minutes = m) }
                    }
                    DurationChoice(
                        title = "In welcher Zeit?", empty = "Eigene Dauer …", label = { Labels.duration(it) },
                        value = t.minutes.takeIf { it !in presets },
                    ) { t = t.copy(minutes = it) }
                }
                TemplateTiming.AT_TIME -> {
                    OutlinedButton(onClick = { pickTime = true }) { Text("${Labels.time(t.minutes)} Uhr") }
                    RepeatFields(t.repeat) { t = t.copy(repeat = it) }
                    if (t.repeat.unit == RepeatUnit.MONTHS) {
                        Stepper(t.dayOfMonth, 1..31, "am ${t.dayOfMonth}. des Monats") { t = t.copy(dayOfMonth = it) }
                    }
                }
            }
            if (t.timing != TemplateTiming.NONE && !t.repeat.withinDay) {
                LeadFields(t.leadMinutes) { t = t.copy(leadMinutes = it) }
            }

            Toggle("Beim Antippen sofort anlegen", "Aus: Text vorher ergänzen", t.instant) { t = t.copy(instant = it) }
            Toggle("Im Widget anzeigen", "Die ersten drei erscheinen im großen Widget", t.inWidget) { t = t.copy(inWidget = it) }

            if (pickTime) TimeDialog(LocalTime.of(t.minutes / 60, t.minutes % 60), { pickTime = false }) {
                t = t.copy(minutes = it.hour * 60 + it.minute)
                pickTime = false
            }
        }

        FormButtons(
            onCancel = ::finish,
            canSave = t.name.isNotBlank() && !saving,
            onDelete = if (initial.id == 0L) null else ({ confirmDelete = true }),
            onSave = {
                saving = true
                closeAfter { app.repo.saveTemplate(t.copy(name = t.name.trim(), text = t.text.ifBlank { t.name.trim() })) }
            },
        )
        if (confirmDelete) {
            AlertDialog(
                onDismissRequest = { confirmDelete = false },
                title = { Text("Vorlage löschen?") },
                text = { Text("„${initial.name}“ wird entfernt. Daraus angelegte Todos bleiben erhalten.") },
                confirmButton = {
                    TextButton(onClick = {
                        confirmDelete = false
                        closeAfter("Vorlage gelöscht") { app.repo.deleteTemplate(initial.id) }
                    }) { Text("Löschen", color = MaterialTheme.colorScheme.error) }
                },
                dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Abbrechen") } },
            )
        }
    }

    companion object {
        private const val MODE = "mode"
        private const val MODE_PICK = "pick"
        private const val MODE_TEMPLATE = "template"
        private const val ID = "id"
        private const val TEMPLATE_ID = "template_id"
        private const val QUICK = "quick"
        private const val VOICE = "voice"
        private const val CARE = "care"
        private const val DAY = "day"
        private const val NO_DAY = Long.MIN_VALUE

        // Die Daten-URI macht die PendingIntents der Widgets unterscheidbar.
        private fun intent(context: Context, uri: String) =
            Intent(context, EditorActivity::class.java).setData("todo://$uri".toUri())

        /** Ohne [quick] gilt die Zeitwahl des letzten neuen Todos, beim ersten Mal eine Stunde ab jetzt. */
        fun new(context: Context, quick: QuickTime? = null): Intent =
            intent(context, "new/${quick?.name.orEmpty()}").apply { quick?.let { putExtra(QUICK, it.name) } }

        /** Neues Todo an einem Kalendertag. */
        fun on(context: Context, day: LocalDate, speak: Boolean = false): Intent =
            intent(context, "day/$day").putExtra(DAY, day.toEpochDay()).putExtra(VOICE, speak)

        fun newCare(context: Context, area: Area): Intent = intent(context, "care/${area.name}").putExtra(CARE, area.name)

        /** Öffnet die Eingabe und hört sofort zu. */
        fun speak(context: Context): Intent = intent(context, "speak").putExtra(VOICE, true)

        fun edit(context: Context, id: Long): Intent = intent(context, "edit/$id").putExtra(ID, id)

        fun fromTemplate(context: Context, id: Long): Intent = intent(context, "from/$id").putExtra(TEMPLATE_ID, id)

        fun pickTemplate(context: Context): Intent = intent(context, "pick").putExtra(MODE, MODE_PICK)

        fun editTemplate(context: Context, id: Long = 0): Intent =
            intent(context, "template/$id").putExtra(MODE, MODE_TEMPLATE).putExtra(ID, id)
    }
}
