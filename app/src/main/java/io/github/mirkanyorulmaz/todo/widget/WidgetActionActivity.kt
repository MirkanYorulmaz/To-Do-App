package io.github.mirkanyorulmaz.todo.widget

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.core.net.toUri
import io.github.mirkanyorulmaz.todo.app
import io.github.mirkanyorulmaz.todo.data.Todo
import io.github.mirkanyorulmaz.todo.ui.EditorActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

/**
 * Unsichtbar: führt Tipps aus dem Widget aus und beendet sich sofort. Eine Activity statt
 * eines Broadcasts, weil Listenzeilen auch den Editor öffnen und das aus Receivern gesperrt ist.
 */
class WidgetActionActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getLongExtra(ID, 0)
        val repo = app.repo
        when (intent.getStringExtra(WHAT)) {
            COMPLETE -> {
                val due = intent.getLongExtra(DUE, 0).takeIf { it != 0L }
                val done = runBlocking(Dispatchers.IO) { repo.complete(id, due) }
                if (done != null) toast("Erledigt")
            }
            OPEN -> startActivity(EditorActivity.edit(this, id))
            TEMPLATE -> {
                val name = runBlocking(Dispatchers.IO) { repo.dao.template(id)?.also { repo.use(it) }?.name }
                toast(if (name != null) "„$name“ angelegt" else "Vorlage nicht mehr vorhanden")
            }
        }
        finish()
    }

    private fun toast(text: String) = Toast.makeText(applicationContext, text, Toast.LENGTH_SHORT).show()

    companion object {
        private const val WHAT = "what"
        private const val ID = "id"
        private const val DUE = "due"
        private const val COMPLETE = "complete"
        private const val OPEN = "open"
        private const val TEMPLATE = "template"

        fun completeExtras(todo: Todo): Intent =
            Intent().putExtra(WHAT, COMPLETE).putExtra(ID, todo.id).putExtra(DUE, todo.dueAt ?: 0L)

        fun openExtras(todo: Todo): Intent = Intent().putExtra(WHAT, OPEN).putExtra(ID, todo.id)

        fun useTemplate(context: Context, id: Long): Intent = Intent(context, WidgetActionActivity::class.java)
            .setData("todo://use/$id".toUri()).putExtra(WHAT, TEMPLATE).putExtra(ID, id)
    }
}
