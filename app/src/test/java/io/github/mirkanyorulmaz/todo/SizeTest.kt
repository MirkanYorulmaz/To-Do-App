package io.github.mirkanyorulmaz.todo

import android.view.View
import android.widget.FrameLayout
import android.widget.RemoteViews
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import io.github.mirkanyorulmaz.todo.data.EntrySize
import io.github.mirkanyorulmaz.todo.data.Settings
import io.github.mirkanyorulmaz.todo.ui.dimens
import io.github.mirkanyorulmaz.todo.widget.WidgetSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SizeTest {
    private val app = ApplicationProvider.getApplicationContext<App>()

    @Test fun smallIsStandardAndChoiceSurvivesRestart() {
        assertEquals(EntrySize.SMALL, app.settings.size.value)
        app.settings.setSize(EntrySize.LARGE)
        assertEquals(EntrySize.LARGE, Settings(app).size.value)
        assertEquals(EntrySize.SMALL, EntrySize.of("RIESIG"))
    }

    @Test fun sizesGrowAndStayReadable() {
        EntrySize.entries.map { it.dimens }.zipWithNext { a, b ->
            assertTrue(a.entry < b.entry && a.row < b.row && a.button < b.button && a.touch < b.touch && a.icon < b.icon)
        }
        EntrySize.entries.forEach { assertTrue(it.dimens.info >= 12) }
    }

    private fun show(views: RemoteViews): View = views.apply(app, FrameLayout(app))

    @Test fun widgetFollowsSize() = EntrySize.entries.forEach { size ->
        app.settings.setSize(size)
        val density = app.resources.displayMetrics.density
        val bar = show(RemoteViews(app.packageName, R.layout.widget_line).also { WidgetSize(app).bar(it) })
        assertEquals((size.dimens.button.value * density).toInt(), bar.findViewById<View>(R.id.bar).layoutParams.height)

        val item = WidgetSize(app)
        val row = show(RemoteViews(app.packageName, item.item).also { item.item(it) })
        assertEquals(size.dimens.entry * app.resources.displayMetrics.scaledDensity, row.findViewById<TextView>(R.id.title).textSize, 0.5f)
        // Bei „Sehr klein“ steht der Termin neben dem Titel statt darunter.
        assertEquals(size == EntrySize.TINY, row.findViewById<View>(R.id.due).parent === row)
    }
}
