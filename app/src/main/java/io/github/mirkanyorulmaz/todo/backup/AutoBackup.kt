package io.github.mirkanyorulmaz.todo.backup

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import android.util.Log
import androidx.core.content.edit
import androidx.core.net.toUri
import io.github.mirkanyorulmaz.todo.app
import io.github.mirkanyorulmaz.todo.data.BackupException
import io.github.mirkanyorulmaz.todo.data.BackupFile
import io.github.mirkanyorulmaz.todo.data.BackupKey
import io.github.mirkanyorulmaz.todo.data.Labels
import io.github.mirkanyorulmaz.todo.data.Repo
import java.io.IOException
import java.time.LocalDate
import java.util.Base64
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class AutoBackupState(val folder: Uri? = null, val encrypted: Boolean = false, val lastAt: Long = 0, val failed: Boolean = false)

/**
 * Tägliche Sicherung in einen gewählten Ordner. Je Wochentag gibt es eine Datei, die nach einer
 * Woche überschrieben wird. Angefasst werden nur Dateien, die die App selbst angelegt hat.
 */
class AutoBackup(private val context: Context, private val repo: Repo) {
    // Eigene Datei, die von der Android-Sicherung ausgenommen ist: Sie enthält den Schlüssel, nie das Passwort.
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    /** Android startet den täglichen Auftrag gern sofort, also gleichzeitig mit der ersten Sicherung. */
    private val lock = Mutex()
    private val current = MutableStateFlow(load())
    val state: StateFlow<AutoBackupState> = current.asStateFlow()

    private fun load() = AutoBackupState(
        folder = prefs.getString(FOLDER, null)?.toUri(),
        encrypted = prefs.contains(KEY),
        lastAt = prefs.getLong(LAST, 0),
        failed = prefs.getBoolean(FAILED, false),
    )

    /**
     * Schaltet ein und sichert sofort einmal. Rechnet den Schlüssel aus, also nicht im UI-Thread aufrufen.
     * Liefert true, wenn trotz Passwort noch ältere Sicherungen im Ordner liegen, die ungeschützt sein könnten.
     */
    suspend fun enable(folder: Uri, password: String?): Boolean {
        val key = password?.let(BackupKey::create)
        val older = key != null && hasBackups(folder)
        lock.withLock { configure(folder, key) }
        schedule()
        run()
        return older
    }

    private fun hasBackups(folder: Uri): Boolean = try {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(folder, DocumentsContract.getTreeDocumentId(folder))
        val name = DocumentsContract.Document.COLUMN_DISPLAY_NAME
        context.contentResolver.query(children, arrayOf(name), Bundle.EMPTY, null)?.use { rows ->
            generateSequence { if (rows.moveToNext()) rows.getString(0).orEmpty() else null }.any { it.startsWith(NAME) }
        } ?: false
    } catch (e: RuntimeException) {
        // Nur ein Hinweis: Ob der Ordner nutzbar ist, zeigt gleich die erste Sicherung.
        Log.w(TAG, "Ordner nicht lesbar", e)
        false
    }

    private fun configure(folder: Uri, key: BackupKey?) {
        context.contentResolver.takePersistableUriPermission(folder, ACCESS)
        if (state.value.folder != folder) release()
        prefs.edit(commit = true) {
            if (state.value.folder != folder) clear()
            putString(FOLDER, folder.toString())
            remove(KEY).remove(SALT).remove(ITERATIONS)
            if (key != null) {
                putString(KEY, Base64.getEncoder().encodeToString(key.bytes))
                putString(SALT, Base64.getEncoder().encodeToString(key.salt))
                putInt(ITERATIONS, key.iterations)
            }
        }
        current.value = load()
    }

    /** Schaltet aus; vorhandene Sicherungen bleiben liegen. */
    suspend fun disable() = lock.withLock {
        context.getSystemService(JobScheduler::class.java).cancel(JOB)
        release()
        prefs.edit(commit = true) { clear() }
        current.value = load()
    }

    private fun release() {
        val folder = state.value.folder ?: return
        try {
            context.contentResolver.releasePersistableUriPermission(folder, ACCESS)
        } catch (_: SecurityException) {
            // Der Zugriff wurde schon in den Android-Einstellungen entzogen.
        }
    }

    private fun schedule() {
        val job = JobInfo.Builder(JOB, ComponentName(context, BackupJob::class.java))
            .setPeriodic(24 * 3_600_000L).setPersisted(true).build()
        context.getSystemService(JobScheduler::class.java).schedule(job)
    }

    suspend fun run() = lock.withLock {
        val folder = state.value.folder ?: return@withLock
        val now = System.currentTimeMillis()
        val failed = try {
            write(folder, BackupFile.write(repo.snapshot(), now, key()))
            false
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Ordner gelöscht, Zugriff entzogen, Speicher voll, Bestand zu groß: in den Einstellungen anzeigen, nicht abstürzen.
            if (e !is IOException && e !is BackupException && e !is SecurityException && e !is IllegalArgumentException && e !is IllegalStateException) throw e
            Log.w(TAG, "Sicherung fehlgeschlagen", e)
            true
        }
        prefs.edit(commit = true) {
            putBoolean(FAILED, failed)
            if (!failed) putLong(LAST, now)
        }
        current.value = load()
    }

    private fun key(): BackupKey? {
        val bytes = prefs.getString(KEY, null) ?: return null
        val decoder = Base64.getDecoder()
        return BackupKey(decoder.decode(bytes), decoder.decode(prefs.getString(SALT, "")), prefs.getInt(ITERATIONS, 0))
    }

    private fun write(folder: Uri, text: String) {
        val resolver = context.contentResolver
        val day = Labels.days[LocalDate.now().dayOfWeek.ordinal]
        val slot = FILE + day
        val existing = prefs.getString(slot, null)?.toUri()
        if (existing != null) {
            try {
                return overwrite(existing, text)
            } catch (_: IOException) {
                // Von Hand gelöscht: unten neu anlegen.
            } catch (_: SecurityException) {
            } catch (_: IllegalArgumentException) {
            }
        }
        val parent = DocumentsContract.buildDocumentUriUsingTree(folder, DocumentsContract.getTreeDocumentId(folder))
        val created = DocumentsContract.createDocument(resolver, parent, MIME, "$NAME$day.json")
            ?: throw IOException("Datei nicht angelegt")
        overwrite(created, text)
        prefs.edit(commit = true) { putString(slot, created.toString()) }
    }

    private fun overwrite(file: Uri, text: String) {
        val stream = context.contentResolver.openOutputStream(file, "wt") ?: throw IOException("Datei nicht beschreibbar")
        stream.use { it.write(text.toByteArray()) }
    }

    companion object {
        const val MIME = "application/json"
        const val TAG = "AutoBackup"
        private const val NAME = "todo-sicherung-"
        const val PREFS = "auto_backup"
        private const val JOB = 1
        private const val ACCESS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        private const val FOLDER = "folder"
        private const val KEY = "key"
        private const val SALT = "salt"
        private const val ITERATIONS = "iterations"
        private const val LAST = "last"
        private const val FAILED = "failed"
        private const val FILE = "file_"
    }
}

class BackupJob : JobService() {
    private var running: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        running = app.scope.launch {
            app.autoBackup.run()
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        running?.cancel()
        return true
    }
}
