@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)

package io.github.mirkanyorulmaz.todo.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.mirkanyorulmaz.todo.app
import io.github.mirkanyorulmaz.todo.data.Labels
import io.github.mirkanyorulmaz.todo.data.RepeatRule
import io.github.mirkanyorulmaz.todo.data.RepeatUnit
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

@Composable
fun SectionLabel(text: String) = Text(
    text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.padding(top = 12.dp),
)

@Composable
fun ChipRow(content: @Composable () -> Unit) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }

@Composable
fun Choice(label: String, selected: Boolean, onClick: () -> Unit) =
    FilterChip(
        selected = selected, onClick = onClick, label = { Text(label) },
        colors = FilterChipDefaults.filterChipColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true, selected = selected, borderColor = MaterialTheme.colorScheme.outlineVariant,
            selectedBorderColor = MaterialTheme.colorScheme.primary, selectedBorderWidth = 1.5.dp,
        ),
    )

/** Scrollbarer Teil eines Formulars; die Knöpfe darunter bleiben auch über der Tastatur sichtbar. */
@Composable
fun ColumnScope.FormFields(content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(4.dp),
    content = content,
)

@Composable
fun FormButtons(canSave: Boolean, onDelete: (() -> Unit)?, onCancel: () -> Unit, onSave: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onDelete != null) {
            TextButton(onClick = onDelete) { Text("Löschen", color = MaterialTheme.colorScheme.error) }
        }
        Spacer(Modifier.weight(1f))
        TextButton(onClick = onCancel) { Text("Abbrechen") }
        Button(onClick = onSave, enabled = canSave) { Text("Speichern") }
    }
}

