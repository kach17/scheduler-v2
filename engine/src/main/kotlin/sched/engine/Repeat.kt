package sched.engine

import sched.parser.Freq
import sched.parser.Recurrence
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * How an item repeats, stored as one short text: `d3` every 3 days, `w1:MO,WE` weekly on Monday and Wednesday, `m1` monthly,
 * with `>2027-01-31` for an end date. Expanded when read, never stored as occurrences.
 */
data class Repeat(val rule: Recurrence, val until: LocalDate? = null) {

    /** How often, in the engine's own terms, so the app never needs the parser's types. */
    enum class Every { DAY, WEEK, MONTH }

    val every: Every get() = when (rule.freq) { Freq.DAILY -> Every.DAY; Freq.WEEKLY -> Every.WEEK; Freq.MONTHLY -> Every.MONTH }
    val interval: Int get() = rule.interval
    val weekdays: Set<DayOfWeek> get() = rule.weekdays

    /** Occurrence dates in [from, to], for a series that started on `anchor`. */
    fun dates(anchor: LocalDate, from: LocalDate, to: LocalDate): List<LocalDate> {
        val end = if (until != null && until < to) until else to
        return if (end < from) emptyList() else rule.datesBetween(anchor, from, end)
    }

    /** The day a new series starts: the first allowed day from `from` whose time is still ahead. */
    fun first(from: LocalDate, time: LocalTime, now: LocalDateTime): LocalDate {
        var d = from
        repeat(400) {
            if (allows(d) && d.atTime(time) > now) return d
            d = d.plusDays(1)
        }
        return from
    }

    private fun allows(d: LocalDate) = rule.freq != Freq.WEEKLY || rule.weekdays.isEmpty() || d.dayOfWeek in rule.weekdays

    /** The few ways of repeating the form offers by name. Anything else that was said ("every 3 days") is kept as it is. */
    enum class Preset(val label: String) {
        NEVER(Words.NEVER), DAILY(Words.DAILY), WEEKDAYS(Words.WEEKDAYS), WEEKLY(Words.WEEKLY), MONTHLY(Words.MONTHLY), AS_IT_IS(Words.CUSTOM);

        /** The repeat this preset means for an item on `date`; AS_IT_IS keeps `current`. */
        fun repeat(date: LocalDate, current: Repeat?): Repeat? = when (this) {
            NEVER -> null
            DAILY -> of(Every.DAY)
            WEEKDAYS -> of(Every.WEEK, 1, WORKDAYS)
            WEEKLY -> of(Every.WEEK, 1, setOf(date.dayOfWeek))
            MONTHLY -> of(Every.MONTH)
            AS_IT_IS -> current
        }

        companion object {
            fun of(r: Repeat?): Preset = when {
                r == null -> NEVER
                r.interval != 1 || r.until != null -> AS_IT_IS
                r.every == Every.DAY -> DAILY
                r.every == Every.MONTH -> MONTHLY
                r.weekdays == WORKDAYS -> WEEKDAYS
                r.weekdays.size <= 1 -> WEEKLY
                else -> AS_IT_IS
            }
        }
    }

    val text: String
        get() = buildString {
            append(LETTER.getValue(rule.freq)).append(rule.interval)
            if (rule.weekdays.isNotEmpty()) append(':').append(rule.weekdays.sorted().joinToString(",") { it.name.take(2) })
            until?.let { append('>').append(it) }
        }

    companion object {
        val WORKDAYS = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)

        fun of(every: Every, interval: Int = 1, weekdays: Set<DayOfWeek> = emptySet(), until: LocalDate? = null) = Repeat(
            Recurrence(when (every) { Every.DAY -> Freq.DAILY; Every.WEEK -> Freq.WEEKLY; Every.MONTH -> Freq.MONTHLY }, interval, weekdays), until,
        )

        private val LETTER = mapOf(Freq.DAILY to 'd', Freq.WEEKLY to 'w', Freq.MONTHLY to 'm')
        private val TEXT = Regex("""^([dwm])(\d+)(?::([A-Z,]+))?(?:>(\d{4}-\d{2}-\d{2}))?$""")

        fun parse(text: String): Repeat {
            val m = requireNotNull(TEXT.matchEntire(text)) { "not a repeat: $text" }
            val freq = LETTER.entries.first { it.value == m.groupValues[1][0] }.key
            val days = m.groupValues[3].split(',').filter { it.isNotEmpty() }
                .map { d -> DayOfWeek.entries.first { it.name.startsWith(d) } }.toSet()
            val until = m.groupValues[4].ifEmpty { null }?.let(LocalDate::parse)
            return Repeat(Recurrence(freq, m.groupValues[2].toInt(), days), until)
        }
    }
}
