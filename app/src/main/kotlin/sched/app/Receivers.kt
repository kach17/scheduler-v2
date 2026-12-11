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

/** An alarm went off: ask the engine what to ring for. Nothing rings for an item that was deleted or done since. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val item = intent.getLongExtra(ITEM, -1)
        val at = if (intent.hasExtra(AT)) Moment(intent.getIntExtra(AT, 0)) else null
        App.of(context).engine.ring(item, at)?.let { Notifications.ring(context, it) }
        // The ring's alarm is spent: the plan moves on, and the phone keeps its "last ran" for what a restart would miss.
        App.of(context).phone.reconcile()
    }

    companion object {
        const val ITEM = "item"
        const val AT = "at"
    }
}

/** Done, Snooze and Undo from a notification: each is one command through the same engine as everything else. */
class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val engine = App.of(context).engine
        val notification = intent.getIntExtra(NOTIFICATION, 0)
        val item = intent.getLongExtra(ITEM, -1)
        val at = if (intent.hasExtra(AT)) Moment(intent.getIntExtra(AT, 0)) else null
        val command = when (intent.action) {
            DONE -> Complete(Target.Id(item, at))
            SNOOZE -> Snooze(Target.Id(item, at))
            UNDO -> Undo(intent.getLongExtra(TOKEN, -1))
            else -> return
        }
        val reply = engine.handle(Input.Run(UUID.randomUUID().toString(), command, Source.NOTIFICATION))
        reply.notice?.let { Notifications.notice(context, notification, it) }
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
        val phone = App.of(context).phone
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED -> phone.reconcile(fresh = true, booted = true)
            Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED -> phone.reconcile(fresh = true)
            // The widget's line would now say something else: the same reconcile as after any change.
            WAKE -> phone.reconcile()
        }
    }

    companion object {
        const val WAKE = "sched.app.WAKE"
    }
}
