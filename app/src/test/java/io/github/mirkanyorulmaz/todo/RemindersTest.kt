package io.github.mirkanyorulmaz.todo

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import androidx.test.core.app.ApplicationProvider
import io.github.mirkanyorulmaz.todo.reminder.Reminders
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

    @Test fun blockedAppIsNoticed() {
        shadowOf(manager).setNotificationsEnabled(true)
        assertFalse(Reminders.blocked(app))
        shadowOf(manager).setNotificationsEnabled(false)
        assertTrue(Reminders.blocked(app))
    }

    @Test fun blockedChannelIsNoticed() {
        shadowOf(manager).setNotificationsEnabled(true)
        val id = manager.notificationChannels.single().id
        manager.deleteNotificationChannel(id)
        manager.createNotificationChannel(NotificationChannel(id, "Erinnerungen", NotificationManager.IMPORTANCE_NONE))
        assertTrue(Reminders.blocked(app))
    }

    @Test fun vibrationCanBeSwitched() {
        assertFalse(Reminders.vibrates(app))
        val ids = mutableSetOf(manager.notificationChannels.single().id)
        listOf(true, false, true).forEach { on ->
            Thread.sleep(2)
            Reminders.setVibration(app, on)
            assertEquals(on, Reminders.vibrates(app))
            // Eine alte Kennung brächte in Android die alten Einstellungen zurück.
            assertTrue(ids.add(manager.notificationChannels.single().id))
        }
        // Der nächste Start der App ändert nichts daran.
        Reminders.createChannel(app)
        assertEquals(1, manager.notificationChannels.size)
        assertTrue(Reminders.vibrates(app))
    }

    @Test fun switchingVibrationKeepsBlockAndSound() {
        val id = manager.notificationChannels.single().id
        manager.deleteNotificationChannel(id)
        // Unter der alten Kennung käme der alte Ton zurück.
        manager.createNotificationChannel(
            NotificationChannel("${id}_0", "Erinnerungen", NotificationManager.IMPORTANCE_NONE).apply { setSound(null, null) },
        )
        Reminders.setVibration(app, true)
        assertTrue(Reminders.blocked(app))
        assertNull(manager.notificationChannels.single().sound)
    }

    @Test fun switchingVibrationKeepsShownReminders() {
        val id = manager.notificationChannels.single().id
        manager.notify(7, Notification.Builder(app, id).setSmallIcon(R.drawable.ic_check).setContentTitle("Tee abgießen").build())
        Reminders.setVibration(app, true)
        val shown = manager.activeNotifications.single()
        assertEquals(7, shown.id)
        assertEquals(manager.notificationChannels.single().id, shown.notification.channelId)
        assertEquals("Tee abgießen", shown.notification.extras.getString(Notification.EXTRA_TITLE))
    }
}
