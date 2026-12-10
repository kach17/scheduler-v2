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
    /** The app icon's shortcuts (res/xml/shortcuts.xml): listening at once, or the to-do list open. */
    data object Talk : Destination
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
            is Destination.Item -> { intent.putExtra(WHERE, "item").putExtra(ITEM, to.id); to.at?.let { intent.putExtra(AT, it.minutes) } }
            Destination.Talk -> intent.setAction(TALK)
            Destination.ToDo -> intent.setAction(TODO_LIST)
        }
        return PendingIntent.getActivity(context, code, intent, FLAGS)
    }

    /** The capture screen over the home screen: listening at once (the widget's mic), or with the to-do list open (its count). */
    fun capture(context: Context, code: Int, toDo: Boolean = false): PendingIntent =
        PendingIntent.getActivity(context, code, Intent(context, CaptureActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra(TODO, toDo), FLAGS)

    /** The capture screen was opened for the to-do list. */
    const val TODO = "todo"

    /** The shortcuts' actions, as res/xml/shortcuts.xml names them. */
    private const val TALK = "sched.app.TALK"
    private const val TODO_LIST = "sched.app.TODO"

    /** A broadcast to one of the app's receivers. The `uri` makes each one distinct, so it can be replaced or cancelled. */
    fun broadcast(context: Context, receiver: Class<*>, uri: String, action: String? = null, extras: Intent.() -> Unit = {}): PendingIntent {
        val intent = Intent(context, receiver).setData(Uri.parse(uri)).apply { action?.let { setAction(it) } }.apply(extras)
        return PendingIntent.getBroadcast(context, 0, intent, FLAGS)
    }

    /** Where an intent that opened the activity wants to go; it is read once, then cleared. */
    fun read(intent: Intent?): Destination {
        when (intent?.action) {
            TALK -> return Destination.Talk.also { intent.action = Intent.ACTION_MAIN }
            TODO_LIST -> return Destination.ToDo.also { intent.action = Intent.ACTION_MAIN }
        }
        val where = intent?.getStringExtra(WHERE) ?: return Destination.Home
        intent.removeExtra(WHERE)
        return when (where) {
            "item" -> Destination.Item(intent.getLongExtra(ITEM, -1), if (intent.hasExtra(AT)) Moment(intent.getIntExtra(AT, 0)) else null)
            else -> Destination.Home
        }
    }
}
