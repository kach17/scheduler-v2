package sched.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import sched.engine.Alarm
import sched.engine.Moment
import sched.engine.Output
import java.time.ZoneId

/**
 * The one runner (ARCHITECTURE.md): carries out what the engine decided, each [Output] with one phone call, and decides
 * nothing. It is the only code that speaks, posts or takes back notifications, sets alarms, or draws the widget.
 */
class Runner(private val context: Context, private val speaker: Speaker) {
    private val alarms = context.getSystemService(AlarmManager::class.java)

    fun run(outputs: List<Output>) = outputs.forEach { o ->
        when (o) {
            is Output.Say -> speaker.say(o.line)
            is Output.Ring -> Notifications.ring(context, o.ring)
            is Output.Notify -> o.origin?.toIntOrNull()?.let { Notifications.notice(context, it, o.notice) }
            is Output.Missed -> Notifications.missed(context, o.lines)
            is Output.Withdraw -> Notifications.withdraw(context, o.target)
            is Output.SetAlarm -> at(o.alarm.at, ring(o.alarm.key, o.alarm))
            is Output.CancelAlarm -> alarms.cancel(ring(o.key, null))
            is Output.DrawWidget -> Widgets.draw(context, o.widget)
            is Output.Wake -> at(o.at, wake())
        }
    }

    /** One alarm at a wall-clock moment, exact when the phone allows it. */
    private fun at(m: Moment, pi: PendingIntent) {
        // A wall-clock time that does not exist on a daylight-saving day resolves to the next valid minute.
        val millis = m.date.atTime(m.time).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        try {
            if (alarms.canScheduleExactAlarms()) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pi)
            else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pi)
        } catch (e: SecurityException) {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pi)
        }
    }

    /** The one wake: always the same PendingIntent, so setting it again replaces the last one. */
    private fun wake(): PendingIntent = Open.broadcast(context, SystemReceiver::class.java, "sched://wake", SystemReceiver.WAKE) {}

    /** The same key always gives the same PendingIntent, so it can be cancelled later without the alarm itself. */
    private fun ring(key: String, a: Alarm?): PendingIntent = Open.broadcast(context, AlarmReceiver::class.java, "sched://ring/$key") {
        if (a != null) {
            putExtra(AlarmReceiver.ITEM, a.item)
            a.occurrence?.let { putExtra(AlarmReceiver.AT, it.minutes) }
        }
    }
}
