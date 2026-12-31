package io.github.mirkanyorulmaz.todo.ui

import android.app.Activity
import android.content.Context
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.mirkanyorulmaz.todo.app
import io.github.mirkanyorulmaz.todo.data.ThemeColor
import java.util.concurrent.ConcurrentHashMap

/** Farben des Hintergrundbilds liefert erst Android 12. */
val hasDynamicColors = Build.VERSION.SDK_INT >= 31

/** Grundfarben eines Themes; null = Farben des Hintergrundbilds. */
internal fun tones(color: ThemeColor, dark: Boolean): Tones? = when (color) {
    ThemeColor.SYSTEM -> null
    ThemeColor.CLEAR -> if (dark) ClearDark else ClearLight
    ThemeColor.FOREST -> if (dark) ForestDark else ForestLight
    ThemeColor.SEA -> if (dark) SeaDark else SeaLight
    ThemeColor.SUNSET -> if (dark) SunsetDark else SunsetLight
    ThemeColor.BERRY -> if (dark) BerryDark else BerryLight
    ThemeColor.NIGHT -> Night
}

private val schemes = ConcurrentHashMap<Pair<ThemeColor, Boolean>, ColorScheme>()

/** Vor Android 12 gibt es keine Farben des Hintergrundbilds, dann gilt „Wald“. */
internal fun palette(color: ThemeColor, dark: Boolean): ColorScheme {
    val own = if (color == ThemeColor.SYSTEM) ThemeColor.FOREST else color
    val night = dark || own.alwaysDark
    return schemes.getOrPut(own to night) {
        val inverse = if (own.alwaysDark) Color(0xFF5B43B5) else tones(own, !night)!!.accent
        scheme(tones(own, night)!!, night, inverse)
    }
}

fun colorsFor(context: Context, color: ThemeColor, dark: Boolean): ColorScheme = when {
    color == ThemeColor.SYSTEM && Build.VERSION.SDK_INT >= 31 ->
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    else -> palette(color, dark)
}

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val look by context.app.settings.look.collectAsStateWithLifecycle()
    val dark = look.dark(isSystemInDarkTheme())
    val view = LocalView.current
    // Symbole der Statusleiste passend zum gewählten Modus, nicht zum System.
    SideEffect {
        (context as? Activity)?.window?.let { window ->
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    val size by context.app.settings.size.collectAsStateWithLifecycle()
    val dimens = size.dimens
    val type = remember(dimens) { typography(dimens) }
    MaterialTheme(colorScheme = colorsFor(context, look.color, dark), typography = type) {
        CompositionLocalProvider(
            LocalDimens provides dimens, LocalMinimumInteractiveComponentSize provides dimens.touch, content = content,
        )
    }
}
