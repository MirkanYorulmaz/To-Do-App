package io.github.mirkanyorulmaz.todo.ui

import android.content.ActivityNotFoundException
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.mirkanyorulmaz.todo.app
import io.github.mirkanyorulmaz.todo.backup.AutoBackup
import io.github.mirkanyorulmaz.todo.data.Area
import io.github.mirkanyorulmaz.todo.data.Backup
import io.github.mirkanyorulmaz.todo.data.BackupError
import io.github.mirkanyorulmaz.todo.data.BackupException
import io.github.mirkanyorulmaz.todo.data.BackupFile
import io.github.mirkanyorulmaz.todo.data.BackupKey
import io.github.mirkanyorulmaz.todo.data.Labels
import io.github.mirkanyorulmaz.todo.data.Merge
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Was nach der Eingabe eines neuen Passworts geschehen soll. */
private enum class Purpose { EXPORT, AUTO }

/** Sichern, Wiederherstellen und die tägliche Sicherung. */
@Composable
fun BackupSection(snackbar: SnackbarHostState) {
    val context = LocalContext.current
    val app = context.app
    val scope = rememberCoroutineScope()
    val zone = ZoneId.systemDefault()
    val auto by app.autoBackup.state.collectAsStateWithLifecycle()
    var ask by remember { mutableStateOf<Purpose?>(null) }
    var busy by remember { mutableStateOf(false) }
    // Eingelesene, noch verschlüsselte Datei
    var locked by remember { mutableStateOf<String?>(null) }
    var wrongPassword by remember { mutableStateOf(false) }
    var loaded by remember { mutableStateOf<Backup?>(null) }
    var olderFiles by remember { mutableStateOf(false) }

    fun say(text: String) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(text)
        }
    }

    /** Rechnet und liest im Hintergrund; [block] liefert eine Meldung oder null. */
    fun work(block: suspend () -> String?) {
        if (busy) return
        busy = true
        scope.launch {
            val message = try {
                withContext(Dispatchers.IO) { block() }
            } catch (_: IOException) {
                "Die Datei ließ sich nicht lesen oder schreiben."
            } catch (e: BackupException) {
                e.error.text
            } catch (_: SecurityException) {
                "Kein Zugriff auf diesen Speicherort."
            } finally {
                busy = false
            }
            message?.let(::say)
        }
    }

    val saveFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(AutoBackup.MIME)) { target ->
        val content = app.pendingExport
        app.pendingExport = null
        if (target == null) return@rememberLauncherForActivityResult
        work {
            if (content == null) {
                // Die App wurde inzwischen beendet. Nie stattdessen unverschlüsselt schreiben.
                runCatching { DocumentsContract.deleteDocument(context.contentResolver, target) }
                return@work "Das hat nicht geklappt. Bitte noch einmal sichern."
            }
            val stream = context.contentResolver.openOutputStream(target, "wt") ?: throw IOException()
            stream.use { it.write(content.toByteArray()) }
            "Sicherung gespeichert"
        }
    }

    fun read(text: String, password: String?): String? =
        try {
            loaded = BackupFile.read(text, password)
            locked = null
            null
        } catch (e: BackupException) {
            when (e.error) {
                BackupError.PASSWORD_NEEDED -> {
                    wrongPassword = false
                    locked = text
                    null
                }
                BackupError.WRONG_PASSWORD -> {
                    wrongPassword = true
                    null
                }
                else -> {
                    locked = null
                    e.error.text
                }
            }
        }

    val openFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { source: Uri? ->
        if (source == null) return@rememberLauncherForActivityResult
        work {
            try {
                read((context.contentResolver.openInputStream(source) ?: throw IOException()).use(BackupFile::load), null)
            } catch (e: BackupException) {
                e.error.text
            }
        }
    }

    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { folder: Uri? ->
        val pending = app.pendingPassword
        app.pendingPassword = null
        if (folder == null) return@rememberLauncherForActivityResult
        work {
            if (pending == null) return@work "Das hat nicht geklappt. Bitte noch einmal einschalten."
            olderFiles = app.autoBackup.enable(folder, pending.ifEmpty { null })
            if (app.autoBackup.state.value.failed) "In diesen Ordner kann die App nicht schreiben." else "Tägliche Sicherung eingeschaltet"
        }
    }

    fun openPicker(start: () -> Unit) = try {
        start()
    } catch (_: ActivityNotFoundException) {
        say("Auf diesem Handy fehlt eine Dateiverwaltung.")
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "Sichert Todos, Wartungen mit Verlauf und Vorlagen in eine Datei, auf Wunsch mit Passwort verschlüsselt.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FilledTonalButton(onClick = { ask = Purpose.EXPORT }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
            Text(if (busy) "Einen Moment …" else "Jetzt sichern")
        }
        OutlinedButton(
            onClick = { openPicker { openFile.launch(arrayOf("*/*")) } }, enabled = !busy, modifier = Modifier.fillMaxWidth(),
        ) { Text("Sicherung wiederherstellen") }
        Toggle(
            "Täglich automatisch sichern",
            when {
                auto.folder == null -> "In einen Ordner deiner Wahl, die letzten sieben Tage bleiben erhalten"
                auto.failed -> "Letzte Sicherung fehlgeschlagen. Bitte aus- und wieder einschalten."
                else -> "Zuletzt ${Labels.due(auto.lastAt, System.currentTimeMillis(), zone)}" +
                    if (auto.encrypted) ", verschlüsselt" else ", ohne Passwort"
            },
            auto.folder != null,
        ) { on -> if (on) ask = Purpose.AUTO else scope.launch { app.autoBackup.disable() } }
    }

    ask?.let { purpose ->
        NewPasswordDialog(onDismiss = { ask = null }) { password ->
            ask = null
            when (purpose) {
                Purpose.EXPORT -> work {
                    app.pendingExport = BackupFile.write(
                        app.repo.snapshot(), System.currentTimeMillis(), password.ifEmpty { null }?.let(BackupKey::create),
                    )
                    withContext(Dispatchers.Main) { openPicker { saveFile.launch("todo-sicherung-${LocalDate.now()}.json") } }
                    null
                }
                Purpose.AUTO -> {
                    app.pendingPassword = password
                    openPicker { pickFolder.launch(null) }
                }
            }
        }
    }

    if (olderFiles) {
        AlertDialog(
            onDismissRequest = { olderFiles = false },
            title = { Text("Ältere Sicherungen im Ordner") },
            text = {
                Text(
                    "Das Passwort schützt nur neue Dateien. In diesem Ordner liegen noch ältere Sicherungen. " +
                        "Wurden sie ohne Passwort angelegt, kann sie jeder lesen. Lösche sie bei Bedarf in deiner Dateiverwaltung.",
                )
            },
            confirmButton = { TextButton(onClick = { olderFiles = false }) { Text("Verstanden") } },
        )
    }

    locked?.let { text ->
        PasswordDialog(wrongPassword, busy, onDismiss = { locked = null }) { work { read(text, it) } }
    }

    loaded?.let { backup ->
        RestoreDialog(backup, zone, onDismiss = { loaded = null }) { replace ->
            loaded = null
            scope.launch {
                val before = app.repo.snapshot()
                val now = System.currentTimeMillis()
                app.repo.merge { if (replace) Merge.replace(it, backup.data, now) else Merge.restore(it, backup.data, now) }
                val answer = snackbar.showSnackbar("Wiederhergestellt", "Rückgängig", duration = SnackbarDuration.Long)
                if (answer == SnackbarResult.ActionPerformed) app.repo.merge { before }
            }
        }
    }
}

