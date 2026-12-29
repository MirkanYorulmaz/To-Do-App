package io.github.mirkanyorulmaz.todo

import android.app.NotificationChannel
import android.app.NotificationManager
import androidx.test.core.app.ApplicationProvider
import io.github.mirkanyorulmaz.todo.reminder.Reminders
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
}