@Composable
fun Toggle(title: String, hint: String, checked: Boolean, onChange: (Boolean) -> Unit) {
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

/** Vibration eines einzelnen Todos; solange nichts gewählt ist (null), gilt die Einstellung der App. */
@Composable
fun VibrateToggle(value: Boolean?, onChange: (Boolean) -> Unit) {
    val standard by LocalContext.current.app.settings.vibrate.collectAsStateWithLifecycle()
    Toggle("Vibrieren", "Das Handy vibriert bei dieser Erinnerung", value ?: standard, onChange)
}

/** Wie [VibrateToggle], aber schmal genug für den Platz neben der Uhrzeit. */
@Composable
fun VibrateSwitch(value: Boolean?, enabled: Boolean, onChange: (Boolean) -> Unit) {
    val standard by LocalContext.current.app.settings.vibrate.collectAsStateWithLifecycle()
    val on = value ?: standard
    Column(
        Modifier.clip(RoundedCornerShape(14.dp)).toggleable(on, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .alpha(if (enabled) 1f else 0.38f).padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Vibrieren", style = MaterialTheme.typography.labelMedium)
        Switch(on, onCheckedChange = null)
    }
}

/** Zahl per Knopf ändern oder direkt eintippen. */
@Composable
fun Stepper(value: Int, range: IntRange, label: String, prefix: String? = null, onChange: (Int) -> Unit) {
    var text by remember { mutableStateOf("$value") }
    LaunchedEffect(value) { if (text.toIntOrNull() != value) text = "$value" }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        prefix?.let { Text(it) }
        FilledTonalIconButton(
            onClick = { onChange(value - 1) }, enabled = value > range.first,
            modifier = Modifier.semantics { contentDescription = "Weniger" },
        ) { Text("−") }
        OutlinedTextField(
            value = text,
            onValueChange = { input ->
                text = input.filter { it in '0'..'9' }.take(range.last.toString().length)
                text.toIntOrNull()?.takeIf { it in range }?.let(onChange)
            },
            singleLine = true,
            textStyle = LocalTextStyle.current.copy(textAlign = TextAlign.Center),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            // Leere oder ungültige Eingaben beim Verlassen auf den gültigen Wert zurücksetzen.
            modifier = Modifier.width(76.dp).semantics { contentDescription = "Anzahl" }
                .onFocusChanged { if (!it.isFocused) text = "$value" },
        )
        FilledTonalIconButton(
            onClick = { onChange(value + 1) }, enabled = value < range.last,
            modifier = Modifier.semantics { contentDescription = "Mehr" },
        ) { Text("+") }
        Text(label, modifier = Modifier.weight(1f))
    }
}

private val unitNames = mapOf(
    RepeatUnit.NONE to "Nie",
    RepeatUnit.MINUTES to "Minütlich",
    RepeatUnit.HOURS to "Stündlich",
    RepeatUnit.DAYS to "Täglich",
    RepeatUnit.WEEKS to "Wöchentlich",
    RepeatUnit.MONTHS to "Monatlich",
)

/** Häufigkeit, Abstand und Wochentage einer Vorlage. */
@Composable
fun RepeatFields(rule: RepeatRule, onChange: (RepeatRule) -> Unit) {
    SectionLabel("Wiederholen")
    ChipRow {
        unitNames.forEach { (unit, name) ->
            Choice(name, rule.unit == unit) {
                if (unit != rule.unit) {
                    // Jede Minute will kaum jemand, deshalb ein ruhigerer Startwert.
                    val interval = if (unit == RepeatUnit.MINUTES) 30 else 1
                    onChange(RepeatRule(unit, interval))
                }
            }
        }
    }
    if (!rule.repeats) return

    Stepper(rule.interval, 1..999, Labels.repeat(rule.copy(weekdays = 0))) { onChange(rule.copy(interval = it)) }

    if (rule.unit == RepeatUnit.WEEKS) {
        ChipRow {
            Labels.days.forEachIndexed { i, name ->
                Choice(name, rule.weekdays and (1 shl i) != 0) { onChange(rule.copy(weekdays = rule.weekdays xor (1 shl i))) }
            }
        }
    }
}

@Composable
fun LeadFields(lead: Int?, presets: List<Int?> = listOf(null, 0, 10, 30, 60, 1440), onChange: (Int?) -> Unit) {
    SectionLabel("Erinnerung")
    ChipRow {
        presets.forEach { m -> Choice(Labels.lead(m), lead == m) { onChange(m) } }
        DurationChoice(
            title = "Wie lange vorher erinnern?", empty = "Eigener Vorlauf …", label = Labels::lead,
            value = lead?.takeIf { it !in presets }, onPick = onChange,
        )
    }
}

/** Chip für eine frei wählbare Dauer; [value] ist nur gesetzt, wenn keine Vorgabe passt. */
@Composable
fun DurationChoice(title: String, empty: String, label: (Int) -> String, value: Int?, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Choice(value?.let(label) ?: empty, value != null) { open = true }
    if (open) DurationDialog(title, value ?: 0, onDismiss = { open = false }) {
        onPick(it)
        open = false
    }
}

/** Dauer in Tagen, Stunden und Minuten; liefert die Summe in Minuten. */
@Composable
private fun DurationDialog(title: String, initial: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    fun start(n: Int) = if (n == 0) "" else "$n"
    var days by remember { mutableStateOf(start(initial / 1440)) }
    var hours by remember { mutableStateOf(start(initial % 1440 / 60)) }
    var minutes by remember { mutableStateOf(start(initial % 60)) }
    val total = (days.toIntOrNull() ?: 0) * 1440 + (hours.toIntOrNull() ?: 0) * 60 + (minutes.toIntOrNull() ?: 0)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.titleMedium) },
        text = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField("Tage", days, Modifier.weight(1f)) { days = it }
                NumberField("Std.", hours, Modifier.weight(1f)) { hours = it }
                NumberField("Min.", minutes, Modifier.weight(1f)) { minutes = it }
            }
        },
        confirmButton = { TextButton(onClick = { onPick(total) }, enabled = total > 0) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}

@Composable
internal fun NumberField(unit: String, value: String, modifier: Modifier, onChange: (String) -> Unit) = OutlinedTextField(
    value = value,
    onValueChange = { input -> onChange(input.filter { it in '0'..'9' }.take(3)) },
    label = { Text(unit) },
    singleLine = true,
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    modifier = modifier,
)

@Composable
fun DateDialog(initial: LocalDate, onDismiss: () -> Unit, onPick: (LocalDate) -> Unit) {
    // Der Material-Kalender rechnet in UTC-Tagen.
    val state = rememberDatePickerState(initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                val picked = state.selectedDateMillis
                if (picked == null) onDismiss() else onPick(Instant.ofEpochMilli(picked).atZone(ZoneOffset.UTC).toLocalDate())
            }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    ) { DatePicker(state) }
}

@Composable
fun TimeDialog(initial: LocalTime, onDismiss: () -> Unit, startTyping: Boolean = false, onPick: (LocalTime) -> Unit) {
    val state = rememberTimePickerState(initial.hour, initial.minute, is24Hour = true)
    var typing by remember { mutableStateOf(startTyping) }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { onPick(LocalTime.of(state.hour, state.minute)) }) { Text("OK") } },
        dismissButton = {
            TextButton(onClick = { typing = !typing }) { Text(if (typing) "Zifferblatt" else "Eintippen") }
            TextButton(onClick = onDismiss) { Text("Abbrechen") }
        },
        text = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                if (typing) TimeInput(state) else TimePicker(state)
            }
        },
    )
}
