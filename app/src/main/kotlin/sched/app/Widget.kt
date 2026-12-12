package sched.app

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.text.SpannableString
import android.text.Spanned
import android.text.style.StyleSpan
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.RemoteViews
import androidx.compose.ui.geometry.Size as GeoSize
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import sched.app.kit.Cookie
import sched.engine.Arrival
import sched.engine.Widget
import sched.engine.WidgetLine
import sched.engine.Words

/** The home-screen widget. When the launcher asks for it, it comes through the one door like every other change. */
class WidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val app = App.of(context)
        app.writer.later(this) { app.phone.reconcile(redraw = true) }
    }
}

/**
 * Draws the engine's widget content (SCREENS.md, Widget) with the app's rules, each thing once and in fixed places: on the
 * left, top-anchored, the first thing in the soft accent and the lines after it, or "You're free!" when the rest of the day is;
 * on the right, the mic and under it the to-do count. Every part opens where it points: an item its form, the count the to-do
 * list, the mic straight into listening. The launcher picks the size; each size shows a little more.
 */
object Widgets {
    /** The sizes, smallest first: the least room each needs, and what a phone usually gives (for the screenshots). */
    enum class Size(val dp: SizeF, val typical: SizeF) {
        TILE(SizeF(40f, 40f), SizeF(74f, 84f)),
        PAIR(SizeF(110f, 40f), SizeF(164f, 84f)),
        LINE(SizeF(180f, 40f), SizeF(254f, 84f)),
        MEDIUM(SizeF(250f, 110f), SizeF(344f, 184f)),
        LARGE(SizeF(250f, 180f), SizeF(344f, 284f));
    }

