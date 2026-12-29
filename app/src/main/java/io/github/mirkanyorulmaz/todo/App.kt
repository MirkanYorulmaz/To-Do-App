package io.github.mirkanyorulmaz.todo

import android.app.Application
import android.content.Context
import io.github.mirkanyorulmaz.todo.backup.AutoBackup
import io.github.mirkanyorulmaz.todo.data.Repo
import io.github.mirkanyorulmaz.todo.data.Settings
import io.github.mirkanyorulmaz.todo.reminder.Reminders
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class App : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    lateinit var repo: Repo
        private set

    lateinit var settings: Settings
        private set

    lateinit var autoBackup: AutoBackup
        private set

    /**
     * Fertige Sicherung und Passwort, während die Dateiauswahl offen ist. Bewusst nur im Speicher,
     * damit Android sie nicht zusammen mit dem Bildschirmzustand ablegt.
     */
    var pendingExport: String? = null
    var pendingPassword: String? = null

    override fun onCreate() {
        super.onCreate()
        settings = Settings(this)
        repo = Repo(this)
        autoBackup = AutoBackup(this, repo)
        Reminders.createChannels(this)
        scope.launch { repo.seed() }
    }
}

val Context.app get() = applicationContext as App
