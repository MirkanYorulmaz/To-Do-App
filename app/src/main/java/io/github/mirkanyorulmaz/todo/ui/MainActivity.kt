@file:OptIn(ExperimentalMaterial3Api::class)

package io.github.mirkanyorulmaz.todo.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.mirkanyorulmaz.todo.R
import io.github.mirkanyorulmaz.todo.app
import io.github.mirkanyorulmaz.todo.data.AgendaItem
import io.github.mirkanyorulmaz.todo.data.Area
import io.github.mirkanyorulmaz.todo.data.Care
import io.github.mirkanyorulmaz.todo.data.Labels
import io.github.mirkanyorulmaz.todo.data.Template
import io.github.mirkanyorulmaz.todo.data.Todo
import io.github.mirkanyorulmaz.todo.reminder.Reminders
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Bereiche der Navigationsleiste; „Erledigt“ ist über „Offen“ erreichbar. */
private enum class Tab(val label: String) {
    OPEN("Offen"), CALENDAR("Kalender"), CARE("Haus & Auto"), TEMPLATES("Vorlagen"), DONE("Erledigt")
}

class MainActivity : ComponentActivity() {
    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    /** Zählt hoch, sobald sich die Benachrichtigungen in Android geändert haben könnten. */
    private var resumed by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 33 && savedInstanceState == null) {
            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        setContent { AppTheme { MainScreen() } }
    }

    override fun onStart() {
        super.onStart()
        app.scope.launch { app.repo.sync() }
    }

    /** Auch nach der Rückkehr aus den Einstellungen und nach der Frage von Android. */
    override fun onResume() {
        super.onResume()
        resumed++
    }

    @Composable
    private fun MainScreen() {
        val dao = app.repo.dao
        val open by remember { dao.openFlow() }.collectAsStateWithLifecycle(null)
        val done by remember { dao.doneFlow() }.collectAsStateWithLifecycle(emptyList())
        val history by remember { dao.careHistoryFlow() }.collectAsStateWithLifecycle(emptyList())
        val templates by remember { dao.templatesFlow() }.collectAsStateWithLifecycle(emptyList())
        var tab by rememberSaveable { mutableStateOf(if (intent.getBooleanExtra(SHOW_CARE, false)) Tab.CARE else Tab.OPEN) }
        var day by rememberSaveable { mutableLongStateOf(LocalDate.now().toEpochDay()) }
        var confirmClear by remember { mutableStateOf(false) }
        val snackbar = remember { SnackbarHostState() }
        val scope = rememberCoroutineScope()
        var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
        // „Überfällig“ und „Heute“ sollen auch bei offener App stimmen.
        LaunchedEffect(Unit) {
            while (true) {
                now = System.currentTimeMillis()
                delay(15_000)
            }
        }

        BackHandler(tab == Tab.DONE) { tab = Tab.OPEN }

        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(tab.label) },
                    navigationIcon = {
                        if (tab == Tab.DONE) {
                            IconButton(onClick = { tab = Tab.OPEN }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück") }
                        }
                    },
                    actions = {
                        if (tab == Tab.OPEN) {
                            IconButton(onClick = { tab = Tab.DONE }) { Icon(Icons.Default.CheckCircle, "Erledigte anzeigen") }
                        }
                        if (tab == Tab.DONE && done.isNotEmpty()) {
                            TextButton(onClick = { confirmClear = true }) { Text("Alle löschen") }
                        }
                        IconButton(onClick = { startActivity(Intent(this@MainActivity, SettingsActivity::class.java)) }) {
                            Icon(Icons.Default.Settings, "Einstellungen")
                        }
                    },
                )
            },
            bottomBar = {
                NavigationBar {
                    (Tab.entries - Tab.DONE).forEach { t ->
                        NavigationBarItem(
                            selected = tab == t || (t == Tab.OPEN && tab == Tab.DONE), onClick = { tab = t },
                            icon = {
                                when (t) {
                                    Tab.CALENDAR -> Icon(Icons.Default.DateRange, null)
                                    Tab.CARE -> Icon(painterResource(R.drawable.ic_house), null)
                                    Tab.TEMPLATES -> Icon(Icons.Default.Star, null)
                                    else -> Icon(Icons.AutoMirrored.Filled.List, null)
                                }
                            },
                            label = { Text(t.label, maxLines = 1) },
                        )
                    }
                }
            },
            floatingActionButton = {
                val name = when (tab) {
                    Tab.OPEN, Tab.CALENDAR -> "Neues Todo"
                    Tab.CARE -> "Neue Wartung"
                    Tab.TEMPLATES -> "Neue Vorlage"
                    Tab.DONE -> null
                }
                if (name != null) {
                    ExtendedFloatingActionButton(
                        onClick = {
                            startActivity(
                                when (tab) {
                                    Tab.CALENDAR -> EditorActivity.on(this, LocalDate.ofEpochDay(day))
                                    Tab.CARE -> EditorActivity.newCare(this, Area.HOUSE)
                                    Tab.TEMPLATES -> EditorActivity.editTemplate(this)
                                    else -> EditorActivity.new(this)
                                },
                            )
                        },
                        // Der Knopftext selbst ist für Screenreader unsichtbar.
                        icon = { Icon(Icons.Default.Add, name) },
                        text = { Text(name) },
                    )
                }
            },
            snackbarHost = { SnackbarHost(snackbar) },
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                // Ohne Todo mit Erinnerung fehlt auch nichts.
                val blocked = remember(open, resumed) {
                    open.orEmpty().any { it.dueAt != null && it.leadMinutes != null && Reminders.blocked(this@MainActivity, it) }
                }
                if (blocked) BlockedHint()
                when (tab) {
                    Tab.OPEN -> open?.let { all -> OpenList(all.filter { Care.inOpenList(it, now) }, now, scope, snackbar) }
                    Tab.CALENDAR -> CalendarScreen(
                        open.orEmpty(), remember(done, history) { (done + history).distinctBy { it.id } },
                        // Rückt um Mitternacht von allein weiter.
                        today = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate(),
                        selected = LocalDate.ofEpochDay(day), onSelect = { day = it.toEpochDay() },
                    ) { AgendaRow(it, now) { complete(it.todo, scope, snackbar) } }
                    Tab.CARE -> open?.let { all ->
                        CareScreen(
                            all.filter { it.area != Area.NONE }, history, now,
                            onOpen = { startActivity(EditorActivity.edit(this@MainActivity, it.id)) },
                            onDone = { complete(it, scope, snackbar) },
                            onAdd = { startActivity(EditorActivity.newCare(this@MainActivity, it)) },
                        )
                    }
                    Tab.TEMPLATES -> TemplateList(templates, scope, snackbar)
                    Tab.DONE -> DoneList(done, now, scope)
                }
            }
        }

        if (confirmClear) {
            AlertDialog(
                onDismissRequest = { confirmClear = false },
                title = { Text("Erledigte löschen?") },
                text = { Text("Alle erledigten Todos werden endgültig entfernt. Der Verlauf laufender Wartungen bleibt erhalten.") },
                confirmButton = {
                    TextButton(onClick = {
                        confirmClear = false
                        scope.launch { app.repo.clearDone() }
                    }) { Text("Löschen") }
                },
                dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Abbrechen") } },
            )
        }
    }

    @Composable
    private fun BlockedHint() = Row(
        Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth()
            .background(MaterialTheme.colorScheme.errorContainer, RoundedCornerShape(20.dp)).padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "Benachrichtigungen sind aus, du wirst nicht erinnert.", style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.weight(1f).padding(vertical = 12.dp),
        )
        TextButton(onClick = {
            startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName),
            )
        }) { Text("Einschalten", color = MaterialTheme.colorScheme.onErrorContainer) }
    }

    @Composable
    private fun OpenList(todos: List<Todo>, now: Long, scope: CoroutineScope, snackbar: SnackbarHostState) {
        if (todos.isEmpty()) return Empty("Nichts offen. Tippe auf „Neues Todo“ oder nimm eine Vorlage.")
        val zone = ZoneId.systemDefault()
        val tomorrow = LocalDate.now(zone).plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val groups = todos.groupBy {
            when {
                it.dueAt == null -> "Ohne Zeit"
                it.dueAt < now -> "Überfällig"
                it.dueAt < tomorrow -> "Heute"
                else -> "Demnächst"
            }
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 88.dp)) {
            listOf("Überfällig", "Heute", "Demnächst", "Ohne Zeit").forEach { name ->
                groups[name]?.let { group ->
                    header(name)
                    items(group, key = { it.id }) { todo ->
                        TodoRow(todo, now, Modifier.animateItem()) { complete(todo, scope, snackbar) }
                    }
                }
            }
        }
    }

    private fun complete(todo: Todo, scope: CoroutineScope, snackbar: SnackbarHostState) {
        scope.launch {
            val doneId = app.repo.complete(todo.id, todo.dueAt) ?: return@launch
            snackbar.currentSnackbarData?.dismiss()
            val answer = snackbar.showSnackbar("Erledigt", "Rückgängig", duration = SnackbarDuration.Short)
            if (answer == SnackbarResult.ActionPerformed) app.repo.reopen(doneId)
        }
    }

    private fun LazyListScope.header(name: String) = item(key = "header-$name") {
        Text(
            name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 20.dp, top = 16.dp, bottom = 4.dp),
        )
    }

    @Composable
    private fun TodoRow(todo: Todo, now: Long, modifier: Modifier, onDone: () -> Unit) {
        Row(
            modifier.fillMaxWidth().clickable { startActivity(EditorActivity.edit(this, todo.id)) }
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(false, { onDone() }, Modifier.semantics { contentDescription = "${todo.title} erledigen" })
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(todo.title, style = MaterialTheme.typography.bodyLarge)
                val info = listOfNotNull(
                    todo.area.label.takeIf { it.isNotEmpty() },
                    todo.dueAt?.let { Labels.due(it, now, ZoneId.systemDefault()) },
                    Labels.repeat(todo.repeat).takeIf { it.isNotEmpty() },
                    todo.note.takeIf { it.isNotBlank() },
                ).joinToString(" · ")
                if (info.isNotEmpty()) {
                    Text(
                        info, style = MaterialTheme.typography.bodySmall, maxLines = 2,
                        color = if (todo.dueAt != null && todo.dueAt < now) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    /** Zeile im Kalender: abhaken lässt sich nur der nächste Termin. */
    @Composable
    private fun AgendaRow(item: AgendaItem, now: Long, onDone: () -> Unit) {
        val todo = item.todo
        if (!item.planned && !item.done) return TodoRow(todo, now, Modifier, onDone)
        val time = Labels.time(item.at, ZoneId.systemDefault())
        Row(
            Modifier.fillMaxWidth().clickable(enabled = !item.done) { startActivity(EditorActivity.edit(this, todo.id)) }
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                if (item.done) Icons.Default.Check else Icons.Default.Refresh, null,
                Modifier.padding(horizontal = 12.dp), tint = MaterialTheme.colorScheme.outline,
            )
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(todo.title, textDecoration = if (item.done) TextDecoration.LineThrough else null)
                Text(
                    if (item.done) "Erledigt um $time" else "$time · ${Labels.repeat(todo.repeat)}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    @Composable
    private fun DoneList(todos: List<Todo>, now: Long, scope: CoroutineScope) {
        if (todos.isEmpty()) return Empty("Hier landet, was du abhakst.")
        LazyColumn(Modifier.fillMaxSize()) {
            items(todos, key = { it.id }) { todo ->
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        true, { scope.launch { app.repo.reopen(todo.id) } },
                        Modifier.semantics { contentDescription = "${todo.title} wieder öffnen" },
                    )
                    Column(Modifier.weight(1f)) {
                        Text(todo.title, textDecoration = TextDecoration.LineThrough)
                        Text(
                            "Erledigt: ${Labels.due(todo.doneAt ?: 0, now, ZoneId.systemDefault())}",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun TemplateList(templates: List<Template>, scope: CoroutineScope, snackbar: SnackbarHostState) {
        if (templates.isEmpty()) return Empty("Noch keine Vorlagen. Lege eine für Notizen oder wiederkehrende Todos an.")
        val (recurring, quick) = templates.partition { it.repeat.repeats }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 88.dp)) {
            listOf("Schnelle Einträge" to quick, "Wiederkehrende Todos" to recurring).forEach { (name, group) ->
                if (group.isEmpty()) return@forEach
                header(name)
                items(group, key = { it.id }) { t ->
                    Row(
                        Modifier.fillMaxWidth()
                            .clickable {
                                if (t.instant) {
                                    scope.launch {
                                        app.repo.use(t)
                                        snackbar.currentSnackbarData?.dismiss()
                                        snackbar.showSnackbar("„${t.name}“ angelegt")
                                    }
                                } else {
                                    startActivity(EditorActivity.fromTemplate(this@MainActivity, t.id))
                                }
                            }
                            .padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(t.name, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                Labels.template(t), style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { startActivity(EditorActivity.editTemplate(this@MainActivity, t.id)) }) {
                            Icon(Icons.Default.Edit, "${t.name} bearbeiten")
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun Empty(text: String) = Box(Modifier.fillMaxSize().padding(40.dp), contentAlignment = Alignment.Center) {
        Text(text, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }

    companion object {
        private const val SHOW_CARE = "care"

        /** Öffnet die App im Bereich „Haus & Auto“. */
        fun care(context: Context): Intent =
            Intent(context, MainActivity::class.java).setData("todo://care".toUri()).putExtra(SHOW_CARE, true)
    }
}