@Composable
private fun PasswordField(label: String, value: String, error: String? = null, onChange: (String) -> Unit) = OutlinedTextField(
    value = value, onValueChange = onChange, label = { Text(label) }, singleLine = true,
    isError = error != null, supportingText = error?.let { { Text(it) } },
    visualTransformation = PasswordVisualTransformation(),
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
    modifier = Modifier.fillMaxWidth(),
)

/** Liefert das neue Passwort oder einen leeren Text für „ohne Passwort“. */
@Composable
private fun NewPasswordDialog(onDismiss: () -> Unit, onPick: (String) -> Unit) {
    var password by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    val short = password.length < BackupKey.MIN_PASSWORD
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Mit Passwort schützen?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Ein vergessenes Passwort lässt sich nicht zurücksetzen. Ohne Passwort kann jeder die Datei lesen, der sie bekommt.")
                PasswordField(
                    "Passwort", password, "Mindestens ${BackupKey.MIN_PASSWORD} Zeichen".takeIf { password.isNotEmpty() && short },
                ) { password = it }
                PasswordField(
                    "Passwort wiederholen", again, "Stimmt nicht überein".takeIf { again.isNotEmpty() && again != password },
                ) { again = it }
            }
        },
        confirmButton = {
            TextButton(onClick = { onPick(password) }, enabled = !short && password == again) { Text("Weiter") }
        },
        dismissButton = { TextButton(onClick = { onPick("") }, enabled = password.isEmpty()) { Text("Ohne Passwort") } },
    )
}

@Composable
private fun PasswordDialog(wrong: Boolean, busy: Boolean, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    var password by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Passwort der Sicherung") },
        text = { PasswordField("Passwort", password, BackupError.WRONG_PASSWORD.text.takeIf { wrong && !busy }) { password = it } },
        confirmButton = {
            TextButton(onClick = { onPick(password) }, enabled = password.isNotEmpty() && !busy) {
                Text(if (busy) "Einen Moment …" else "Öffnen")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}

@Composable
private fun RestoreDialog(backup: Backup, zone: ZoneId, onDismiss: () -> Unit, onRestore: (replace: Boolean) -> Unit) {
    var replace by remember { mutableStateOf(false) }
    val open = backup.data.todos.filter { it.doneAt == null }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Wiederherstellen") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Sicherung vom ${Labels.date(backup.createdAt, zone)}: ${open.count { it.area == Area.NONE }} offene Todos, " +
                        "${open.count { it.area != Area.NONE }} Wartungen, ${backup.data.templates.size} Vorlagen.",
                )
                ChipRow {
                    Choice("Ergänzen", !replace) { replace = false }
                    Choice("Alles ersetzen", replace) { replace = true }
                }
                Text(
                    if (replace) "Alles, was jetzt in der App steht, wird gelöscht und durch die Sicherung ersetzt."
                    else "Fehlendes kommt dazu. Gibt es einen Eintrag schon, bleibt die neuere Fassung.",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (replace) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { TextButton(onClick = { onRestore(replace) }) { Text(if (replace) "Ersetzen" else "Ergänzen") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}
