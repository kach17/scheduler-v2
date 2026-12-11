package sched.engine

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * A local wall-clock minute, counted from 1970-01-01 00:00. 9:00 stays 9:00 when the zone changes, and moments sort as one int.
 * It becomes an instant only at the Android edge, when an alarm is set.
 */
@JvmInline
value class Moment(val minutes: Int) : Comparable<Moment> {
    override fun compareTo(other: Moment) = minutes.compareTo(other.minutes)
    operator fun plus(m: Int) = Moment(minutes + m)
    operator fun minus(m: Int) = Moment(minutes - m)
    operator fun minus(o: Moment): Int = minutes - o.minutes

    val date: LocalDate get() = LocalDate.ofEpochDay(Math.floorDiv(minutes, DAY).toLong())
    val time: LocalTime get() = LocalTime.of(Math.floorMod(minutes, DAY) / 60, Math.floorMod(minutes, DAY) % 60)
    override fun toString() = "$date $time"

    companion object {
        const val DAY = 1440
        fun of(d: LocalDate, t: LocalTime) = Moment((d.toEpochDay() * DAY).toInt() + t.minuteOfDay)
        fun of(dt: LocalDateTime) = of(dt.toLocalDate(), dt.toLocalTime())
        fun startOf(d: LocalDate) = of(d, LocalTime.MIDNIGHT)
    }
}

/** A stretch of time, end exclusive. Used for clashes, free slots, repeat windows, queries and quiet hours. */
data class Span(val start: Moment, val end: Moment) {
    init { require(end >= start) { "a span cannot end before it starts" } }

    val minutes: Int get() = end - start
    /** The one day this span covers, if it covers one day at most. */
    val oneDay: java.time.LocalDate? get() = start.date.takeIf { java.time.temporal.ChronoUnit.DAYS.between(it, end.date) <= 1 }
    fun overlaps(o: Span) = start < o.end && o.start < end
    operator fun contains(m: Moment) = m >= start && m < end

    /** The free stretches of this span that none of `busy` covers, in order. */
    fun gaps(busy: List<Span>): List<Span> {
        val out = ArrayList<Span>()
        var from = start
        for (b in busy.filter { it.overlaps(this) }.sortedBy { it.start }) {
            if (b.start > from) out += Span(from, b.start)
            if (b.end > from) from = b.end
        }
        if (from < end) out += Span(from, end)
        return out
    }

    companion object {
        fun day(d: LocalDate) = Span(Moment.startOf(d), Moment.startOf(d.plusDays(1)))
        fun days(from: LocalDate, count: Int) = Span(Moment.startOf(from), Moment.startOf(from.plusDays(count.toLong())))
    }
}

/** Minutes since midnight: where a time sits in its day (BLUEPRINT: time). */
val LocalTime.minuteOfDay: Int get() = hour * 60 + minute

/** The time arithmetic every time row needs: the first time, and the minutes to the second, across midnight. */
fun gapOf(from: LocalTime, to: LocalTime): Int = Math.floorMod(to.toSecondOfDay() / 60 - from.toSecondOfDay() / 60, 24 * 60)

/** The next quarter hour from `t`. */
fun nextQuarter(t: LocalTime): LocalTime = t.withSecond(0).withNano(0).plusMinutes((15 - t.minute % 15).toLong())

/**
 * The small hours: after midnight and before the middle of the person's [sleep] hours, when they are most likely still in the
 * day before (DESIGN.md, Principles). "Tomorrow" said then means the coming morning. The middle, not waking: someone up at
 * 06:00 may have slept already, someone up at 01:30 most likely has not. None when the sleep hours never cross midnight.
 */
fun smallHours(now: LocalDateTime, sleep: Stretch): Boolean {
    val from = sleep.from.minuteOfDay
    val length = (sleep.to.minuteOfDay - from + Moment.DAY) % Moment.DAY
    if (length == 0) return false
    val middle = (from + length / 2) % Moment.DAY
    return middle < Moment.DAY / 2 && now.toLocalTime().minuteOfDay < middle
}
