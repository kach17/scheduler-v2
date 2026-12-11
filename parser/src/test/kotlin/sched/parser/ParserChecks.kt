package sched.parser

import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.system.exitProcess

// Tiny dependency-free test harness: `./gradlew :parser:checks` (or run main directly).
private var failures = 0
private var total = 0

private fun check(name: String, block: () -> Unit) {
    total++
    try { block(); println("ok    $name") } catch (e: Throwable) { failures++; println("FAIL  $name\n        ${e.message}") }
}
private fun <T> eq(actual: T, expected: T, what: String = "") {
    if (actual != expected) throw AssertionError("$what expected <$expected> but was <$actual>")
}
private fun isTrue(c: Boolean, msg: String) { if (!c) throw AssertionError(msg) }

// Monday 7 Dec 2026, 08:00
private val NOW = LocalDateTime.of(2026, 12, 7, 8, 0)
private val parser = Parser()
private fun dt(d: Int, h: Int, m: Int = 0, month: Int = 12) = LocalDateTime.of(2026, month, d, h, m)
private fun D(d: Int, month: Int = 12) = LocalDate.of(2026, month, d)
private fun T(h: Int, m: Int = 0) = LocalTime.of(h, m)
private fun mins(m: Long) = Duration.ofMinutes(m)

/** The command a sentence makes; an open sentence (README: items first) makes the new item it carries. */
private fun made(text: String, now: LocalDateTime): Command = parser.parse(text, now).let { (it as? Command.Open)?.create ?: it }

