package sched.engine

/**
 * One alarm the phone should hold. `key` is stable for the same ring of the same occurrence, so the app can tell
 * what to set and what to cancel. `nag` 0 is the first ring; later ones repeat it until it is answered.
 */
data class Alarm(val key: String, val at: Moment, val item: Long, val occurrence: Moment?, val title: String, val nag: Int)

/**
 * What the widget shows, each thing once: the [lead] (what is on now, or the next thing; none when the rest of the day is
 * free), up to [THEN] things [after] it, and the to-do count. Clock times, and a countdown only in five-minute steps in the
 * hour before the next thing, since a widget cannot redraw every minute. Everything is worded already, so drawing it asks
 * nothing more of the engine.
 */
data class Widget(val lead: WidgetLine?, val after: List<WidgetLine>, val todo: Int, val warm: Boolean) {
    /** What it shows, as one text: the same text, the same widget, so it is not drawn again. */
    val key: String get() = (listOf(lead?.key, todo.toString(), warm.toString()) + after.map { it.key }).joinToString("\n")

    companion object { const val THEN = 3 }
}

/**
 * One thing on the widget: its start [time] (none while it is on), its [title], what the lead says under it ([note]: "until
 * 10:00" while it is on, "in 20 min" in the hour before it) and what a tap opens.
 */
data class WidgetLine(val time: String?, val title: String, val target: Target.Id, val note: String? = null) {
    val key: String get() = "$time|$title|$note|$target"
}

/**
 * What the phone should look like now: every alarm to hold, the widget, and which rings may still show ([ringing]). It runs
 * after every change, on boot, on a time or zone change and when a permission changes, and at [wake]: the next moment the
 * widget would say something else (what is on now ends, the next thing starts, or the day turns). Nothing polls: the phone is
 * told when to look again. Alarms and notifications are reconciled the same way: what the phone holds, against the plan.
 */
data class Plan(val alarms: List<Alarm>, val widget: Widget, val ringing: Set<Target.Id>, val wake: Moment) {

    /**
     * What to set and what to cancel, given what the phone holds now (key to time, as the app saved it after the last run).
     * Pass `held` empty after a time or zone change: every alarm must then be set again, because the same wall-clock time is
     * a different instant.
     */
    fun against(held: Map<String, Moment>): AlarmChanges =
        AlarmChanges(set = alarms.filter { held[it.key] != it.at }, cancel = held.keys.filter { k -> alarms.none { it.key == k } })

    /**
     * Which ring notifications to take back, given those showing: a ring stays while its occurrence is open and its first ring
     * has come. Finished, skipped, deleted or moved later, it goes; moved later, it rings again at its new time.
     */
    fun withdraw(showing: Collection<Target.Id>): List<Target.Id> = showing.filter { it !in ringing }

