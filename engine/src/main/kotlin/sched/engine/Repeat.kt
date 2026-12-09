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

    val text: String
        get() = buildString {
            append(LETTER.getValue(rule.freq)).append(rule.interval)
            if (rule.weekdays.isNotEmpty()) append(':').append(rule.weekdays.sorted().joinToString(",") { it.name.take(2) })
            until?.let { append('>').append(it) }
        }

    companion object {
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
