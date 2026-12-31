package io.github.mirkanyorulmaz.todo.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.mirkanyorulmaz.todo.data.Agenda
import io.github.mirkanyorulmaz.todo.data.AgendaItem
import io.github.mirkanyorulmaz.todo.data.Area
import io.github.mirkanyorulmaz.todo.data.Labels
import io.github.mirkanyorulmaz.todo.data.Todo
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlinx.coroutines.launch

/** Mitte des Blätterbereichs; reicht hundert Jahre in beide Richtungen. */
private const val CENTER = 1200
private val monthTitle = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.GERMAN)
private val dayTitle = DateTimeFormatter.ofPattern("EEEE, d. MMMM", Locale.GERMAN)

/** Monatsübersicht zum Wischen, darunter die Einträge des gewählten Tages. */
@Composable
fun CalendarScreen(
    open: List<Todo>,
    done: List<Todo>,
    today: LocalDate,
    selected: LocalDate,
    onSelect: (LocalDate) -> Unit,
    row: @Composable (AgendaItem) -> Unit,
) {
    val zone = ZoneId.systemDefault()
    val base = remember { YearMonth.from(today) }
    fun page(day: LocalDate) = CENTER + ChronoUnit.MONTHS.between(base, YearMonth.from(day)).toInt()
    val pager = rememberPagerState(page(selected)) { 2 * CENTER }
    val scope = rememberCoroutineScope()
    val month = base.plusMonths((pager.currentPage - CENTER).toLong())

    // Nach dem Blättern soll der gewählte Tag im sichtbaren Monat liegen.
    LaunchedEffect(pager.settledPage) {
        val settled = base.plusMonths((pager.settledPage - CENTER).toLong())
        if (YearMonth.from(selected) != settled) {
            onSelect(if (YearMonth.from(today) == settled) today else settled.atDay(1))
        }
    }

    fun go(to: Int) {
        scope.launch { pager.animateScrollToPage(to) }
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
        item(key = "month") {
            Card(
                Modifier.padding(horizontal = 12.dp, vertical = 4.dp).fillMaxWidth(), shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            ) {
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { go(pager.currentPage - 1) }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Voriger Monat")
                    }
                    Text(
                        month.format(monthTitle), style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center, modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { go(pager.currentPage + 1) }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Nächster Monat")
                    }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                    Labels.days.forEach {
                        Text(
                            it, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f),
                        )
                    }
                }
                val height by animateDpAsState((LocalDimens.current.day + 16.dp) * (Agenda.days(month).size / 7), label = "Höhe")
                HorizontalPager(
                    pager, Modifier.fillMaxWidth().height(height).padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.Top,
                ) { index ->
                    Month(base.plusMonths((index - CENTER).toLong()), open, done, today, selected, zone) { day ->
                        onSelect(day)
                        if (page(day) != pager.currentPage) go(page(day))
                    }
                }
            }
        }
        item(key = "day") {
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    (if (selected == today) "Heute, " else "") + selected.format(dayTitle),
                    style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f).padding(vertical = 12.dp),
                )
                if (selected != today) {
                    TextButton(onClick = {
                        onSelect(today)
                        go(page(today))
                    }) { Text("Heute") }
                }
            }
        }
        val items = Agenda.between(selected, selected, open, done, zone)[selected].orEmpty()
        if (items.isEmpty()) {
            item(key = "empty") {
                Text(
                    "Nichts eingetragen.", color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }
        }
        items(items, key = { "${it.todo.id}-${it.at}-${it.done}" }) { row(it) }
    }
}

@Composable
private fun Month(
    month: YearMonth, open: List<Todo>, done: List<Todo>, today: LocalDate, selected: LocalDate, zone: ZoneId,
    onSelect: (LocalDate) -> Unit,
) {
    val days = remember(month) { Agenda.days(month) }
    val agenda = remember(month, open, done, zone) { Agenda.between(days.first(), days.last(), open, done, zone) }
    Column {
        days.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                week.forEach { day ->
                    Day(
                        day, agenda[day].orEmpty(), inMonth = YearMonth.from(day) == month, isToday = day == today,
                        isSelected = day == selected, modifier = Modifier.weight(1f),
                    ) { onSelect(day) }
                }
            }
        }
    }
}

@Composable
private fun Day(
    day: LocalDate, items: List<AgendaItem>, inMonth: Boolean, isToday: Boolean, isSelected: Boolean,
    modifier: Modifier, onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val openItems = items.filter { !it.done }
    val label = day.format(dayTitle) + when (openItems.size) {
        0 -> ""
        1 -> ", 1 Eintrag"
        else -> ", ${openItems.size} Einträge"
    }
    Column(
        modifier.height(LocalDimens.current.day + 16.dp).clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = label
                this.selected = isSelected
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.padding(top = 2.dp).size(LocalDimens.current.day - 1.dp).clip(CircleShape)
                .background(if (isSelected) colors.primary else Color.Transparent)
                .border(1.5.dp, if (isToday) colors.primary else Color.Transparent, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "${day.dayOfMonth}", style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (isToday) FontWeight.Bold else null,
                color = when {
                    isSelected -> colors.onPrimary
                    inMonth -> colors.onSurface
                    else -> colors.outline
                },
            )
        }
        // Punkt für Todos, Haus und Auto als Symbol: ohne Legende verständlich.
        Row(
            Modifier.height(13.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Area.entries.forEach { area ->
                val here = openItems.filter { it.todo.area == area }
                if (here.isEmpty()) return@forEach
                val tint = (if (area == Area.NONE) colors.primary else colors.tertiary)
                    .copy(alpha = if (here.all { it.planned }) 0.5f else 1f)
                if (area == Area.NONE) {
                    Box(Modifier.size(6.dp).background(tint, CircleShape))
                } else {
                    Icon(painterResource(areaIcon(area)), null, Modifier.size(12.dp), tint = tint)
                }
            }
        }
    }
}
