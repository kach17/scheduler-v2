package sched.app

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import sched.engine.Moment

/** Where a tap from outside the app (a notification, the widget) takes the person. */
sealed interface Destination {
    data object Home : Destination
    /** That item's day, with its form open. */
    data class Item(val id: Long, val at: Moment?) : Destination
    /** Straight into listening: the widget's mic. */
    data object Listen : Destination
    /** The to-do list, grown open: the widget's count. */
    data object ToDo : Destination
}

/**
 * Every way into the app and every broadcast to it, built once, with the same flags. A destination travels as intent
 * extras and is read back by [read] in the activity.
 */
object Open {
    private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    private const val WHERE = "where"
    private const val ITEM = "item"
    private const val AT = "at"

    /** Opens the app at `to`. `code` keeps each notification's or button's intent its own. */
    fun app(context: Context, to: Destination, code: Int = 0): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        when (to) {
            Destination.Home -> {}
            Destination.Listen -> intent.putExtra(WHERE, "listen")
            Destination.ToDo -> intent.putExtra(WHERE, "todo")
            is Destination.Item -> { intent.putExtra(WHERE, "item").putExtra(ITEM, to.id); to.at?.let { intent.putExtra(AT, it.minutes) } }
        }
        return PendingIntent.getActivity(context, code, intent, FLAGS)
    }

    /** A broadcast to one of the app's receivers. The `uri` makes each one distinct, so it can be replaced or cancelled. */
    fun broadcast(context: Context, receiver: Class<*>, uri: String, action: String? = null, extras: Intent.() -> Unit = {}): PendingIntent {
        val intent = Intent(context, receiver).setData(Uri.parse(uri)).apply { action?.let { setAction(it) } }.apply(extras)
        return PendingIntent.getBroadcast(context, 0, intent, FLAGS)
    }

    /** Where an intent that opened the activity wants to go; it is read once, then cleared. */
    fun read(intent: Intent?): Destination {
        val where = intent?.getStringExtra(WHERE) ?: return Destination.Home
        intent.removeExtra(WHERE)
        return when (where) {
            "listen" -> Destination.Listen
            "todo" -> Destination.ToDo
            "item" -> Destination.Item(intent.getLongExtra(ITEM, -1), if (intent.hasExtra(AT)) Moment(intent.getIntExtra(AT, 0)) else null)
            else -> Destination.Home
        }
    }
}