fun main() {
    check("parser: corpus (every sentence we have met, parsed as expected)") {
        val bad = CORPUS.lines().filter { " => " in it }.mapNotNull { line ->
            val (input, want) = line.split(" => ", limit = 2)
            val got = brief(parser.parse(input, NOW))
            if (got == want.trim()) null else "$input\n          want $want\n          got  $got"
        }
        isTrue(bad.isEmpty(), "\n        " + bad.joinToString("\n        "))
    }
    // ------------------------------------------------------------------ parser
    check("parse: Add an appointment tomorrow at 10") {
        val c = made("Add an appointment tomorrow at 10.", NOW) as Command.CreateAppointment
        eq(c.title, "Appointment"); eq(c.at.date, D(8)); eq(c.at.time, T(10))
    }
    check("parse: Remind me to buy groceries (no moment: the engine asks when)") {
        val c = made("Remind me to buy groceries.", NOW) as Command.AddReminder
        eq(c.title, "Buy groceries"); eq(c.at.isEmpty, true)
    }
    check("parse: Move my dentist appointment to Friday") {
        val c = made("Move my dentist appointment to Friday.", NOW) as Command.Reschedule
        eq(c.target, "my dentist appointment"); eq(c.at.date, D(11)); eq(c.at.time, null)
    }
    check("parse: What do I have tomorrow") {
        val c = made("What do I have tomorrow?", NOW) as Command.Query
        eq(c.scope, QueryScope.SCHEDULE); eq(c.range, TimeRange(dt(8, 0), dt(9, 0)))
    }
    check("parse: Mark shopping as completed") {
        eq(parser.parse("Mark shopping as completed.", NOW), Command.Complete("shopping"))
    }
    check("parse: Clean the kitchen (no length said: nothing is missing, length stays unset)") {
        val c = made("Clean the kitchen.", NOW) as Command.CreateTask
        eq(c.title, "Clean the kitchen"); eq(c.duration, null); eq(c.at.isEmpty, true)
    }
    check("parse: duration in the same sentence") {
        val c = made("Clean the kitchen for 30 minutes", NOW) as Command.CreateTask
        eq(c.duration, mins(30)); eq(c.title, "Clean the kitchen")
    }
    check("parse: deadline with date, time and word-number duration") {
        val c = made("Finish the report by Friday at 5 pm, about two hours", NOW) as Command.CreateTask
        eq(c.title, "Finish the report"); eq(c.duration, mins(120))
        eq(c.deadline, When(D(11), T(17))); eq(c.at.isEmpty, true)
    }
    check("parse: deadline without time = end of day") {
        val c = made("write the essay by friday for 90 minutes", NOW) as Command.CreateTask
        eq(c.deadline?.toDeadline(NOW), dt(11, 23, 59)); eq(c.duration, mins(90))
    }
    check("parse: every N days") {
        val c = made("water the plants every 3 days at 8 am for 10 minutes", NOW) as Command.CreateTask
        eq(c.recurrence, Recurrence(Freq.DAILY, 3)); eq(c.at.time, T(8)); eq(c.title, "Water the plants")
    }
    check("parse: selected weekdays and 'an hour'") {
        val c = made("gym every Monday and Wednesday at 6 pm for an hour", NOW) as Command.CreateTask
        eq(c.recurrence, Recurrence(Freq.WEEKLY, 1, setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY)))
        eq(c.at.time, T(18)); eq(c.duration, mins(60)); eq(c.title, "Gym")
    }
    check("parse: weekly / monthly / daily / weekdays") {
        eq((made("pay rent monthly at 9 am for 5 minutes", NOW) as Command.CreateTask).recurrence, Recurrence(Freq.MONTHLY))
        eq((made("stretch every day at 7 am for 10 minutes", NOW) as Command.CreateTask).recurrence, Recurrence(Freq.DAILY))
        eq((made("review inbox every weekday at 9 am for 15 minutes", NOW) as Command.CreateTask).recurrence?.weekdays?.size, 5)
        eq((made("call mom weekly at 6 pm for 20 minutes", NOW) as Command.CreateTask).recurrence, Recurrence(Freq.WEEKLY))
    }
    check("parse: relative time 'in 2 hours'") {
        val c = made("remind me in 2 hours to call mom", NOW) as Command.AddReminder
        eq(c.at.toDateTime(NOW), dt(7, 10)); eq(c.title, "Call mom")
    }
    check("parse: explicit date + verb schedule makes an appointment") {
        val c = made("schedule dentist on december 15th at 3 pm", NOW) as Command.CreateAppointment
        eq(c.title, "Dentist"); eq(c.at, When(D(15), T(15)))
    }
    check("parse: bare hours get a sensible am/pm, daypart overrides") {
        eq((made("take medicine at half past 7 tonight", NOW) as Command.CreateTask).at, When(D(7), T(19, 30), true))
        eq((made("add appointment at 3 tomorrow", NOW) as Command.CreateAppointment).at.time, T(15))
        eq((made("add appointment at 9 tomorrow", NOW) as Command.CreateAppointment).at.time, T(9))
        eq((made("add appointment at 10:30 am tomorrow", NOW) as Command.CreateAppointment).at, When(D(8), T(10, 30)))
        eq((made("add appointment at ten thirty tomorrow", NOW) as Command.CreateAppointment).at.time, T(10, 30))
        eq((made("add appointment at noon tomorrow", NOW) as Command.CreateAppointment).at.time, T(12))
        eq((made("add appointment at 8 in the evening tomorrow", NOW) as Command.CreateAppointment).at.time, T(20))
    }
    check("parse: 'Friday' is next Friday; 'next Monday' is next week") {
        eq(upcoming(D(7), DayOfWeek.FRIDAY, false), D(11))
        eq(upcoming(D(7), DayOfWeek.FRIDAY, true), D(18))     // Mon -> "next Friday" = following week
        eq(upcoming(D(7), DayOfWeek.MONDAY, true), D(14))
        eq(upcoming(D(11), DayOfWeek.FRIDAY, false), D(18))   // said on a Friday = next week's
    }
    check("parse: queries (week, tasks)") {
        val w = made("what's on this week", NOW) as Command.Query
        eq(w.range, TimeRange(dt(7, 0), dt(14, 0)))
        eq((made("show my pending tasks", NOW) as Command.Query).scope, QueryScope.PENDING_TASKS)
    }
    check("parse: cancel / complete variants / unknown") {
        eq(parser.parse("cancel the dentist appointment", NOW), Command.Cancel("the dentist appointment"))
        eq(parser.parse("I finished the laundry", NOW), Command.Complete("the laundry"))
        eq(parser.parse("done with shopping", NOW), Command.Complete("shopping"))
        eq(parser.parse("   ", NOW) is Command.Unknown, true)
    }
    check("parse: keeps capitalisation, strips filler, bare verbs ask which one") {
        eq((made("call John at 5", NOW) as Command.CreateTask).title, "Call John")
        eq((made("Meeting with Anna tomorrow at 3 for an hour", NOW) as Command.CreateAppointment).title, "Meeting with Anna")
        val c = made("clean the bathroom it takes about forty five minutes", NOW) as Command.CreateTask
        eq(c.title, "Clean the bathroom"); eq(c.duration, mins(45))
        eq(parser.parse("cancel", NOW), Command.Cancel(""))
        eq(made("Add a dentist appointment for tomorrow at 2:30 p.m.", NOW).let { (it as Command.CreateAppointment).at }, When(D(8), T(14, 30)))
    }
    check("readers: short answers read as a moment, a title or a reference") {
        eq(parser.moment("tomorrow at 5 pm", NOW), When(D(8), T(17)))
        eq(parser.moment("5", NOW), When(null, T(17), true))
        eq(parser.moment("banana", NOW).isEmpty, true)
        eq(parser.title("buy milk for John"), "Buy milk for John")
        eq(parser.title("to"), "")
        eq(parser.reference("today's judo", NOW), Reference("judo", D(7)))
        eq(parser.reference("judo on wednesday", NOW), Reference("judo", D(9)))
        eq(parser.reference("the dentist", NOW), Reference("the dentist", null))
    }

    // ------------------------------------------------------------------ recurrence
    check("recurrence: every 3 days, weekdays, monthly clamp") {
        eq(Recurrence(Freq.DAILY, 3).datesBetween(D(7), D(7), D(20)), listOf(D(7), D(10), D(13), D(16), D(19)))
        val mw = Recurrence(Freq.WEEKLY, 1, setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY))
        eq(mw.datesBetween(D(7), D(7), D(16)), listOf(D(7), D(9), D(14), D(16)))
        eq(Recurrence(Freq.MONTHLY).datesBetween(LocalDate.of(2027, 1, 31), LocalDate.of(2027, 1, 31), LocalDate.of(2027, 3, 31)),
            listOf(LocalDate.of(2027, 1, 31), LocalDate.of(2027, 2, 28), LocalDate.of(2027, 3, 31)))
        eq(Recurrence(Freq.WEEKLY, 2).datesBetween(D(7), D(7), D(28)), listOf(D(7), D(21)))
    }
    check("intents: a sentence is claimed by one intent, or the overlap is declared and the earlier one wins") {
        // Overlaps we accept on purpose. The first name is earlier in the list, so it wins.
        val declared = mapOf(
            "next+question" to "'what's next' is a question word but is about the schedule",
            "query+question" to "'what/how ... on friday' is a schedule question; any other question is not",
            "shift+reschedule" to "'move X 15 minutes later' is a shift, 'move X to 5pm' a reschedule",
        )
        val undeclared = CORPUS.lines().filter { " => " in it }.map { it.substringBefore(" => ") }.mapNotNull { sentence ->
            val c = parser.claimedBy(sentence, NOW)
            if (c.size > 1 && c.joinToString("+") !in declared) "$sentence -> ${c.joinToString("+")}" else null
        }
        isTrue(undeclared.isEmpty(), "undeclared overlaps; reorder the intents or declare the overlap:\n        " + undeclared.joinToString("\n        "))
    }

    println("\n${total - failures}/$total checks passed")
    if (failures > 0) exitProcess(1)
}
