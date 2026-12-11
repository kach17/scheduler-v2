package sched.engine

import java.time.LocalDateTime

/**
 * What the app should do, as plain data (ARCHITECTURE.md): the engine decides, and one runner in the app carries each out
 * with one phone call. Nothing outside the runner touches the speaker, notifications, alarms or the widget.
 */
sealed interface Output {
    /** Say this aloud: a reply to something spoken, with Spoken replies on. */
    data class Say(val line: String) : Output
    /** Ring: a notification with Done and Snooze when it can be finished; an open app shows it in the dock too. */
    data class Ring(val ring: sched.engine.Ring) : Output
    /** The reply to a button pressed in a notification, in place of that notification ([origin]). */
    data class Notify(val origin: String?, val notice: Notice) : Output
    /** What was missed while the phone was off, as one notification. */
    data class Missed(val lines: List<String>) : Output
    /** Take back a ring that no longer holds. */
    data class Withdraw(val target: Target.Id) : Output
    data class SetAlarm(val alarm: Alarm) : Output
    data class CancelAlarm(val key: String) : Output
    /** Draw the widget with this. */
    data class DrawWidget(val widget: Widget) : Output
    /** Look again then: the one wake, replacing the last. */
    data class Wake(val at: Moment) : Output
}

/**
 * What the phone holds now, as the app last applied it: alarms by key, the rings it shows, the widget drawn and the wake set,
 * and when it last ran. The app keeps it; the engine compares it with the plan ([Engine.phone]).
 */
data class Held(
    val alarms: Map<String, Moment> = emptyMap(),
    val rings: List<Target.Id> = emptyList(),
    val widget: String? = null,
    val wake: Moment? = null,
    val ran: LocalDateTime? = null,
)

/** What to do to bring the phone in line, and what it then holds. Nothing to do: no outputs, and the same [held]. */
data class Synced(val outputs: List<Output>, val held: Held)
