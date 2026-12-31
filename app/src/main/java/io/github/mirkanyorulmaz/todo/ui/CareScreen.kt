package io.github.mirkanyorulmaz.todo.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.mirkanyorulmaz.todo.R
import io.github.mirkanyorulmaz.todo.data.Area
import io.github.mirkanyorulmaz.todo.data.Care
import io.github.mirkanyorulmaz.todo.data.CareState
import io.github.mirkanyorulmaz.todo.data.Labels
import io.github.mirkanyorulmaz.todo.data.Todo
import java.time.ZoneId

@DrawableRes
fun areaIcon(area: Area) = if (area == Area.CAR) R.drawable.ic_car else R.drawable.ic_house

/** Übersicht der Wartungen: oben der Stand, darunter Haus und Auto getrennt. */
@Composable
fun CareScreen(
    items: List<Todo>,
    history: List<Todo>,
    now: Long,
    onOpen: (Todo) -> Unit,
    onDone: (Todo) -> Unit,
    onAdd: (Area) -> Unit,
) {
    val zone = ZoneId.systemDefault()
    val lastDone = history.filter { it.seriesId != null }.groupBy { it.seriesId }.mapValues { (_, all) -> all.maxOf { it.doneAt ?: 0 } }
    LazyColumn(
        Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(LocalDimens.current.gap),
    ) {
        item(key = "summary") { Summary(items, now, zone) }
        listOf(Area.HOUSE, Area.CAR).forEach { area ->
            val group = items.filter { it.area == area }
            item(key = area.name) {
                Row(
                    Modifier.padding(start = 4.dp, top = LocalDimens.current.gap), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(painterResource(areaIcon(area)), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                    Text(area.label, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                }
            }
            if (group.isEmpty()) {
                item(key = "add-${area.name}") {
                    OutlinedButton(onClick = { onAdd(area) }, Modifier.fillMaxWidth()) {
                        Text(if (area == Area.HOUSE) "Erste Wartung fürs Haus eintragen" else "Erste Wartung fürs Auto eintragen")
                    }
                }
            }
            items(group, key = { it.id }) { todo ->
                CareCard(todo, lastDone[todo.id], now, zone, Modifier.animateItem(), { onOpen(todo) }, { onDone(todo) })
            }
        }
    }
}

@Composable
private fun Summary(items: List<Todo>, now: Long, zone: ZoneId) {
    val urgent = items.count { Care.state(it, now) != CareState.LATER }
    val next = items.filter { it.dueAt != null }.minByOrNull { it.dueAt!! }
    Card(
        Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer),
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                when {
                    items.isEmpty() -> "Noch nichts geplant"
                    urgent == 0 -> "Alles im grünen Bereich"
                    else -> "$urgent jetzt oder bald fällig"
                },
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                next?.let { "Als Nächstes: ${it.title}, ${Care.remaining(it.dueAt!!, now, zone)}" }
                    ?: "Trage TÜV, Filter oder Heizung ein und du wirst rechtzeitig erinnert.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun CareCard(
    todo: Todo, lastDone: Long?, now: Long, zone: ZoneId, modifier: Modifier, onOpen: () -> Unit, onDone: () -> Unit,
) {
    val color = stateColor(Care.state(todo, now))
    val dimens = LocalDimens.current
    Card(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).clickable(onClick = onOpen), shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = dimens.gap), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    progress = { Care.progress(todo, now, zone) }, modifier = Modifier.size(dimens.ring),
                    color = color, trackColor = MaterialTheme.colorScheme.surfaceContainerHighest, strokeWidth = 3.dp,
                )
                Icon(painterResource(areaIcon(todo.area)), null, Modifier.size(dimens.ring / 2), tint = color)
            }
            Column(Modifier.weight(1f)) {
                Text(todo.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                todo.dueAt?.let {
                    Text(
                        "${Care.remaining(it, now, zone).replaceFirstChar { c -> c.uppercase() }} · ${Labels.date(it, zone)}",
                        style = MaterialTheme.typography.bodyMedium, color = color,
                    )
                }
                val info = listOfNotNull(
                    Labels.repeat(todo.repeat).ifEmpty { "Einmalig" },
                    lastDone?.let { "zuletzt ${Labels.date(it, zone)}" },
                ).joinToString(" · ")
                Text(info, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            FilledTonalIconButton(onClick = onDone, Modifier.size(dimens.button)) { Icon(Icons.Default.Check, "${todo.title} erledigen") }
        }
    }
}

@Composable
private fun stateColor(state: CareState): Color = when (state) {
    CareState.OVERDUE -> MaterialTheme.colorScheme.error
    CareState.SOON -> MaterialTheme.colorScheme.tertiary
    CareState.LATER -> MaterialTheme.colorScheme.primary
}
