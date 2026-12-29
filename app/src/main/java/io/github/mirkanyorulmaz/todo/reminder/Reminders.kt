package io.github.mirkanyorulmaz.todo.reminder

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.net.toUri
import io.github.mirkanyorulmaz.todo.R
import io.github.mirkanyorulmaz.todo.app
import io.github.mirkanyorulmaz.todo.data.Area
import io.github.mirkanyorulmaz.todo.data.Care
import io.github.mirkanyorulmaz.todo.data.Labels
import io.github.mirkanyorulmaz.todo.data.Schedule
import io.github.mirkanyorulmaz.todo.data.Todo
import io.github.mirkanyorulmaz.todo.ui.MainActivity
import java.time.ZoneId
import kotlinx.coroutines.launch

/**
 * Es gibt immer nur einen Systemalarm: den für die nächste Erinnerung. Löst er aus,
 * meldet [sweep] alles, was seit dem letzten Durchlauf fällig wurde. So geht auch
 * nichts verloren, wenn das Handy zwischendurch aus war.
 */
object Reminders {
    private const val CHANNEL = "reminders"
    private const val NAME = "Erinnerungen"
    private const val LAST_SWEEP = "last_sweep"

    private fun manager(context: Context) = context.getSystemService(NotificationManager::class.java)

    /** Der neueste Kanal; seine Kennung wechselt mit jedem [setVibration]. */
    private fun channel(context: Context): NotificationChannel? =
        manager(context).notificationChannels.filter { it.id.startsWith(CHANNEL) }.maxByOrNull { it.id }

    fun createChannel(context: Context) {
        if (channel(context) != null) return
        manager(context).createNotificationChannel(NotificationChannel(CHANNEL, NAME, NotificationManager.IMPORTANCE_HIGH))
    }

    /** Fragt den Kanal selbst, denn die Vibration lässt sich auch in den Android-Einstellungen ändern. */
    fun vibrates(context: Context) = channel(context)?.shouldVibrate() == true

    /**
     * Android übernimmt eine geänderte Vibration nur für einen neuen Kanal. Unter einer schon benutzten
     * Kennung kämen die alten Einstellungen zurück, deshalb bekommt jeder Kanal eine eigene.
     */
    fun setVibration(context: Context, on: Boolean) {
        val manager = manager(context)
        val old = channel(context)
        if (old?.shouldVibrate() == on) return
        val new = NotificationChannel(
            "${CHANNEL}_${System.currentTimeMillis()}", NAME, old?.importance ?: NotificationManager.IMPORTANCE_HIGH,
        )
        if (old != null) {
            // Was der Nutzer in Android eingestellt hat, bleibt.
            new.setSound(old.sound, old.audioAttributes)
            new.enableLights(old.shouldShowLights())
            new.lightColor = old.lightColor
            new.lockscreenVisibility = old.lockscreenVisibility
            new.setShowBadge(old.canShowBadge())
        }
        new.enableVibration(on)
        manager.createNotificationChannel(new)

        // Mit dem alten Kanal verschwänden auch seine Benachrichtigungen, also vorher umziehen.
        manager.activeNotifications.filter { it.notification.channelId.orEmpty().startsWith(CHANNEL) }.forEach {
            val moved = Notification.Builder.recoverBuilder(context, it.notification).setChannelId(new.id).setOnlyAlertOnce(true)
            manager.notify(it.tag, it.id, moved.build())
        }
        manager.notificationChannels.filter { it.id.startsWith(CHANNEL) && it.id != new.id }
            .forEach { manager.deleteNotificationChannel(it.id) }
    }

    /** Hat der Nutzer die Benachrichtigungen der App oder nur die Erinnerungen abgeschaltet? */
    fun blocked(context: Context): Boolean {
        val manager = NotificationManagerCompat.from(context)
        return !manager.areNotificationsEnabled() || channel(context)?.importance == NotificationManager.IMPORTANCE_NONE
    }

    fun sweep(context: Context, open: List<Todo>) {
        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        val prefs = context.getSharedPreferences("reminders", Context.MODE_PRIVATE)
        // minOf: falls die Uhr zurückgestellt wurde.
        val last = minOf(prefs.getLong(LAST_SWEEP, now), now)

        open.filter { Schedule.reminderDue(it, last, now, zone) }.forEach { notify(context, it, now, zone) }
        prefs.edit(commit = true) { putLong(LAST_SWEEP, now) }

        val alarms = context.getSystemService(AlarmManager::class.java)
        val pending = PendingIntent.getBroadcast(
            context, 0, Intent(context, ReminderReceiver::class.java).setAction(ReminderReceiver.SWEEP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val next = open.mapNotNull { Schedule.nextReminder(it, now, zone) }.minOrNull()
        when {
            next == null -> alarms.cancel(pending)
            Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms() ->
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pending)
            else -> alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pending)
        }
    }

    fun cancel(context: Context, id: Long) = NotificationManagerCompat.from(context).cancel(id.toInt())

    private fun notify(context: Context, todo: Todo, now: Long, zone: ZoneId) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val open = PendingIntent.getActivity(
            context, todo.id.toInt(), Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val text = listOfNotNull(
            todo.dueAt?.let { Labels.due(it, now, zone) },
            todo.note.takeIf { it.isNotBlank() },
        ).joinToString(" · ")
        val notification = NotificationCompat.Builder(context, channel(context)?.id ?: CHANNEL)
            .setSmallIcon(R.drawable.ic_check)
            .setContentTitle(todo.title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(open)
            .addAction(0, "Erledigt", action(context, ReminderReceiver.DONE, todo, 0))
            .apply {
                // Eine Wartung verschiebt man eher um Tage als um Minuten.
                val delays = if (todo.area == Area.NONE) listOf("+10 Min." to 10, "+1 Std." to 60)
                else listOf("+1 Tag" to Care.DAY, "+1 Woche" to Care.WEEK)
                delays.forEach { (name, minutes) -> addAction(0, name, action(context, ReminderReceiver.SNOOZE, todo, minutes)) }
            }
            .build()
        NotificationManagerCompat.from(context).notify(todo.id.toInt(), notification)
    }

    private fun action(context: Context, action: String, todo: Todo, minutes: Int): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java)
            .setAction(action)
            .setData("todo://${todo.id}/$minutes".toUri())
            .putExtra("id", todo.id)
            .putExtra("due", todo.dueAt ?: 0L)
            .putExtra("minutes", minutes)
        return PendingIntent.getBroadcast(
            context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action !in ALLOWED_ACTIONS) return

        val result = goAsync()
        val app = context.app
        app.scope.launch {
            try {
                val id = intent.getLongExtra("id", 0)
                when (action) {
                    DONE -> app.repo.complete(id, intent.getLongExtra("due", 0).takeIf { it != 0L })
                    SNOOZE -> app.repo.snooze(id, intent.getIntExtra("minutes", 10))
                    // Alarm, Neustart, Zeit- oder Zonenwechsel, App-Update
                    else -> app.repo.sync()
                }
            } finally {
                result.finish()
            }
        }
    }

    companion object {
        const val SWEEP = "io.github.mirkanyorulmaz.todo.SWEEP"
        const val DONE = "io.github.mirkanyorulmaz.todo.DONE"
        const val SNOOZE = "io.github.mirkanyorulmaz.todo.SNOOZE"

        private val ALLOWED_ACTIONS = setOf(
            SWEEP,
            DONE,
            SNOOZE,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_LOCALE_CHANGED,
            Intent.ACTION_DATE_CHANGED,
        )
    }
}
