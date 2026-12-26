package io.github.mirkanyorulmaz.todo.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import io.github.mirkanyorulmaz.todo.R
import io.github.mirkanyorulmaz.todo.app
import io.github.mirkanyorulmaz.todo.data.Labels
import io.github.mirkanyorulmaz.todo.data.QuickTime
import io.github.mirkanyorulmaz.todo.data.RepeatRule
import io.github.mirkanyorulmaz.todo.data.RepeatUnit
import io.github.mirkanyorulmaz.todo.data.Schedule
import io.github.mirkanyorulmaz.todo.data.Template
import io.github.mirkanyorulmaz.todo.data.TemplateTiming
import io.github.mirkanyorulmaz.todo.data.Todo
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.launch

/**
 * Eingabefeld am unteren Rand, das sich über App oder Startbildschirm legt.
 * App und Widgets benutzen dieselbe Eingabe.
 */
class EditorActivity : ComponentActivity() {
    private val zone = ZoneId.systemDefault()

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

    /** Führt die Änderung aus und schließt erst danach, damit nichts verloren geht. */
    private fun closeAfter(message: String? = null, block: suspend () -> Unit) {
        lifecycleScope.launch {
            block()
            message?.let { Toast.makeText(applicationContext, it, Toast.LENGTH_SHORT).show() }
            finish()
        }
    }

    private fun choose(template: Template) {
        if (template.instant) {
            closeAfter("„${template.name}“ angelegt") { app.repo.use(template) }
        } else {
            startActivity(fromTemplate(this, template.id))
            finish()
        }
    }

