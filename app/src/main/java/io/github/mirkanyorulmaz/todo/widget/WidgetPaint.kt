package io.github.mirkanyorulmaz.todo.widget

import android.content.Context
import android.content.res.ColorStateList
import android.os.Build
import android.widget.RemoteViews
import androidx.annotation.ColorRes
import androidx.annotation.RequiresApi
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import io.github.mirkanyorulmaz.todo.R
import io.github.mirkanyorulmaz.todo.app
import io.github.mirkanyorulmaz.todo.data.Look
import io.github.mirkanyorulmaz.todo.data.ThemeMode
import io.github.mirkanyorulmaz.todo.ui.colorsFor

/** Farbrollen der Widgets: Standardfarbe aus den Ressourcen und Gegenstück im gewählten Thema. */
enum class Tone(@param:ColorRes val res: Int, val pick: (ColorScheme) -> Color) {
    BACKGROUND(R.color.widget_background, { it.surface }),
    ACCENT(R.color.widget_accent, { it.primaryContainer }),
    ON_ACCENT(R.color.widget_on_accent, { it.onPrimaryContainer }),
    CHIP(R.color.widget_chip, { it.secondaryContainer }),
    TEXT(R.color.widget_text, { it.onSurface }),
    TEXT_SOFT(R.color.widget_text_soft, { it.onSurfaceVariant }),
    LATE(R.color.widget_late, { it.error }),
}

/** Färbt Widgets im gewählten Thema. Vor Android 12 fehlt dafür die Schnittstelle, dort bleibt der Standard. */
class WidgetPaint(private val context: Context) {
    private val look = context.app.settings.look.value

    fun background(views: RemoteViews, tone: Tone, vararg ids: Int) = tint(views, "setBackgroundTintList", tone, ids)

    fun icon(views: RemoteViews, tone: Tone, vararg ids: Int) = tint(views, "setImageTintList", tone, ids)

    fun text(views: RemoteViews, tone: Tone, vararg ids: Int) {
        if (Build.VERSION.SDK_INT < 31) return
        ids.forEach { id ->
            if (look == Look()) {
                views.setColor(id, "setTextColor", tone.res)
            } else {
                views.setColorInt(id, "setTextColor", argb(tone, night = false), argb(tone, night = true))
            }
        }
    }

    private fun tint(views: RemoteViews, method: String, tone: Tone, ids: IntArray) {
        if (Build.VERSION.SDK_INT < 31) return
        ids.forEach { id ->
            // Auch der Standard wird gesetzt, sonst bliebe nach einem Wechsel die alte Farbe stehen.
            if (look == Look()) {
                views.setColorStateList(id, method, tone.res)
            } else {
                views.setColorStateList(
                    id, method,
                    ColorStateList.valueOf(argb(tone, night = false)), ColorStateList.valueOf(argb(tone, night = true)),
                )
            }
        }
    }

    @RequiresApi(31)
    private fun argb(tone: Tone, night: Boolean): Int {
        val dark = if (look.mode == ThemeMode.SYSTEM) night else look.mode == ThemeMode.DARK
        return tone.pick(colorsFor(context, look.color, dark)).toArgb()
    }
}
