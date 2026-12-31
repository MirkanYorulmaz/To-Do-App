package io.github.mirkanyorulmaz.todo

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import io.github.mirkanyorulmaz.todo.data.Look
import io.github.mirkanyorulmaz.todo.data.ThemeColor
import io.github.mirkanyorulmaz.todo.data.ThemeMode
import io.github.mirkanyorulmaz.todo.ui.palette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LookTest {
    @Test fun storedNamesAreRead() =
        assertEquals(Look(ThemeColor.SEA, ThemeMode.DARK), Look.of("SEA", "DARK"))

    @Test fun unknownNamesFallBackToDefault() {
        assertEquals(Look(), Look.of(null, null))
        assertEquals(Look(ThemeColor.SYSTEM, ThemeMode.LIGHT), Look.of("NEON", "LIGHT"))
        assertEquals(Look(ThemeColor.BERRY, ThemeMode.SYSTEM), Look.of("BERRY", "dark"))
    }

    /** Wer vor dem Update ein Farbthema gewählt hatte, behält ein ähnliches. */
    @Test fun formerThemesMoveOn() {
        val now = listOf("OCEAN", "LAVENDER", "ROSE", "GRAPHITE", "FOREST", "SUNSET").map { Look.of(it, null).color }
        val expected = listOf(
            ThemeColor.SEA, ThemeColor.BERRY, ThemeColor.BERRY, ThemeColor.CLEAR, ThemeColor.FOREST, ThemeColor.SUNSET,
        )
        assertEquals(expected, now)
    }

    @Test fun nightIsAlwaysDark() {
        assertTrue(Look(ThemeColor.NIGHT, ThemeMode.LIGHT).dark(systemDark = false))
        assertFalse(Look(ThemeColor.CLEAR, ThemeMode.LIGHT).dark(systemDark = true))
        assertEquals(Color.Black, palette(ThemeColor.NIGHT, dark = false).surface)
    }

    @Test fun modeOverridesSystem() {
        assertTrue(ThemeMode.DARK.dark(systemDark = false))
        assertFalse(ThemeMode.LIGHT.dark(systemDark = true))
        assertTrue(ThemeMode.SYSTEM.dark(systemDark = true))
        assertFalse(ThemeMode.SYSTEM.dark(systemDark = false))
    }

    private fun contrast(a: Color, b: Color): Float {
        val (light, dark) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (light + 0.05f) / (dark + 0.05f)
    }

    /** 4,5:1 ist die Mindestanforderung für gut lesbaren Text (WCAG AA). */
    @Test fun everyThemeIsReadable() = ThemeColor.entries.forEach { color ->
        listOf(false, true).forEach { dark ->
            val c = palette(color, dark)
            listOf(
                c.onSurface to c.surface,
                c.onSurfaceVariant to c.surfaceContainerLow,
                c.onPrimary to c.primary,
                c.onPrimaryContainer to c.primaryContainer,
                c.onSurface to c.secondaryContainer,
                c.onSecondaryContainer to c.secondaryContainer,
                c.onTertiaryContainer to c.tertiaryContainer,
                c.error to c.surface,
                c.primary to c.surface,
                c.tertiary to c.surfaceContainerLow,
                c.error to c.surfaceContainerLow,
                c.primary to c.surfaceContainerLow,
                c.inversePrimary to c.inverseSurface,
            ).forEachIndexed { i, (text, ground) ->
                assertTrue("$color dunkel=$dark Paar $i", contrast(text, ground) >= 4.5f)
            }
        }
    }

    @Test fun darkThemesAreDark() = ThemeColor.entries.forEach {
        assertTrue(palette(it, dark = true).surface.luminance() < 0.05f)
        assertTrue(it.alwaysDark || palette(it, dark = false).surface.luminance() > 0.8f)
    }
}
