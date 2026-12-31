package io.github.mirkanyorulmaz.todo.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.mirkanyorulmaz.todo.R
import io.github.mirkanyorulmaz.todo.data.Labels
import io.github.mirkanyorulmaz.todo.data.Limits
import io.github.mirkanyorulmaz.todo.data.QuickTime
import io.github.mirkanyorulmaz.todo.data.RepeatRule
import io.github.mirkanyorulmaz.todo.data.RepeatUnit
import io.github.mirkanyorulmaz.todo.data.Schedule
import io.github.mirkanyorulmaz.todo.data.Template
import io.github.mirkanyorulmaz.todo.data.Todo
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

private enum class FormTab(val title: String, val icon: ImageVector) {
    WHEN("Wann", Icons.Default.DateRange),
    REPEAT("Wiederholen", Icons.Default.Refresh),
    REMIND("Erinnern", Icons.Default.Notifications),
    NOTE("Notiz", Icons.AutoMirrored.Filled.List),
}

/** Eingabe eines Todos: oben der Text, darunter Reiter, die ihren gewählten Wert gleich mit anzeigen. */
@Composable
fun ColumnScope.TodoForm(
    initial: Todo,
    initialQuick: QuickTime?,
    initialMinutes: Int?,
    /** false = der Tag ist nur ein Vorschlag, am Uhrzeitrad gilt dann der nächste passende. */
    dayChosen: Boolean,
    dictateFirst: Boolean,
    templates: List<Template>,
    zone: ZoneId,
    onTemplate: (Template) -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
    /** Dazu, womit der Termin gewählt wurde: Schnellzeit oder Minuten ab jetzt. */
    onSave: (Todo, QuickTime?, Int?) -> Unit,
    onUnsaved: (Boolean) -> Unit,
) {
    val now = remember { System.currentTimeMillis() }
    var title by remember { mutableStateOf(TextFieldValue(initial.title, TextRange(initial.title.length))) }
    var todo by remember { mutableStateOf(initial) }
    var quick by remember { mutableStateOf(initialQuick ?: QuickTime.NONE.takeIf { initial.dueAt == null }) }
    var custom by remember { mutableStateOf(initialMinutes) }
    var dayOpen by remember { mutableStateOf(initial.dueAt == null || !dayChosen) }
    var tab by remember { mutableStateOf(FormTab.WHEN) }
    var saving by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val dictate = rememberDictation(onNothing = { focus.requestFocus() }) { spoken ->
        // An vorhandenen Text anhängen, z. B. an „Einkaufen: “ aus einer Vorlage.
        val text = if (title.text.isBlank()) spoken.replaceFirstChar { it.uppercase() } else "${title.text.trimEnd()} $spoken"
        title = TextFieldValue(text, TextRange(text.length))
    }

    // Ein neues Todo ohne Text und Notiz ist noch nichts, was verloren gehen könnte.
    val empty = initial.id == 0L && title.text.isBlank() && todo.note.isBlank()
    SideEffect { onUnsaved(!empty && (title.text != initial.title || todo != initial)) }

    fun save() {
        if (title.text.isBlank() || saving) return
        saving = true
        onSave(todo.copy(title = title.text.trim(), note = todo.note.trim()), quick, custom)
    }

    /** [q] und [minutes] merken, womit der Termin gewählt wurde. */
    fun setDue(at: Long?, q: QuickTime? = null, minutes: Int? = null) {
        quick = q
        custom = minutes
        dayOpen = at == null
        todo = todo.copy(dueAt = at, repeat = if (at == null) RepeatRule() else todo.repeat)
    }

    /** Ohne gewählten Tag gilt immer der nächste, an dem die Uhrzeit noch kommt, auch nach mehrmaligem Drehen. */
    fun setTime(time: LocalTime) {
        val open = dayOpen
        setDue(Schedule.withTime(if (open) null else todo.dueAt, time, System.currentTimeMillis(), zone))
        dayOpen = open
    }

    var started by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (started) return@LaunchedEffect
        started = true
        if (dictateFirst) dictate() else if (initial.id == 0L) focus.requestFocus()
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onCancel) { Icon(Icons.Default.Close, "Abbrechen") }
        Text(
            if (initial.id == 0L) "Neues Todo" else "Todo bearbeiten", style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f).padding(start = 4.dp),
        )
        if (initial.id != 0L) {
            IconButton(onClick = { confirmDelete = true }) {
                Icon(Icons.Default.Delete, "Löschen", tint = MaterialTheme.colorScheme.error)
            }
        }
        // Oben, damit ihn die Tastatur nie verdeckt.
        Button(onClick = ::save, enabled = title.text.isNotBlank() && !saving) { Text("Speichern") }
    }
    TitleField(title, { title = it.copy(text = it.text.take(Limits.TITLE)) }, Modifier.focusRequester(focus), onDone = ::save, onDictate = dictate)

    val due = todo.dueAt
    val canRemind = due != null
    val shown = if (tab == FormTab.REMIND && !canRemind) FormTab.WHEN else tab
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        FormTab.entries.forEach { t ->
            val value = when (t) {
                FormTab.WHEN -> due?.let { Labels.due(it, now, zone) } ?: "Ohne Zeit"
                FormTab.REPEAT -> Labels.repeat(todo.repeat).ifEmpty { "Einmalig" }
                FormTab.REMIND -> when {
                    !canRemind -> "–"
                    // Mehrmals am Tag wird immer zum Termin selbst erinnert.
                    todo.repeat.withinDay && todo.leadMinutes != null -> Labels.lead(0)
                    else -> Labels.lead(todo.leadMinutes)
                }
                FormTab.NOTE -> todo.note.ifBlank { "Keine" }
            }
            TabButton(t, value, shown == t, enabled = t != FormTab.REMIND || canRemind,
                // Datum mit Uhrzeit ist der längste Wert.
                Modifier.weight(if (t == FormTab.WHEN) 1.2f else 1f),
            ) {
                // Tastatur weg, damit die Einstellungen Platz haben.
                focusManager.clearFocus()
                tab = t
            }
        }
    }

    // Feste Höhe, damit die Eingabe beim Wechseln der Reiter nicht springt.
    key(shown) {
        Column(
            Modifier.weight(1f, fill = false).height(LocalDimens.current.formHeight).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            when (shown) {
                FormTab.WHEN -> {
                    if (initial.id == 0L && initial.title.isEmpty() && title.text.isEmpty() && templates.isNotEmpty()) {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            templates.take(6).forEach { t -> Choice(t.name, false) { onTemplate(t) } }
                        }
                    }
                    WhenFields(due, quick, custom, now, zone, ::setTime, ::setDue) {
                        // Ohne Erinnerung gibt es nichts, was vibrieren könnte.
                        VibrateSwitch(todo.vibrate, enabled = canRemind && todo.leadMinutes != null) { todo = todo.copy(vibrate = it) }
                    }
                }
                FormTab.REPEAT -> RepeatTab(todo.repeat, due, now, zone) { rule ->
                    // Eine Wiederholung braucht einen Starttermin.
                    if (todo.dueAt == null) {
                        setDue(QuickTime.HOUR_1.resolve(System.currentTimeMillis(), zone), QuickTime.HOUR_1)
                    }
                    todo = todo.copy(repeat = rule)
                }
                FormTab.REMIND -> {
                    RemindTab(todo.leadMinutes, todo.repeat.withinDay) { todo = todo.copy(leadMinutes = it) }
                    if (todo.leadMinutes != null) VibrateToggle(todo.vibrate) { todo = todo.copy(vibrate = it) }
                }
                FormTab.NOTE -> OutlinedTextField(
                    value = todo.note, onValueChange = { todo = todo.copy(note = it.take(Limits.NOTE)) },
                    label = { Text("Notiz") }, minLines = 4,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Todo löschen?", style = MaterialTheme.typography.titleMedium) },
            text = { Text(initial.title) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete()
                }) { Text("Löschen", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Abbrechen") } },
        )
    }
}

/** Nutzt die Spracherkennung des Handys, die App selbst braucht keinen Mikrofonzugriff. */
@Composable
private fun rememberDictation(onNothing: () -> Unit, onText: (String) -> Unit): () -> Unit {
    val context = LocalContext.current
    val speech = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        // Abgebrochen: einfach tippen.
        if (spoken.isNullOrBlank()) onNothing() else onText(spoken)
    }
    return {
        try {
            speech.launch(
                Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_PROMPT, "Was ist zu tun?"),
            )
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context.applicationContext, "Auf diesem Handy ist keine Spracherkennung installiert", Toast.LENGTH_LONG).show()
            onNothing()
        }
    }
}

