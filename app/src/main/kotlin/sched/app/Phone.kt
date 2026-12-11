package sched.app

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.text.format.DateFormat
import sched.engine.Device
import sched.engine.Engine
import sched.engine.Held
import sched.engine.Moment
import sched.engine.Requirement
import java.time.LocalDateTime

/**
 * The one door to the phone: tells the engine what the phone holds and runs what comes back ([Engine.phone]). It decides
 * nothing; it remembers what it holds, so it knows what to cancel even after the process was killed. The wake comes back
 * here, through the same plan: nothing polls. Already in line: nothing runs and nothing is written.
 */
class Phone(private val context: Context, private val engine: Engine, private val runner: Runner) {
    private val prefs = Memory.of(context)

    /**
     * `fresh`: the clock, the zone or the app changed, so every alarm is set again and everything drawn again.
     * `redraw`: the launcher asked for the widget, so it is drawn even if it shows the same.
     */
    @Synchronized
    fun reconcile(fresh: Boolean = false, redraw: Boolean = false) {
        val held = load()
        val synced = engine.phone(held.copy(rings = Notifications.showing(context), widget = held.widget.takeUnless { redraw }), fresh)
        if (synced.outputs.isEmpty()) return
        runner.run(synced.outputs)
        save(synced.held)
    }

    /** When the phone last ran, for what a restart missed. */
    fun lastRan(): LocalDateTime? = load().ran

    private fun load() = Held(
        alarms = prefs.getStringSet(HELD, emptySet()).orEmpty().mapNotNull { e ->
            val (key, at) = e.split('=').takeIf { it.size == 2 } ?: return@mapNotNull null
            at.toIntOrNull()?.let { key to Moment(it) }
        }.toMap(),
        widget = prefs.getString(WIDGET, null),
        wake = if (prefs.contains(WAKE)) Moment(prefs.getInt(WAKE, 0)) else null,
        ran = prefs.getString(RAN, null)?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() },
    )

    private fun save(h: Held) {
        val e = prefs.edit()
            .putStringSet(HELD, h.alarms.map { (k, at) -> "$k=${at.minutes}" }.toSet())
            .putString(WIDGET, h.widget)
            .putString(RAN, h.ran?.toString())
        val wake = h.wake
        if (wake != null) e.putInt(WAKE, wake.minutes) else e.remove(WAKE)
        e.apply()
    }

    private companion object {
        const val HELD = "held"
        const val WIDGET = "widget"
        const val WAKE = "wake"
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
