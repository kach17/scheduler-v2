package sched.engine

/**
 * One alarm the phone should hold. `key` is stable for the same ring of the same occurrence, so the app can tell
 * what to set and what to cancel. `nag` 0 is the first ring; later ones repeat it until it is answered.
 */
data class Alarm(val key: String, val at: Moment, val item: Long, val occurrence: Moment?, val title: String, val nag: Int)

/** What the widget shows: the day, what is next today, and how many things need the person. */
data class Widget(val title: String, val next: List<Occurrence>, val attention: Int, val empty: String?)

/**
 * What the phone should look like now: every alarm to hold, the widget, and what was missed since the last run
 * (shown as one notification). It runs after every change, on boot, on a time or zone change and when a permission changes.
 */
data class Plan(val alarms: List<Alarm>, val widget: Widget, val missed: List<Occurrence>) {

    /** What to set and what to cancel, given the plan the phone holds now. */
    fun since(previous: Plan?): AlarmChanges {
        val old = previous?.alarms?.associateBy { it.key } ?: emptyMap()
        val new = alarms.associateBy { it.key }
        return AlarmChanges(set = alarms.filter { old[it.key] != it }, cancel = old.keys.filter { it !in new })
    }

    companion object {
        /** How far ahead alarms are set, and how many at most: the phone limits how many an app may hold. */
        const val DAYS_AHEAD = 7
        const val MAX_ALARMS = 100

        fun of(s: Snapshot, c: Context, since: Moment?): Plan {
            val now = c.moment
            val settings = s.settings
            val nags = settings[Setting.NAGS]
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

            val look = Look(s, now, c)
            val today = s.occurrences(Span(now, Moment.startOf(c.today.plusDays(1)))).filter { it.open }
            val attention = Attention.of(look)
            val widget = Widget(Words.day(c.today, c), today.take(3), attention.total, if (today.isEmpty()) Words.NOTHING_PLANNED else null)

            val missed = if (since == null) emptyList() else look.around.filter { o ->
                val at = o.item.kind.missedAt(o, settings)
                o.open && at != null && at > since && at <= now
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

data class AlarmChanges(val set: List<Alarm>, val cancel: List<String>)
