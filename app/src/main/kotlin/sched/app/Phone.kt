package sched.app

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.text.format.DateFormat
import sched.engine.Alarm
import sched.engine.Engine
import sched.engine.Moment
import sched.engine.Device
import sched.engine.Requirement
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Brings the phone in line with the engine's plan: sets and cancels alarms, refreshes the widget, sets one wake for when the
 * widget would next say something else, and after a restart lists what was missed. It saves which alarms it set, so it knows
 * what to cancel even after the process was killed. The wake comes back here, through the same plan: nothing polls.
 */
class Phone(private val context: Context, private val engine: Engine) {
    private val prefs = context.getSharedPreferences("phone", Context.MODE_PRIVATE)
    private val alarms = context.getSystemService(AlarmManager::class.java)

    /**
     * `fresh`: the clock or zone changed or the app was replaced, so every alarm is set again.
     * `booted`: the phone just started, so whatever was missed while it was off is listed in one notification.
     */
    @Synchronized
    fun reconcile(fresh: Boolean = false, booted: Boolean = false) {
        val since = prefs.getString(RAN, null)?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() }
        val plan = engine.reconcile(since)
        val held = if (fresh) emptyMap() else prefs.getStringSet(HELD, emptySet()).orEmpty().mapNotNull { e ->
            val (key, at) = e.split('=').takeIf { it.size == 2 } ?: return@mapNotNull null
            at.toIntOrNull()?.let { key to Moment(it) }
        }.toMap()
        if (fresh) prefs.getStringSet(HELD, emptySet()).orEmpty().forEach { alarms.cancel(ring(it.substringBefore('='), null)) }
        val changes = plan.against(held)
        changes.cancel.forEach { alarms.cancel(ring(it, null)) }
        changes.set.forEach { set(it) }
        Widgets.refresh(context, plan.widget, force = fresh)
        at(plan.wake, wake())
        if (booted && plan.missed.isNotEmpty()) Notifications.missed(context, plan.missed.map { engine.line(it, withDay = true) })
        prefs.edit()
            .putStringSet(HELD, plan.alarms.map { "${it.key}=${it.at.minutes}" }.toSet())
            .putString(RAN, LocalDateTime.now().toString())
            .apply()
    }

    private fun set(a: Alarm) = at(a.at, ring(a.key, a))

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

    private companion object {
        const val HELD = "held"
        const val RAN = "ran"
    }
}

/** What the phone says about itself: which requirements are met, and its own 12 or 24 hour clock. */
class AndroidDevice(private val context: Context) : Device {
    override fun has(r: Requirement): Boolean = when (r) {
        Requirement.MICROPHONE -> context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        Requirement.SPEECH_PACK -> Voice.available(context)
        Requirement.NOTIFICATIONS -> context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
        Requirement.EXACT_ALARMS -> context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
    }

    override val clock24: Boolean get() = DateFormat.is24HourFormat(context)
}
