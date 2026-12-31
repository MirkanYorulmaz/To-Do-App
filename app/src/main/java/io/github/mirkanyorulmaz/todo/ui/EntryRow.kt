package io.github.mirkanyorulmaz.todo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.mirkanyorulmaz.todo.data.Labels
import io.github.mirkanyorulmaz.todo.data.Todo
import java.time.ZoneId

/** Ein Todo in der Liste: Titel, darunter Termin und Einzelheiten, bei „Sehr klein“ der Termin rechts daneben. */
@Composable
fun EntryRow(todo: Todo, now: Long, zone: ZoneId, modifier: Modifier = Modifier, check: @Composable () -> Unit) {
    val dimens = LocalDimens.current
    val due = todo.dueAt?.let { Labels.due(it, now, zone) }
    val color =
        if (todo.dueAt != null && todo.dueAt < now) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier.fillMaxWidth().heightIn(min = dimens.row).padding(start = 8.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        check()
        if (dimens.oneLine) {
            Text(
                todo.title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(vertical = dimens.rowPadding),
            )
            if (due != null) {
                Row(
                    Modifier.padding(start = 10.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    // Wie oft, steht erst nach dem Antippen da, dass es sich wiederholt, schon hier.
                    if (todo.repeat.repeats) Icon(Icons.Default.Refresh, Labels.repeat(todo.repeat), Modifier.size(14.dp), tint = color)
                    Text(due, style = MaterialTheme.typography.bodySmall, color = color, maxLines = 1)
                }
            }
        } else {
            Column(Modifier.weight(1f).padding(vertical = dimens.rowPadding)) {
                Text(todo.title, style = MaterialTheme.typography.bodyLarge)
                val info = listOfNotNull(
                    todo.area.label.takeIf { it.isNotEmpty() }, due,
                    Labels.repeat(todo.repeat).takeIf { it.isNotEmpty() },
                    todo.note.takeIf { it.isNotBlank() },
                ).joinToString(" · ")
                if (info.isNotEmpty()) {
                    Text(
                        info, style = MaterialTheme.typography.bodySmall, color = color,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** Rundes Kästchen zum Abhaken; ohne [onClick] nur ein Bild, z. B. in der Vorschau. */
@Composable
fun CheckRing(checked: Boolean, late: Boolean, label: String, onClick: (() -> Unit)?) {
    val dimens = LocalDimens.current
    val color = if (late) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    val tap = if (onClick == null) Modifier else Modifier.clip(CircleShape)
        .toggleable(checked, role = Role.Checkbox) { onClick() }.semantics { contentDescription = label }
    Box(Modifier.size(dimens.touch).then(tap), contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(dimens.check).clip(CircleShape).background(if (checked) color else Color.Transparent).border(2.dp, color, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) Icon(Icons.Default.Check, null, Modifier.padding(3.dp), tint = MaterialTheme.colorScheme.onPrimary)
        }
    }
}
