package sched.engine

import sched.parser.DayPart
import sched.parser.Freq
import sched.parser.Recurrence
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import kotlin.system.exitProcess

// Tiny dependency-free harness, as in the parser: `./gradlew :engine:checks`.
private var failures = 0
private var total = 0

private fun check(name: String, block: () -> Unit) {
    total++
    try { block(); println("ok    $name") } catch (e: Throwable) { failures++; println("FAIL  $name\n        ${e.message ?: e}") }
}
private fun <T> eq(actual: T, expected: T, what: String = "") {
    if (actual != expected) throw AssertionError("$what expected <$expected> but was <$actual>")
}

private val START: LocalDateTime = LocalDateTime.of(2026, 12, 7, 8, 0)

private class Session(report: (Throwable) -> Unit = { throw it }) {
    var now = START
    val tables = MemoryTables()
    var unmet = emptySet<Requirement>()
    var twentyFour = true
    val engine = Engine(TableStore(tables), { now }, object : Device {
        override fun has(r: Requirement) = r !in unmet
        override val clock24 get() = twentyFour
    }, report)
    var seq = 0
    var lastReply: Reply? = null
    /** What the last input told the app to do. */
    var outputs: List<Output> = emptyList()
    init { engine.events { e -> if (e is Event.Did) outputs = e.outputs } }

    fun say(text: String, source: Source = Source.KEYBOARD) = send(Input.Text("t${++seq}", text, source))
    fun send(input: Input): Reply = engine.handle(input).also { lastReply = it }
    /** An alarm fires: what rings, if anything. */
    fun ring(item: Long, at: Moment?): Ring? { send(Input.Ring("r${++seq}", item, at)); return outputs.filterIsInstance<Output.Ring>().firstOrNull()?.ring }
    /** The phone started again after being off since [since]: the titles listed as missed. */
    fun missed(since: LocalDateTime): List<String> {
        send(Input.Started("s${++seq}", since))
        return outputs.filterIsInstance<Output.Missed>().singleOrNull()?.lines?.map { it.substringAfterLast("  ") } ?: emptyList()
    }
}

/** One readable line per reply: `day 12-08 | Added, X [Undo]`, `ask Which one? [A/B]`, `read Today: 09:00 Gym; ...`. */
internal fun brief(r: Reply): String {
    val focus = when (val f = r.focus) {
        null -> "-"
        is Focus.Day -> "day ${f.date.toString().substring(5)}"
        is Focus.Asking -> "ask ${f.question}" + if (f.options.isEmpty()) "" else " [${f.options.joinToString("/")}]"
        is Focus.Reading -> "read ${f.title}:" + f.entries.joinToString(";") { o ->
            " " + listOfNotNull(o.start?.time?.toString(), o.item.title).joinToString(" ")
        }
    }
    val notice = r.notice?.let { n -> " | ${n.text}" + (n.button?.let { " [${it.label}]" } ?: "") } ?: ""
    return focus + notice
}

private fun runExamples(): List<String> {
    val bad = ArrayList<String>()
    for (block in EXAMPLES.trim().split(Regex("""\n\s*\n"""))) {
        val s = Session()
        var title = ""
        for (raw in block.lines().map { it.trim() }.filter { it.isNotEmpty() }) {
            if (raw.startsWith("#")) { title = raw.drop(1).trim(); continue }
            if (raw.startsWith("seed:")) {
                val r = s.say(raw.removePrefix("seed:").trim())
                if (r.notice?.button !is Button.Undo) bad += "$title\n          seed did not add: $raw -> ${brief(r)}"
                continue
            }
            val (input, want) = raw.split(" => ", limit = 2).let { it[0] to it.getOrElse(1) { "" }.trim() }
            val got = when {
                input == "@undo" -> (s.lastReply?.notice?.button as? Button.Undo)
                    ?.let { s.send(Input.Run("u${++s.seq}", Undo(it.token), Source.KEYBOARD)) } ?: s.send(Input.Run("u${++s.seq}", Undo(-1)))
                input.startsWith("@pick ") -> s.send(Input.Pick("p${++s.seq}", input.removePrefix("@pick ").trim().toInt() - 1))
                input == "@fail" -> { s.tables.failAfter = 0; null }
                input == "@nothing" -> s.send(Input.Fault("f${++s.seq}", Failure.NOTHING_HEARD))
                input.startsWith("@unmet ") -> { s.unmet = input.removePrefix("@unmet ").split(' ').map { Requirement.valueOf(it) }.toSet(); null }
                input.startsWith("@clock ") -> { s.now = START.toLocalDate().atTime(LocalTime.parse(input.removePrefix("@clock "))); null }
                input.startsWith("@voice ") -> s.say(input.removePrefix("@voice "), Source.VOICE).also {
                    if (it.spoken != it.notice?.text) bad += "$title\n          spoken <${it.spoken}> differs from the notice"
                }
                else -> s.say(input)
            }
            val line = got?.let { brief(it) } ?: "-"
            if (line != want) bad += "$title\n          $input\n          want $want\n          got  $line"
        }
    }
    return bad
}

/** Runs [TALK]: each line on a fresh copy of the same day. */
private fun runTalk(): List<String> = TALK.trim().lines().filter { " => " in it }.mapNotNull { raw ->
    val s = Session()
    TALK_DAY.forEach { s.say(it) }
    s.now = START.withHour(10).withMinute(30)
    val (input, want) = raw.split(" => ", limit = 2).let { it[0].trim() to it[1].trim() }
    val rang = Regex("""^\[ring (.+?)] """).find(input)
    rang?.let { m -> s.engine.snapshot.items.values.first { it.title == m.groupValues[1] }.let { s.ring(it.id, s.engine.occurrence(it.id, null)?.at) } }
    val got = brief(s.say(rang?.let { input.removeRange(it.range) } ?: input))
    if (got == want) null else "$input\n          want $want\n          got  $got"
}

