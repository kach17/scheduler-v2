package sched.app

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import sched.engine.Complete
import sched.engine.Input
import sched.engine.Moment
import sched.engine.Snooze
import sched.engine.Source
import sched.engine.Target
import sched.engine.Undo
import java.util.UUID

/** An alarm went off: tell the engine. Nothing rings for an item that was deleted or done since. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val item = intent.getLongExtra(ITEM, -1)
        val at = if (intent.hasExtra(AT)) Moment(intent.getIntExtra(AT, 0)) else null
        // An input like any other: the engine rings if it still can, and the runner posts it.
        App.of(context).writer.send(this, Input.Ring(UUID.randomUUID().toString(), item, at))
    }

    companion object {
        const val ITEM = "item"
        const val AT = "at"
    }
}

/** Done, Snooze and Undo from a notification: each is one command through the same engine as everything else. */
class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = App.of(context)
        val notification = intent.getIntExtra(NOTIFICATION, 0)
        val item = intent.getLongExtra(ITEM, -1)
        val at = if (intent.hasExtra(AT)) Moment(intent.getIntExtra(AT, 0)) else null
        val command = when (intent.action) {
            DONE -> Complete(Target.Id(item, at))
            SNOOZE -> Snooze(Target.Id(item, at))
            UNDO -> Undo(intent.getLongExtra(TOKEN, -1))
            else -> return
        }
        // The reply goes back to this notification: the engine says so, and the runner draws it.
        app.writer.send(this, Input.Run(UUID.randomUUID().toString(), command, Source.NOTIFICATION, origin = notification.toString()))
    }

    companion object {
        const val DONE = "sched.DONE"
        const val SNOOZE = "sched.SNOOZE"
        const val UNDO = "sched.UNDO"
        const val ITEM = "item"
        const val AT = "at"
        const val TOKEN = "token"
        const val NOTIFICATION = "notification"
    }
}

/**
 * The phone started, the app was updated, the clock or zone changed, or exact alarms were allowed or taken away.
 * Alarms do not survive a restart, and the same wall-clock time is a different instant after a zone change: set them all again.
 */
class SystemReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = App.of(context)
        val phone = app.phone
        if (intent.action !in HANDLED) return
        // What was missed while the phone was off: an input, listed once by the runner, before everything is set again.
        val started = phone.lastRan()?.takeIf { intent.action == Intent.ACTION_BOOT_COMPLETED }?.let { Input.Started(UUID.randomUUID().toString(), it) }
        val fresh = intent.action != WAKE
        // On the engine's thread, after anything already sent, so the phone is brought in line with the latest plan. A wake
        // means only that the widget's line would now say something else; anything else sets everything again.
        app.writer.later(this, started) { phone.reconcile(fresh = fresh) }
    }

    companion object {
        const val WAKE = "sched.app.WAKE"
        private val HANDLED = setOf(
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED, WAKE,
        )
    }
}
