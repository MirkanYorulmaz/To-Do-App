package io.github.mirkanyorulmaz.todo

import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Bundle
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.LinearLayout
import io.github.mirkanyorulmaz.todo.widget.CareWidget
import io.github.mirkanyorulmaz.todo.widget.LineWidget
import io.github.mirkanyorulmaz.todo.widget.ListWidget

/** Kleiner Startbildschirm-Ersatz, damit die Tests die Widgets echt anzeigen und antippen können. */
class WidgetHostActivity : Activity() {
    private lateinit var host: AppWidgetHost

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        host = AppWidgetHost(applicationContext, 1).apply { deleteHost() }
        val density = resources.displayMetrics.density
        val width = (resources.displayMetrics.widthPixels / density).toInt() - 16
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((8 * density).toInt(), (60 * density).toInt(), (8 * density).toInt(), 0)
        }
        val widgets =
            if (intent.getBooleanExtra("care", false)) listOf(CareWidget::class.java to 72, CareWidget::class.java to 330)
            else listOf(LineWidget::class.java to 72, ListWidget::class.java to 330)
        widgets.forEach { (provider, height) ->
            val manager = AppWidgetManager.getInstance(this)
            val id = host.allocateAppWidgetId()
            val options = Bundle().apply {
                putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, width)
                putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, width)
                putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, height)
                putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, height)
            }
            check(manager.bindAppWidgetIdIfAllowed(id, ComponentName(this, provider), options)) { "Widget nicht erlaubt" }
            val view = host.createView(applicationContext, id, manager.getAppWidgetInfo(id))
            view.setPadding(0, 0, 0, 0)
            column.addView(
                view,
                LinearLayout.LayoutParams(MATCH_PARENT, (height * density).toInt()).apply { bottomMargin = (24 * density).toInt() },
            )
        }
        setContentView(column)
    }

    override fun onStart() {
        super.onStart()
        host.startListening()
    }

    override fun onStop() {
        super.onStop()
        host.stopListening()
    }
}
