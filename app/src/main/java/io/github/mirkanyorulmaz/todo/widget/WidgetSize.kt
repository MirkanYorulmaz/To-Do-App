package io.github.mirkanyorulmaz.todo.widget

import android.content.Context
import android.os.Build
import android.util.TypedValue.COMPLEX_UNIT_DIP
import android.util.TypedValue.COMPLEX_UNIT_SP
import android.widget.RemoteViews
import androidx.compose.ui.unit.Dp
import io.github.mirkanyorulmaz.todo.R
import io.github.mirkanyorulmaz.todo.app
import io.github.mirkanyorulmaz.todo.ui.dimens

/** Überträgt die gewählte Größe auf Widgets. Höhen und Breiten lassen sich erst ab Android 12 ändern, davor nur die Schrift. */
class WidgetSize(context: Context) {
    private val dimens = context.app.settings.size.value.dimens
    private val density = context.resources.displayMetrics.density

    val oneLine get() = dimens.oneLine
    val item = if (oneLine) R.layout.widget_item_line else R.layout.widget_item

    fun bar(views: RemoteViews) {
        height(views, dimens.button, R.id.bar)
        width(views, dimens.button, R.id.speak, R.id.pick_template)
        square(views, dimens.icon, R.id.add_icon)
        centered(views, R.id.speak, R.id.pick_template)
        text(views, dimens.entry - 1, R.id.add_label)
        text(views, dimens.info - 1, R.id.summary, R.id.quick_hour)
    }

    fun templates(views: RemoteViews) {
        height(views, dimens.touch, R.id.templates)
        text(views, dimens.info, R.id.template_1, R.id.template_2, R.id.template_3)
    }

    fun care(views: RemoteViews) {
        height(views, dimens.button, R.id.bar)
        square(views, dimens.icon, R.id.add_house_icon, R.id.add_car_icon)
        text(views, dimens.entry - 1, R.id.care_label)
        text(views, dimens.info - 1, R.id.care_summary)
    }

    fun item(views: RemoteViews) {
        text(views, dimens.entry, R.id.title)
        text(views, dimens.info - if (dimens.oneLine) 0 else 1, R.id.due, R.id.due_late)
        if (Build.VERSION.SDK_INT < 31) return
        square(views, dimens.touch, R.id.check)
        val padding = px((dimens.touch - dimens.check) / 2)
        views.setViewPadding(R.id.check, padding, padding, padding, padding)
    }

    /** Symbol in der Mitte eines quadratischen Knopfs. */
    private fun centered(views: RemoteViews, vararg ids: Int) {
        if (Build.VERSION.SDK_INT < 31) return
        val padding = px((dimens.button - dimens.icon) / 2)
        ids.forEach { views.setViewPadding(it, padding, padding, padding, padding) }
    }

    private fun square(views: RemoteViews, size: Dp, vararg ids: Int) {
        height(views, size, *ids)
        width(views, size, *ids)
    }

    private fun height(views: RemoteViews, size: Dp, vararg ids: Int) {
        if (Build.VERSION.SDK_INT >= 31) ids.forEach { views.setViewLayoutHeight(it, size.value, COMPLEX_UNIT_DIP) }
    }

    private fun width(views: RemoteViews, size: Dp, vararg ids: Int) {
        if (Build.VERSION.SDK_INT >= 31) ids.forEach { views.setViewLayoutWidth(it, size.value, COMPLEX_UNIT_DIP) }
    }

    private fun text(views: RemoteViews, sp: Int, vararg ids: Int) =
        ids.forEach { views.setTextViewTextSize(it, COMPLEX_UNIT_SP, sp.toFloat()) }

    private fun px(size: Dp) = (size.value * density).toInt()
}
