package io.github.mirkanyorulmaz.todo.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import androidx.core.net.toUri
import io.github.mirkanyorulmaz.todo.R
import io.github.mirkanyorulmaz.todo.app
import io.github.mirkanyorulmaz.todo.data.Labels
import io.github.mirkanyorulmaz.todo.data.QuickTime
import io.github.mirkanyorulmaz.todo.data.Template
import io.github.mirkanyorulmaz.todo.data.Todo
import io.github.mirkanyorulmaz.todo.ui.EditorActivity
import java.time.ZoneId
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

abstract class TodoWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = redraw(context)

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        redraw(context)

    private fun redraw(context: Context) {
        val result = goAsync()
        context.app.scope.launch {
            try {
                Widgets.refresh(context.applicationContext)
            } finally {
                result.finish()
            }
        }
    }
}

/** Eine Zeile, volle Breite. */
class LineWidget : TodoWidget()

/** Mehrere Zeilen, volle Breite, in der Höhe frei veränderbar. */
class ListWidget : TodoWidget()

object Widgets {
    /** Ab dieser Höhe (dp) ist Platz für die Vorlagenzeile. */
    private const val TEMPLATE_ROW_MIN_HEIGHT = 170

    suspend fun refresh(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val lineIds = manager.getAppWidgetIds(ComponentName(context, LineWidget::class.java))
        val listIds = manager.getAppWidgetIds(ComponentName(context, ListWidget::class.java))
        if (lineIds.isEmpty() && listIds.isEmpty()) return

        val open = context.app.repo.dao.open()
        val paint = WidgetPaint(context)
        val templates = context.app.repo.dao.templates().filter { it.inWidget }.take(3)
        lineIds.forEach { id ->
            val views = RemoteViews(context.packageName, R.layout.widget_line)
            bindBar(context, views, open, paint)
            manager.updateAppWidget(id, views)
        }
        listIds.forEach { id ->
            val height = manager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
            val views = RemoteViews(context.packageName, R.layout.widget_list)
            bindBar(context, views, open, paint)
            paint.background(views, Tone.CHIP, R.id.template_1, R.id.template_2, R.id.template_3)
            paint.text(views, Tone.TEXT, R.id.template_1, R.id.template_2, R.id.template_3)
            paint.text(views, Tone.TEXT_SOFT, R.id.empty)
            bindTemplates(context, views, if (height == 0 || height >= TEMPLATE_ROW_MIN_HEIGHT) templates else emptyList())
            views.setRemoteAdapter(R.id.list, Intent(context, ListWidgetService::class.java).setData("todo://list/$id".toUri()))
            views.setEmptyView(R.id.list, R.id.empty)
            views.setPendingIntentTemplate(
                R.id.list,
                PendingIntent.getActivity(
                    context, 0,
                    Intent(context, WidgetActionActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    // Muss veränderbar sein: jede Zeile ergänzt ihre id.
                    PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0,
                ),
            )
            manager.updateAppWidget(id, views)
        }
        @Suppress("DEPRECATION")
        manager.notifyAppWidgetViewDataChanged(listIds, R.id.list)
    }

    private fun bindBar(context: Context, views: RemoteViews, open: List<Todo>, paint: WidgetPaint) {
        paint.background(views, Tone.BACKGROUND, android.R.id.background)
        paint.background(views, Tone.ACCENT, R.id.add)
        paint.icon(views, Tone.ON_ACCENT, R.id.add_icon)
        paint.text(views, Tone.ON_ACCENT, R.id.add_label, R.id.summary)
        paint.background(views, Tone.CHIP, R.id.quick_hour, R.id.speak, R.id.pick_template)
        paint.text(views, Tone.TEXT, R.id.quick_hour)
        paint.icon(views, Tone.TEXT, R.id.speak, R.id.pick_template)
        val next = open.firstOrNull { it.dueAt != null } ?: open.firstOrNull()
        val summary = when (next) {
            null -> "Nichts offen"
            else -> {
                val due = next.dueAt?.let { " · " + Labels.due(it, System.currentTimeMillis(), ZoneId.systemDefault()) }.orEmpty()
                "${open.size} offen · ${next.title}$due"
            }
        }
        views.setTextViewText(R.id.summary, summary)
        views.setOnClickPendingIntent(R.id.add, activity(context, EditorActivity.new(context)))
        views.setOnClickPendingIntent(R.id.quick_hour, activity(context, EditorActivity.new(context, QuickTime.HOUR_1)))
        views.setOnClickPendingIntent(R.id.speak, activity(context, EditorActivity.speak(context)))
        views.setOnClickPendingIntent(R.id.pick_template, activity(context, EditorActivity.pickTemplate(context)))
    }

    private fun bindTemplates(context: Context, views: RemoteViews, templates: List<Template>) {
        views.setViewVisibility(R.id.templates, if (templates.isEmpty()) View.GONE else View.VISIBLE)
        listOf(R.id.template_1, R.id.template_2, R.id.template_3).forEachIndexed { i, viewId ->
            val template = templates.getOrNull(i)
            views.setViewVisibility(viewId, if (template == null) View.INVISIBLE else View.VISIBLE)
            if (template != null) {
                views.setTextViewText(viewId, template.name)
                val intent =
                    if (template.instant) WidgetActionActivity.useTemplate(context, template.id)
                    else EditorActivity.fromTemplate(context, template.id)
                views.setOnClickPendingIntent(viewId, activity(context, intent))
            }
        }
    }

    private fun activity(context: Context, intent: Intent): PendingIntent = PendingIntent.getActivity(
        context, 0, intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

class ListWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory = Factory(applicationContext)

    private class Factory(private val context: Context) : RemoteViewsFactory {
        private var todos = emptyList<Todo>()

        override fun onCreate() = Unit
        override fun onDestroy() = Unit

        // Läuft auf einem Binder-Thread, Blockieren ist hier vorgesehen.
        override fun onDataSetChanged() {
            todos = runBlocking { context.app.repo.dao.open() }
        }

        override fun getCount() = todos.size

        override fun getViewAt(position: Int): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_item)
            val todo = todos.getOrNull(position) ?: return views
            val now = System.currentTimeMillis()
            val due = todo.dueAt?.let { Labels.due(it, now, ZoneId.systemDefault()) }.orEmpty() +
                if (todo.repeat.repeats) " ↻" else ""
            val overdue = todo.dueAt != null && todo.dueAt < now
            val paint = WidgetPaint(context)
            paint.icon(views, Tone.TEXT_SOFT, R.id.check)
            paint.text(views, Tone.TEXT, R.id.title)
            paint.text(views, Tone.TEXT_SOFT, R.id.due)
            paint.text(views, Tone.LATE, R.id.due_late)
            views.setTextViewText(R.id.title, todo.title)
            views.setTextViewText(R.id.due, due)
            views.setTextViewText(R.id.due_late, due)
            views.setViewVisibility(R.id.due, if (todo.dueAt != null && !overdue) View.VISIBLE else View.GONE)
            views.setViewVisibility(R.id.due_late, if (overdue) View.VISIBLE else View.GONE)
            views.setContentDescription(R.id.check, "${todo.title} erledigen")
            views.setOnClickFillInIntent(R.id.check, WidgetActionActivity.completeExtras(todo))
            views.setOnClickFillInIntent(R.id.row, WidgetActionActivity.openExtras(todo))
            return views
        }

        override fun getLoadingView(): RemoteViews? = null
        override fun getViewTypeCount() = 1
        override fun getItemId(position: Int) = todos.getOrNull(position)?.id ?: 0
        override fun hasStableIds() = true
    }
}
