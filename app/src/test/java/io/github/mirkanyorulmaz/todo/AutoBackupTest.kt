package io.github.mirkanyorulmaz.todo

import android.app.job.JobScheduler
import android.content.Context
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsProvider
import androidx.test.core.app.ApplicationProvider
import io.github.mirkanyorulmaz.todo.backup.AutoBackup
import io.github.mirkanyorulmaz.todo.data.BackupError
import io.github.mirkanyorulmaz.todo.data.BackupException
import io.github.mirkanyorulmaz.todo.data.BackupFile
import io.github.mirkanyorulmaz.todo.data.Todo
import java.io.File
import java.io.FileNotFoundException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog

/** Ordner des Handys als einfaches Verzeichnis. */
class FakeDocuments : DocumentsProvider() {
    override fun onCreate() = true
    override fun queryRoots(projection: Array<out String>?): Cursor = MatrixCursor(emptyArray())
    override fun queryDocument(id: String, projection: Array<out String>?): Cursor = MatrixCursor(emptyArray())
    override fun queryChildDocuments(id: String, projection: Array<out String>?, order: String?): Cursor {
        if (broken) throw FileNotFoundException(id)
        return MatrixCursor(arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME)).apply { dir.list()!!.forEach { addRow(arrayOf(it)) } }
    }
    override fun isChildDocument(parent: String, id: String) = true

    override fun createDocument(parent: String, mime: String, name: String): String {
        if (broken) throw FileNotFoundException("kein Platz")
        var file = File(dir, name)
        if (file.exists()) file = File(dir, "$name (1)")
        file.createNewFile()
        return file.name
    }

    override fun openDocument(id: String, mode: String, signal: CancellationSignal?): ParcelFileDescriptor {
        val file = File(dir, id)
        if (broken || !file.exists()) throw FileNotFoundException(id)
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.parseMode(mode))
    }

    companion object {
        lateinit var dir: File
        var broken = false
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AutoBackupTest {
    private val app = ApplicationProvider.getApplicationContext<App>()
    private val folder: Uri = DocumentsContract.buildTreeDocumentUri("test.documents", "root")
    private val files get() = FakeDocuments.dir.listFiles()!!.toList()
    private val prefs get() = app.getSharedPreferences(AutoBackup.PREFS, Context.MODE_PRIVATE)

    /** Nennt bei einem Fehler auch den Grund. */
    private fun assertWorked() {
        val reasons = ShadowLog.getLogsForTag(AutoBackup.TAG).mapNotNull { it.throwable?.stackTraceToString() }
        assertFalse(reasons.joinToString(), app.autoBackup.state.value.failed)
    }

    private fun run(block: suspend () -> Unit) = runBlocking { block() }

    @Before fun setUp() {
        FakeDocuments.dir = File(app.cacheDir, "docs").apply { mkdirs() }
        FakeDocuments.broken = false
        val info = ProviderInfo().apply {
            authority = "test.documents"
            exported = true
            grantUriPermissions = true
            readPermission = android.Manifest.permission.MANAGE_DOCUMENTS
            writePermission = android.Manifest.permission.MANAGE_DOCUMENTS
        }
        Robolectric.buildContentProvider(FakeDocuments::class.java).create(info)
        runBlocking {
            app.repo.seed()
            app.repo.save(Todo(title = "Paket abholen"))
        }
    }

    @After fun tearDown() {
        FakeDocuments.dir.deleteRecursively()
    }

    @Test fun savesAtOnceAndThenDaily() = run {
        app.autoBackup.enable(folder, null)
        assertWorked()
        assertEquals(app.repo.snapshot().todos.single().title, BackupFile.read(files.single().readText()).data.todos.single().title)
        val job = app.getSystemService(JobScheduler::class.java).allPendingJobs.single()
        assertTrue(job.isPeriodic && job.isPersisted)
        assertEquals(24 * 3_600_000L, job.intervalMillis)
    }

    @Test fun sameDayReusesTheFile() = run {
        app.autoBackup.enable(folder, null)
        app.repo.save(Todo(title = "x".repeat(500)))
        app.autoBackup.run()
        app.repo.dao.open().filter { it.title.length == 500 }.forEach { app.repo.delete(it.id) }
        // Kürzerer Inhalt darf keine Reste des längeren hinterlassen.
        app.autoBackup.run()
        assertEquals(1, BackupFile.read(files.single().readText()).data.todos.size)
    }

    @Test fun simultaneousRunsCreateOneFile() = run {
        app.autoBackup.enable(folder, null)
        files.single().delete()
        coroutineScope { repeat(8) { launch(Dispatchers.IO) { app.autoBackup.run() } } }
        assertWorked()
        assertEquals(1, files.size)
    }

    @Test fun deletedFileIsCreatedAgain() = run {
        app.autoBackup.enable(folder, null)
        files.single().delete()
        app.autoBackup.run()
        assertWorked()
        assertEquals(1, files.size)
    }

    @Test fun foreignFilesAreNeverTouched() = run {
        app.autoBackup.enable(folder, null)
        val name = files.single().name
        app.autoBackup.disable()
        files.single().writeText("alt")
        app.autoBackup.enable(folder, null)
        assertEquals("alt", File(FakeDocuments.dir, name).readText())
        assertEquals(2, files.size)
    }

    @Test fun passwordEncryptsAndIsNotStored() = run {
        app.autoBackup.enable(folder, "sehr geheim")
        val text = files.single().readText()
        assertFalse(text.contains("Paket"))
        assertEquals("Paket abholen", BackupFile.read(text, "sehr geheim").data.todos.single().title)
        assertTrue(app.autoBackup.state.value.encrypted)
        assertTrue(prefs.all.values.none { it.toString().contains("geheim") })
        try {
            BackupFile.read(text)
            throw AssertionError("ohne Passwort lesbar")
        } catch (e: BackupException) {
            assertEquals(BackupError.PASSWORD_NEEDED, e.error)
        }
    }

    @Test fun failureIsShownAndRecovers() = run {
        FakeDocuments.broken = true
        app.autoBackup.enable(folder, null)
        assertTrue(app.autoBackup.state.value.failed)
        assertEquals(0L, app.autoBackup.state.value.lastAt)
        FakeDocuments.broken = false
        app.autoBackup.run()
        assertWorked()
        assertTrue(app.autoBackup.state.value.lastAt > 0)
    }

    @Test fun switchingOffForgetsEverything() = run {
        app.autoBackup.enable(folder, "sehr geheim")
        app.autoBackup.disable()
        assertNull(app.autoBackup.state.value.folder)
        assertTrue(prefs.all.isEmpty())
        assertTrue(app.getSystemService(JobScheduler::class.java).allPendingJobs.isEmpty())
        app.autoBackup.run()
        assertEquals(1, files.size)
    }

    @Test fun olderFilesAreReportedWithPassword() = run {
        File(FakeDocuments.dir, "urlaub.jpg").createNewFile()
        assertFalse(app.autoBackup.enable(folder, "sehr geheim"))
        app.autoBackup.disable()
        files.forEach { it.delete() }

        assertFalse(app.autoBackup.enable(folder, null))
        app.autoBackup.disable()
        val before = files.map { it.name to it.readText() }
        assertTrue(app.autoBackup.enable(folder, "sehr geheim"))
        // Nur ein Hinweis, gelöscht oder geändert wird nichts.
        before.forEach { (name, text) -> assertEquals(text, File(FakeDocuments.dir, name).readText()) }
    }

    @Test fun unreadableFolderDoesNotCrash() = run {
        FakeDocuments.broken = true
        assertFalse(app.autoBackup.enable(folder, "sehr geheim"))
        assertTrue(app.autoBackup.state.value.failed)
    }
}
