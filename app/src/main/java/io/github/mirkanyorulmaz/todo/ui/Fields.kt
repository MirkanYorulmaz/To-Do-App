@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)

package io.github.mirkanyorulmaz.todo.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.mirkanyorulmaz.todo.data.Labels
import io.github.mirkanyorulmaz.todo.data.RepeatRule
import io.github.mirkanyorulmaz.todo.data.RepeatUnit
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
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
    FilterChip(selected = selected, onClick = onClick, label = { Text(label) })

@Composable
fun Stepper(value: Int, range: IntRange, label: String, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalIconButton(
            onClick = { onChange(value - 1) }, enabled = value > range.first,
            modifier = Modifier.semantics { contentDescription = "Weniger" },
        ) { Text("−") }
        Text(label, textAlign = TextAlign.Center, modifier = Modifier.widthIn(min = 110.dp))
        FilledTonalIconButton(
            onClick = { onChange(value + 1) }, enabled = value < range.last,
            modifier = Modifier.semantics { contentDescription = "Mehr" },
        ) { Text("+") }
    }
}

private val unitNames = mapOf(
    RepeatUnit.NONE to "Nie",
    RepeatUnit.HOURS to "Stündlich",
    RepeatUnit.DAYS to "Täglich",
    RepeatUnit.WEEKS to "Wöchentlich",
    RepeatUnit.MONTHS to "Monatlich",
    RepeatUnit.YEARS to "Jährlich",
)

/** Häufigkeit, Abstand, Wochentage und (für Todos) das Ende der Wiederholung. */
@Composable
fun RepeatFields(rule: RepeatRule, forTemplate: Boolean, zone: ZoneId, onChange: (RepeatRule) -> Unit) {
    var pickEnd by remember { mutableStateOf(false) }

    SectionLabel("Wiederholen")
    ChipRow {
        unitNames.filterKeys { !forTemplate || it != RepeatUnit.YEARS }.forEach { (unit, name) ->
            Choice(name, rule.unit == unit) {
                if (unit != rule.unit) onChange(RepeatRule(unit, until = rule.until, count = rule.count))
            }
        }
    }
    if (!rule.repeats) return

    Stepper(rule.interval, 1..99, Labels.repeat(rule.copy(weekdays = 0))) { onChange(rule.copy(interval = it)) }

    if (rule.unit == RepeatUnit.WEEKS) {
        ChipRow {
            Labels.days.forEachIndexed { i, name ->
                Choice(name, rule.weekdays and (1 shl i) != 0) { onChange(rule.copy(weekdays = rule.weekdays xor (1 shl i))) }
            }
        }
    }

    if (!forTemplate) {
        SectionLabel("Endet")
        ChipRow {
            Choice("Nie", rule.until == null && rule.count == null) { onChange(rule.copy(until = null, count = null)) }
            Choice(
                rule.until?.let { "Am ${Labels.day(it, System.currentTimeMillis(), zone)}" } ?: "An Datum",
                rule.until != null,
            ) { pickEnd = true }
            Choice("Nach Anzahl", rule.count != null) { onChange(rule.copy(until = null, count = rule.count ?: 5)) }
        }
        rule.count?.let { n -> Stepper(n, 1..999, "$n-mal") { onChange(rule.copy(count = it)) } }
    }
    if (pickEnd) {
        val initial = rule.until?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() } ?: LocalDate.now(zone).plusMonths(1)
        DateDialog(initial, onDismiss = { pickEnd = false }) { day ->
            // Bis zum Ende des gewählten Tages.
            val end = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1
            onChange(rule.copy(until = end, count = null))
            pickEnd = false
        }
    }
}

@Composable
fun LeadFields(lead: Int?, onChange: (Int?) -> Unit) {
    SectionLabel("Erinnerung")
    ChipRow {
        listOf(null, 0, 10, 30, 60, 1440).forEach { m -> Choice(Labels.lead(m), lead == m) { onChange(m) } }
    }
}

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
fun TimeDialog(initial: LocalTime, onDismiss: () -> Unit, onPick: (LocalTime) -> Unit) {
    val state = rememberTimePickerState(initial.hour, initial.minute, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { onPick(LocalTime.of(state.hour, state.minute)) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
        text = { Column(horizontalAlignment = Alignment.CenterHorizontally) { TimePicker(state) } },
    )
}
