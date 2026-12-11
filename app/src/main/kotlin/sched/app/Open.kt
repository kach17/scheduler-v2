package sched.app

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import sched.engine.Arrival
import sched.engine.Moment

/**
 * Every way into the app and every broadcast to it, built once, with the same flags. Where each lands is the engine's
 * [Arrival] (decided in `Nav.arrive`); it travels in the intent and is read back by [read]. None: the app as it was left.
 */
object Open {
    private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    private const val ITEM = "item"
    private const val AT = "at"

    /** Opens the app at `to`. `code` keeps each notification's or button's intent its own. */
    fun app(context: Context, to: Arrival?, code: Int = 0): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        // Each kind by its action, so two kinds never share one pending intent; an item's extras are kept apart by `code`.
        when (to) {
            null -> {}
            is Arrival.Item -> { intent.setAction(ITEM_ACTION).putExtra(ITEM, to.id); to.at?.let { intent.putExtra(AT, it.minutes) } }
            Arrival.Today -> intent.setAction(TODAY)
            Arrival.Talk -> intent.setAction(TALK)
            Arrival.ToDo -> intent.setAction(TODO_LIST)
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
    private const val TODAY = "sched.app.TODAY"
    private const val ITEM_ACTION = "sched.app.ITEM"

    /** A broadcast to one of the app's receivers. The `uri` makes each one distinct, so it can be replaced or cancelled. */
    fun broadcast(context: Context, receiver: Class<*>, uri: String, action: String? = null, extras: Intent.() -> Unit = {}): PendingIntent {
        val intent = Intent(context, receiver).setData(Uri.parse(uri)).apply { action?.let { setAction(it) } }.apply(extras)
        return PendingIntent.getBroadcast(context, 0, intent, FLAGS)
    }

    /** Where an intent that opened the activity wants to go; it is read once, then cleared, so a recreated screen does not go again. */
    fun read(intent: Intent?): Arrival? {
        val to = when (intent?.action) {
            TALK -> Arrival.Talk
            TODO_LIST -> Arrival.ToDo
            TODAY -> Arrival.Today
            ITEM_ACTION -> Arrival.Item(intent.getLongExtra(ITEM, -1), if (intent.hasExtra(AT)) Moment(intent.getIntExtra(AT, 0)) else null)
            else -> null
        }
        if (to != null) intent?.action = Intent.ACTION_MAIN
        return to
    }
}