    /** Draws it. Only the runner calls it, when the engine says it shows something else. */
    fun draw(context: Context, widget: Widget) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, WidgetProvider::class.java))
        if (ids.isEmpty()) return
        manager.updateAppWidget(ids, RemoteViews(Size.entries.associate { it.dp to build(context, widget, it) }))
    }

    /**
     * One size of the widget. Separate from [draw] so the screenshot tests can draw each size. One by one is the mic; two by
     * one the to-do count and the mic; three by one the first thing and the mic; four by two adds the next thing and the count;
     * taller, up to three things after the first.
     */
    fun build(context: Context, widget: Widget, size: Size): RemoteViews = when (size) {
        Size.TILE -> RemoteViews(context.packageName, R.layout.widget_tile).apply {
            setContentDescription(android.R.id.background, Words.TALK)
            setOnClickPendingIntent(android.R.id.background, Open.capture(context, LISTEN_CODE))
        }
        Size.PAIR -> RemoteViews(context.packageName, R.layout.widget_pair).apply { sides(context, widget, todo = true) }
        else -> full(context, widget, size)
    }

    private fun full(context: Context, widget: Widget, size: Size): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget)
        val line = size == Size.LINE
        // One row of cells: less room around, the mic at its short size, the first thing as tall as the row.
        if (line) {
            val edge = context.resources.getDimensionPixelSize(R.dimen.space_s)
            views.setViewPadding(R.id.widget_inside, edge, edge, edge, edge)
            val mic = context.resources.getDimension(R.dimen.widget_mic_short) / context.resources.displayMetrics.density
            views.setViewLayoutWidth(R.id.widget_mic, mic, TypedValue.COMPLEX_UNIT_DIP)
            views.setViewLayoutHeight(R.id.widget_mic, mic, TypedValue.COMPLEX_UNIT_DIP)
            views.setViewLayoutHeight(R.id.widget_lead, ViewGroup.LayoutParams.MATCH_PARENT.toFloat(), TypedValue.COMPLEX_UNIT_PX)
            views.setViewLayoutHeight(R.id.widget_free, ViewGroup.LayoutParams.MATCH_PARENT.toFloat(), TypedValue.COMPLEX_UNIT_PX)
            views.setTextViewTextSize(R.id.widget_lead_title, TypedValue.COMPLEX_UNIT_PX, context.resources.getDimension(R.dimen.text_body))
        }

        val lead = widget.lead
        views.setViewVisibility(R.id.widget_lead, if (lead != null) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.widget_free, if (lead == null) View.VISIBLE else View.GONE)
        if (lead != null) {
            views.setTextViewText(R.id.widget_lead_title, worded(lead))
            views.setTextViewText(R.id.widget_lead_note, lead.note.orEmpty())
            views.setViewVisibility(R.id.widget_lead_note, if (lead.note != null) View.VISIBLE else View.GONE)
            views.setOnClickPendingIntent(R.id.widget_lead, Open.app(context, Arrival.Item(lead.target.id, lead.target.at), code = ITEM_CODE))
        } else {
            // Free: the one line, and below it the quiet shape where there is room; it never sits behind words.
            views.setTextViewText(R.id.widget_free_text, Words.FREE)
            views.setOnClickPendingIntent(R.id.widget_free, Open.app(context, Arrival.Today))
            if (!line) {
                val tall = size == Size.LARGE
                val px = context.resources.getDimension(if (tall) R.dimen.widget_shape_tall else R.dimen.widget_shape)
                views.setImageViewBitmap(R.id.widget_shape, cookie(px.toInt()))
                if (tall) {
                    views.setViewLayoutWidth(R.id.widget_shape, px, TypedValue.COMPLEX_UNIT_PX)
                    views.setViewLayoutHeight(R.id.widget_shape, px, TypedValue.COMPLEX_UNIT_PX)
                    views.setViewLayoutMargin(R.id.widget_shape, RemoteViews.MARGIN_BOTTOM, context.resources.getDimension(R.dimen.widget_shape_sink_tall), TypedValue.COMPLEX_UNIT_PX)
                }
            }
        }
        views.setViewVisibility(R.id.widget_shape, if (lead == null && !line) View.VISIBLE else View.GONE)

        val shown = when (size) { Size.MEDIUM -> 1; Size.LARGE -> Widget.THEN; else -> 0 }
        AFTER.forEachIndexed { i, id ->
            val o = widget.after.getOrNull(i)?.takeIf { i < shown }
            views.setViewVisibility(id, if (o == null) View.GONE else View.VISIBLE)
            if (o != null) {
                views.setTextViewText(id, worded(o))
                views.setOnClickPendingIntent(id, Open.app(context, Arrival.Item(o.target.id, o.target.at), code = ITEM_CODE + 1 + i))
            }
        }
        views.sides(context, widget, todo = !line)
        return views
    }

    /** The mic and the to-do count, in their places: the count quiet, warm while something from earlier waits. */
    private fun RemoteViews.sides(context: Context, widget: Widget, todo: Boolean) {
        val count = todo && widget.todo > 0
        setViewVisibility(R.id.widget_todo, if (count) View.VISIBLE else View.GONE)
        if (count) {
            setTextViewText(R.id.widget_todo, widget.todo.toString())
            setContentDescription(R.id.widget_todo, Words.todo(widget.todo))
            setInt(R.id.widget_todo, "setBackgroundResource", if (widget.warm) R.drawable.widget_pill_background else R.drawable.widget_todo_background)
            setTextColor(R.id.widget_todo, context.getColor(if (widget.warm) R.color.ink_on_warm else R.color.ink_main))
            setOnClickPendingIntent(R.id.widget_todo, Open.capture(context, TODO_CODE, toDo = true))
        }
        setContentDescription(R.id.widget_mic, Words.TALK)
        setOnClickPendingIntent(R.id.widget_mic, Open.capture(context, LISTEN_CODE))
    }

    /** The app's own cookie ([Cookie]) as a mask [px] wide; the layout tints it. A widget cannot draw a Compose shape itself. */
    private fun cookie(px: Int): Bitmap {
        val outline = Cookie.createOutline(GeoSize(px.toFloat(), px.toFloat()), LayoutDirection.Ltr, Density(1f)) as Outline.Generic
        return Bitmap.createBitmap(px, px, Bitmap.Config.ALPHA_8).also { Canvas(it).drawPath(outline.path.asAndroidPath(), Paint(Paint.ANTI_ALIAS_FLAG)) }
    }

    /** "11:00  Dentist" with its time in bold, or the title alone while it is on. */
    private fun worded(l: WidgetLine): CharSequence {
        val time = l.time ?: return l.title
        return SpannableString("$time\u2002${l.title}").apply { setSpan(StyleSpan(Typeface.BOLD), 0, time.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
    }

    private val AFTER = intArrayOf(R.id.widget_after0, R.id.widget_after1, R.id.widget_after2)
    private const val LISTEN_CODE = 1
    private const val TODO_CODE = 2
    private const val ITEM_CODE = 10
}
