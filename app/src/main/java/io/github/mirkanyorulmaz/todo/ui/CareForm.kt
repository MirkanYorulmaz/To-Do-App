package io.github.mirkanyorulmaz.todo.ui

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import io.github.mirkanyorulmaz.todo.data.Area
import io.github.mirkanyorulmaz.todo.data.Care
import io.github.mirkanyorulmaz.todo.data.Labels
import io.github.mirkanyorulmaz.todo.data.RepeatRule
import io.github.mirkanyorulmaz.todo.data.RepeatUnit
import io.github.mirkanyorulmaz.todo.data.Todo
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Eingabe einer Wartung: Vorschlag antippen genügt, alles Weitere lässt sich anpassen. */
@Composable
fun ColumnScope.CareForm(
    initial: Todo,
    history: List<Todo>,
    zone: ZoneId,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
    onDone: () -> Unit,
    onSave: (Todo) -> Unit,
) {
    val isNew = initial.id == 0L
    val now = remember { System.currentTimeMillis() }
    var todo by remember { mutableStateOf(initial) }
    // Solange kein Tag gewählt ist, folgt der Termin dem Abstand.
    var datePicked by remember { mutableStateOf(!isNew) }
    var custom by remember { mutableStateOf(initial.repeat !in Care.intervals) }
    var pickDue by remember { mutableStateOf(false) }
    var pickLast by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }

    fun setRule(rule: RepeatRule) {
        val due = if (datePicked) todo.dueAt else Care.afterDone(LocalDate.now(zone), rule, zone)
        todo = todo.copy(repeat = rule, dueAt = due)
    }

    Text(if (isNew) "Neue Wartung" else "Wartung bearbeiten", style = MaterialTheme.typography.titleMedium)
    FormFields {
        ChipRow {
            listOf(Area.HOUSE, Area.CAR).forEach { a -> Choice(a.label, todo.area == a) { todo = todo.copy(area = a) } }
        }
        if (isNew) {
            SectionLabel("Vorschläge")
            ChipRow {
                Care.ideas.filter { it.area == todo.area }.forEach { idea ->
                    Choice(idea.title, todo.title == idea.title) {
                        todo = Care.fromIdea(idea, LocalDate.now(zone), zone).copy(note = todo.note)
                        // Ein jahreszeitlicher Termin ist schon passend gewählt.
                        datePicked = idea.month != null
                        custom = false
                    }
                }
            }
        }
        OutlinedTextField(
            value = todo.title, onValueChange = { todo = todo.copy(title = it) }, singleLine = true,
            label = { Text("Was ist zu tun?") },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth(),
        )

        SectionLabel("Wie oft")
        ChipRow {
            Care.intervals.forEach { rule ->
                Choice(Labels.repeat(rule).ifEmpty { "Einmalig" }, !custom && todo.repeat == rule) {
                    custom = false
                    setRule(rule)
                }
            }
            Choice(if (custom) Labels.repeat(todo.repeat) else "Eigener Abstand …", custom) {
                custom = true
                if (!todo.repeat.repeats) setRule(RepeatRule(RepeatUnit.MONTHS))
            }
        }
        if (custom) {
            ChipRow {
                listOf(
                    RepeatUnit.DAYS to "Tage", RepeatUnit.WEEKS to "Wochen",
                    RepeatUnit.MONTHS to "Monate", RepeatUnit.YEARS to "Jahre",
                ).forEach { (unit, name) ->
                    Choice(name, todo.repeat.unit == unit) { setRule(RepeatRule(unit, todo.repeat.interval)) }
                }
            }
            Stepper(todo.repeat.interval, 1..99, Labels.repeat(todo.repeat)) { setRule(todo.repeat.copy(interval = it)) }
        }

        val due = todo.dueAt ?: now
        SectionLabel("Nächster Termin")
        ChipRow {
            OutlinedButton(onClick = { pickDue = true }) { Text(Labels.date(due, zone)) }
            if (todo.repeat.repeats) {
                TextButton(onClick = { pickLast = true }) { Text("Aus letzter Erledigung …") }
            }
        }
        Text(
            Care.remaining(due, now, zone).replaceFirstChar { it.uppercase() },
            style = MaterialTheme.typography.bodySmall,
            color = if (due < now) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (todo.repeat.repeats) {
            Toggle(
                "Ab Erledigung zählen", "Aus: fester Termin, z. B. immer im Oktober", todo.fromDone,
            ) { todo = todo.copy(fromDone = it) }
        }
        LeadFields(todo.leadMinutes, Care.leads) { todo = todo.copy(leadMinutes = it) }

        SectionLabel("Notiz")
        OutlinedTextField(
            value = todo.note, onValueChange = { todo = todo.copy(note = it) },
            placeholder = { Text("z. B. Filtergröße, Werkstatt, Kennzeichen") },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth(),
        )

        if (history.isNotEmpty()) {
            SectionLabel("Verlauf")
            history.take(10).forEach { Text("Erledigt am ${Labels.date(it.doneAt ?: 0, zone)}") }
        }
        if (!isNew) {
            FilledTonalButton(
                onClick = {
                    saving = true
                    onDone()
                },
                enabled = !saving, modifier = Modifier.fillMaxWidth(),
            ) { Text("Heute erledigt") }
        }
    }
    FormButtons(
        canSave = todo.title.isNotBlank() && !saving,
        onDelete = if (isNew) null else ({ confirmDelete = true }),
        onCancel = onCancel,
        onSave = {
            saving = true
            onSave(todo.copy(title = todo.title.trim(), note = todo.note.trim()))
        },
    )

    if (pickDue) DateDialog(Instant.ofEpochMilli(due).atZone(zone).toLocalDate(), { pickDue = false }) {
        datePicked = true
        todo = todo.copy(dueAt = Care.at(it, zone))
        pickDue = false
    }
    if (pickLast) DateDialog(LocalDate.now(zone), { pickLast = false }) {
        datePicked = true
        todo = todo.copy(dueAt = Care.afterDone(it, todo.repeat, zone))
        pickLast = false
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Wartung löschen?") },
            text = { Text("„${initial.title}“ wird mit dem gesamten Verlauf entfernt.") },
            confirmButton = { TextButton(onClick = onDelete, enabled = !saving) { Text("Löschen") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Abbrechen") } },
        )
    }
}
