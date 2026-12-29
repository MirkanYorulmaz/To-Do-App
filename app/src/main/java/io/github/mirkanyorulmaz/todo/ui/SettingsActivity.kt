@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package io.github.mirkanyorulmaz.todo.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.mirkanyorulmaz.todo.app
import io.github.mirkanyorulmaz.todo.data.Look
import io.github.mirkanyorulmaz.todo.data.ThemeColor
import io.github.mirkanyorulmaz.todo.data.ThemeMode
import io.github.mirkanyorulmaz.todo.reminder.Reminders
import io.github.mirkanyorulmaz.todo.widget.Widgets
import kotlinx.coroutines.launch

class SettingsActivity : ComponentActivity() {
    private var vibrates by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { AppTheme { SettingsScreen() } }
    }

    /** Auch nach der Rückkehr aus den Android-Einstellungen. */
    override fun onResume() {
        super.onResume()
        vibrates = Reminders.vibrates(this)
    }

    private fun setVibration(on: Boolean) {
        Reminders.setVibration(this, on)
        vibrates = Reminders.vibrates(this)
    }

    private fun setLook(look: Look) {
        app.settings.setLook(look)
        app.scope.launch { Widgets.refresh(applicationContext) }
    }

    @Composable
    private fun SettingsScreen() {
        val look by app.settings.look.collectAsStateWithLifecycle()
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
                    ColorPicker(look.color) { setLook(look.copy(color = it)) }
                    ChipRow {
                        ThemeMode.entries.forEach { m -> Choice(m.label, look.mode == m) { setLook(look.copy(mode = m)) } }
                    }
                }
                Section("Erinnerungen") {
                    Toggle("Vibrieren", "Das Handy vibriert, wenn eine Erinnerung kommt", vibrates, ::setVibration)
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
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }

    @Composable
    private fun ColorPicker(selected: ThemeColor, onPick: (ThemeColor) -> Unit) {
        val context = LocalContext.current
        val look by app.settings.look.collectAsStateWithLifecycle()
        val dark = look.mode.dark(isSystemInDarkTheme())
        // Ohne Farben des Hintergrundbilds ist „Wald“ der Standard.
        val shown = if (hasDynamicColors) selected else selected.takeIf { it != ThemeColor.SYSTEM } ?: ThemeColor.FOREST
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ThemeColor.entries.filter { hasDynamicColors || it != ThemeColor.SYSTEM }.forEach { color ->
                val colors = colorsFor(context, color, dark)
                Column(
                    Modifier.width(76.dp).clip(RoundedCornerShape(16.dp))
                        .selectable(shown == color, role = Role.RadioButton) { onPick(color) }
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        Modifier.size(52.dp)
                            .border(3.dp, if (shown == color) colors.primary else colors.outlineVariant, CircleShape)
                            .padding(6.dp).clip(CircleShape).background(colors.primary),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (shown == color) Icon(Icons.Default.Check, null, tint = colors.onPrimary)
                    }
                    Text(
                        color.label, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, maxLines = 1,
                    )
                }
            }
        }
    }
}