    @Composable
    private fun Sheet(content: @Composable ColumnScope.() -> Unit) {
        Box(
            Modifier.fillMaxSize()
                .clickable(remember { MutableInteractionSource() }, indication = null) { finish() }
                .safeDrawingPadding(),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shadowElevation = 6.dp,
                modifier = Modifier.padding(8.dp).widthIn(max = 640.dp).fillMaxWidth()
                    .clickable(remember { MutableInteractionSource() }, indication = null) { },
            ) {
                Column(Modifier.padding(20.dp), content = content)
            }
        }
    }

    /** Scrollbarer Teil; die Knöpfe darunter bleiben auch über der Tastatur sichtbar. */
    @Composable
    private fun ColumnScope.Fields(content: @Composable ColumnScope.() -> Unit) = Column(
        Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        content = content,
    )

    @Composable
    private fun ColumnScope.TemplatePicker() {
        val templates by app.repo.dao.templatesFlow().collectAsStateWithLifecycle(emptyList())
        Text("Vorlage verwenden", style = MaterialTheme.typography.titleMedium)
        Fields {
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
            val quick = intent.getStringExtra(QUICK)?.let { QuickTime.valueOf(it) } ?: QuickTime.NONE
            value = (if (id != 0L) app.repo.dao.get(id) else null)
                ?: (if (templateId != 0L) app.repo.dao.template(templateId) else null)
                    ?.let { Schedule.fromTemplate(it, now, zone) }
                ?: Todo(title = "", dueAt = quick.resolve(now, zone))
        }
        initial?.let { TodoForm(it, intent.getStringExtra(QUICK)?.let(QuickTime::valueOf)) }
    }

    @Composable
    private fun ColumnScope.TodoForm(initial: Todo, initialQuick: QuickTime?) {
        val now = remember { System.currentTimeMillis() }
        var title by remember { mutableStateOf(TextFieldValue(initial.title, TextRange(initial.title.length))) }
        var todo by remember { mutableStateOf(initial) }
        var quick by remember { mutableStateOf(initialQuick ?: QuickTime.NONE.takeIf { initial.dueAt == null }) }
        var custom by remember { mutableStateOf<Int?>(null) }
        var details by remember { mutableStateOf(initial.id != 0L || initial.repeat.repeats) }
        var pickDate by remember { mutableStateOf(false) }
        var pickTime by remember { mutableStateOf(false) }
        var saving by remember { mutableStateOf(false) }
        val focus = remember { FocusRequester() }
        val focusManager = LocalFocusManager.current
        val templates by app.repo.dao.templatesFlow().collectAsStateWithLifecycle(emptyList())

        fun save() {
            if (title.text.isBlank() || saving) return
            saving = true
            closeAfter { app.repo.save(todo.copy(title = title.text.trim(), note = todo.note.trim())) }
        }

        /** [q] und [minutes] markieren, womit der Termin gewählt wurde. */
        fun setDue(at: Long?, q: QuickTime? = null, minutes: Int? = null) {
            quick = q
            custom = minutes
            todo = todo.copy(dueAt = at, repeat = if (at == null) RepeatRule() else todo.repeat)
        }

        val speech = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (spoken.isNullOrBlank()) {
                // Abgebrochen: einfach tippen.
                focus.requestFocus()
            } else {
                // An vorhandenen Text anhängen, z. B. an „Einkaufen: “ aus einer Vorlage.
                val text = if (title.text.isBlank()) spoken.replaceFirstChar { it.uppercase() } else "${title.text.trimEnd()} $spoken"
                title = TextFieldValue(text, TextRange(text.length))
            }
        }

        // Nutzt die Spracherkennung des Handys, die App selbst braucht keinen Mikrofonzugriff.
        fun dictate() {
            try {
                speech.launch(
                    Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        .putExtra(RecognizerIntent.EXTRA_PROMPT, "Was ist zu tun?"),
                )
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(applicationContext, "Auf diesem Handy ist keine Spracherkennung installiert", Toast.LENGTH_LONG).show()
                focus.requestFocus()
            }
        }

        var started by rememberSaveable { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            if (started) return@LaunchedEffect
            started = true
            if (intent.getBooleanExtra(VOICE, false)) dictate() else if (initial.id == 0L) focus.requestFocus()
        }

        Text(if (initial.id == 0L) "Neues Todo" else "Todo bearbeiten", style = MaterialTheme.typography.titleMedium)
        Fields {
            OutlinedTextField(
                value = title, onValueChange = { title = it },
                placeholder = { Text("Was ist zu tun?") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { save() }),
                trailingIcon = {
                    IconButton(onClick = ::dictate) { Icon(painterResource(R.drawable.ic_mic), "Todo einsprechen") }
                },
                maxLines = 4,
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )

            SectionLabel("Wann")
            ChipRow {
                QuickTime.entries.forEach { q ->
                    Choice(Labels.quick(q, now, zone), quick == q) {
                        setDue(q.resolve(System.currentTimeMillis(), zone), q)
                    }
                }
                DurationChoice(
                    title = "In welcher Zeit?", empty = "Eigene Dauer …",
                    label = { "In ${Labels.duration(it)}" }, value = custom,
                ) { setDue(Schedule.inMinutes(System.currentTimeMillis(), it), minutes = it) }
                if (!details) {
                    Choice("Wiederholen, erinnern …", false) {
                        // Tastatur weg, damit die Einstellungen Platz haben.
                        focusManager.clearFocus()
                        details = true
                        if (todo.dueAt == null) {
                            setDue(QuickTime.HOUR_1.resolve(System.currentTimeMillis(), zone), QuickTime.HOUR_1)
                        }
                    }
                }
            }
            val due = todo.dueAt
            ChipRow {
                OutlinedButton(onClick = { pickDate = true }) {
                    Text(if (due == null) "Datum wählen" else "Datum: ${Labels.day(due, now, zone)}")
                }
                OutlinedButton(onClick = { pickTime = true }) {
                    Text(if (due == null) "Uhrzeit wählen" else "Uhrzeit: ${Labels.time(due, zone)}")
                }
            }
            if (due != null && due < now) {
                Text(
                    "Dieser Termin liegt in der Vergangenheit.",
                    color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall,
                )
            }
            val shown = Instant.ofEpochMilli(due ?: now).atZone(zone)
            if (pickDate) DateDialog(shown.toLocalDate(), { pickDate = false }) {
                setDue(Schedule.withDate(due, it, System.currentTimeMillis(), zone))
                pickDate = false
            }
            if (pickTime) TimeDialog(shown.toLocalTime(), { pickTime = false }) {
                setDue(Schedule.withTime(due, it, System.currentTimeMillis(), zone))
                pickTime = false
            }

            if (details) {
                RepeatFields(todo.repeat, forTemplate = false, zone) { rule ->
                    // Eine Wiederholung braucht einen Starttermin.
                    if (todo.dueAt == null) {
                        setDue(QuickTime.HOUR_1.resolve(System.currentTimeMillis(), zone), QuickTime.HOUR_1)
                    }
                    todo = todo.copy(repeat = rule)
                }
                if (todo.dueAt != null && !todo.repeat.withinDay) {
                    LeadFields(todo.leadMinutes) { todo = todo.copy(leadMinutes = it) }
                }
                SectionLabel("Notiz")
                OutlinedTextField(
                    value = todo.note, onValueChange = { todo = todo.copy(note = it) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
            } else if (initial.title.isEmpty() && templates.isNotEmpty()) {
                SectionLabel("Oder aus Vorlage")
                ChipRow { templates.take(6).forEach { t -> Choice(t.name, false) { choose(t) } } }
            }
        }

        Buttons(
            canSave = title.text.isNotBlank() && !saving,
            onDelete = if (initial.id == 0L) null else ({ closeAfter("Gelöscht") { app.repo.delete(initial.id) } }),
            onSave = ::save,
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

        Text(if (t.id == 0L) "Neue Vorlage" else "Vorlage bearbeiten", style = MaterialTheme.typography.titleMedium)
        Fields {
            OutlinedTextField(
                value = t.name, onValueChange = { t = t.copy(name = it) }, singleLine = true,
                label = { Text("Name der Vorlage") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = t.text, onValueChange = { t = t.copy(text = it) },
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
                    RepeatFields(t.repeat, forTemplate = true, zone) { t = t.copy(repeat = it) }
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

        Buttons(
            canSave = t.name.isNotBlank() && !saving,
            onDelete = if (initial.id == 0L) null else ({ closeAfter("Vorlage gelöscht") { app.repo.deleteTemplate(initial.id) } }),
            onSave = {
                saving = true
                closeAfter { app.repo.saveTemplate(t.copy(name = t.name.trim(), text = t.text.ifBlank { t.name.trim() })) }
            },
        )
    }

    @Composable
    private fun Toggle(title: String, hint: String, checked: Boolean, onChange: (Boolean) -> Unit) {
        Row(
            Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title)
                Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked, onChange)
        }
    }

    @Composable
    private fun Buttons(canSave: Boolean, onDelete: (() -> Unit)?, onSave: () -> Unit) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onDelete != null) {
                TextButton(onClick = onDelete) { Text("Löschen", color = MaterialTheme.colorScheme.error) }
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = ::finish) { Text("Abbrechen") }
            Button(onClick = onSave, enabled = canSave) { Text("Speichern") }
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

        // Die Daten-URI macht die PendingIntents der Widgets unterscheidbar.
        private fun intent(context: Context, uri: String) =
            Intent(context, EditorActivity::class.java).setData("todo://$uri".toUri())

        fun new(context: Context, quick: QuickTime = QuickTime.NONE): Intent =
            intent(context, "new/${quick.name}").putExtra(QUICK, quick.name)

        /** Öffnet die Eingabe und hört sofort zu. */
        fun speak(context: Context): Intent = intent(context, "speak").putExtra(VOICE, true)

        fun edit(context: Context, id: Long): Intent = intent(context, "edit/$id").putExtra(ID, id)

        fun fromTemplate(context: Context, id: Long): Intent = intent(context, "from/$id").putExtra(TEMPLATE_ID, id)

        fun pickTemplate(context: Context): Intent = intent(context, "pick").putExtra(MODE, MODE_PICK)

        fun editTemplate(context: Context, id: Long = 0): Intent =
            intent(context, "template/$id").putExtra(MODE, MODE_TEMPLATE).putExtra(ID, id)
    }
}
