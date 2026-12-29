package io.github.mirkanyorulmaz.todo

import androidx.test.core.app.ApplicationProvider
import io.github.mirkanyorulmaz.todo.data.LastChoice
import io.github.mirkanyorulmaz.todo.data.QuickTime
import io.github.mirkanyorulmaz.todo.data.Settings
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LastChoiceTest {
    private val app = ApplicationProvider.getApplicationContext<App>()
    private val zone = ZoneId.of("Europe/Berlin")
    private fun t(text: String) = LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()

    @Test fun firstTimeIsInOneHour() {
        assertEquals(LastChoice(), app.settings.last)
        assertEquals(t("2026-12-29T16:45"), app.settings.last.due(t("2026-12-29T15:45"), zone))
    }

    @Test fun everyChoiceSurvivesRestart() = listOf(
        LastChoice(QuickTime.NONE, leadMinutes = null, vibrate = false),
        LastChoice(QuickTime.TOMORROW, leadMinutes = 30, vibrate = true),
        LastChoice(quick = null, minutes = 167),
        LastChoice(quick = null, time = 0, leadMinutes = 1440),
    ).forEach {
        app.settings.last = it
        assertEquals(it, Settings(app).last)
    }

    /** Eine Uhrzeit gilt für den nächsten Tag, an dem sie noch kommt, nie für die Vergangenheit. */
    @Test fun timeOfDayMovesOn() {
        val evening = LastChoice(quick = null, time = 20 * 60 + 15)
        assertEquals(t("2026-12-29T20:15"), evening.due(t("2026-12-29T15:45"), zone))
        assertEquals(t("2026-12-30T20:15"), evening.due(t("2026-12-29T21:00"), zone))
        assertEquals(t("2026-12-29T18:32"), LastChoice(quick = null, minutes = 167).due(t("2026-12-29T15:45"), zone))
        assertNull(LastChoice(QuickTime.NONE).due(t("2026-12-29T15:45"), zone))
    }

    @Test fun newStandardReplacesLastVibration() {
        app.settings.last = LastChoice(QuickTime.MIN_15, vibrate = true)
        app.settings.setVibrate(false)
        assertEquals(LastChoice(QuickTime.MIN_15), app.settings.last)
    }
}
