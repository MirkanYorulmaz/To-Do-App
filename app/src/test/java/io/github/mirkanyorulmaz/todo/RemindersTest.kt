package io.github.mirkanyorulmaz.todo

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import io.github.mirkanyorulmaz.todo.data.Settings
import io.github.mirkanyorulmaz.todo.data.Todo
import io.github.mirkanyorulmaz.todo.reminder.Reminders
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 35])
class RemindersTest {
    private val app = ApplicationProvider.getApplicationContext<App>()
    private val manager = app.getSystemService(NotificationManager::class.java)

    private val still = Todo(title = "Tee abgießen", vibrate = false)
    private val vibrating = still.copy(vibrate = true)
    private val standard = still.copy(vibrate = null)

    private fun ids() = manager.notificationChannels.map { it.id }.toSet()

    @Test fun blockedAppIsNoticed() {
        shadowOf(manager).setNotificationsEnabled(true)
        assertFalse(Reminders.blocked(app, standard))
        shadowOf(manager).setNotificationsEnabled(false)
        assertTrue(Reminders.blocked(app, standard))
    }

    @Test fun blockedChannelIsNoticedOnlyWhereItCounts() {
        shadowOf(manager).setNotificationsEnabled(true)
        manager.notificationChannels.single { it.shouldVibrate() }.importance = NotificationManager.IMPORTANCE_NONE
        assertTrue(Reminders.blocked(app, vibrating))
        assertFalse(Reminders.blocked(app, still))
        assertFalse(Reminders.blocked(app, standard))
        app.settings.setVibrate(true)
        assertTrue(Reminders.blocked(app, standard))
    }

    /** Die eigene Wahl eines Todos geht vor, sonst gilt die Einstellung. */
    @Test fun everyTodoVibratesAsChosen() {
        fun vibrates(todo: Todo): Boolean {
            val now = System.currentTimeMillis()
            app.getSharedPreferences("reminders", Context.MODE_PRIVATE).edit(commit = true) { putLong("last_sweep", now - 60_000) }
            shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
            Reminders.sweep(app, listOf(todo.copy(id = 7, dueAt = now - 1_000, updatedAt = now - 90_000)))
            val shown = manager.activeNotifications.single { it.id == 7 }
            return manager.getNotificationChannel(shown.notification.channelId).shouldVibrate()
        }
        listOf(false, true).forEach { default ->
            app.settings.setVibrate(default)
            assertTrue(vibrates(vibrating))
            assertFalse(vibrates(still))
            assertEquals(default, vibrates(standard))
        }
    }

    @Test fun vibrationSettingIsRemembered() {
        assertFalse(app.settings.vibrate.value)
        app.settings.setVibrate(true)
        assertTrue(Settings(app).vibrate.value)
    }

    /** Version 1.1.67 hatte einen einzigen Kanal mit wechselnder Kennung. */
    private fun fromOldVersion(vibrate: Boolean, level: Int = NotificationManager.IMPORTANCE_HIGH) {
        ids().forEach(manager::deleteNotificationChannel)
        manager.createNotificationChannel(
            NotificationChannel("reminders_1798545806920", "Erinnerungen", level).apply {
                enableVibration(vibrate)
                setSound(null, null)
            },
        )
    }

    @Test fun updateKeepsVibrationAndShownReminders() {
        val fresh = ids()
        fromOldVersion(vibrate = true)
        manager.notify(
            7, Notification.Builder(app, "reminders_1798545806920").setSmallIcon(R.drawable.ic_check).setContentTitle("Tee abgießen").build(),
        )
        Reminders.createChannels(app)
        assertEquals(fresh, ids())
        assertTrue(app.settings.vibrate.value)
        val shown = manager.activeNotifications.single()
        assertEquals(7, shown.id)
        assertTrue(manager.getNotificationChannel(shown.notification.channelId).shouldVibrate())
        assertEquals("Tee abgießen", shown.notification.extras.getString(Notification.EXTRA_TITLE))

        // Der nächste Start der App ändert nichts daran.
        app.settings.setVibrate(false)
        Reminders.createChannels(app)
        assertEquals(fresh, ids())
        assertFalse(app.settings.vibrate.value)
    }

    @Test fun updateKeepsBlock() {
        fromOldVersion(vibrate = false, NotificationManager.IMPORTANCE_NONE)
        Reminders.createChannels(app)
        assertFalse(app.settings.vibrate.value)
        assertTrue(Reminders.blocked(app, still))
        assertTrue(Reminders.blocked(app, vibrating))
    }
}
