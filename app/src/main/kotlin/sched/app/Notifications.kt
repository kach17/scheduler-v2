package sched.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Bundle
import sched.engine.Arrival
import sched.engine.Button
import sched.engine.Moment
import sched.engine.Notice
import sched.engine.Ring
import sched.engine.Target
import sched.engine.Words

/**
 * The notification surface. It draws what the engine says, in the engine's words: a ring (with Done and Snooze when it can be
 * finished), the result of an action as a notice (with Undo, for the same time as in the app), and the list of what was
 * missed while off.
 */
object Notifications {
    private const val RINGS = "rings"
    private const val NOTICES = "notices"
    private const val MISSED = "missed"
    private const val MISSED_ID = 1

    /**
     * BLUEPRINT: alerting. A ring is the one thing that sounds: it comes up over what is on screen, with the phone's own sound
     * and a vibration. A notice after an action and the list of what was missed arrive quietly.
     */
    fun channels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(RINGS, Words.CHANNEL_RINGS, NotificationManager.IMPORTANCE_HIGH).apply {
            enableVibration(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        })
        for ((id, name) in listOf(NOTICES to Words.CHANNEL_NOTICES, MISSED to Words.CHANNEL_MISSED)) {
            nm.createNotificationChannel(NotificationChannel(id, name, NotificationManager.IMPORTANCE_LOW).apply {
                setSound(null, null)
                enableVibration(false)
            })
        }
    }

    /** One notification per occurrence: a nag replaces the earlier ring instead of stacking up. */
    fun idOf(item: Long, at: Int?) = "$item@$at".hashCode()

    fun ring(context: Context, r: Ring) {
        val id = idOf(r.item, r.at?.minutes)
        val n = Notification.Builder(context, RINGS)
            .setSmallIcon(R.drawable.ic_bell)
            .setContentTitle(r.heading)
            .setContentText(r.time)
            .setCategory(Notification.CATEGORY_REMINDER)
            // What it rang for, so the plan can say when it no longer holds (withdraw).
            .addExtras(Bundle().apply { putLong(ITEM, r.item); r.at?.let { putInt(AT, it.minutes) } })
            .setContentIntent(Open.app(context, Arrival.Item(r.item, r.at), id))
            .setAutoCancel(true)
        // An appointment just passes: its heads-up and its start ring have nothing to finish or put off.
        if (r.finishable) {
            n.addAction(action(context, Words.DONE, R.drawable.ic_check, ActionReceiver.DONE, id) { onItem(r) })
            n.addAction(action(context, Words.SNOOZE, R.drawable.ic_bell, ActionReceiver.SNOOZE, id) { onItem(r) })
        }
        post(context, id, n.build())
    }

    /** The rings showing now, by what each rang for: what the phone holds, for the engine to compare with the plan. */
    fun showing(context: Context): List<Target.Id> =
        context.getSystemService(NotificationManager::class.java).activeNotifications.filter { it.notification.channelId == RINGS }.mapNotNull { sbn ->
            val e = sbn.notification.extras
            if (!e.containsKey(ITEM)) null else Target.Id(e.getLong(ITEM), if (e.containsKey(AT)) Moment(e.getInt(AT)) else null)
        }

    /** Takes back a ring that no longer holds. A notice that replaced it keeps its own time. */
    fun withdraw(context: Context, target: Target.Id) =
        context.getSystemService(NotificationManager::class.java).cancel(idOf(target.id, target.at?.minutes))

    /** The result of a notification action, in place of the ring, gone after the notice's own time. */
    fun notice(context: Context, id: Int, notice: Notice) {
        val b = Notification.Builder(context, NOTICES)
            .setSmallIcon(R.drawable.ic_bell)
            .setContentTitle(notice.text)
            .setContentIntent(Open.app(context, null))
            .setAutoCancel(true)
            .setTimeoutAfter(notice.seconds * 1000L)
        when (val button = notice.button) {
            is Button.Undo -> b.addAction(action(context, button.label, R.drawable.ic_check, ActionReceiver.UNDO, id) { putExtra(ActionReceiver.TOKEN, button.token) })
            else -> {}
        }
        post(context, id, b.build())
    }

    fun missed(context: Context, lines: List<String>) {
        val style = Notification.InboxStyle()
        lines.take(MAX_LINES).forEach { style.addLine(it) }
        if (lines.size > MAX_LINES) style.setSummaryText("+${lines.size - MAX_LINES}")
        val n = Notification.Builder(context, MISSED)
            .setSmallIcon(R.drawable.ic_bell)
            .setContentTitle(Words.MISSED_TITLE)
            .setContentText(lines.joinToString(", "))
            .setStyle(style)
            .setContentIntent(Open.app(context, Arrival.ToDo))
            .setAutoCancel(true)
            .build()
        post(context, MISSED_ID, n)
    }

    private fun post(context: Context, id: Int, n: Notification) {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.areNotificationsEnabled()) nm.notify(id, n)
    }

    /** Opens the app; with an item, on that item's day with its form open. `code` keeps each notification's extras its own. */
    private fun Intent.onItem(r: Ring) {
        putExtra(ActionReceiver.ITEM, r.item)
        r.at?.let { putExtra(ActionReceiver.AT, it.minutes) }
    }

    private fun action(context: Context, label: String, icon: Int, what: String, id: Int, extras: Intent.() -> Unit): Notification.Action {
        val pi = Open.broadcast(context, ActionReceiver::class.java, "sched://action/$what/$id", what) {
            putExtra(ActionReceiver.NOTIFICATION, id); extras()
        }
        return Notification.Action.Builder(Icon.createWithResource(context, icon), label, pi).build()
    }

    private const val MAX_LINES = 6
    private const val ITEM = "sched.item"
    private const val AT = "sched.at"
}
