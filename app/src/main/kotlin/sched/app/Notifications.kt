package sched.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.Uri
import sched.engine.Button
import sched.engine.Notice
import sched.engine.Ring
import sched.engine.Words

/**
 * The notification surface. It draws what the engine says, in the engine's words: a ring with Done and Snooze, the result of
 * an action as a notice (with Undo, for the same 6 or 10 seconds as in the app), and the list of what was missed while off.
 */
object Notifications {
    private const val RINGS = "rings"
    private const val NOTICES = "notices"
    private const val MISSED = "missed"
    private const val MISSED_ID = 1

    fun channels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(RINGS, Words.CHANNEL_RINGS, NotificationManager.IMPORTANCE_HIGH))
        nm.createNotificationChannel(NotificationChannel(NOTICES, Words.CHANNEL_NOTICES, NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(NotificationChannel(MISSED, Words.CHANNEL_MISSED, NotificationManager.IMPORTANCE_DEFAULT))
    }

    /** One notification per occurrence: a nag replaces the earlier ring instead of stacking up. */
    fun idOf(item: Long, at: Int?) = "$item@$at".hashCode()

    fun ring(context: Context, r: Ring) {
        val id = idOf(r.item, r.at?.minutes)
        val n = Notification.Builder(context, RINGS)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(r.title)
            .setContentText(r.time)
            .setCategory(Notification.CATEGORY_REMINDER)
            .setContentIntent(open(context, id) { putExtra(MainActivity.ITEM, r.item); r.at?.let { putExtra(MainActivity.AT, it.minutes) } })
            .setAutoCancel(true)
            .addAction(action(context, Words.DONE, ActionReceiver.DONE, id) { putExtra(ActionReceiver.ITEM, r.item); r.at?.let { putExtra(ActionReceiver.AT, it.minutes) } })
            .addAction(action(context, Words.SNOOZE, ActionReceiver.SNOOZE, id) { putExtra(ActionReceiver.ITEM, r.item); r.at?.let { putExtra(ActionReceiver.AT, it.minutes) } })
            .build()
        post(context, id, n)
    }

    /** The result of a notification action, in place of the ring, gone after the notice's own time. */
    fun notice(context: Context, id: Int, notice: Notice) {
        val b = Notification.Builder(context, NOTICES)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(notice.text)
            .setContentIntent(open(context))
            .setAutoCancel(true)
            .setTimeoutAfter(notice.seconds * 1000L)
        when (val button = notice.button) {
            is Button.Undo -> b.addAction(action(context, button.label, ActionReceiver.UNDO, id) { putExtra(ActionReceiver.TOKEN, button.token) })
            else -> {}
        }
        post(context, id, b.build())
    }

    fun missed(context: Context, lines: List<String>) {
        val style = Notification.InboxStyle()
        lines.take(MAX_LINES).forEach { style.addLine(it) }
        if (lines.size > MAX_LINES) style.setSummaryText("+${lines.size - MAX_LINES}")
        val n = Notification.Builder(context, MISSED)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(Words.MISSED_TITLE)
            .setContentText(lines.joinToString(", "))
            .setStyle(style)
            .setContentIntent(open(context))
            .setAutoCancel(true)
            .build()
        post(context, MISSED_ID, n)
    }

    private fun post(context: Context, id: Int, n: Notification) {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.areNotificationsEnabled()) nm.notify(id, n)
    }

    /** Opens the app; with an item, on that item's day with its form open. `code` keeps each notification's extras its own. */
    private inline fun open(context: Context, code: Int = 0, extras: Intent.() -> Unit = {}): PendingIntent = PendingIntent.getActivity(
        context, code, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP).apply(extras),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private inline fun action(context: Context, label: String, what: String, id: Int, extras: Intent.() -> Unit): Notification.Action {
        val intent = Intent(context, ActionReceiver::class.java).setAction(what).setData(Uri.parse("sched://action/$what/$id"))
            .putExtra(ActionReceiver.NOTIFICATION, id).apply(extras)
        val pi = PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return Notification.Action.Builder(Icon.createWithResource(context, android.R.drawable.ic_popup_reminder), label, pi).build()
    }

    private const val MAX_LINES = 6
}