@Composable
private fun TitleField(
    value: TextFieldValue, onChange: (TextFieldValue) -> Unit, modifier: Modifier, onDone: () -> Unit, onDictate: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.titleLarge
    Row(
        Modifier.padding(vertical = 4.dp).background(colors.surfaceContainerLow, RoundedCornerShape(16.dp)).padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicTextField(
            value = value, onValueChange = onChange,
            textStyle = style.copy(color = colors.onSurface), cursorBrush = SolidColor(colors.primary),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onDone() }),
            maxLines = 4,
            decorationBox = { field ->
                Box(Modifier.heightIn(min = LocalDimens.current.button).padding(start = 8.dp, end = 8.dp), contentAlignment = Alignment.CenterStart) {
                    if (value.text.isEmpty()) Text("Was ist zu tun?", style = style, color = colors.onSurfaceVariant)
                    field()
                }
            },
            modifier = modifier.weight(1f),
        )
        FilledTonalIconButton(onClick = onDictate, Modifier.size(LocalDimens.current.button)) {
            Icon(painterResource(R.drawable.ic_mic), "Todo einsprechen", Modifier.size(LocalDimens.current.icon))
        }
    }
}

@Composable
private fun TabButton(
    tab: FormTab, value: String, selected: Boolean, enabled: Boolean, modifier: Modifier, onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        selected = selected, onClick = onClick, enabled = enabled, shape = RoundedCornerShape(16.dp),
        color = if (selected) colors.secondaryContainer else Color.Transparent,
        contentColor = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant,
        modifier = modifier.alpha(if (enabled) 1f else 0.38f),
    ) {
        Column(Modifier.padding(horizontal = 2.dp, vertical = LocalDimens.current.gap), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(tab.icon, null, Modifier.size(LocalDimens.current.icon))
            // Vier Reiter nebeneinander, deshalb wächst die Schrift hier nicht mit.
            val style = MaterialTheme.typography.labelSmall
            Text(tab.title, style = style, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(value, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Auswahlkarte mit zweiter Zeile, z. B. „Morgen“ und darunter „09:00“. */
@Composable
private fun QuickTile(title: String, hint: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        selected = selected, onClick = onClick, shape = RoundedCornerShape(14.dp),
        color = if (selected) colors.primary else colors.surfaceContainerLow,
        contentColor = if (selected) colors.onPrimary else colors.onSurface,
    ) {
        Column(
            Modifier.heightIn(min = LocalDimens.current.button).padding(horizontal = 14.dp, vertical = 3.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            Text(title, style = MaterialTheme.typography.labelLarge)
            Text(hint, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun WhenFields(
    due: Long?, quick: QuickTime?, custom: Int?, now: Long, zone: ZoneId,
    setTime: (LocalTime) -> Unit,
    setDue: (at: Long?, q: QuickTime?, minutes: Int?) -> Unit,
    besideTime: @Composable () -> Unit,
) {
    var typeTime by remember { mutableStateOf(false) }
    val at = Instant.ofEpochMilli(due ?: now).atZone(zone)
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()

    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        QuickTime.entries.forEach { q ->
            val (title, hint) = Labels.quickTile(q, now, zone)
            // Ein gespeicherter Termin wie „Morgen, 09:00“ bleibt als solcher erkennbar.
            val same = quick == null && custom == null && q.fixed && q.resolve(now, zone) == due
            QuickTile(title, hint, quick == q || same) { setDue(q.resolve(System.currentTimeMillis(), zone), q, null) }
        }
    }
    DayPicker(due?.let { at.toLocalDate() }, today) {
        setDue(Schedule.withDate(due, it, System.currentTimeMillis(), zone), null, null)
    }
    Box(Modifier.fillMaxWidth()) {
        TimeWheels(at.toLocalTime(), Modifier.align(Alignment.Center).alpha(if (due == null) 0.5f else 1f), setTime)
        Column(Modifier.align(Alignment.CenterEnd), horizontalAlignment = Alignment.CenterHorizontally) {
            TextButton(onClick = { typeTime = true }) { Text("Eintippen") }
            besideTime()
        }
    }
    if (due != null && due < now) {
        Text(
            "Dieser Termin liegt in der Vergangenheit.",
            color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall,
        )
    }
    SectionLabel("Oder ab jetzt in …")
    DurationFields(custom) { setDue(Schedule.inMinutes(System.currentTimeMillis(), it), null, it) }

    if (typeTime) TimeDialog(at.toLocalTime(), { typeTime = false }, startTyping = true) {
        setTime(it)
        typeTime = false
    }
}

private val unitNames = listOf(
    RepeatUnit.NONE to "Nie",
    RepeatUnit.DAYS to "Täglich",
    RepeatUnit.WEEKS to "Wöchentlich",
    RepeatUnit.MONTHS to "Monatlich",
    RepeatUnit.YEARS to "Jährlich",
    RepeatUnit.HOURS to "Stündlich",
    RepeatUnit.MINUTES to "Minütlich",
)

@Composable
private fun RepeatTab(rule: RepeatRule, due: Long?, now: Long, zone: ZoneId, onChange: (RepeatRule) -> Unit) {
    ChipRow {
        unitNames.forEach { (unit, name) ->
            Choice(name, rule.unit == unit) { if (unit != rule.unit) onChange(rule.switchedTo(unit)) }
        }
    }
    if (!rule.repeats || due == null) return

    Stepper(rule.interval, 1..999, Labels.unit(rule), prefix = "Alle") { onChange(rule.copy(interval = it)) }
    val start = Instant.ofEpochMilli(due).atZone(zone).toLocalDate()
    if (rule.unit == RepeatUnit.WEEKS) {
        // Ohne Auswahl gilt der Wochentag des Termins, deshalb ist er hier schon markiert.
        val mask = rule.weekdays.takeIf { it != 0 } ?: Schedule.bit(start.dayOfWeek)
        WeekdayRow(mask) { onChange(rule.copy(weekdays = it)) }
    }
    val next = remember(rule, due, zone) { Labels.next(due, rule, zone) }
    Text(
        next ?: "Das Ende liegt vor dem ersten Termin.", style = MaterialTheme.typography.bodyMedium,
        color = if (next == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
    )

    SectionLabel("Endet")
    val until = rule.until?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
    ChipRow {
        Choice("Nie", rule.until == null && rule.count == null) { onChange(rule.copy(until = null, count = null)) }
        Choice(until?.let { "Am ${Labels.date(rule.until, zone)}" } ?: "An Datum", until != null) {
            if (until == null) onChange(rule.copy(until = Schedule.endOf(start.plusMonths(1), zone), count = null))
        }
        Choice("Nach Anzahl", rule.count != null) { onChange(rule.copy(until = null, count = rule.count ?: 5)) }
    }
    rule.count?.let { n ->
        Stepper(n, 1..999, if (n == 1) "Termin" else "Terminen", prefix = "Nach") { onChange(rule.copy(count = it)) }
    }
    if (until != null) {
        DayPicker(until, Instant.ofEpochMilli(now).atZone(zone).toLocalDate()) {
            onChange(rule.copy(until = Schedule.endOf(it, zone), count = null))
        }
    }
}

private fun RepeatRule.switchedTo(unit: RepeatUnit) =
    // Jede Minute will kaum jemand, deshalb ein ruhigerer Startwert.
    if (unit == RepeatUnit.NONE) RepeatRule() else RepeatRule(unit, if (unit == RepeatUnit.MINUTES) 30 else 1, until = until, count = count)

@Composable
private fun RemindTab(lead: Int?, withinDay: Boolean, onChange: (Int?) -> Unit) {
    if (withinDay) {
        // Ein Vorlauf wäre hier oft länger als der Abstand der Termine.
        ChipRow {
            Choice(Labels.lead(null), lead == null) { onChange(null) }
            Choice(Labels.lead(0), lead != null) { onChange(0) }
        }
        return
    }
    val presets = listOf(null, 0, 10, 30, 60, 1440)
    var own by remember { mutableStateOf(lead !in presets) }
    ChipRow {
        presets.forEach { m ->
            Choice(Labels.lead(m), !own && lead == m) {
                own = false
                onChange(m)
            }
        }
        Choice("Eigener Vorlauf", own) { own = true }
    }
    if (own) {
        DurationFields(lead) { onChange(it) }
        Text(
            if (lead == null) "Keine Erinnerung" else "Erinnerung: ${Labels.lead(lead)}",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
