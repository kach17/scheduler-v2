package sched.app

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.view.View
import android.widget.RemoteViews
import sched.engine.Widget
import sched.engine.Words

/** The home-screen widget. The launcher asks for it every half hour; the app pushes it after every change. */
class WidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = Widgets.refresh(context, force = true)
}

/**
 * Draws the engine's widget content: today, its status line, the next two things, what is still on your list, and the mic. The mic opens the app
 * straight into listening, so the widget has no voice session of its own (one voice session, one notice contract).
 */
object Widgets {
    private val LINES = intArrayOf(R.id.widget_line1, R.id.widget_line2, R.id.widget_line3)

    /** Redraws only when what it shows has changed, so a minute tick costs nothing. */
    fun refresh(context: Context, widget: Widget = App.of(context).engine.reconcile().widget, force: Boolean = false) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, WidgetProvider::class.java))
        if (ids.isEmpty()) return
        val engine = App.of(context).engine
        val lines = listOf(widget.status) + widget.next.map { engine.line(it) }
        val content = (listOf(widget.title, widget.attention.toString()) + lines).joinToString("\n")
        val prefs = context.getSharedPreferences("widget", Context.MODE_PRIVATE)
        if (!force && prefs.getString(SHOWN, null) == content) return
        prefs.edit().putString(SHOWN, content).apply()

        val views = RemoteViews(context.packageName, R.layout.widget)
        views.setTextViewText(R.id.widget_title, widget.title)
        val needs = Words.needYou(widget.attention)
        views.setTextViewText(R.id.widget_attention, needs)
        views.setViewVisibility(R.id.widget_attention, if (needs.isEmpty()) View.GONE else View.VISIBLE)
        LINES.forEachIndexed { i, id ->
            val line = lines.getOrNull(i)
            views.setTextViewText(id, line ?: "")
            views.setViewVisibility(id, if (line == null) View.GONE else View.VISIBLE)
        }
        views.setContentDescription(R.id.widget_mic, Words.TALK)
        views.setOnClickPendingIntent(R.id.widget_mic, Open.app(context, Destination.Listen, code = 1))
        views.setOnClickPendingIntent(R.id.widget_open, Open.app(context, Destination.Home))
        manager.updateAppWidget(ids, views)
    }

    private const val SHOWN = "shown"
}
