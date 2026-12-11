package sched.engine

import sched.parser.Correction
import sched.parser.Shorthand
import sched.parser.Command as Parsed
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

/** What is true now, for every surface to draw. A new state is published after each change and each new minute. */
data class State(val snapshot: Snapshot, val now: Moment, val attention: Attention)

/**
 * What just happened, once: kept apart from [State] so a redraw never repeats a spoken answer or a ring. Every input gives one:
 * what came in, the reply, and what the app should do ([Output]), all decided here.
 */
sealed interface Event {
    data class Did(val input: Input, val reply: Reply, val outputs: List<Output>) : Event
}

/**
 * The one writer. Every input goes through [handle], which resolves it to one reply and at most one transaction.
 * It holds what must outlive a single input: the open question, the item "it" refers to, and the ids already handled.
 * Reads are pure and served from [Derived] views, so asking twice costs nothing.
 */
class Engine(
    private val store: Store, private val clock: Clock, private val device: Device = Device.Allowing,
    /** Where a listener's failure goes: it is reported, never thrown back into the writer that has already saved. */
    private val report: (Throwable) -> Unit = { it.printStackTrace() },
) {
    /** Replaced whole on each change, never changed in place: a read from another thread sees one finished snapshot. */
    @Volatile var snapshot: Snapshot = store.load()
        private set

    private var minute: Moment = Moment.of(clock.now())
    private val stateListeners = LinkedHashSet<(State) -> Unit>()
    private val eventListeners = LinkedHashSet<(Event) -> Unit>()

    /** The open question: what it asked, and what an answer turns into. */
    private class Pending(val slot: Slot, val then: (Any) -> Command?, val askedAt: LocalDateTime, val tries: Int = 0)

    @Volatile private var pending: Pending? = null
    /** Times in a row nothing was heard: the first passes quietly. */
    private var heardNothing = 0
    /**
     * What the person was just dealing with, in one place: the item last touched ("it"), the one just made (a correction
     * may follow), and the one that just rang ("done" or "later" alone). Each with when, so each can go stale.
     */
    private data class Recent(val touched: Long? = null, val made: Pair<Long, LocalDateTime>? = null, val rang: Pair<Target.Id, LocalDateTime>? = null)
    private var recent = Recent()
    private val handled = LinkedHashMap<String, Reply>()

    init { forgetOld() }

    /**
     * Everything stored has a lifetime: what happened to occurrences, and single items done, more than [KEEP_DAYS] ago are
     * let go when the engine starts. Nothing the person still needs is that old: the to-do list and "missed" look back days.
     */
    private fun forgetOld() {
        val cutoff = Moment.startOf(clock.now().toLocalDate().minusDays(KEEP_DAYS))
        val old = snapshot.oneOffs.values.filter { maxOf(it.at, it.movedTo ?: it.at) < cutoff } +
            snapshot.items.values.filter { item -> val done = item.done; item.repeat == null && done != null && maxOf(done, item.start ?: done) < cutoff }
        if (old.isEmpty()) return
        val commit = Commit(old.map { Change(it, null) })
        try { store.commit(commit); snapshot = snapshot.apply(commit) } catch (e: Exception) { report(e) }
    }

    @Synchronized
    fun handle(input: Input): Reply {
        handled[input.id]?.let { return it }
        val now = clock.now()
        val before = snapshot
        val c = context(now, input.source, input.screen)
        pending?.let { if (Duration.between(it.askedAt, now) > QUESTION_LIFETIME) pending = null }
        val turned = c.moment != minute
        val outputs = ArrayList<Output>()
        if (input !is Input.Fault && input !is Input.Tick) heardNothing = 0
        val reply = when (input) {
            // Feedback in proportion to what was meant (DESIGN.md, Principles): nothing heard once is a brush or a silent hold, and
            // says nothing (the mic shakes); twice in a row it is a real problem, and the keyboard is offered.
            is Input.Fault -> if (input.failure == Failure.NOTHING_HEARD && heardNothing++ == 0) Reply(null, null, null)
                else failed(input.failure, input.missing?.label ?: "", c, input.missing)
            is Input.Run -> { pending = null; run(input.command, c) }
            is Input.Drop -> { pending = null; Reply(null, null, null) }
            is Input.Pick -> pending?.let { p -> p.slot.read(Answer.Picked(input.index), now)?.let { answer(p, it, c) } } ?: Reply(null, null, null)
            is Input.Text -> heard(input, c)
            is Input.Tick -> Reply(null, null, null)
            is Input.Ring -> { ringFor(input.item, input.at, c)?.let { outputs += Output.Ring(it) }; Reply(null, null, null) }
            is Input.Started -> {
                Plan.missed(snapshot, c, Moment.of(input.since)).takeIf { it.isNotEmpty() }
                    ?.let { m -> outputs += Output.Missed(m.map { Words.entry(it, c, withDay = true) }) }
                Reply(null, null, null)
            }
        }
        reply.spoken?.let { outputs.add(0, Output.Say(it)) }
        if (input is Input.Run && input.source == Source.NOTIFICATION) reply.notice?.let { outputs += Output.Notify(input.origin, it) }
        handled[input.id] = reply
        if (handled.size > HANDLED_KEPT) handled.remove(handled.keys.first())
        minute = c.moment
        // A change, a new minute, or an alarm spent: the plan moves on.
        if (snapshot !== before || (input is Input.Tick && turned) || input is Input.Ring) publish(c)
        emit(Event.Did(input, reply, outputs))
        return reply
    }

    // ---------------------------------------------------------------- observe

    /** Calls `listener` now and after every change or new minute. Close the result to stop. */
    @Synchronized
    fun observe(listener: (State) -> Unit): AutoCloseable {
        stateListeners += listener
        listener(state(context(clock.now())))
        return AutoCloseable { synchronized(this) { stateListeners -= listener } }
    }

    /** Calls `listener` for each one-time event from now on. */
    @Synchronized
    fun events(listener: (Event) -> Unit): AutoCloseable {
        eventListeners += listener
        return AutoCloseable { synchronized(this) { eventListeners -= listener } }
    }

    private fun publish(c: Context) { val s = state(c); stateListeners.toList().forEach { safely { it(s) } } }
    private fun emit(e: Event) = eventListeners.toList().forEach { safely { it(e) } }
    private inline fun safely(call: () -> Unit) = try { call() } catch (e: Exception) { report(e) }
    private fun state(c: Context) = State(snapshot, c.moment, attentionView.get(snapshot, c, Unit))

    // ---------------------------------------------------------------- reads, all pure

    fun day(date: LocalDate): List<Occurrence> = dayView.get(snapshot, now(), date)
    fun range(from: LocalDate, to: LocalDate): List<Occurrence> = Views.range(snapshot, from, to)
    fun month(ym: YearMonth): Map<LocalDate, Int> = monthView.get(snapshot, now(), ym)
    fun item(id: Long): Item? = snapshot.items[id]
    /** Tasks with no time that are not done: the "any time" list. */
    fun attention(): Attention = attentionView.get(snapshot, now(), Unit)
    fun next(): Occurrence? = Views.next(snapshot, now())
    fun freeSlots(date: LocalDate, minutes: Int): List<Span> = Views.freeSlots(snapshot, now(), date, minutes)
    fun search(text: String): List<Item> = Views.search(snapshot, text)
    /** Today, by the engine's clock: screens never read the system clock. */
    fun today(): LocalDate = clock.now().toLocalDate()
    fun time(): LocalDateTime = clock.now()
    fun settings(): Settings = snapshot.settings
    /** A message still holds: a ring's Done only while what rang is still open. */
    fun holds(n: Notice): Boolean = when (val b = n.button) {
        is Button.Done -> occurrence(b.target.id, b.target.at)?.open ?: false
        else -> true
    }
    /** The question waiting for an answer, if any. The engine is its one owner: the screen shows this and keeps no copy. */
    fun asking(): Focus.Asking? = pending?.takeIf { Duration.between(it.askedAt, clock.now()) <= QUESTION_LIFETIME }?.let { Focus.Asking(it.slot.question, it.slot.options) }

    // Screen models: what each screen shows (BLUEPRINT: meaning). Screens draw these and decide nothing.
    fun dayModel(date: LocalDate): DayModel = dayModelView.get(snapshot, now(), date)
    /** Everything with no time now, behind the top bar's to-do button. */
    fun toDo(): ToDoModel = toDoView.get(snapshot, now(), Unit)
    fun formModel(draft: FormDraft, opened: FormDraft, moreOpen: Boolean, tried: Boolean): FormModel = FormModel.of(draft, opened, moreOpen, tried, now())
    /** The titles the recognizer is asked to favour while listening, so a name like "Aldi" is heard as itself, not "Audi". */
    fun voiceWords(): List<String> = Vocabulary.favoured(snapshot, now().today)

    fun settingsModel(): SettingsModel = SettingsModel.of(snapshot.settings, requirements(), now(), store.unreadable)
    /** How a setting's value reads ("15 min", "Twice", "22:00"). */
    fun <T : Any> show(setting: Setting<T>, value: T): String = setting.show(value, now())
    /** Everything stored, as the text of one file to keep. [Import] reads it back. */
    fun export(): String = Backup.write(snapshot)
    /** The phone shows a 24-hour clock; pickers follow it too. */
    val clock24: Boolean get() = device.clock24
    fun requirements(): List<RequirementStatus> = Requirement.entries.map { RequirementStatus(it, device.has(it)) }

    /** One occurrence: of a series, the one at `at`; of a single item, the item. Null if the item is gone. */
    fun occurrence(item: Long, at: Moment?): Occurrence? = snapshot.items[item]?.let { i ->
        occurrence(snapshot, now(), i, if (i.repeat == null) null else at, null)
    }

    /** What a ringing alarm shows, or null if there is nothing to ring for any more (deleted, done, skipped). */
    private fun ringFor(item: Long, at: Moment?, c: Context): Ring? {
        val o = occurrence(item, at)?.takeIf { it.open && it.start != null } ?: return null
        val now = c.moment
        val start = o.start!!
        val heading = when {
            start > now -> Words.startsSoon(o.item.title, start - now)
            o.item.kind == Kind.APPOINTMENT -> Words.ringing(o.item.title)
            o.item.kind == Kind.TASK -> Words.timeToStart(o.item.title)
            else -> o.item.title
        }
        val ring = Ring(o.id, o.at, o.item.title, heading, label(start), o.item.kind.glyph, o.item.kind.finishable)
        recent = recent.copy(rang = ring.target to c.now)
        return ring
    }

    /** "Today 15:00": how a time reads, with the phone's clock setting, for surfaces outside the engine's replies. */
    fun label(m: Moment): String = Words.at(m, now())
    /** One occurrence as a line ("15:00  Dentist"; with its day: "Thu 15:00  Dentist"). */
    fun line(o: Occurrence, withDay: Boolean = false): String = Words.entry(o, now(), withDay)
    /** When an occurrence is ("15:00", or "Thu 15:00"), or null with no time. */
    fun timeOf(o: Occurrence, withDay: Boolean = false): String? = Words.timeOf(o, now(), withDay)
    /** "Today", "Thu", "Thu 17 Dec". */
    fun label(d: LocalDate): String = Words.day(d, now())
    /** "15:00" or "3:00 PM". */
    fun clock(m: Moment): String = Words.time(m.time, now())

    /** What the phone should hold now: one plan per change or minute, built from the screens' own models. */
    internal fun reconcile(): Plan = planView.get(snapshot, now(), Unit)

    /**
     * What to do to bring the phone in line with the plan, given what it [held]. `fresh`: the clock, the zone or the app
     * changed, so every alarm is set again and everything is drawn again. Already in line: nothing to do.
     */
    @Synchronized
    fun phone(held: Held, fresh: Boolean = false): Synced {
        val plan = reconcile()
        val out = ArrayList<Output>()
        if (fresh) held.alarms.keys.forEach { out += Output.CancelAlarm(it) }
        val alarms = plan.against(if (fresh) emptyMap() else held.alarms)
        alarms.cancel.forEach { out += Output.CancelAlarm(it) }
        alarms.set.forEach { out += Output.SetAlarm(it) }
        val gone = plan.withdraw(held.rings)
        gone.forEach { out += Output.Withdraw(it) }
        if (fresh || plan.widget.key != held.widget) out += Output.DrawWidget(plan.widget)
        if (fresh || plan.wake != held.wake) out += Output.Wake(plan.wake)
        if (out.isEmpty()) return Synced(out, held)
        return Synced(out, Held(plan.alarms.associate { it.key to it.at }, held.rings - gone.toSet(), plan.widget.key, plan.wake, clock.now()))
    }

    private val dayView = Derived<LocalDate, List<Occurrence>>(usesClock = false) { s, _, d -> Views.day(s, d) }
    // Days older than what is kept show no marks: what happened then has been let go ([forgetOld]).
    private val monthView = Derived<YearMonth, Map<LocalDate, Int>>(usesClock = true) { s, c, ym -> Views.month(s, ym).filterKeys { it >= c.today.minusDays(KEEP_DAYS) } }
    private val attentionView = Derived<Unit, Attention>(usesClock = true) { s, c, _ -> Attention.of(Scene(s, c.moment, c)) }
    private val dayModelView = Derived<LocalDate, DayModel>(usesClock = true) { s, c, d -> DayModel.of(s, c, d) }
    private val toDoView = Derived<Unit, ToDoModel>(usesClock = true) { s, c, _ -> ToDoModel.of(s, c, attentionView.get(s, c, Unit)) }
    private val planView = Derived<Unit, Plan>(usesClock = true) { s, c, _ -> Plan.of(s, c, dayModelView.get(s, c, c.today), toDoView.get(s, c, Unit)) }

    private fun now() = context(clock.now())
    private fun context(now: LocalDateTime, source: Source = Source.KEYBOARD, screen: Long? = null) = Context(
        now, source, screen, recent.touched, device.clock24,
        Requirement.entries.filterTo(HashSet()) { !device.has(it) },
        recent.rang?.takeIf { Duration.between(it.second, now) <= RANG_FRESH }?.first,
    )

    private fun text(t: String, c: Context): Reply {
        val p = pending
        if (p != null) {
            p.slot.read(Answer.Said(t), c.now)?.let { return answer(p, it, c) }
            // "Never mind": the question closing is the answer; nothing more is said.
            if (words(t).joinToString(" ") in DISMISS) { pending = null; return Reply(null, null, null) }
            val parsed = parser.parse(t, c.now, yours)
            if (parsed.isAboutExisting()) { pending = null; return run(parsed.toCommand(), c) }
            return unclear(p, c)
        }
        val fresh = recent.made?.takeIf { Duration.between(it.second, c.now) <= CORRECTION_WINDOW }
        if (fresh != null) Correction.moment(t, c.now)?.let { return run(Move(Target.Id(fresh.first), Motion.To(it), correction = true), c) }
        return run(parser.parse(t, c.now, yours).toCommand(), c)
    }

    /** The person's own words, which the parser's shorthand never rewrites. */
    private val yours: Set<String> get() = Vocabulary.yours(snapshot)

    /**
     * Words heard or typed: the recognizer's guess to act on ([chosen]); and when the first would add something new at a time
     * while another guess plainly names one of the person's open items, the one question "A new one, or move …?" instead of a
     * near-duplicate ("audi at 6pm" beside "Go to Aldi"). Never decided silently.
     */
    private fun heard(said: Input.Text, c: Context): Reply {
        val input = lived(said, c)
        val t = chosen(input, c)
        if (t == input.text && pending == null) misheard(input, c)?.let { return run(it, c) }
        val reply = text(t, c)
        // "Tomorrow" read across midnight is a guess about whether the person has slept: the result names its day, so a wrong
        // guess shows at once and Undo is one tap.
        val turned = input.text != said.text
        return if (turned) reply.notice?.let { reply.copy(notice = it.copy(text = it.full)) } ?: reply else reply
    }

    /** In the small hours the person is still in the day before: "tomorrow" means the coming morning ([smallHours]). */
    private fun lived(input: Input.Text, c: Context): Input.Text {
        if (!smallHours(c.now, snapshot.settings.sleep)) return input
        fun read(t: String) = Shorthand.smallHours(Shorthand.expand(t, yours))
        val text = read(input.text)
        if (text == Shorthand.expand(input.text, yours)) return input
        return input.copy(text = text, alternatives = input.alternatives.map(::read))
    }

    private fun misheard(input: Input.Text, c: Context): Command? {
        if (input.alternatives.isEmpty()) return null
        val parsed = parser.parse(input.text, c.now, yours)
        val at = when (parsed) {
            is Parsed.Open -> parsed.said.at
            is Parsed.CreateAppointment -> parsed.at
            is Parsed.CreateTask -> parsed.at
            is Parsed.AddReminder -> parsed.at
            else -> return null
        }
        if (at.isEmpty) return null
        val first = parsed.toCommand()
        val adds = first.resolve(snapshot, c).let { it is Resolution.Apply && it.seq > 0 }
        if (!adds) return null
        val yoursNamed = input.alternatives.firstNotNullOfOrNull { named(it, c) } ?: return null
        return NewOrMove(first, yoursNamed.target, at, yoursNamed.item.title)
    }

    /** The one open item these words plainly name, if any. */
    private fun named(t: String, c: Context): Occurrence? {
        val said = when (val p = parser.parse(t, c.now, yours)) {
            is Parsed.Open -> p.said.words
            is Parsed.CreateAppointment -> words(p.title).toList()
            is Parsed.CreateTask -> words(p.title).toList()
            is Parsed.AddReminder -> words(p.title).toList()
            else -> return null
        }
        return (anchor(snapshot, c, said, open = true) as? Anchor.One)?.occ
    }

    /**
     * Which of the recognizer's guesses to act on: the first, unless it means nothing to act on (not understood, or nothing found);
     * then the first other guess that does. Each is only looked at, never run, so a guess can turn a failure into a result but
     * never change a result: a first guess that asks a question is kept, as said. None works: the first, and its own failure.
     */
    private fun chosen(input: Input.Text, c: Context): String {
        if (input.alternatives.isEmpty() || works(input.text, c)) return input.text
        return input.alternatives.firstOrNull { works(it, c) } ?: input.text
    }

    /** Whether these words would lead anywhere, taking the same path as [text] without acting. */
    private fun works(t: String, c: Context): Boolean {
        pending?.let { p ->
            if (p.slot.read(Answer.Said(t), c.now) != null) return true
            val parsed = parser.parse(t, c.now, yours)
            return parsed.isAboutExisting() && leads(parsed.toCommand().resolve(snapshot, c))
        }
        val fresh = recent.made?.takeIf { Duration.between(it.second, c.now) <= CORRECTION_WINDOW }
        if (fresh != null && Correction.moment(t, c.now) != null) return true
        return leads(parser.parse(t, c.now, yours).toCommand().resolve(snapshot, c))
    }

    private fun leads(r: Resolution) = !(r is Resolution.Fail && (r.failure == Failure.NOT_UNDERSTOOD || r.failure == Failure.NOT_FOUND))

    private fun answer(p: Pending, value: Any, c: Context): Reply {
        pending = null
        // Answered with nothing to do ("no"): the question closing is the answer.
        val next = p.then(value) ?: return Reply(null, null, null)
        return run(next, c)
    }

    /** Asked twice and still unclear: keep the question and offer the keyboard. */
    private fun unclear(p: Pending, c: Context): Reply {
        val again = Pending(p.slot, p.then, p.askedAt, p.tries + 1)
        pending = again
        val notice = if (again.tries >= 2) Notice(Words.NOT_CAUGHT, Button.TypeIt) else null
        return Reply(Focus.Asking(p.slot.question, p.slot.options), notice, speak(p.slot.question, c))
    }

    private fun run(command: Command, c: Context): Reply = when (val r = command.resolve(snapshot, c)) {
        is Resolution.NeedInfo -> ask(r.slot, { r.command.fill(it) }, c)
        is Resolution.Propose -> ask(ChoiceSlot.yesNo(r.question), { if (it == true) r.ifYes else null }, c)
        is Resolution.Show -> Reply(Focus.Reading(r.title, r.entries, r.day), null, speak(r.line, c))
        is Resolution.Fail -> failed(r.failure, r.detail, c)
        is Resolution.Say -> said(r.line, c)
        is Resolution.Apply -> commit(r, c)
    }

    private fun ask(slot: Slot, then: (Any) -> Command?, c: Context): Reply {
        pending = Pending(slot, then, c.now)
        return Reply(Focus.Asking(slot.question, slot.options), null, speak(slot.question, c))
    }

    /** Writes one transaction. If the store refuses, nothing changes and the one failure reply says so. */
    private fun commit(r: Resolution.Apply, c: Context): Reply {
        if (r.changes.isEmpty()) return Reply(r.day?.let { Focus.Day(it) }, Notice(r.line), speak(r.line, c), r.highlight)
        val seq = maxOf(snapshot.seq, r.seq)
        val push = if (r.undoable) UndoEntry(seq + 1, r.changes) else null
        val commit = Commit(r.changes, push, r.pop, push?.token ?: seq)
        val next = try { snapshot.apply(commit) } catch (e: IllegalStateException) { return failed(Failure.GONE, "", c) }
        try { store.commit(commit) } catch (e: Exception) { return failed(Failure.STORAGE_FAILED, "", c) }
        snapshot = next
        recent = recent.copy(
            touched = r.highlight ?: recent.touched,
            made = if (r.created && r.highlight != null) r.highlight to c.now else null,
        )
        // On screen the result is in view, so the notice leaves out what the screen shows; spoken, it says everything.
        val shown = r.seen?.takeIf { c.source != Source.VOICE } ?: r.line
        return Reply(r.day?.let { Focus.Day(it) }, Notice(shown, push?.let { Button.Undo(it.token) }, r.line, r.highlight?.let { snapshot.items[it]?.title }), speak(r.line, c), r.highlight)
    }

    /** A failure while a question is open keeps the question showing: it is still waiting for an answer. */
    private fun failed(f: Failure, detail: String, c: Context, missing: Requirement? = null): Reply {
        val line = Words.failure(f, detail)
        val asking = pending?.let { Focus.Asking(it.slot.question, it.slot.options) }
        return Reply(asking, Notice(line, f.button(c.source, missing), failed = true), speak(line, c))
    }

    private fun said(line: String, c: Context) = Reply(null, Notice(line), speak(line, c))
    /** Said aloud only in answer to speech, and only while Spoken replies is on: decided here, once. */
    private fun speak(line: String, c: Context) = line.takeIf { c.source == Source.VOICE && snapshot.settings[Setting.SPOKEN] }

    private companion object {
        /** How long "done" or "later" alone still means what just rang: its nags and a little after. */
        val RANG_FRESH: Duration = Duration.ofMinutes(40)
        val QUESTION_LIFETIME: Duration = Duration.ofMinutes(2)
        val CORRECTION_WINDOW: Duration = Duration.ofMinutes(10)
        const val HANDLED_KEPT = 64
    }
}

/** How long what happened (done, skipped, moved) is kept before it is let go. */
const val KEEP_DAYS = 180L
