package sched.parser

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters

/** Date arithmetic the parser needs: pure functions of their arguments, no clock, no storage. */

internal fun nextDateOf(t: LocalTime, now: LocalDateTime): LocalDate =
    if (now.toLocalDate().atTime(t).isAfter(now)) now.toLocalDate() else now.toLocalDate().plusDays(1)

private fun sameWeek(a: LocalDate, b: LocalDate): Boolean {
    val mon = TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)
    return a.with(mon) == b.with(mon)
}

/** "friday" = next Friday after today. "next friday" = skips the one still in this Mon-Sun week. */
fun upcoming(today: LocalDate, dow: DayOfWeek, next: Boolean): LocalDate {
    var d = today.plusDays(1)
    while (d.dayOfWeek != dow) d = d.plusDays(1)
    if (next && sameWeek(today, d)) d = d.plusDays(7)
    return d
}

/** First moment a repeating item happens, at or after today. */
internal fun firstAnchor(rec: Recurrence, at: When, now: LocalDateTime): LocalDateTime {
    val time = at.time!!
    var d = at.date ?: now.toLocalDate()
    repeat(400) {
        val dayOk = rec.weekdays.isEmpty() || d.dayOfWeek in rec.weekdays
        if (dayOk && d.atTime(time).isAfter(now)) return d.atTime(time)
        d = d.plusDays(1)
    }
    error("no occurrence found")
}

