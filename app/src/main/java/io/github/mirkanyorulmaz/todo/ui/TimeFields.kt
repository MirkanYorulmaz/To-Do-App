package io.github.mirkanyorulmaz.todo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.mirkanyorulmaz.todo.data.Agenda
import io.github.mirkanyorulmaz.todo.data.Labels
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val monthTitle = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.GERMAN)
private val dayTitle = DateTimeFormatter.ofPattern("EEEE, d. MMMM yyyy", Locale.GERMAN)

/** Kalender zum direkten Antippen: zuerst die nächsten vier Wochen, blättern zeigt ganze Monate. */
@Composable
fun DayPicker(selected: LocalDate?, today: LocalDate, onPick: (LocalDate) -> Unit) {
    val coming = remember(today) { Agenda.comingWeeks(today) }
    // null = nächste vier Wochen; eine neue Auswahl springt dorthin, wo sie zu sehen ist.
    var month by remember(selected) {
        mutableStateOf(selected?.takeIf { it !in coming }?.let { YearMonth.from(it) })
    }
    val shown = month
    val days = remember(shown, coming) { shown?.let { Agenda.days(it) } ?: coming }
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { month = shown?.minusMonths(1) ?: YearMonth.from(today) }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Voriger Monat")
            }
            Text(
                shown?.format(monthTitle) ?: "Nächste vier Wochen", style = MaterialTheme.typography.titleSmall,
                textAlign = TextAlign.Center, modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { month = (shown ?: YearMonth.from(today)).plusMonths(1) }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Nächster Monat")
            }
        }
        Row(Modifier.fillMaxWidth()) {
            Labels.days.forEach {
                Text(
                    it, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f),
                )
            }
        }
        days.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                week.forEach { day ->
                    PickerDay(
                        day, dim = day < today || (shown != null && YearMonth.from(day) != shown),
                        // Ohne Monatsnamen darüber sagt der Erste, welcher Monat beginnt.
                        text = if (shown == null && day.dayOfMonth == 1) "1.${day.monthValue}." else "${day.dayOfMonth}",
                        isToday = day == today, isSelected = day == selected, modifier = Modifier.weight(1f),
                    ) { onPick(day) }
                }
            }
        }
    }
}

@Composable
private fun PickerDay(
    day: LocalDate, dim: Boolean, text: String, isToday: Boolean, isSelected: Boolean, modifier: Modifier, onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier.height(LocalDimens.current.day).clip(CircleShape).clickable(onClick = onClick).clearAndSetSemantics {
            contentDescription = day.format(dayTitle)
            selected = isSelected
            onClick {
                onClick()
                true
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(LocalDimens.current.day - 2.dp).clip(CircleShape)
                .background(if (isSelected) colors.primary else Color.Transparent)
                .border(1.5.dp, if (isToday) colors.primary else Color.Transparent, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text, style = MaterialTheme.typography.bodyMedium, fontWeight = if (isToday) FontWeight.Bold else null,
                color = when {
                    isSelected -> colors.onPrimary
                    dim -> colors.outline
                    else -> colors.onSurface
                },
            )
        }
    }
}

/** Uhrzeit minutengenau per Wischen oder Tipp auf die Nachbarzahl. */
@Composable
fun TimeWheels(time: LocalTime, modifier: Modifier = Modifier, onPick: (LocalTime) -> Unit) {
    val wheelRow = LocalDimens.current.wheel
    Box(modifier, contentAlignment = Alignment.Center) {
        Box(
            Modifier.width(168.dp).height(wheelRow)
                .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(14.dp)),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Wheel(time.hour, 24, "Stunde", "Uhr") { onPick(time.withHour(it)) }
            Text(":", style = MaterialTheme.typography.titleLarge)
            Wheel(time.minute, 60, "Minute", "Min.") { onPick(time.withMinute(it)) }
        }
    }
}

@Composable
private fun Wheel(value: Int, count: Int, name: String, unit: String, onPick: (Int) -> Unit) {
    val wheelRow = LocalDimens.current.wheel
    val state = rememberLazyListState(value)
    val half = with(LocalDensity.current) { wheelRow.toPx() / 2 }
    val centered by remember(state, half) {
        derivedStateOf { state.firstVisibleItemIndex + if (state.firstVisibleItemScrollOffset > half) 1 else 0 }
    }
    val current by rememberUpdatedState(value)
    val pick by rememberUpdatedState(onPick)
    // Schon während der Drehung übernehmen, damit sofortiges Speichern die sichtbare Zahl sichert.
    LaunchedEffect(state) {
        snapshotFlow { centered }.collect { if (state.isScrollInProgress && it != current) pick(it) }
    }
    // Von außen gesetzt (z. B. Schnellzeit) oder nicht angenommen (Stunde fehlt bei der Zeitumstellung).
    LaunchedEffect(value, state.isScrollInProgress) {
        if (!state.isScrollInProgress && centered != value) state.scrollToItem(value)
    }
    LazyColumn(
        state = state, flingBehavior = rememberSnapFlingBehavior(state),
        contentPadding = PaddingValues(vertical = wheelRow),
        modifier = Modifier.width(76.dp).height(wheelRow * 3).semantics { contentDescription = name },
    ) {
        items(count) { i ->
            Box(
                Modifier.fillMaxWidth().height(wheelRow).clip(RoundedCornerShape(14.dp)).clickable { onPick(i) }
                    .semantics { contentDescription = "$i $unit" },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "$i".padStart(2, '0'), style = MaterialTheme.typography.titleLarge,
                    color = if (i == centered) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.outline,
                )
            }
        }
    }
}

/** Dauer in Tagen, Stunden und Minuten; meldet jede gültige Eingabe sofort. */
@Composable
fun DurationFields(value: Int?, onPick: (Int) -> Unit) {
    fun part(n: Int) = if (n == 0) "" else "$n"
    var days by remember { mutableStateOf("") }
    var hours by remember { mutableStateOf("") }
    var minutes by remember { mutableStateOf("") }
    fun total() = (days.toIntOrNull() ?: 0) * 1440 + (hours.toIntOrNull() ?: 0) * 60 + (minutes.toIntOrNull() ?: 0)
    // Nur Änderungen von außen übernehmen, damit „90 Min.“ beim Tippen nicht zu „1 Std. 30 Min.“ wird.
    LaunchedEffect(value) {
        val n = value ?: 0
        if (total() != n) {
            days = part(n / 1440)
            hours = part(n % 1440 / 60)
            minutes = part(n % 60)
        }
    }
    fun changed() {
        if (total() > 0) onPick(total())
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 4.dp)) {
        NumberField("Tage", days, Modifier.weight(1f)) {
            days = it
            changed()
        }
        NumberField("Std.", hours, Modifier.weight(1f)) {
            hours = it
            changed()
        }
        NumberField("Min.", minutes, Modifier.weight(1f)) {
            minutes = it
            changed()
        }
    }
}

/** Sieben Wochentage in einer Zeile; [mask] und das Ergebnis sind Bitmasken ab Montag. */
@Composable
fun WeekdayRow(mask: Int, onChange: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Labels.days.forEachIndexed { i, name ->
            val on = mask and (1 shl i) != 0
            Box(
                Modifier.weight(1f).height(LocalDimens.current.touch).clip(CircleShape)
                    .background(if (on) colors.primary else colors.surfaceContainerHighest)
                    .clickable { onChange(mask xor (1 shl i)) }.semantics { selected = on },
                contentAlignment = Alignment.Center,
            ) {
                Text(name, style = MaterialTheme.typography.labelLarge, color = if (on) colors.onPrimary else colors.onSurface)
            }
        }
    }
}
