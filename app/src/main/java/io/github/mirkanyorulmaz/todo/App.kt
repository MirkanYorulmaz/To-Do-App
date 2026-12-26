package io.github.mirkanyorulmaz.todo

import android.app.Application
import android.content.Context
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

    override fun onCreate() {
        super.onCreate()
        settings = Settings(this)
        repo = Repo(this)
        Reminders.createChannel(this)
        scope.launch { repo.seed() }
    }
}

val Context.app get() = applicationContext as App
