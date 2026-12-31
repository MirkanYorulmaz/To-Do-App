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
import io.github.mirkanyorulmaz.todo.data.Area
import io.github.mirkanyorulmaz.todo.data.Care
import io.github.mirkanyorulmaz.todo.data.Labels
import io.github.mirkanyorulmaz.todo.data.QuickTime
import io.github.mirkanyorulmaz.todo.data.Template
import io.github.mirkanyorulmaz.todo.data.Todo
import io.github.mirkanyorulmaz.todo.ui.EditorActivity
import io.github.mirkanyorulmaz.todo.ui.MainActivity
import io.github.mirkanyorulmaz.todo.ui.areaIcon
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

/** Wartungen für Haus und Auto, eine bis vier Zeilen hoch. */
class CareWidget : TodoWidget()

object Widgets {
    /** Ab dieser Höhe (dp) passt unter die Knöpfe eine Liste. */
    private const val CARE_LIST_MIN_HEIGHT = 110

    /** Ab dieser Höhe (dp) ist Platz für die Vorlagenzeile. */
    private const val TEMPLATE_ROW_MIN_HEIGHT = 170

    suspend fun refresh(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val lineIds = manager.getAppWidgetIds(ComponentName(context, LineWidget::class.java))
        val listIds = manager.getAppWidgetIds(ComponentName(context, ListWidget::class.java))
        val careIds = manager.getAppWidgetIds(ComponentName(context, CareWidget::class.java))
        if (careIds.isNotEmpty()) refreshCare(context, manager, careIds)
        if (lineIds.isEmpty() && listIds.isEmpty()) return

        val open = context.app.repo.openList()
        val paint = WidgetPaint(context)
        val size = WidgetSize(context)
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
            size.templates(views)
            bindTemplates(context, views, if (height == 0 || height >= TEMPLATE_ROW_MIN_HEIGHT) templates else emptyList())
            bindList(context, views, "todo://list/$id")
            manager.updateAppWidget(id, views)
        }
        @Suppress("DEPRECATION")
        manager.notifyAppWidgetViewDataChanged(listIds, R.id.list)
    }

    private suspend fun refreshCare(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val summary = Care.summary(context.app.repo.careList(), System.currentTimeMillis(), ZoneId.systemDefault())
        val paint = WidgetPaint(context)
        ids.forEach { id ->
            val height = manager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
            val views = RemoteViews(context.packageName, R.layout.widget_care)
            WidgetSize(context).care(views)
            paint.background(views, Tone.BACKGROUND, android.R.id.background)
            paint.background(views, Tone.ACCENT, R.id.care_overview)
            paint.text(views, Tone.ON_ACCENT, R.id.care_label, R.id.care_summary)
            paint.background(views, Tone.CHIP, R.id.add_house, R.id.add_car)
            paint.icon(views, Tone.TEXT, R.id.add_house_plus, R.id.add_house_icon, R.id.add_car_plus, R.id.add_car_icon)
            paint.text(views, Tone.TEXT_SOFT, R.id.empty)
            views.setTextViewText(R.id.care_summary, summary)
            views.setOnClickPendingIntent(R.id.care_overview, activity(context, MainActivity.care(context)))
            views.setOnClickPendingIntent(R.id.add_house, activity(context, EditorActivity.newCare(context, Area.HOUSE)))
            views.setOnClickPendingIntent(R.id.add_car, activity(context, EditorActivity.newCare(context, Area.CAR)))
            val list = height == 0 || height >= CARE_LIST_MIN_HEIGHT
            views.setViewVisibility(R.id.care_items, if (list) View.VISIBLE else View.GONE)
            bindList(context, views, ListWidgetService.CARE + id)
            manager.updateAppWidget(id, views)
        }
        @Suppress("DEPRECATION")
        manager.notifyAppWidgetViewDataChanged(ids, R.id.list)
    }

    private fun bindList(context: Context, views: RemoteViews, uri: String) {
        views.setRemoteAdapter(R.id.list, Intent(context, ListWidgetService::class.java).setData(uri.toUri()))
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
    }

    private fun bindBar(context: Context, views: RemoteViews, open: List<Todo>, paint: WidgetPaint) {
        WidgetSize(context).bar(views)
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
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory =
        Factory(applicationContext, care = intent.dataString.orEmpty().startsWith(CARE))

    companion object {
        const val CARE = "todo://care-list/"
    }

    private class Factory(private val context: Context, private val care: Boolean) : RemoteViewsFactory {
        private var todos = emptyList<Todo>()

        override fun onCreate() = Unit
        override fun onDestroy() = Unit

        // Läuft auf einem Binder-Thread, Blockieren ist hier vorgesehen.
        override fun onDataSetChanged() {
            todos = runBlocking { context.app.repo.run { if (care) careList() else openList() } }
        }

        override fun getCount() = todos.size

        override fun getViewAt(position: Int): RemoteViews {
            val size = WidgetSize(context)
            val views = RemoteViews(context.packageName, size.item)
            val todo = todos.getOrNull(position) ?: return views
            val now = System.currentTimeMillis()
            val zone = ZoneId.systemDefault()
            val due = when {
                todo.dueAt == null -> ""
                care -> Care.remaining(todo.dueAt, now, zone).replaceFirstChar { it.uppercase() } +
                    // In einer Zeile bliebe sonst zu wenig Platz für den Titel.
                    if (size.oneLine) "" else " · ${Labels.date(todo.dueAt, zone)}"
                else -> Labels.due(todo.dueAt, now, zone) + if (todo.repeat.repeats) " ↻" else ""
            }
            val overdue = todo.dueAt != null && todo.dueAt < now
            size.item(views)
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
            if (care) {
                // Ein versehentlicher Tipp soll den TÜV nicht um Jahre verschieben: die Zeile öffnet nur.
                views.setImageViewResource(R.id.check, areaIcon(todo.area))
                views.setContentDescription(R.id.check, todo.area.label)
                views.setOnClickFillInIntent(R.id.check, WidgetActionActivity.openExtras(todo))
            } else {
                views.setContentDescription(R.id.check, "${todo.title} erledigen")
                views.setOnClickFillInIntent(R.id.check, WidgetActionActivity.completeExtras(todo))
            }
            views.setOnClickFillInIntent(R.id.row, WidgetActionActivity.openExtras(todo))
            return views
        }

        override fun getLoadingView(): RemoteViews? = null
        override fun getViewTypeCount() = 2 // widget_item und widget_item_line
        override fun getItemId(position: Int) = todos.getOrNull(position)?.id ?: 0
        override fun hasStableIds() = true
    }
}
