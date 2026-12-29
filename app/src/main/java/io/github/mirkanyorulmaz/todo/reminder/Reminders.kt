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
    private const val OLD_CHANNEL = "reminders"
    private const val LAST_SWEEP = "last_sweep"

    /**
     * Ob es vibriert, legt Android je Kanal fest und lässt es nachträglich nicht ändern. Deshalb gibt es zwei
     * Kanäle, und jede Erinnerung nimmt den passenden.
     */
    fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        // Bis Version 1.1.67 gab es nur einen Kanal, dessen Kennung mit der Vibration wechselte.
        val old = manager.notificationChannels.filter { it.id.startsWith(OLD_CHANNEL) }
        val last = old.maxByOrNull { it.id }
        val vibrated = last?.shouldVibrate() == true
        if (vibrated) context.app.settings.setVibrate(true)

        manager.createNotificationChannels(listOf(true, false).map { channel(it, last) })
        if (last == null) return
        // Mit dem alten Kanal verschwänden auch seine Benachrichtigungen, also vorher umziehen.
        manager.activeNotifications.filter { it.notification.channelId.orEmpty().startsWith(OLD_CHANNEL) }.forEach {
            val moved = Notification.Builder.recoverBuilder(context, it.notification)
                .setChannelId(channelId(vibrated)).setOnlyAlertOnce(true)
            manager.notify(it.tag, it.id, moved.build())
        }
        old.forEach { manager.deleteNotificationChannel(it.id) }
    }

    /** Übernimmt aus [old], was der Nutzer in Android eingestellt hat. */
    private fun channel(vibrate: Boolean, old: NotificationChannel?) = NotificationChannel(
        channelId(vibrate), if (vibrate) "Erinnerungen mit Vibration" else "Erinnerungen ohne Vibration",
        old?.importance ?: NotificationManager.IMPORTANCE_HIGH,
    ).apply {
        enableVibration(vibrate)
        if (old != null) {
            setSound(old.sound, old.audioAttributes)
            enableLights(old.shouldShowLights())
            lightColor = old.lightColor
            lockscreenVisibility = old.lockscreenVisibility
            setShowBadge(old.canShowBadge())
        }
    }

    private fun channelId(vibrate: Boolean) = if (vibrate) "remind_vibrate" else "remind_still"

    private fun vibrates(context: Context, todo: Todo) = todo.vibrate ?: context.app.settings.vibrate.value

    /** Hat der Nutzer die Benachrichtigungen der App oder die Erinnerungen dieser Art abgeschaltet? */
    fun blocked(context: Context, todo: Todo): Boolean {
        val manager = NotificationManagerCompat.from(context)
        val channel = manager.getNotificationChannel(channelId(vibrates(context, todo)))
        return !manager.areNotificationsEnabled() || channel?.importance == NotificationManager.IMPORTANCE_NONE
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
        val notification = NotificationCompat.Builder(context, channelId(vibrates(context, todo)))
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
