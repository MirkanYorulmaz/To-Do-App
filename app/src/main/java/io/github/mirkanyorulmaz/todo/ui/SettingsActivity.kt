@file:OptIn(ExperimentalMaterial3Api::class)

package io.github.mirkanyorulmaz.todo.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.mirkanyorulmaz.todo.app
import io.github.mirkanyorulmaz.todo.data.EntrySize
import io.github.mirkanyorulmaz.todo.data.Look
import io.github.mirkanyorulmaz.todo.data.RepeatRule
import io.github.mirkanyorulmaz.todo.data.RepeatUnit
import io.github.mirkanyorulmaz.todo.data.Schedule
import io.github.mirkanyorulmaz.todo.data.ThemeColor
import io.github.mirkanyorulmaz.todo.data.ThemeMode
import io.github.mirkanyorulmaz.todo.data.Todo
import io.github.mirkanyorulmaz.todo.widget.Widgets
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.launch

class SettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { AppTheme { SettingsScreen() } }
    }

    private fun setLook(look: Look) {
        app.settings.setLook(look)
        app.scope.launch { Widgets.refresh(applicationContext) }
    }

    @Composable
    private fun SettingsScreen() {
        val look by app.settings.look.collectAsStateWithLifecycle()
        val size by app.settings.size.collectAsStateWithLifecycle()
        val vibrate by app.settings.vibrate.collectAsStateWithLifecycle()
        val snackbar = remember { SnackbarHostState() }
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Einstellungen") },
                    navigationIcon = {
                        IconButton(onClick = ::finish) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück") }
                    },
                )
            },
            snackbarHost = { SnackbarHost(snackbar) },
        ) { padding ->
            Column(
                Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Section("Aussehen") {
                    ThemePicker(look.color) { setLook(look.copy(color = it)) }
                    ChipRow {
                        ThemeMode.entries.forEach { m -> Choice(m.label, look.mode == m) { setLook(look.copy(mode = m)) } }
                    }
                }
                Section("Größe") {
                    SizePicker(size) {
                        app.settings.setSize(it)
                        app.scope.launch { Widgets.refresh(applicationContext) }
                    }
                }
                Section("Erinnerungen") {
                    Toggle("Vibrieren", "Standard für alle Todos, einzeln änderbar unter „Erinnern“", vibrate, app.settings::setVibrate)
                }
                Section("Sicherung") { BackupSection(snackbar) }
            }
        }
    }

    @Composable
    private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) = Card(
        Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }

    @Composable
    private fun SizePicker(selected: EntrySize, onPick: (EntrySize) -> Unit) {
        Text(
            "Gilt für Listen, Widgets und Eingabe.", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EntrySize.entries.forEach { size ->
                val on = size == selected
                Surface(
                    selected = on, onClick = { onPick(size) }, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f),
                    color = if (on) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface,
                    border = if (on) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                ) {
                    Column(
                        Modifier.height(72.dp).padding(bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom,
                    ) {
                        Text("A", fontSize = (15 + 5 * size.ordinal).sp, fontWeight = FontWeight.Bold, modifier = Modifier.clearAndSetSemantics { })
                        Text(size.label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                }
            }
        }
        // Zeigt sofort, wie die Liste mit dieser Größe aussieht.
        val zone = ZoneId.systemDefault()
        val now = remember { System.currentTimeMillis() }
        val samples = remember {
            listOf(
                Todo(title = "Paket abholen", dueAt = Schedule.withDate(null, LocalDate.now(zone).plusDays(1), now, zone)),
                Todo(
                    title = "Mülltonnen rausstellen", repeat = RepeatRule(RepeatUnit.WEEKS),
                    dueAt = Schedule.withDate(null, LocalDate.now(zone).plusDays(2), now, zone),
                ),
                Todo(title = "Geschenkidee notieren"),
            )
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surface).clearAndSetSemantics { }) {
            samples.forEach { EntryRow(it, now, zone) { Checkbox(false, null, Modifier.padding(horizontal = 10.dp)) } }
        }
    }

    @Composable
    private fun ThemePicker(selected: ThemeColor, onPick: (ThemeColor) -> Unit) {
        val context = LocalContext.current
        val look by app.settings.look.collectAsStateWithLifecycle()
        val dark = look.mode.dark(isSystemInDarkTheme())
        // Ohne Farben des Hintergrundbilds ist „Wald“ der Standard.
        val shown = if (hasDynamicColors) selected else selected.takeIf { it != ThemeColor.SYSTEM } ?: ThemeColor.FOREST
        // Die sechs eigenen Themes zuerst, damit sie zwei volle Reihen füllen.
        val themes = ThemeColor.entries - ThemeColor.SYSTEM + listOf(ThemeColor.SYSTEM).filter { hasDynamicColors }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            themes.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { ThemeTile(it, colorsFor(context, it, dark), dark || it.alwaysDark, shown == it, Modifier.weight(1f)) { onPick(it) } }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        if (shown.alwaysDark) {
            Text(
                "„Nacht“ ist immer dunkel, mit echtem Schwarz.", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    @Composable
    private fun ThemeTile(
        color: ThemeColor, colors: ColorScheme, dark: Boolean, selected: Boolean, modifier: Modifier, onClick: () -> Unit,
    ) {
        val shape = RoundedCornerShape(18.dp)
        Column(
            modifier.clip(shape).selectable(selected, role = Role.RadioButton, onClick = onClick).padding(bottom = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(
                Modifier.fillMaxWidth().aspectRatio(1.1f)
                    .border(3.dp, if (selected) MaterialTheme.colorScheme.primary else Color.Transparent, shape).padding(4.dp),
            ) {
                ThemeScene(color, dark, colors, Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp)))
            }
            Text(color.label, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, maxLines = 1)
        }
    }
}
