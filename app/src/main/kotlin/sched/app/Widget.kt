package sched.app

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import sched.engine.Engine
import sched.engine.Widget
import sched.engine.Words

/** The home-screen widget. The launcher asks for it every half hour; the app pushes it after every change. */
class WidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = Widgets.refresh(context, force = true)
}

/**
 * Draws the engine's widget content (SCREENS.md, Widget) with the app's rules, each thing once: the lead line in clock times
 * (a widget cannot redraw every minute), set apart like the next block; the to-do count; the mic, round and filled. Every part
 * opens where it points: an item its form, the count the to-do list, the mic straight into listening. The launcher picks the size; each size shows a little more.
 */
object Widgets {
    /** The three sizes, smallest first: what shows grows with the room. */
    enum class Size(val dp: SizeF) {
        SMALL(SizeF(110f, 50f)), MEDIUM(SizeF(180f, 110f)), LARGE(SizeF(250f, 180f));
    }

    /** Redraws only when what it shows has changed, so a minute tick costs nothing. */
    fun refresh(context: Context, widget: Widget = App.of(context).engine.reconcile().widget, force: Boolean = false) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, WidgetProvider::class.java))
        if (ids.isEmpty()) return
        val engine = App.of(context).engine
        val content = (listOf(widget.lead, widget.todo.toString(), widget.warm.toString()) + widget.after.map { engine.line(it) }).joinToString("\n")
        val prefs = context.getSharedPreferences("widget", Context.MODE_PRIVATE)
        if (!force && prefs.getString(SHOWN, null) == content) return
        prefs.edit().putString(SHOWN, content).apply()
        val sized = Size.entries.associate { it.dp to build(context, engine, widget, it) }
        manager.updateAppWidget(ids, RemoteViews(sized))
    }

    /**
     * One size of the widget. Separate from [refresh] so the screenshot tests can draw each size. Small is the lead line and the
     * mic; medium adds the to-do count; large up to three things after it.
     */
    fun build(context: Context, engine: Engine, widget: Widget, size: Size): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget)
        // Small: less room around, and the mic smaller so it stays round.
        if (size == Size.SMALL) {
            val edge = context.resources.getDimensionPixelSize(R.dimen.space_s)
            views.setViewPadding(android.R.id.background, edge, edge, edge, edge)
            views.setViewLayoutWidth(R.id.widget_mic, SMALL_MIC_DP, TypedValue.COMPLEX_UNIT_DIP)
            views.setViewLayoutHeight(R.id.widget_mic, SMALL_MIC_DP, TypedValue.COMPLEX_UNIT_DIP)
        }

        // The lead line: set apart like the next block when it is about something; quiet when nothing else is planned.
        val lead = widget.leadItem
        views.setTextViewText(R.id.widget_lead, widget.lead)
        views.setInt(R.id.widget_lead, "setBackgroundResource", if (lead != null) R.drawable.widget_next_background else 0)
        views.setTextColor(R.id.widget_lead, context.getColor(if (lead != null) R.color.ink_on_accent_soft else R.color.ink_muted))
        views.setOnClickPendingIntent(R.id.widget_lead, if (lead != null) Open.app(context, Destination.Item(lead.id, lead.at), code = ITEM_CODE) else Open.app(context, Destination.Home))

        // The to-do count, as in the app's top bar: quiet, warm while something from earlier waits.
        val todo = size != Size.SMALL && widget.todo > 0
        views.setViewVisibility(R.id.widget_todo, if (todo) View.VISIBLE else View.GONE)
        if (todo) {
            views.setTextViewText(R.id.widget_todo, widget.todo.toString())
            views.setContentDescription(R.id.widget_todo, Words.todo(widget.todo))
            views.setInt(R.id.widget_todo, "setBackgroundResource", if (widget.warm) R.drawable.widget_pill_background else R.drawable.widget_todo_background)
            views.setTextColor(R.id.widget_todo, context.getColor(if (widget.warm) R.color.ink_on_warm else R.color.ink_main))
            views.setOnClickPendingIntent(R.id.widget_todo, Open.app(context, Destination.ToDo, code = TODO_CODE))
        }

        AFTER.forEachIndexed { i, id ->
            val o = widget.after.getOrNull(i)?.takeIf { size == Size.LARGE }
            views.setViewVisibility(id, if (o == null) View.GONE else View.VISIBLE)
            if (o != null) {
                views.setTextViewText(id, engine.line(o))
                views.setOnClickPendingIntent(id, Open.app(context, Destination.Item(o.id, o.at), code = ITEM_CODE + 1 + i))
            }
        }

        views.setContentDescription(R.id.widget_mic, Words.TALK)
        views.setOnClickPendingIntent(R.id.widget_mic, Open.app(context, Destination.Listen, code = LISTEN_CODE))
        return views
    }

    private val AFTER = intArrayOf(R.id.widget_after0, R.id.widget_after1, R.id.widget_after2)
    private const val SHOWN = "shown"
    private const val LISTEN_CODE = 1
    private const val TODO_CODE = 2
    private const val ITEM_CODE = 10
    private const val SMALL_MIC_DP = 40f
}
