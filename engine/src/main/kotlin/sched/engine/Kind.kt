package sched.engine

/**
 * What an item is, as data: how it occupies time and whether it alerts. Code asks the kind, never which kind it is,
 * so a new kind is one more value here.
 */
class Kind private constructor(
    val name: String,
    /** Stored in the item row. */
    val code: String,
    /** The icon the UI draws for it. */
    val glyph: String,
    /** It cannot exist without a time. */
    val needsTime: Boolean,
    /** It takes up time, so it can clash and free-slot search avoids it. */
    val blocksTime: Boolean,
    /** It rings at its time. */
    val alerts: Boolean,
    /** How long it lasts when no length was given. */
    val defaultMinutes: Int,
    /** When an occurrence still open counts as missed, or null if it never does (an appointment just passes). */
    private val missedRule: (Occurrence, Settings) -> Moment?,
) {
    fun missedAt(o: Occurrence, settings: Settings): Moment? = if (o.start == null) null else missedRule(o, settings)

    /** It is something to do, so it can be finished: tasks and reminders. An appointment just passes. */
    val finishable: Boolean get() = this !== APPOINTMENT

    override fun toString() = name

    companion object {
        val APPOINTMENT = Kind("appointment", "a", "calendar", needsTime = true, blocksTime = true, alerts = true, defaultMinutes = 60) { _, _ -> null }
        /** A task with a time rings at it, and is missed once its planned time is over. */
        val TASK = Kind("task", "t", "check", needsTime = false, blocksTime = true, alerts = true, defaultMinutes = 30) { o, _ -> o.span!!.end }
        /** A reminder is missed when its last nag has rung unanswered. */
        val REMINDER = Kind("reminder", "r", "bell", needsTime = true, blocksTime = false, alerts = true, defaultMinutes = 5) { o, s ->
            alertOf(o) + s.nags * NAG_GAP + 1
        }
        val ALL = listOf(APPOINTMENT, TASK, REMINDER)
        fun of(code: String) = ALL.first { it.code == code }
    }
}

/** Minutes between one nag and the next. */
const val NAG_GAP = 10

/** A snooze is always this long: one tap, nothing to choose. */
const val SNOOZE_MINUTES = 10

/** When an occurrence rings: its start, less the item's lead time. */
fun alertOf(o: Occurrence): Moment = o.start!! - (o.item.remindBefore ?: 0)
