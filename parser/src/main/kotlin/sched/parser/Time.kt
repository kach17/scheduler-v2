package sched.parser

import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** All times are local wall-clock times. Time zones are handled at the Android edge. */

enum class Kind { APPOINTMENT, TASK, REMINDER }
enum class Freq { DAILY, WEEKLY, MONTHLY }

data class TimeRange(val start: LocalDateTime, val end: LocalDateTime) {
    init { require(!end.isBefore(start)) { "end before start" } }
    fun overlaps(o: TimeRange) = start.isBefore(o.end) && o.start.isBefore(end)
    val duration: Duration get() = Duration.between(start, end)
}

/**
 * - Every N days:        DAILY, interval = N
 * - Selected weekdays:   WEEKLY, weekdays = {...}
 * - Weekly:              WEEKLY, weekdays empty (uses the anchor's weekday)
 * - Monthly:             MONTHLY (clamped to month length)
 */
data class Recurrence(val freq: Freq, val interval: Int = 1, val weekdays: Set<DayOfWeek> = emptySet()) {
    init { require(interval >= 1) { "interval must be >= 1" } }

    fun matches(anchor: LocalDate, d: LocalDate): Boolean {
        if (d.isBefore(anchor)) return false
        return when (freq) {
            Freq.DAILY -> ChronoUnit.DAYS.between(anchor, d) % interval == 0L
            Freq.WEEKLY -> {
                val monday = TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)
                val weeks = ChronoUnit.WEEKS.between(anchor.with(monday), d.with(monday))
                val days = weekdays.ifEmpty { setOf(anchor.dayOfWeek) }
                weeks % interval == 0L && d.dayOfWeek in days
            }
            Freq.MONTHLY -> {
                val months = ChronoUnit.MONTHS.between(anchor.withDayOfMonth(1), d.withDayOfMonth(1))
                months % interval == 0L && d.dayOfMonth == minOf(anchor.dayOfMonth, d.lengthOfMonth())
            }
        }
    }

    /** Occurrence dates in [from, to] (inclusive). */
    fun datesBetween(anchor: LocalDate, from: LocalDate, to: LocalDate): List<LocalDate> {
        val out = ArrayList<LocalDate>()
        var d = if (from.isAfter(anchor)) from else anchor
        while (!d.isAfter(to)) {
            if (matches(anchor, d)) out.add(d)
            d = d.plusDays(1)
        }
        return out
    }
}
