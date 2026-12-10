package sched.engine

/**
 * One alarm the phone should hold. `key` is stable for the same ring of the same occurrence, so the app can tell
 * what to set and what to cancel. `nag` 0 is the first ring; later ones repeat it until it is answered.
 */
data class Alarm(val key: String, val at: Moment, val item: Long, val occurrence: Moment?, val title: String, val nag: Int)

/**
 * What the widget shows, each thing once: the [lead] line (what is happening now with its end, or the next thing with its
 * time, or that nothing else is planned), up to [THEN] things [after] it, and the to-do count. Clock times, since a widget
 * cannot redraw every minute. [leadItem] is what the lead line opens.
 */
data class Widget(val lead: String, val leadItem: Occurrence?, val after: List<Occurrence>, val todo: Int, val warm: Boolean) {
    companion object { const val THEN = 3 }
}

/**
 * What the phone should look like now: every alarm to hold, the widget, and what was missed since the last run
 * (shown as one notification). It runs after every change, on boot, on a time or zone change and when a permission changes.
 */
data class Plan(val alarms: List<Alarm>, val widget: Widget, val missed: List<Occurrence>) {

    /**
     * What to set and what to cancel, given what the phone holds now (key to time, as the app saved it after the last run).
     * Pass `held` empty after a time or zone change: every alarm must then be set again, because the same wall-clock time is
     * a different instant.
     */
    fun against(held: Map<String, Moment>): AlarmChanges =
        AlarmChanges(set = alarms.filter { held[it.key] != it.at }, cancel = held.keys.filter { k -> alarms.none { it.key == k } })

    companion object {
        /** How far ahead alarms are set, and how many at most: the phone limits how many an app may hold. */
        const val DAYS_AHEAD = 7
        const val MAX_ALARMS = 100

        fun of(s: Snapshot, c: Context, since: Moment?): Plan {
            val now = c.moment
            val settings = s.settings
            val nags = settings.nags
            val window = Span(now - (nags * NAG_GAP + Moment.DAY), now + DAYS_AHEAD * Moment.DAY)
            val alarms = s.occurrences(window).asSequence()
                .filter { it.open && it.item.kind.alerts && it.start != null }
                .flatMap { o ->
                    (0..nags).asSequence().mapNotNull { n ->
                        val at = outOfQuiet(alertOf(o) + n * NAG_GAP, settings)
                        if (at <= now) null else Alarm(keyOf(o, n), at, o.id, o.at, o.item.title, n)
                    }
                }
                .sortedBy { it.at }.take(MAX_ALARMS).toList()

            val look = Scene(s, now, c)
            val attention = Attention.of(look)
            val ahead = DayModel.of(s, c, c.today).blocks.filter { it.state == BlockState.RUNNING || it.state == BlockState.NEXT || it.state == BlockState.NORMAL }
            val first = ahead.firstOrNull()
            val lead = when {
                first == null -> Words.NOTHING_ELSE
                first.state == BlockState.RUNNING -> Words.until(first.title, first.occurrence.span!!.end.time, c)
                else -> Words.entry(first.occurrence, c)
            }
            val todo = ToDoModel.of(s, c, attention)
            val widget = Widget(lead, first?.occurrence, ahead.drop(1).take(Widget.THEN).map { it.occurrence }, todo.count, todo.warm)

            // Missed by the attention rule, and only what became missed since the last run.
            val missed = if (since == null) emptyList() else look.around.filter { o ->
                Missed.reason(o, look) != null && o.item.kind.missedAt(o, settings)!! > since
            }
            return Plan(alarms, widget, missed)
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

/** What a ringing reminder shows: its title and when, with Done and Snooze acting on `item` at `at`. */
data class Ring(val item: Long, val at: Moment?, val title: String, val time: String, val glyph: String)

data class AlarmChanges(val set: List<Alarm>, val cancel: List<String>)