    companion object {
        /** How far ahead alarms are set, and how many at most: the phone limits how many an app may hold. */
        const val DAYS_AHEAD = 7
        /** The widget's countdown: shown in the last hour before the next thing, in steps of five minutes. */
        private const val HOUR = 60
        private const val STEP = 5
        const val MAX_ALARMS = 100

        /** From the models the screens already use ([today], [todo]), so the widget and the app say the same thing. */
        fun of(s: Snapshot, c: Context, today: DayModel, todo: ToDoModel): Plan {
            val now = c.moment
            val settings = s.settings
            val nags = settings.nags
            val window = Span(now - (nags * NAG_GAP + Moment.DAY), now + DAYS_AHEAD * Moment.DAY)
            val ringable = s.occurrences(window).filter { it.open && it.item.kind.alerts && it.start != null }.map { it to ringsOf(it, nags, settings) }
            val alarms = ringable.asSequence()
                .flatMap { (o, rings) ->
                    rings.asSequence().withIndex().mapNotNull { (n, at) ->
                        if (at <= now) null else Alarm(keyOf(o, n), at, o.id, o.at, o.item.title, n)
                    }
                }
                .sortedBy { it.at }.take(MAX_ALARMS).toList()
            val ringing = ringable.filter { (_, rings) -> rings.first() <= now }.mapTo(HashSet()) { (o, _) -> o.target }

            val ahead = today.blocks.filter { it.state == BlockState.RUNNING || it.state == BlockState.NEXT || it.state == BlockState.NORMAL }
            val first = ahead.firstOrNull()
            val running = first?.state == BlockState.RUNNING
            val start = first?.occurrence?.start?.takeIf { !running }
            val left = start?.let { it - now }
            val lead = first?.let {
                val o = it.occurrence
                if (running) WidgetLine(null, it.title, o.target, Words.untilTime(o.span!!.end.time, c))
                else WidgetLine(Words.timeOf(o, c), it.title, o.target, left?.takeIf { m -> m < HOUR }?.let { m -> Words.soon(m / STEP * STEP) })
            }
            val widget = Widget(
                lead, ahead.drop(1).take(Widget.THEN).map { WidgetLine(Words.timeOf(it.occurrence, c), it.title, it.occurrence.target) },
                todo.count, todo.warm,
            )
            val turn = Moment.startOf(c.today.plusDays(1))
            val change = first?.occurrence?.span?.let { if (running) it.end else it.start }
            // The countdown's next step: an hour ahead it starts at 55; then each five minutes, rounded down, so it is never late.
            val step = if (start == null || left == null) null else when {
                left >= HOUR -> start - (HOUR - 1)
                left >= STEP -> start - (left / STEP * STEP - 1)
                else -> null
            }
            val wake = listOfNotNull(change, step).filter { it > now && it < turn }.minOrNull() ?: turn
            return Plan(alarms, widget, ringing, wake)
        }

        /** What became missed (by the attention rule) since [since], when the phone last ran: listed once after a restart. */
        fun missed(s: Snapshot, c: Context, since: Moment): List<Occurrence> {
            val look = Scene(s, c.moment, c)
            return look.around.filter { o -> Missed.reason(o, look) != null && o.item.kind.missedAt(o, s.settings)!! > since }
        }

        /**
         * When an occurrence rings. An appointment: a heads-up at its lead time, so there is time to wrap up, and once more as it
         * starts; never after, since it has begun. A task or a reminder: at its time, then again up to `nags` times until
         * answered. A first ring inside sleep hours waits until they end, and the rest keep their spacing after it.
         */
        private fun ringsOf(o: Occurrence, nags: Int, settings: Settings): List<Moment> {
            val first = outOfQuiet(alertOf(o), settings)
            return if (o.item.kind == Kind.APPOINTMENT) listOf(first, outOfQuiet(o.start!!, settings)).distinct()
            else (0..nags).map { first + it * NAG_GAP }
        }

        /** Moving a single item keeps its keys, so its alarms are replaced rather than cancelled and set again. */
        private fun keyOf(o: Occurrence, nag: Int) = if (o.item.repeat == null) "a${o.id}#$nag" else "a${o.id}@${o.at?.minutes}#$nag"

        /** A ring inside quiet hours waits until they end. */
        private fun outOfQuiet(at: Moment, settings: Settings): Moment {
            if (!settings.isQuiet(at.time)) return at
            val end = Moment.of(at.date, settings.quietTo)
            return if (end > at) end else Moment.of(at.date.plusDays(1), settings.quietTo)
        }
    }
}

/**
 * What a ring shows: its [heading] ("Dentist in 15 min", "Dentist, now", "Time to start: Pay rent", or a reminder's title) and
 * when. Done and Snooze act on `item` at `at`, and only on what can be finished: an appointment just passes.
 */
data class Ring(val item: Long, val at: Moment?, val title: String, val heading: String, val time: String, val glyph: String, val finishable: Boolean) {
    /** What rang, as a command names it. */
    val target: Target.Id get() = Target.Id(item, at)
}

data class AlarmChanges(val set: List<Alarm>, val cancel: List<String>)