fun main() {
    check("items first: what is said about an item changes it; only a new thing is added") {
        val bad = runTalk()
        if (bad.isNotEmpty()) throw AssertionError("\n        " + bad.joinToString("\n        "))
    }

    check("match: words joined or split, a slip of spelling on a longer word, a stray word; short words stay exact; close asks") {
        fun fresh(vararg seeds: String) = Session().also { s -> seeds.forEach { s.say(it) } }
        var s = fresh("dentist appointment at 3pm")
        eq(brief(s.say("move dentest to 4pm")).startsWith("day 12-07 | Moved, Dentist"), true, "a slip of spelling: \"dentest\" is the dentist")
        s = fresh("dentist appointment at 3pm")
        eq(brief(s.say("move the dentist thing to 4pm")).startsWith("day 12-07 | Moved, Dentist"), true, "a stray word does not sink the match")
        s = fresh("workout at 6pm")
        eq(brief(s.say("move work out to 7pm")).startsWith("day 12-07 | Moved, Workout"), true, "two words said for one")
        s = fresh("check up at 2pm")
        eq(brief(s.say("move checkup to 4pm")).startsWith("day 12-07 | Moved, Check up"), true, "one word said for two")
        s = fresh("gym at 6pm")
        eq(brief(s.say("cancel gem")), "- | I can't find gem", "short words stay exact: gem is not gym")
        s = fresh("call mom at 5pm", "call tom at 6pm")
        eq(brief(s.say("cancel call")).startsWith("ask Which one?"), true, "an exact tie asks")
        s = fresh("dentist appointment at 3pm", "dental floss")
        eq(brief(s.say("cancel dent")).startsWith("ask Which one?"), true, "two close matches ask")
        eq(Match.score(listOf("aldy"), listOf("aldi")), 0f, "four letters: too short for a slip")
        eq(Match.score(listOf("dentest"), listOf("dentist")) >= Match.ACT, true)
    }

    check("guesses: the first unless it means nothing, then the first other that does; a result is never changed") {
        val s = Session().also { it.say("dentist appointment at 3pm") }
        fun heard(first: String, vararg others: String) = brief(s.send(Input.Text("v${first.hashCode()}${others.size}", first, Source.VOICE, alternatives = others.toList())))
        eq(heard("cancel the dancest party", "cancel the dentist").startsWith("day 12-07 | Deleted, Dentist"), true, "the first finds nothing: the next guess that does is used")
        s.say("undo")
        eq(heard("move dentist to 4pm", "move dentist to 5pm").contains("16:00"), true, "the first works: it is kept")
        s.say("undo")
        eq(heard("cancel the zebra", "cancel the giraffe"), "- | I can't find the zebra", "none works: the first, and its own failure")
    }

    check("misheard: a first guess that would add a near-duplicate asks \"A new one, or move …?\"; never decided silently") {
        fun aldi() = Session().also { it.say("go to aldi at 5pm") }
        fun heard(s: Session, first: String, vararg others: String) =
            brief(s.send(Input.Text("v${first.hashCode()}${others.size}", first, Source.VOICE, alternatives = others.toList())))
        var s = aldi()
        eq(heard(s, "audi at 6pm", "aldi at 6pm"), "ask A new one, or move Go to aldi? [Add new/Move Go to aldi]", "another guess names one of yours: one question")
        eq(brief(s.say("move")), "day 12-07 | Moved, Go to aldi [Undo]", "move: theirs, to the time said")
        s = aldi(); heard(s, "audi at 6pm", "aldi at 6pm")
        eq(brief(s.say("add new")), "day 12-07 | Added, Audi [Undo]", "add new: the first guess, as said")
        s = aldi()
        eq(heard(s, "audi at 6pm"), "day 12-07 | Added, Audi, Today 18:00 [Undo]", "no other guess: added as said")
        s = aldi()
        eq(heard(s, "swim at 6pm", "swim at 6 pm"), "day 12-07 | Added, Swim, Today 18:00 [Undo]", "a truly new thing: added, no question")
    }

    check("vocabulary: the parser's shorthand never rewrites the person's own words") {
        val s = Session().also { it.say("lunch with wed crew at 1pm") }
        eq(brief(s.say("move wed crew to 2pm")), "day 12-07 | Moved, Lunch with wed crew [Undo]", "\"wed\" is theirs here, not Wednesday")
        eq(Vocabulary.yours(s.engine.snapshot).contains("wed"), true)
    }

    check("small hours: before the middle of the night \"tomorrow\" is the coming morning, said with its day; after it, the calendar's") {
        fun at(h: Int, m: Int, sleep: Stretch? = null) = Session().also { s ->
            if (sleep != null) s.send(Input.Run("sleep", Configure(Setting.SLEEP, sleep)))
            s.now = START.withHour(h).withMinute(m)
        }
        eq(brief(at(1, 30).say("dentist tomorrow at 9am")), "day 12-07 | Added, Dentist, Today 09:00 [Undo]", "01:30: still the night before; the day is named")
        eq(brief(at(1, 30).say("swim the day after tomorrow at 7am")), "day 12-08 | Added, Swim, Tomorrow 07:00 [Undo]", "the day after tomorrow, one day on")
        eq(brief(at(1, 30).say("what's on tomorrow")).startsWith("read Today"), true, "a question too")
        eq(brief(at(4, 0).say("dentist tomorrow at 9am")), "day 12-08 | Added, Dentist [Undo]", "04:00, past the middle of 23:00-07:00: the new day")
        eq(brief(at(23, 0).say("dentist tomorrow at 9am")), "day 12-08 | Added, Dentist [Undo]", "before midnight: the calendar's tomorrow")
        val late = Stretch(LocalTime.of(1, 0), LocalTime.of(9, 0))
        eq(brief(at(4, 30, late).say("dentist tomorrow at 9am")), "day 12-07 | Added, Dentist, Today 09:00 [Undo]", "a late sleeper turns later: 04:30 is still their night")
        eq(smallHours(START.withHour(2), Stretch(LocalTime.of(20, 0), LocalTime.of(23, 0))), false, "sleep that never crosses midnight has no small hours")
        val s = at(1, 30)
        eq(s.engine.dayModel(START.toLocalDate()).ending.label, "Tue", "the day page's foot names the next day by its weekday then")
    }

    check("engine: example tables (input to reply)") {
        val bad = runExamples()
        if (bad.isNotEmpty()) throw AssertionError("\n        " + bad.joinToString("\n        "))
    }

    check("undo: every change, taken back, restores the rows exactly") {
        val sentences = listOf(
            "dentist appointment tomorrow at 3pm", "gym every day at 9am", "judo every tuesday at 7pm", "call mom tomorrow morning",
            "I need to finish the report", "move dentist to 4pm", "push dentist back by an hour", "done with gym", "skip gym tomorrow",
            "move judo to 9pm tomorrow only", "mark report as done", "cancel the dentist", "cancel judo", "the form is due saturday",
        )
        val answers = listOf("all", "this one", "yes", "1")
        val s = Session()
        var undone = 0
        for (sentence in sentences) {
            var r = s.say(sentence)
            for (a in answers) if (r.focus is Focus.Asking) r = s.say(a)
            val token = (r.notice?.button as? Button.Undo)?.token ?: continue
            val before = s.engine.snapshot
            s.send(Input.Run("undo-$token", Undo(token)))
            val after = s.engine.snapshot
            val prior = before.undo.dropLast(1)
            // Undo must give back the rows as they were before the change, which the Undo entry's inverse describes.
            val entry = before.undo.last()
            val restored = before.copy(undo = prior).apply(Commit(entry.changes.reversed().map { it.inverse() }))
            eq(after.items, restored.items, sentence); eq(after.oneOffs, restored.oneOffs, sentence)
            // And doing it again lands where the change had put it.
            eq(restored.apply(Commit(entry.changes)).items, before.items, "$sentence (redo)")
            s.say(sentence); for (a in answers) if (s.lastReply?.focus is Focus.Asking) s.say(a)
            undone++
        }
        if (undone < 10) throw AssertionError("only $undone changes were checked")
    }

    check("undo: the ring keeps the last $UNDO_DEPTH changes") {
        val s = Session()
        repeat(UNDO_DEPTH + 5) { s.say("task number $it") }
        eq(s.engine.snapshot.undo.size, UNDO_DEPTH)
        eq((s.engine.snapshot.undo.first().changes.single().after as Item).title, "Task number 5", "the oldest kept is the sixth")
    }

    check("input: an id seen twice is handled once") {
        val s = Session()
        val a = s.send(Input.Text("same", "call mom at 5pm"))
        val b = s.send(Input.Text("same", "call mom at 5pm"))
        eq(a, b); eq(s.engine.snapshot.items.size, 1)
    }

    check("question: it expires after two minutes, so a late answer is new input") {
        val s = Session()
        eq(brief(s.say("remind me to call mom")), "ask When? [Today 08:15/Today 18:00/Tomorrow 09:00]", "ready answers: free times that fit, one tap")
        s.now = START.plusMinutes(3)
        eq(brief(s.say("at 5pm")), "ask What is it?") // new input: a task at 5pm with no title yet
        eq(brief(s.say("call dad")), "day 12-07 | Added, Call dad [Undo]")
        eq(s.engine.snapshot.items.values.none { it.title == "Call mom" }, true, "the expired question must not be answered")
    }

    check("voice: questions and results are spoken, typed input is not") {
        val s = Session()
        eq(s.say("remind me to call mom", Source.VOICE).spoken, "When?")
        eq(s.say("at 5pm", Source.VOICE).spoken, "Added, Call mom, Today 17:00")
        eq(s.say("what's next").spoken, null)
    }

    check("form: Edit saves fields, runs the same checks, and asks this one or all for a series") {
        val s = Session()
        s.say("lunch tomorrow 12 to 1pm")
        s.say("dentist appointment tomorrow at 3pm")
        val dentist = s.engine.snapshot.items.values.first { it.title == "Dentist appointment" }
        val noon = Moment.of(LocalDate.of(2026, 12, 8), LocalTime.NOON)
        val f = Fields(Kind.APPOINTMENT, "Dentist", noon, 30, null, null, null)
        eq(brief(s.send(Input.Run("e1", Edit(Target.Id(dentist.id), f)))), "day 12-08 | Saved, Dentist, overlaps Lunch [Undo]")
        s.say("judo every tuesday at 7pm")
        val judo = s.engine.snapshot.items.values.first { it.title == "Judo" }
        val later = Fields(Kind.TASK, "Judo", judo.start!! + 60, null, null, judo.repeat, null)
        eq(brief(s.send(Input.Run("e2", Edit(Target.Id(judo.id, judo.start), later)))), "ask Just this one, or all of them? [This one/All]")
        eq(brief(s.say("this one")), "day 12-08 | Saved, Judo [Undo]")
        eq(s.engine.snapshot.occurrences(Span.day(LocalDate.of(2026, 12, 8))).first { it.id == judo.id }.start?.time, LocalTime.of(20, 0))
        val bad = Fields(Kind.APPOINTMENT, "Dentist", noon, 0, null, null, null)
        eq(brief(s.send(Input.Run("e3", Edit(Target.Id(dentist.id), bad)))), "- | That doesn't work: the length must be between a minute and a day")
        s.send(Input.Run("e4", Delete(Target.Id(dentist.id))))
        eq(brief(s.send(Input.Run("e5", Edit(Target.Id(dentist.id), f)))), "- | That item no longer exists")
    }

    check("form: a new item from the form goes through the same pipeline") {
        val s = Session()
        s.say("lunch tomorrow 12 to 1pm")
        val noon = Moment.of(LocalDate.of(2026, 12, 8), LocalTime.of(12, 30))
        val f = Fields(Kind.APPOINTMENT, "Call", noon, 30, null, Repeat.of(Repeat.Every.WEEK, 1, setOf(DayOfWeek.TUESDAY)), null)
        eq(brief(s.send(Input.Run("f1", New(f)))), "day 12-08 | Added, Call, overlaps Lunch [Undo]")
        eq(s.engine.snapshot.items.values.first { it.title == "Call" }.remindBefore, 15, "appointments get the lead time")
        eq(brief(s.send(Input.Run("f2", New(f.copy(title = " "))))), "- | That doesn't work: it needs a title")
        eq(brief(s.send(Input.Run("f3", New(Fields(Kind.REMINDER, "Pills", null, null, null, null, null))))), "- | That doesn't work: a reminder needs a time")
        eq(Repeat.of(Repeat.Every.MONTH, 2).text, "m2"); eq(Repeat.parse("w1:TU").every, Repeat.Every.WEEK)
        val tue = LocalDate.of(2026, 12, 8)
        for (p in Repeat.Preset.entries.filter { it != Repeat.Preset.AS_IT_IS }) eq(Repeat.Preset.of(p.repeat(tue, null)), p, p.name)
        eq(Repeat.Preset.of(Repeat.parse("d3")), Repeat.Preset.AS_IT_IS); eq(Repeat.Preset.AS_IT_IS.repeat(tue, Repeat.parse("d3")), Repeat.parse("d3"))
        val draft = Draft(Kind.REMINDER, "Water plants", sched.parser.When(LocalDate.of(2026, 12, 9), LocalTime.of(18, 0)))
        eq(brief(s.send(Input.Run("n1", Create(draft)))), "day 12-09 | Added, Water plants [Undo]")
    }

    check("time: moments are wall-clock minutes; spans find gaps") {
        val m = Moment.of(LocalDateTime.of(2026, 3, 29, 2, 30)) // a time that does not exist in Berlin that night is still a minute here
        eq(m.date, LocalDate.of(2026, 3, 29)); eq(m.time, LocalTime.of(2, 30))
        eq(Moment.of(LocalDate.of(1969, 12, 31), LocalTime.of(23, 59)).time, LocalTime.of(23, 59))
        val day = Span(Moment(0), Moment(600))
        eq(day.gaps(listOf(Span(Moment(100), Moment(200)), Span(Moment(150), Moment(300)), Span(Moment(550), Moment(700)))),
            listOf(Span(Moment(0), Moment(100)), Span(Moment(300), Moment(550))))
    }

    check("repeat: stored text round-trips; an end date stops it; month ends clamp") {
        val r = Repeat(Recurrence(Freq.WEEKLY, 2, setOf(DayOfWeek.WEDNESDAY, DayOfWeek.MONDAY)), LocalDate.of(2027, 1, 31))
        eq(r.text, "w2:MO,WE>2027-01-31"); eq(Repeat.parse(r.text), r)
        eq(Repeat.parse("d1").text, "d1"); eq(Repeat.parse("m1").rule.freq, Freq.MONTHLY)
        val until = Repeat(Recurrence(Freq.DAILY), LocalDate.of(2026, 12, 9))
        eq(until.dates(LocalDate.of(2026, 12, 7), LocalDate.of(2026, 12, 7), LocalDate.of(2026, 12, 20)).size, 3)
        val monthly = Repeat(Recurrence(Freq.MONTHLY))
        eq(monthly.dates(LocalDate.of(2027, 1, 31), LocalDate.of(2027, 2, 1), LocalDate.of(2027, 2, 28)), listOf(LocalDate.of(2027, 2, 28)))
    }

    check("vocabulary: every repeat the form offers by name is understood when said") {
        val s = Session()
        val named = Repeat.Preset.entries.filter { it != Repeat.Preset.NEVER && it != Repeat.Preset.AS_IT_IS }
        for (p in named) {
            s.say("${p.label.lowercase()} stretch ${p.name.lowercase()} at 9pm")
            val item = s.engine.snapshot.items.values.last()
            eq(Repeat.Preset.of(item.repeat), p, p.label)
        }
    }

    check("zones: two containers, at most one grown; while one is, the day steps back and a tap closes it") {
        val q = Focus.Asking("What time?", emptyList())
        val list = Focus.Reading("Today", emptyList())
        fun nav(vararg m: Mode) = Nav(listOf(Mode.Day) + m)
        fun row(n: Nav, away: Boolean = true, question: Focus.Asking? = q) = Zones.of(n, away, question).let { z ->
            "${z.top} ${z.dock}" + (if (z.message) " message" else "") + (if (z.today) " today" else "") + (if (z.stepBack) " back" else "") +
                (if (z.tapCloses) " tapCloses" else "") + (z.layer?.let { " $it" } ?: "") + (if (z.question != null) " q" else "") + (if (z.reading != null) " read" else "")
        }
        eq(row(nav()), "REST REST message today")
        eq(row(nav(), away = false), "REST REST message", "the way back to now only when away from it")
        eq(row(nav(Mode.Listening)), "REST LISTENING back", "listening: the message steps aside; letting go ends it, not a tap")
        eq(row(nav(Mode.Asking, Mode.Listening)), "REST QUESTION back q", "answering by voice keeps the question")
        eq(row(nav(Mode.Asking)), "REST QUESTION back tapCloses q")
        eq(row(nav(Mode.Reading(list))), "REST ANSWER back tapCloses read", "an answer grows from the dock, where it was asked")
        eq(row(nav(Mode.Typing)), "REST TYPING back tapCloses", "the keyboard over the day answers nothing")
        eq(row(nav(Mode.Asking, Mode.Typing)), "REST TYPING back tapCloses q", "the keyboard over a question says it above the field")
        eq(row(nav(Mode.Editing)), "REST FORM tapCloses", "the day draws the edited block in front itself")
        eq(row(nav(Mode.ToDo, Mode.Editing)), "REST FORM tapCloses", "only what is on top is drawn")
        eq(row(nav(Mode.Month)), "MONTH REST message back tapCloses", "the month grows from the title; the dock under it still says a reply")
        eq(row(nav(Mode.ToDo)), "TODO REST message back tapCloses", "the to-do list grows from its button; a step's Undo shows at once")
        eq(row(nav(Mode.Settings)), "REST NONE message SETTINGS")
        eq(row(Nav.FIRST_RUN), "REST NONE FIRST_RUN")
        eq(Zones.of(Nav.DAY, false, capture = true, finished = true).dock, Dock.MESSAGE, "capture, after a result: the message alone, nothing to press")
        eq(Zones.of(Nav.DAY, false, capture = true, finished = false).dock, Dock.REST, "capture, after a failure: the mic, to try again")
        val all = listOf(nav(), nav(Mode.Listening), nav(Mode.Asking), nav(Mode.Reading(list)), nav(Mode.Typing), nav(Mode.Editing), nav(Mode.Month), nav(Mode.ToDo))
        eq(all.count { Zones.of(it, true).let { z -> z.top != Top.REST && z.dock != Dock.REST } }, 0, "never both grown")
        eq(all.all { Zones.of(it, true).let { z -> !z.message || z.dock == Dock.REST } }, true, "a message only where the dock is at rest")
        // The mic only where speaking is next, and pressing it keeps what it was pressed in: the press is never lost under the finger.
        for (n in all + listOf(nav(Mode.Asking, Mode.Typing))) {
            val d = Zones.of(n, true, q).dock
            if (!Zones.hasMic(d)) continue
            val listening = Zones.of(n.listen(), true, q).dock
            eq(listening == d || (d == Dock.REST && listening == Dock.LISTENING), true, "the mic in $d keeps its place while listening (${n.stack})")
        }
        eq(listOf(Dock.ANSWER, Dock.TYPING, Dock.FORM, Dock.MESSAGE).none(Zones::hasMic), true, "no mic where speaking is not next")
    }

    check("moving around: closing goes back to what was there; a step in a list stays in the list") {
        val day = LocalDate.of(2026, 12, 8)
        val list = Focus.Reading("Tomorrow", emptyList())
        fun nav(vararg m: Mode) = Nav(listOf(Mode.Day) + m)
        fun changed(f: Focus?) = Reply(f, Notice("Moved", Button.Undo(1)), null)
        fun said(f: Focus?) = Reply(f, Notice("Couldn't find it"), null)
        // Opening and closing.
        eq(nav(Mode.ToDo).open(Mode.Editing).close(), nav(Mode.ToDo), "a row's form, closed, is the list again")
        eq(nav(Mode.Reading(list)).open(Mode.Editing).close(), nav(Mode.Reading(list)), "an answer's row, closed, is the answer again")
        eq(nav(Mode.ToDo).fromBar(Mode.Month), nav(Mode.Month), "the top bar replaces what is open")
        eq(nav(Mode.Month).fromBar(Mode.Month), nav(), "pressed again, it closes")
        eq(Nav.FIRST_RUN.close(), nav(), "first run, closed, is the day")
        eq(nav(Mode.Asking, Mode.Typing).close(), nav(Mode.Asking), "closing the keyboard over a question goes back to the question")
        eq(nav(Mode.Month).listen(), nav(Mode.Listening), "the mic under the month is the day's mic")
        // Replies.
        eq(nav(Mode.ToDo).after(changed(Focus.Day(day)), false), nav(Mode.ToDo) to null, "a step in the list: the list stays, the day does not move")
        eq(nav(Mode.Settings).after(changed(Focus.Day(day)), false), nav(Mode.Settings) to null, "a change made in settings stays in settings")
        eq(nav(Mode.Listening).after(changed(Focus.Day(day)), false), nav() to day, "said on the day: the day turns to show it")
        eq(nav(Mode.Typing).after(changed(Focus.Day(day)), false), nav() to day, "typed: the keyboard is done")
        eq(nav(Mode.Typing).after(said(null), false), nav(Mode.Typing) to null, "not understood: the keyboard stays, to try again")
        eq(nav(Mode.Asking, Mode.Listening).after(changed(Focus.Day(day)), false), nav() to day, "answered by voice: the question and listening go")
        eq(nav(Mode.Asking, Mode.Typing).after(said(null), false), nav() to null, "answered or dropped, the keyboard that answered it goes with it")
        eq(nav(Mode.Listening).after(Reply(Focus.Asking("When?", emptyList()), null, null), true), nav(Mode.Asking) to null)
        eq(nav(Mode.Typing).after(Reply(Focus.Asking("When?", emptyList()), null, null), true), nav(Mode.Asking, Mode.Typing) to null, "asked while typing: the keyboard stays over it")
        eq(nav(Mode.Listening).after(Reply(list, null, null), false), nav(Mode.Reading(list)) to null, "an answer grows from where it was asked")
        eq(nav(Mode.Reading(list)).after(changed(Focus.Day(day)), false), nav() to day, "a change makes an answer list out of date: it closes")
        eq(nav(Mode.Asking).after(Reply(null, null, null), true), nav(Mode.Asking) to null, "the engine still holds the question: it stays")
        // Ways in, and coming back.
        eq(nav(Mode.Month).arrive(Arrival.Item(1, null)), nav(Mode.Editing), "a reminder: its form, from anywhere")
        eq(nav(Mode.Editing).arrive(Arrival.Talk), null, "a shortcut never over a form being filled in")
        eq(Nav.FIRST_RUN.arrive(Arrival.ToDo), null, "nothing over first run")
        eq(nav(Mode.Settings).arrive(Arrival.ToDo), nav(Mode.ToDo), "the missed list and the To do shortcut: the to-do list")
        eq(nav(Mode.Reading(list)).arrive(Arrival.Today), nav(), "the widget's lead with nothing next: today")
        eq(nav(Mode.ToDo, Mode.Asking).resume(), nav(), "back after a while: what was passing is let go")
        eq(nav(Mode.ToDo, Mode.Editing).resume(), nav(Mode.Editing), "a form being filled in is kept")
        eq(nav(Mode.Settings).resume(), nav(Mode.Settings), "settings is kept")
    }

    check("interruptions: one message at a time, the newest replacing it, rings too; what no longer holds is dropped") {
        val s = Session()
        val added = s.say("call mom at 9am").notice!!
        val ringing = Notice("Call mom, now", Button.Done(Target.Id(1, null)))
        var m = Messages().add(added).add(ringing, ring = true)
        eq(m.current?.notice, ringing, "a ring right after a change shows at once")
        eq(m.current?.ring, true)
        m = m.add(added)
        eq(m.current?.notice, added, "the newest replaces whatever is on show: never late, Undo means the latest change")
        eq(Messages().add(added).add(added).current?.id, 2, "the same again starts its time again")
        eq(Messages().add(added).hint(Notice("Hold a block to finish it")), null, "a hint never covers a message")
        eq(Messages().hint(Notice("Hold a block to finish it"))?.current?.notice?.text, "Hold a block to finish it", "with nothing on show, it comes")
        eq(Messages().add(added).gone(-1).current?.notice, added, "only the one on show can be gone")
        eq(Messages().add(added, where = Mode.Editing).current?.where, Mode.Editing, "it knows what was open when it came")
        eq(s.engine.holds(ringing), true)
        s.say("done with call mom")
        eq(s.engine.holds(ringing), false, "finished since it rang: it no longer holds")
        eq(Messages().add(ringing, ring = true).settle(s.engine::holds).current, null, "and goes")
    }

    check("surviving: where you were and a form being filled in come back after Android closes the app; what may be stale does not") {
        val list = Focus.Reading("Tomorrow", emptyList())
        fun nav(vararg m: Mode) = Nav(listOf(Mode.Day) + m)
        eq(Nav.restore(nav(Mode.ToDo, Mode.Editing).saved()), nav(Mode.ToDo, Mode.Editing), "the list with a row's form open")
        eq(Nav.restore(nav(Mode.Reading(list), Mode.Editing).saved()), nav(Mode.Editing), "an answer list may be stale: left out")
        eq(Nav.restore(nav(Mode.Asking, Mode.Typing).saved()), nav(Mode.Typing), "the question too; the keyboard and its words stay")
        eq(Nav.restore(nav(Mode.Listening).saved()), nav(), "listening never comes back by itself")
        eq(Nav.restore(Nav.FIRST_RUN.saved()), Nav.FIRST_RUN)
        eq(Nav.restore("nonsense"), null, "what cannot be read is dropped")
        val item = Item(7, Kind.TASK, "Water plants", Moment.of(START.withHour(18)), 20, repeat = Repeat.Preset.DAILY.repeat(START.toLocalDate(), null), remindBefore = 10)
        val draft = FormDraft.of(Occurrence(item, item.start, item.start, false, false), START.toLocalDate()).copy(title = "Water the plants")
        eq(FormDraft.restore(draft.saved()), draft, "a form with changes comes back exactly")
        val new = FormDraft.new(START.toLocalDate(), null)
        eq(FormDraft.restore(new.saved()), new, "a new one with nothing set too")
        eq(FormDraft.restore(mapOf("title" to "x")), null, "a broken one is dropped, never half restored")
    }

    check("hints: each from one table, each remembered by its own flag, each said in words") {
        eq(Hint.entries.map { it.key }.toSet().size, Hint.entries.size, "no two hints share a flag")
        eq(Hint.entries.none { it.words.isBlank() || it.until.isBlank() }, true, "each says something, and when it stops")
    }

    check("question: one owner; closed on screen, it is dropped, so the next sentence is new") {
        val s = Session()
        s.say("remind me to call mom")
        eq(s.engine.asking()?.question, "When?", "the engine holds it; the screen shows it from here")
        s.send(Input.Drop("drop"))
        eq(s.engine.asking(), null)
        eq(brief(s.say("dentist tomorrow at 3pm")).substringAfter("| ").substringBefore(","), "Added", "taken as new, not as the answer")
        eq(s.engine.snapshot.items.values.none { it.title == "Call mom" }, true, "the dropped question is not answered")
    }

    check("model: illegal items cannot be built") {
        fun fails(block: () -> Unit) = try { block(); false } catch (e: IllegalArgumentException) { true }
        eq(fails { Item(1, Kind.REMINDER, "Pills") }, true, "reminder without time")
        eq(fails { Item(1, Kind.TASK, " ") }, true, "blank title")
        eq(fails { Item(1, Kind.TASK, "Gym", repeat = Repeat.parse("d1")) }, true, "repeat without time")
        eq(fails { OneOff(1, Moment(0)) }, true, "one-off that changes nothing")
        eq(fails { Item(1, Kind.TASK, "Gym") }, false)
    }

    // ------------------------------------------------------------------ phase 2: attention, plan, settings, state

    check("attention: missed, overdue, now and overlaps, heaviest first, one entry per occurrence") {
        val s = Session()
        s.say("remind me to take pills at 8:10am")
        s.say("call mom today at 9 for 30 minutes")
        s.say("submit the form by today at 9:30")
        s.say("meeting today from 11 to 12")
        s.say("lunch today 11:30 to 12:30")
        fun line() = s.engine.attention().entries.joinToString("; ") { "${it.occurrence.item.title}: ${it.reason}" }
        eq(line(), "Take pills: In 10 min; Meeting: overlaps Lunch; Lunch: overlaps Meeting")
        s.now = START.withHour(8).withMinute(50)
        eq(line(), "Take pills: From earlier; Call mom: In 10 min; Meeting: overlaps Lunch; Lunch: overlaps Meeting")
        s.now = START.withHour(10)
        eq(line(), "Take pills: From earlier; Call mom: From earlier; Submit the form: Was due today; Meeting: overlaps Lunch; Lunch: overlaps Meeting")
        s.say("done with call mom"); s.say("done with pills")
        eq(line(), "Submit the form: Was due today; Meeting: overlaps Lunch; Lunch: overlaps Meeting")
        s.now = START.withHour(11).withMinute(15)
        eq(line(), "Submit the form: Was due today; Meeting: Now; Lunch: In 15 min")
        eq(s.engine.attention().total, 3)
    }

    check("plan: an appointment rings ahead and as it starts, never after; a reminder rings again until answered; sleep hours wait") {
        val s = Session()
        s.say("dentist appointment today at 3pm")
        s.say("remind me to lock the door at 11pm")
        fun rings() = s.engine.reconcile().alarms.joinToString(" ") { "${it.title.take(4)}@${it.at.time}#${it.nag}" }
        eq(rings(), "Dent@14:45#0 Dent@15:00#1 Lock@07:00#0 Lock@07:10#1 Lock@07:20#2 Lock@07:30#3")
        s.now = START.withHour(14).withMinute(50)
        eq(rings().substringBefore(" Lock"), "Dent@15:00#1", "after the heads-up, once more as it starts, and nothing after")
        s.say("done with dentist")
        eq(rings().contains("Dent"), false, "done stops it")
        s.send(Input.Run("c1", Configure(Setting.RING_AGAIN, false)))
        eq(rings(), "Lock@07:00#0")
    }

    check("messages stay long enough to read and no longer: longer with a button, and longer for a long line") {
        eq(Notice("Done, Gym").seconds, 4)
        eq(Notice("Done, Gym", Button.Undo(1)).seconds, 5, "Undo: five seconds once said")
        eq(Notice("Added, Dentist", Button.Undo(1), "Added, Dentist appointment, Thu 17 Dec 15:00, overlaps Lunch with Sam, rings at 14:45").seconds, 5, "Undo does not wait longer for a long line")
        eq(Notice("Dentist appointment, Thu 17 Dec 15:00, overlaps Lunch with Sam, rings at 14:45, then again").seconds, 6, "a long line with nothing to press: a second more per three words past eight")
    }

    check("full day: said once, as the last free time is taken") {
        val s = Session()
        s.now = START.withHour(21)
        eq(brief(s.say("read at 10pm")), "day 12-07 | Added, Read [Undo]", "there is still time before it")
        eq(brief(s.say("walk at 9:20pm")), "day 12-07 | Added, Walk, today is now full [Undo]", "no room left today for anything of the usual length")
        eq(brief(s.say("stretch at 10:40pm")), "day 12-07 | Added, Stretch [Undo]", "said once: it was already full")
    }

    check("rings: the words fit what rings: ahead, now, or time to start; only what can be finished has Done") {
        val s = Session()
        s.say("dentist appointment today at 3pm"); s.say("pay rent at 10am"); s.say("remind me to take pills at 9am")
        fun ring(title: String) = s.engine.snapshot.items.values.first { it.title.startsWith(title) }.let { s.ring(it.id, null)!! }
        s.now = START.withHour(14).withMinute(45)
        eq(ring("Dentist").heading to ring("Dentist").finishable, "Dentist appointment in 15 min" to false)
        s.now = START.withHour(15)
        eq(ring("Dentist").heading, "Dentist appointment, now")
        s.now = START.withHour(10)
        eq(ring("Pay").heading to ring("Pay").finishable, "Time to start: Pay rent" to true)
        s.now = START.withHour(9)
        eq(ring("Take").heading, "Take pills")
    }

    check("plan: what to set and cancel follows from the previous plan; keys are stable") {
        val s = Session()
        s.say("remind me to call mom at 5pm")
        fun held(p: Plan) = p.alarms.associate { it.key to it.at }
        val first = s.engine.reconcile()
        eq(first.against(emptyMap()).set.size, 4); eq(first.against(held(first)), AlarmChanges(emptyList(), emptyList()))
        s.say("move call mom to 6pm")
        val second = s.engine.reconcile()
        val changes = second.against(held(first))
        eq(changes.set.map { it.at.time }, listOf(LocalTime.of(18, 0), LocalTime.of(18, 10), LocalTime.of(18, 20), LocalTime.of(18, 30)))
        eq(changes.cancel.size, 0, "same occurrence, same keys: moved alarms are replaced, not cancelled")
        s.say("cancel call mom")
        eq(s.engine.reconcile().against(held(second)).cancel.size, 4)
    }

    check("plan: what was missed while the phone was off is listed once; the widget shows today") {
        val s = Session()
        s.say("remind me to take pills at 9am")
        s.say("call mom today at 10")
        s.say("dentist appointment today at 11")
        val off = START.withHour(8).withMinute(30)
        s.now = START.withHour(12)
        eq(s.missed(off), listOf("Take pills", "Call mom"))
        eq(s.missed(START.withHour(11).withMinute(50)), emptyList<String>(), "already listed before")
        eq(s.engine.reconcile() === s.engine.reconcile(), true, "one plan per change or minute: asked twice, the same plan")
        val w = s.engine.reconcile().widget
        eq(w.lead, null, "nothing left: the rest of the day is free"); eq(w.after, emptyList<WidgetLine>()); eq(w.todo to w.warm, 2 to true, "what passed is counted, warm")
        s.say("gym today at 6pm"); s.say("read today at 9pm")
        val g = s.engine.reconcile().widget
        fun line(l: WidgetLine?) = l?.let { listOfNotNull(it.time, it.title, it.note).joinToString(" | ") }
        eq(line(g.lead) to g.after.map { line(it) }, "18:00 | Gym" to listOf("21:00 | Read"), "each thing once: the next with its time, then what follows")
        eq(s.engine.reconcile().wake.time.toString(), "17:00", "the widget is told to look again when its line would change: the hour before")
        fun at(h: Int, m: Int) = run { s.now = START.withHour(h).withMinute(m); s.engine.reconcile().let { line(it.widget.lead) to it.wake.time.toString() } }
        eq(at(17, 0), "18:00 | Gym | in 1 h" to "17:01", "a countdown in the last hour, as the status line says it")
        eq(at(17, 1), "18:00 | Gym | in 55 min" to "17:06", "in steps of five")
        eq(at(17, 40), "18:00 | Gym | in 20 min" to "17:41")
        eq(at(17, 41), "18:00 | Gym | in 15 min" to "17:46", "rounded down, so it is never late")
        eq(at(17, 56), "18:00 | Gym | now" to "18:00", "its last minutes say now, until it starts")
        eq(at(18, 10), "Gym | ends in 20 min" to "18:11", "on now: no start time; it counts down to its end")
        eq(s.engine.dayModel(START.toLocalDate()).status, "Gym, ends in 20 min", "the status line says the same")
        s.now = START.withHour(22)
        eq(s.engine.reconcile().wake, Moment.startOf(START.toLocalDate().plusDays(1)), "with nothing left, when the day turns")
    }

    check("plan: a ring shows while it is open and has rung; finished, deleted or moved later, it is taken back") {
        val s = Session()
        s.say("remind me to take pills at 9am")
        s.say("remind me to call mom at 10am")
        s.say("remind me to water plants at 11am")
        val ids = s.engine.snapshot.items.values.associate { it.title to it.id }
        // As the phone holds them: each ring names its occurrence as it rang.
        val showing = s.engine.day(START.toLocalDate()).map { it.target }
        fun gone() = s.engine.reconcile().withdraw(showing).map { t -> ids.entries.first { it.value == t.id }.key }.sorted()
        s.now = START.withHour(11).withMinute(5)
        eq(gone(), emptyList<String>(), "all three have rung and are open")
        s.send(Input.Run("c1", Complete(Target.Id(ids.getValue("Take pills")))))
        s.say("delete call mom")
        eq(gone(), listOf("Call mom", "Take pills"))
        s.say("move water plants to 3pm")
        eq(gone(), listOf("Call mom", "Take pills", "Water plants"), "moved later: it rings again then")
    }

    check("after or before another item: at its end, or ending as it starts, on the day said; kept as said otherwise") {
        val s = Session()
        s.say("judo every monday at 7pm for 90 minutes")
        fun at(title: String) = s.engine.snapshot.items.values.first { it.title == title }.start?.let { "${it.date.toString().substring(5)} ${it.time}" }
        s.say("cook food after judo"); eq(at("Cook food"), "12-07 20:30")
        s.say("pack my bag before judo"); eq(at("Pack my bag"), "12-07 18:30", "a task's usual length, ending as judo starts")
        s.say("stretch after judo next monday"); eq(at("Stretch"), "12-14 20:30")
        s.say("water plants after judo tomorrow"); eq(s.engine.snapshot.items.values.any { it.title == "Water plants after judo" }, true, "no judo tomorrow: as said")
    }

    check("outputs: what the app does is data: a ring, a button's reply in its place, the phone brought in line, nothing twice") {
        val s = Session()
        s.say("remind me to take pills at 9am")
        val pills = s.engine.snapshot.items.values.single()
        fun kinds(o: List<Output>) = o.map { it::class.simpleName }
        // The phone holds nothing yet: every ring's alarm is set, the widget drawn, the wake set.
        val first = s.engine.phone(Held())
        eq(kinds(first.outputs), listOf("SetAlarm", "SetAlarm", "SetAlarm", "SetAlarm", "DrawWidget", "Wake"))
        eq(s.engine.phone(first.held).outputs, emptyList<Output>(), "already in line: nothing to do")
        // It rings: a notification with Done (and Snooze), and the open app is told by the same output.
        s.now = START.withHour(9)
        val ring = s.ring(pills.id, null)!!
        eq(ring.finishable, true)
        // Done from the notification: the reply goes back to that notification.
        s.send(Input.Run("n1", Complete(ring.target), Source.NOTIFICATION, origin = "42"))
        val notify = s.outputs.filterIsInstance<Output.Notify>().single()
        eq(notify.origin to (notify.notice.button is Button.Undo), "42" to true)
        // The next sync takes the ring back and cancels the nags still set; then nothing more.
        val after = s.engine.phone(first.held.copy(rings = listOf(ring.target)))
        eq(after.outputs.filterIsInstance<Output.Withdraw>().map { it.target }, listOf(ring.target))
        eq(after.outputs.filterIsInstance<Output.CancelAlarm>().size, 4, "every ring of a done reminder is cancelled")
        eq(s.engine.phone(after.held).outputs, emptyList<Output>())
        // Spoken replies off: nothing is said, even after speech.
        s.send(Input.Run("spoken-off", Configure(Setting.SPOKEN, false)))
        s.say("call mom at 5pm", Source.VOICE)
        eq(s.lastReply?.spoken to s.outputs.none { it is Output.Say }, null to true)
    }

    check("lifetimes: what happened long ago is let go at start; backups open at older versions; a field not known is ignored") {
        val tables = MemoryTables()
        var now = START
        val first = Engine(TableStore(tables), { now })
        first.handle(Input.Text("a", "gym every day at 7am"))
        first.handle(Input.Text("b", "buy milk"))
        val gym = first.snapshot.items.values.first { it.title == "Gym" }.id
        first.handle(Input.Run("c", Complete(Target.Id(gym, Moment.of(START.toLocalDate(), java.time.LocalTime.of(7, 0))))))
        first.handle(Input.Run("d", Complete(Target.Named("milk"))))
        eq(first.snapshot.oneOffs.size to first.snapshot.items.size, 1 to 2)
        now = START.plusDays(KEEP_DAYS + 2)
        val later = Engine(TableStore(tables), { now })
        eq(later.snapshot.oneOffs.size, 0, "gym done half a year ago: let go")
        eq(later.snapshot.items.values.map { it.title }, listOf("Gym"), "milk bought half a year ago: let go; the series stays")
        val old = "scheduler-backup 1\n" + Backup.write(later.snapshot).lines().drop(1).joinToString("\n") { it + "\u001epart\u001fMORNING" }
        eq(Backup.read(old)?.map { (it as Item).title }, listOf("Gym"), "an older file opens, a field this version dropped is ignored")
        eq(Backup.read("scheduler-backup 99\n"), null, "a newer file is refused, not misread")
    }

    check("engine: a listener that fails is reported; the writer still saves and replies") {
        val failures = mutableListOf<Throwable>()
        val s = Session(report = { failures += it })
        s.engine.observe { if (it.snapshot.items.isNotEmpty()) error("listener broke") }
        s.engine.events { error("event listener broke") }
        val r = s.say("call mom today at 10")
        eq(r.notice?.text?.isNotEmpty(), true, "the reply came back")
        eq(s.engine.snapshot.items.size, 1, "and the change is saved")
        eq(failures.size >= 1, true, "the failure was reported")
    }

    check("snooze: rings again after the snooze length, from a ringing reminder; undoable") {
        val s = Session()
        s.say("remind me to take pills at 9am")
        val pills = s.engine.snapshot.items.values.single()
        s.now = START.withHour(9).withMinute(2)
        val r = s.send(Input.Run("z1", Snooze(Target.Id(pills.id)), Source.NOTIFICATION))
        eq(brief(r), "day 12-07 | Snoozed, Take pills, until 09:12 [Undo]")
        eq(s.engine.reconcile().alarms.first().at.time, LocalTime.of(9, 12))
        s.say("gym every day at 9:30am")
        val gym = s.engine.snapshot.items.values.first { it.title == "Gym" }
        s.now = START.withHour(9).withMinute(30)
        eq(brief(s.send(Input.Run("z2", Snooze(Target.Id(gym.id, gym.start))))), "day 12-07 | Snoozed, Gym, until 09:40 [Undo]")
        eq(Views.day(s.engine.snapshot, START.toLocalDate().plusDays(1)).first { it.id == gym.id }.start?.time, LocalTime.of(9, 30), "only today's moved")
    }

    check("settings: typed, validated, stored as rows, undoable; they change behaviour") {
        val s = Session()
        eq(brief(s.send(Input.Run("c1", Configure(Setting.SLEEP, Stretch(LocalTime.of(22, 30), LocalTime.of(7, 0)))))), "- | Sleep hours: 22:30 – 07:00 [Undo]")
        eq(brief(s.say("remind me to lock the door at 11pm")), "day 12-07 | Added, Lock the door, rings at 07:00 [Undo]", "inside sleep hours it waits")
        eq(brief(s.send(Input.Run("c2", Configure(Setting.LEAD, 500)))), "- | That doesn't work: Heads-up can't be set to that")
        s.twentyFour = false
        eq(brief(s.say("call mom at 5pm")), "day 12-07 | Added, Call mom [Undo]", "the clock follows the phone")
        s.twentyFour = true
        s.send(Input.Run("c4", Undo())); s.send(Input.Run("c5", Undo())); s.send(Input.Run("c5b", Undo()))
        eq(s.engine.settings().sleep.from, LocalTime.of(23, 0), "a setting change is undone like any other")
        eq(brief(s.send(Input.Run("c6", Configure(Setting.SLEEP, Stretch(LocalTime.of(23, 0), LocalTime.of(7, 0)))))), "- | Sleep hours is unchanged")
        eq(Setting.ALL.size, Setting.ALL.map { it.key }.toSet().size, "setting keys are unique")
        eq(Settings(mapOf("lead" to "banana"))[Setting.LEAD], 15, "a broken stored value falls back to the default")
        eq(Settings(mapOf("sleep" to "01:00-08:00")).dayEnd, LocalTime.of(23, 59), "sleep after midnight leaves the whole evening awake")
        eq(Settings(mapOf("sleep" to "01:00-08:00")).isQuiet(LocalTime.of(2, 0)), true)
    }

    check("requirements: reported by the app; something that should ring says when it cannot") {
        val s = Session()
        s.unmet = setOf(Requirement.NOTIFICATIONS)
        eq(s.engine.requirements().filter { !it.met }.map { it.requirement }, listOf(Requirement.NOTIFICATIONS))
        eq(brief(s.say("remind me to call mom at 5pm")), "day 12-07 | Added, Call mom, won't ring: notifications off [Undo]")
        eq(brief(s.say("I need to buy milk")), "day 12-07 | Added, Buy milk [Undo]")
        eq(Requirement.MICROPHONE.fix, Button.SetUp(Requirement.MICROPHONE))
    }

    check("state: published after a change and a new minute, not otherwise; events fire once") {
        val s = Session()
        val states = ArrayList<State>(); val events = ArrayList<Event>()
        val a = s.engine.observe { states += it }; val b = s.engine.events { events += it }
        eq(states.size, 1, "observing gives the current state at once")
        s.say("call mom at 5pm", Source.VOICE)
        eq(states.size, 2); eq(events.size, 1, "one input, one event")
        eq((events.single() as Event.Did).outputs.map { it::class.simpleName }, listOf("Say"), "spoken once; the highlight comes with the reply")
        val mom = s.engine.snapshot.items.values.single().id
        events.clear(); s.ring(mom, null)
        eq((events.single() as Event.Did).outputs.filterIsInstance<Output.Ring>().map { it.ring.item }, listOf(mom), "a ring reaches every surface: the notification, and an open app's dock")
        eq(states.size, 3, "an alarm spent moves the plan on")
        s.say("what's next")
        eq(states.size, 3, "a read changes nothing")
        s.send(Input.Tick("k1")); eq(states.size, 3, "same minute")
        s.now = START.plusMinutes(1); s.send(Input.Tick("k2")); eq(states.size, 4)
        a.close(); b.close()
        s.say("call dad at 6pm"); eq(states.size, 4)
    }

    check("derived: views are cached until the snapshot changes; the clock refreshes only clock views") {
        val s = Session()
        s.say("call mom at 5pm")
        val today = START.toLocalDate()
        val d1 = s.engine.day(today)
        s.now = START.plusMinutes(5)
        eq(s.engine.day(today) === d1, true, "a new minute does not recompute the day")
        s.say("call dad at 6pm")
        eq(s.engine.day(today) === d1, false); eq(s.engine.day(today).size, 2)
    }

    check("reads: overlapping blocks share the width; separate ones take it all") {
        val s = Session()
        s.say("gym tomorrow from 9 to 11am"); s.say("call tomorrow 10am to 12pm"); s.say("walk tomorrow 11am to 1pm"); s.say("read tomorrow 2pm to 3pm")
        val lanes = Views.lanes(s.engine.day(LocalDate.of(2026, 12, 8)))
        eq(lanes.joinToString(" ") { "${it.occurrence.item.title}${it.index}/${it.of}" }, "Gym0/2 Call1/2 Walk0/2 Read0/1")
    }

    check("reads: month marks, free slots and search") {
        val s = Session()
        s.say("gym every day at 9am"); s.say("dentist appointment on december 20 at 3pm"); s.say("I need to call the bank")
        val month = s.engine.month(YearMonth.of(2026, 12))
        eq(month[LocalDate.of(2026, 12, 20)], 2); eq(month[LocalDate.of(2026, 12, 6)], null); eq(month.size, 25)
        eq(s.engine.freeSlots(LocalDate.of(2026, 12, 20), 60).map { "${it.start.time}-${it.end.time}" }, listOf("07:00-08:50", "09:40-14:50", "16:10-23:00"), "10 minutes kept free around what is planned")
        eq(s.engine.freeSlots(START.toLocalDate(), 60).first().start.time, LocalTime.of(9, 40), "never sooner than 15 minutes from now, and clear of the gym")
        eq(s.engine.search("den").map { it.title }, listOf("Dentist appointment")); eq(s.engine.search("").size, 0)
    }

    // ------------------------------------------------------------------ phase 3: storage

    check("storage: after many commands, opening the tables again gives back the same snapshot") {
        val tables = MemoryTables()
        var now = START
        val engine = Engine(TableStore(tables), { now })
        val steps = listOf("dentist appointment tomorrow at 3pm", "gym every day at 9am", "judo every tuesday at 7pm", "skip gym tomorrow",
            "move judo to 9pm tomorrow only", "done with gym", "the form is due saturday", "call mom tomorrow morning", "cancel the dentist")
        steps.forEachIndexed { i, t ->
            var r = engine.handle(Input.Text("s$i", t))
            if (r.focus is Focus.Asking) r = engine.handle(Input.Text("s$i-a", "all"))
        }
        engine.handle(Input.Run("cfg", Configure(Setting.LEAD, 30)))
        engine.handle(Input.Run("undo", Undo()))
        engine.handle(Input.Run("cfg2", Configure(Setting.RING_AGAIN, false)))
        val reopened = TableStore(tables).load()
        val s = engine.snapshot
        eq(reopened.items, s.items); eq(reopened.oneOffs, s.oneOffs); eq(reopened.settingRows, s.settingRows)
        eq(reopened.undo, s.undo); eq(reopened.seq, s.seq)
        // And a second engine on the reopened tables carries on where the first stopped: Undo still works.
        val again = Engine(TableStore(tables), { now })
        eq(brief(again.handle(Input.Run("u", Undo()))), "- | Undone")
        eq(again.settings().nags, 3)
    }

    check("storage: a write that fails halfway leaves the tables and the snapshot as they were") {
        val tables = MemoryTables()
        val engine = Engine(TableStore(tables), { START })
        engine.handle(Input.Text("a", "call mom at 5pm"))
        val before = TableStore(tables).load()
        tables.failAfter = 1
        eq(brief(engine.handle(Input.Text("b", "gym every day at 9am"))), "- | Couldn't save. Nothing changed")
        tables.failAfter = null
        eq(TableStore(tables).load().items, before.items); eq(engine.snapshot.items, before.items)
        eq(brief(engine.handle(Input.Text("c", "gym every day at 9am"))), "day 12-07 | Added, Gym [Undo]")
    }

    check("storage: a damaged row is left out and counted; the rest opens") {
        val tables = MemoryTables()
        val engine = Engine(TableStore(tables), { START })
        engine.handle(Input.Text("a", "call mom at 5pm")); engine.handle(Input.Text("b", "call dad at 6pm"))
        tables.corrupt("items", "kind", "zzz")
        val store = TableStore(tables)
        eq(store.load().items.size, 1); eq(store.unreadable, 1)
    }

    check("storage: every kind of row survives the Undo table's text form, odd titles included") {
        val rows = listOf<Row>(
            Item(7, Kind.APPOINTMENT, "Tom's \"big\" day | x = y", Moment(29_000_000), 90, Moment(29_000_100),
                Repeat.parse("w2:MO,WE>2027-01-31"), 15, Moment(29_000_050)),
            Item(8, Kind.TASK, "Buy milk"),
            OneOff(7, Moment(29_000_000), Moment(29_000_010), true, Moment(29_000_500)),
            OneOff(7, Moment(29_001_440), skipped = true),
            SettingRow("sleep", "23:30-07:00"),
        )
        for (r in rows) eq(Rows.decode(Rows.encode(r)), r, r.key)
        eq(Rows.decode(Rows.encode(Item(9, Kind.TASK, "tab\there"))), Item(9, Kind.TASK, "tab here"), "control characters become spaces")
        eq(Rows.encode(null), null)
    }

    check("backup: export then import restores everything; Undo takes the import back; other files are refused") {
        val s = Session()
        s.say("dentist appointment tomorrow at 3pm"); s.say("gym every day at 9am"); s.say("skip gym tomorrow")
        s.send(Input.Run("c", Configure(Setting.LEAD, 30)))
        val saved = s.engine.export()
        val before = s.engine.snapshot
        s.say("cancel the dentist"); s.say("call mom at 5pm"); s.send(Input.Run("c2", Configure(Setting.LEAD, 60)))
        eq(brief(s.send(Input.Run("i", Import(saved)))), "- | Imported, 2 items [Undo]")
        eq(s.engine.snapshot.items, before.items); eq(s.engine.snapshot.oneOffs, before.oneOffs); eq(s.engine.snapshot.settingRows, before.settingRows)
        s.say("water plants at 6pm")
        eq(s.engine.snapshot.items.keys.size, 3, "new ids never reuse imported ones")
        s.send(Input.Run("u", Undo())); s.send(Input.Run("u2", Undo()))
        eq(s.engine.snapshot.items.values.map { it.title }.sorted(), listOf("Call mom", "Gym"))
        eq(brief(s.send(Input.Run("bad", Import("hello")))), "- | That doesn't work: that is not a saved file from this app")
        eq(brief(s.send(Input.Run("bad2", Import(saved + "\nbroken line")))), "- | That doesn't work: that is not a saved file from this app")
    }

    check("storage: the schema has a key for every table, and only stored columns are written") {
        for (t in Schema.ALL) { eq(t.keys.isNotEmpty(), true, t.name); eq(t.createSql().startsWith("CREATE TABLE IF NOT EXISTS ${t.name} ("), true) }
        val item = Item(1, Kind.TASK, "X")
        eq(Rows.columns(item).keys, Schema.ITEMS.columns.map { it.name }.toSet())
        eq(Rows.columns(OneOff(1, Moment(0), skipped = true)).keys, Schema.ONE_OFFS.columns.map { it.name }.toSet())
    }

    // ---------------------------------------------------------------- screen models: the load check, where it can be counted

    check("screens: today shows only what is ahead; the status line says now and next; what passed moves to the to-do list") {
        val s = Session()
        s.say("call mom at 9am"); s.say("dentist appointment at 11am"); s.say("buy milk")
        val today = START.toLocalDate()
        fun day() = s.engine.dayModel(today)
        fun blocks() = day().blocks.joinToString(" ") { "${it.title}:${it.state}" }
        eq(day().status, "Call mom in 1 h"); eq(s.engine.toDo().anytime.map { it.title }, listOf("Buy milk")); eq(s.engine.toDo().warm, false)
        s.now = START.withHour(9).withMinute(10)
        eq(day().status, "Call mom, ends in 20 min"); eq(s.engine.reconcile().widget.lead?.note, "ends in 20 min", "the widget says what the status line says")
        eq(blocks(), "Call mom:RUNNING Dentist appointment:NEXT")
        eq(day().blocks.map { it.finishable }, listOf(true, false), "a task can be finished by holding it; an appointment just passes")
        eq(day().fromHour, 9, "today starts at the hour now is in")
        s.now = START.withHour(9).withMinute(45)
        eq(blocks(), "Dentist appointment:NEXT", "past and not done leaves the timeline")
        eq(s.engine.toDo().earlier.map { it.title }, listOf("Call mom")); eq(s.engine.toDo().warm, true); eq(day().status, "Free until 11:00")
        s.say("done with call mom")
        eq(s.engine.toDo().earlier, emptyList<ToDoRow>(), "done takes it off the list")
        s.now = START.withHour(10).withMinute(30)
        eq(day().status, "Dentist appointment in 30 min")
        s.now = START.withHour(12)
        eq(day().status, "You're free!")
        eq(s.engine.dayModel(today.plusDays(1)).status, "Nothing planned")
    }

    check("screens: every hour is drawn; sleep is a quiet band, never hidden; every day ends with the next") {
        val s = Session()
        val today = START.toLocalDate()
        fun day(d: LocalDate = today) = s.engine.dayModel(d)
        val tomorrow = today.plusDays(1)
        eq(day(tomorrow).fromHour, 0, "another day: all of it")
        eq(day(tomorrow).opensAt, 7 * 60, "it opens at waking")
        eq(day(tomorrow).sleep, listOf(Band(0, 7 * 60), Band(23 * 60, Moment.DAY)), "asleep before waking and after bedtime")
        s.say("flight tomorrow at 5:30am")
        eq(day(tomorrow).opensAt, 5 * 60 + 30, "something planned before waking: it opens there")
        eq(day(tomorrow).blocks.map { it.title }, listOf("Flight"), "what is planned in sleep hours is drawn where it is")
        eq(day().fromHour, 8, "today starts at the hour now is in"); eq(day().opensAt, 8 * 60)
        eq(day().ending, Ending("Tomorrow", "First: Flight at 05:30"), "every day ends: the next day at its foot, morning too")
        s.now = START.withHour(22).withMinute(10)
        eq(day().sleep, listOf(Band(23 * 60, Moment.DAY)), "today's band starts no earlier than now")
        s.now = START.withHour(23).withMinute(30)
        eq(day().fromHour, 23); eq(day().ending.detail, "First: Flight at 05:30", "after bedtime: never only the night")
        s.now = START.plusDays(1).withHour(0).withMinute(30)
        eq(day(tomorrow).ending.label, "Wed", "after midnight it is the new day; in the small hours its next is named by weekday, not \"tomorrow\"")
        eq(day(tomorrow).sleep, listOf(Band(0, 7 * 60), Band(23 * 60, Moment.DAY)))
        eq(DayModel.sleepOf(Stretch(LocalTime.of(1, 0), LocalTime.of(9, 0))), listOf(Band(60, 9 * 60)), "bedtime after midnight: one band")
        s.send(Input.Run("late", Configure(Setting.SLEEP, Stretch(LocalTime.of(1, 0), LocalTime.of(9, 0)))))
        s.now = START.plusDays(1).withHour(19)
        eq(day(tomorrow.plusDays(1)).ending.label, day(tomorrow.plusDays(1)).date.plusDays(1).dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.ENGLISH), "a later day ends with the next, named as it is everywhere")
    }

    check("screens: each thing said once: the date on today, how another day starts, a seen result without its time, a day's list without its day") {
        val s = Session()
        val today = START.toLocalDate()
        eq(s.engine.dayModel(today).title, "Mon 7 Dec", "today's title is the date: \"Today\" says nothing")
        val swim = s.say("swim tomorrow at 7am")
        eq(brief(swim), "day 12-08 | Added, Swim [Undo]", "the screen turns to it and it pulses there")
        eq(swim.notice?.full, "Added, Swim, Tomorrow 07:00", "a surface that shows no day has the whole line")
        eq(s.say("dentist tomorrow at 3pm", Source.VOICE).spoken, "Added, Dentist, Tomorrow 15:00", "spoken, it says everything")
        eq(s.engine.dayModel(today.plusDays(1)).let { it.title to it.status }, "Tomorrow" to "First: Swim at 07:00")
        val r = s.say("what's on tomorrow").focus as Focus.Reading
        eq(r.day, today.plusDays(1), "its rows need not repeat the day")
    }

    check("to do: Earlier then Anytime, one count, warm only while something from earlier waits, one step that settles it") {
        val s = Session()
        s.say("call mom at 9am"); s.say("buy milk"); s.say("pay rent")
        fun todo() = s.engine.toDo()
        eq(todo().count, 2); eq(todo().warm, false); eq(todo().earlier.size, 0)
        s.now = START.withHour(9).withMinute(45)
        val row = todo().earlier.single()
        eq(row.title to row.detail, "Call mom" to "was 09:00"); eq(row.step?.label, "Later today")
        eq(todo().count, 3); eq(todo().warm, true)
        eq(todo().anytime.map { it.title }, listOf("Buy milk", "Pay rent"))
        s.engine.handle(Input.Run("todo-step", row.step!!.command))
        eq(todo().earlier, emptyList<ToDoRow>(), "the step moves it back onto the day"); eq(todo().warm, false)
        eq(s.engine.dayModel(START.toLocalDate()).blocks.map { it.title }, listOf("Call mom"))
        eq(s.engine.reconcile().widget.let { it.todo to it.warm }, 2 to false, "the widget shows the same count")
    }

    check("to do: a thing moved on again and again is asked about, not moved again; a pile gets one step") {
        val s = Session()
        s.say("call mom at 9am"); s.say("water plants at 10am"); s.say("email Sam at 11am")
        s.now = START.withHour(12)
        fun todo() = s.engine.toDo()
        eq(todo().earlier.size, 3); eq(todo().all?.label, "Move all to tomorrow", "three in Earlier: one step for the pile")
        s.engine.handle(Input.Run("all", todo().all!!.command))
        eq(todo().earlier.size, 0, "all moved, as one change")
        eq(s.engine.dayModel(START.toLocalDate().plusDays(1)).blocks.map { it.title to it.time.take(5) }, listOf("Call mom" to "09:00", "Water plants" to "10:00", "Email Sam" to "11:00"))
        // Call mom keeps slipping: after three moves the step asks instead.
        val mom = s.engine.snapshot.items.values.first { it.title == "Call mom" }
        s.now = START.plusDays(1).withHour(12)
        fun mine() = todo().earlier.first { it.title == "Call mom" }
        repeat(2) {
            s.engine.handle(Input.Run("m$it", mine().step!!.command))
            // Let it slip again: the clock passes its new time.
            val at = s.engine.snapshot.items[mom.id]!!.start!!
            s.now = at.date.atTime(at.time).plusMinutes(31)
        }
        eq(s.engine.snapshot.items[mom.id]!!.moves, 3, "each move on is counted")
        eq(mine().step?.label, "Decide")
        val asked = s.engine.handle(Input.Run("settle", mine().step!!.command))
        eq((asked.focus as Focus.Asking).question, "Moved 3 times. Tomorrow, or let it go?")
        eq((asked.focus as Focus.Asking).options, listOf("Tomorrow", "Let it go"))
        eq(brief(s.engine.handle(Input.Pick("p", 1))).substringAfter("| ").substringBefore(","), "Deleted", "let it go removes it, with Undo")
    }

    check("screens: the form starts small, says its defaults, and every state has at most three buttons and one primary") {
        val c = Context(START)
        val new = FormDraft.new(START.toLocalDate(), LocalTime.of(14, 0))
        val m = FormModel.of(new, new, moreOpen = false, tried = false, c)
        eq(m.rows.map { it.label }, listOf("Date", "Time", "More")); eq(m.rows[1].value, "14:00 – 14:30", "the length is said, not asked")
        eq(m.actions, listOf("Cancel", "Add"))
        eq(FormModel.of(new, new, false, tried = true, c).titleProblem, "Give it a title")
        val item = Item(1, Kind.APPOINTMENT, "Dentist", Moment.of(START.withHour(15)), 45)
        val open = FormDraft.of(Occurrence(item, null, item.start, false, false), START.toLocalDate())
        eq(FormModel.of(open, open, false, false, c).actions, listOf("Close"), "an appointment opened to look: Close; it is never finished")
        val task = FormDraft.of(Occurrence(item.copy(kind = Kind.TASK), null, item.start, false, false), START.toLocalDate())
        eq(FormModel.of(task, task, false, false, c).actions, listOf("Done", "Close"), "opened to look: Close is the primary, Done beside it")
        val edited = open.copy(title = "Dentist, bring card")
        eq(FormModel.of(edited, open, false, false, c).actions, listOf("Cancel", "Save"))
        eq(FormModel.of(edited, open, true, false, c).actions, listOf("Cancel", "Save", "Delete"))
        val repeating = open.copy(repeat = Repeat.Preset.DAILY.repeat(START.toLocalDate(), null))
        eq(FormModel.of(repeating, repeating, false, false, c).rows.map { it.label }, listOf("Time", "More"), "a repeating item keeps its day")
        for (d in listOf(new, open, edited, repeating, open.copy(done = true))) for (more in listOf(false, true)) {
            val f = FormModel.of(d, open, more, false, c)
            eq(f.actions.size <= 3, true, "at most three buttons: ${f.actions}")
            eq(f.actions.count { it == f.primary.label }, 1, "exactly one primary: ${f.actions}")
            eq(f.rows.takeWhile { it.key != "more" }.size <= 2, true, "closed, the form is at most Date and Time above More")
            eq(f.visible.groupBy { it }.filter { it.value.size > 1 }.keys, emptySet<String>(), "nothing on the form is said twice")
        }
    }

    check("screens: rows are one model; a pick turns into one effect, the arithmetic in the engine") {
        val c = Context(START)
        val item = Item(1, Kind.APPOINTMENT, "Dentist", Moment.of(START.withHour(15)), 45)
        val open = FormDraft.of(Occurrence(item, null, item.start, false, false), START.toLocalDate())
        val time = FormModel.of(open, open, false, false, c).rows.first { it.key == "time" }
        eq((time.picker as Picker.Times).gap, 45, "the end starts at the start plus the length")
        val late = (time.pick(Picked.Times(listOf(LocalTime.of(23, 30), LocalTime.of(0, 15)))) as Effect.Draft).draft
        eq(late.time to late.minutes, LocalTime.of(23, 30) to 45, "an end past midnight still gives the length")
        val m2 = FormModel.of(late, open, false, false, c)
        eq(m2.rows.first { it.key == "time" }.look, Look.CHANGED, "a changed row says so"); eq(m2.primary, FormAction.SAVE)
        eq(FormModel.of(open, open, false, false, c).rows.first { it.key == "more" }.pick(Picked.Press), Effect.ToggleMore)
        val kind = FormModel.of(open, open, true, false, c).rows.first { it.key == "kind" }
        eq((kind.pick(Picked.Choice(1)) as Effect.Draft).draft.kind, Kind.TASK)
        val tried = FormModel.of(FormDraft.new(START.toLocalDate(), null).copy(kind = Kind.APPOINTMENT, title = "X"), open, false, true, c)
        eq(tried.rows.first { it.key == "time" }.look, Look.NEEDS_YOU, "a missing time needs you, in place")
        val lead = SettingsModel.of(Settings(), Requirement.entries.map { RequirementStatus(it, true) }, c).groups[0].rows[1]
        eq(lead.pick(Picked.Choice(4)), Effect.Run(Configure(Setting.LEAD, 30)), "settings rows pick the same way")
    }

    check("screens: settings list what needs setting up only while it does, and each setting is one row with its value") {
        val s = Session()
        val all = s.engine.settingsModel()
        eq(all.groups.map { it.label }, listOf("Your day", "The app", "Your data"))
        eq(all.groups.flatMap { it.rows }.map { it.label }, listOf("Sleep hours", "Heads-up", "Ring again", "Spoken replies", "Theme", "Save a copy", "Restore a copy"))
        eq(all.groups[0].rows[0].value, "23:00 – 07:00")
        eq((all.groups[0].rows[0].picker as Picker.Times).gap, 8 * 60, "wake-up starts eight hours after bedtime")
        s.unmet = setOf(Requirement.NOTIFICATIONS)
        val missing = s.engine.settingsModel()
        eq(missing.groups[0].label, "Needs setting up"); eq(missing.groups[0].rows.map { it.label }, listOf("Notifications"))
        eq(missing.groups[0].rows[0].look, Look.NEEDS_YOU)
        eq(missing.groups.flatMap { it.rows }.size <= 9, true, "settings stay few")
        eq(missing.visible.groupBy { it }.filter { it.value.size > 1 }.keys, emptySet<String>(), "nothing in settings is said twice")
    }

    check("words: nothing any surface says blames the person") {
        val banned = Regex("""\b(overdue|late|failed|failure|error|missed)\b""", RegexOption.IGNORE_CASE)
        val said = Words::class.java.declaredFields.filter { it.type == String::class.java && java.lang.reflect.Modifier.isStatic(it.modifiers) }
            .map { it.isAccessible = true; it.get(null) as String } + Failure.entries.map { Words.failure(it, "x") }
        val bad = said.filter { banned.containsMatchIn(it) }
        eq(bad, emptyList<String>())
    }

    println("\n${total - failures}/$total checks passed")
    if (failures > 0) exitProcess(1)
}
