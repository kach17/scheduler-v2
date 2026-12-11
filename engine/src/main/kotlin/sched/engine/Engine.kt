package sched.engine

import sched.parser.Correction
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

/** What is true now, for every surface to draw. A new state is published after each change and each new minute. */
data class State(val snapshot: Snapshot, val now: Moment, val attention: Attention)

/** What just happened, once: kept apart from [State] so a redraw never repeats a spoken answer or a ring. */
sealed interface Event {
    data class Speak(val line: String) : Event
    /** A reminder rang: an open app pulses its block and says so in the dock, with Done. */
    data class Rang(val ring: Ring) : Event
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
    var snapshot: Snapshot = store.load()
        private set

    private var minute: Moment = Moment.of(clock.now())
    private val stateListeners = LinkedHashSet<(State) -> Unit>()
    private val eventListeners = LinkedHashSet<(Event) -> Unit>()

    /** The open question: what it asked, and what an answer turns into. */
    private class Pending(val slot: Slot, val then: (Any) -> Command?, val askedAt: LocalDateTime, val tries: Int = 0)

    private var pending: Pending? = null
    private var last: Long? = null
    private var created: Pair<Long, LocalDateTime>? = null
    private var rang: Pair<Target.Id, LocalDateTime>? = null
    private val handled = LinkedHashMap<String, Reply>()

    @Synchronized
    fun handle(input: Input): Reply {
        handled[input.id]?.let { return it }
        val now = clock.now()
        val before = snapshot
        val c = context(now, input.source, input.screen)
        pending?.let { if (Duration.between(it.askedAt, now) > QUESTION_LIFETIME) pending = null }
        val reply = when (input) {
            is Input.Fault -> failed(input.failure, input.missing?.label ?: "", c, input.missing)
            is Input.Run -> { pending = null; run(input.command, c) }
            is Input.Pick -> pending?.let { p -> p.slot.read(Answer.Picked(input.index), now)?.let { answer(p, it, c) } } ?: Reply(null, null, null)
            is Input.Text -> text(input.text, c)
        }
        handled[input.id] = reply
        if (handled.size > HANDLED_KEPT) handled.remove(handled.keys.first())
        minute = c.moment
        if (snapshot !== before) publish(c)
        reply.spoken?.let { emit(Event.Speak(it)) }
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

    /** The clock moved. Only views that use the clock recompute; the items are not touched. Call it once a minute. */
    @Synchronized
    fun tick() {
        val c = context(clock.now())
        if (c.moment == minute) return
        minute = c.moment
        publish(c)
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

    // Screen models: what each screen shows (DESIGN.md). Screens draw these and decide nothing.
    fun dayModel(date: LocalDate): DayModel = dayModelView.get(snapshot, now(), date)
    /** Everything with no time now, behind the top bar's to-do button. */
    fun toDo(): ToDoModel = toDoView.get(snapshot, now(), Unit)
    fun formModel(draft: FormDraft, opened: FormDraft, moreOpen: Boolean, tried: Boolean): FormModel = FormModel.of(draft, opened, moreOpen, tried, now())
    fun settingsModel(): SettingsModel = SettingsModel.of(snapshot.settings, requirements(), now())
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
    fun ring(item: Long, at: Moment?): Ring? {
        val o = occurrence(item, at)?.takeIf { it.open && it.start != null } ?: return null
        val now = now().moment
        val start = o.start!!
        val heading = when {
            start > now -> Words.startsSoon(o.item.title, start - now)
            o.item.kind == Kind.APPOINTMENT -> Words.ringing(o.item.title)
            o.item.kind == Kind.TASK -> Words.timeToStart(o.item.title)
            else -> o.item.title
        }
        val ring = Ring(o.id, o.at, o.item.title, heading, label(start), o.item.kind.glyph, o.item.kind.finishable)
        rang = ring.target to clock.now()
        // An open app answers the ring too: its block pulses and the dock says it, with Done (the notification keeps Snooze).
        emit(Event.Rang(ring))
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
    fun reconcile(): Plan = planView.get(snapshot, now(), Unit)

    /** What became missed since the phone last ran ([since]): asked once, after a restart. */
    fun missed(since: LocalDateTime): List<Occurrence> = Plan.missed(snapshot, now(), Moment.of(since))

    private val dayView = Derived<LocalDate, List<Occurrence>>(usesClock = false) { s, _, d -> Views.day(s, d) }
    private val monthView = Derived<YearMonth, Map<LocalDate, Int>>(usesClock = false) { s, _, ym -> Views.month(s, ym) }
    private val attentionView = Derived<Unit, Attention>(usesClock = true) { s, c, _ -> Attention.of(Scene(s, c.moment, c)) }
    private val dayModelView = Derived<LocalDate, DayModel>(usesClock = true) { s, c, d -> DayModel.of(s, c, d) }
    private val toDoView = Derived<Unit, ToDoModel>(usesClock = true) { s, c, _ -> ToDoModel.of(s, c, attentionView.get(s, c, Unit)) }
    private val planView = Derived<Unit, Plan>(usesClock = true) { s, c, _ -> Plan.of(s, c, dayModelView.get(s, c, c.today), toDoView.get(s, c, Unit)) }

    private fun now() = context(clock.now())
    private fun context(now: LocalDateTime, source: Source = Source.KEYBOARD, screen: Long? = null) = Context(
        now, source, screen, last, device.clock24,
        Requirement.entries.filterTo(HashSet()) { !device.has(it) },
        rang?.takeIf { Duration.between(it.second, now) <= RANG_FRESH }?.first,
    )

    private fun text(t: String, c: Context): Reply {
        val p = pending
        if (p != null) {
            p.slot.read(Answer.Said(t), c.now)?.let { return answer(p, it, c) }
            if (words(t).joinToString(" ") in DISMISS) { pending = null; return said(Words.NOTHING_CHANGED, c) }
            val parsed = parser.parse(t, c.now)
            if (parsed.isAboutExisting()) { pending = null; return run(parsed.toCommand(), c) }
            return unclear(p, c)
        }
        val fresh = created?.takeIf { Duration.between(it.second, c.now) <= CORRECTION_WINDOW }
        if (fresh != null) Correction.moment(t, c.now)?.let { return run(Move(Target.Id(fresh.first), Motion.To(it), correction = true), c) }
        return run(parser.parse(t, c.now).toCommand(), c)
    }

    private fun answer(p: Pending, value: Any, c: Context): Reply {
        pending = null
        val next = p.then(value) ?: return said(Words.NOTHING_CHANGED, c)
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
        val push = if (r.undoable) UndoEntry(seq + 1, r.line, r.changes) else null
        val commit = Commit(r.changes, push, r.pop, push?.token ?: seq)
        val next = try { snapshot.apply(commit) } catch (e: IllegalStateException) { return failed(Failure.GONE, "", c) }
        try { store.commit(commit) } catch (e: Exception) { return failed(Failure.STORAGE_FAILED, "", c) }
        snapshot = next
        r.highlight?.let { last = it }
        created = if (r.created && r.highlight != null) r.highlight to c.now else null
        // On screen the result is in view, so the notice leaves out what the screen shows; spoken, it says everything.
        val shown = r.seen?.takeIf { c.source != Source.VOICE } ?: r.line
        return Reply(r.day?.let { Focus.Day(it) }, Notice(shown, push?.let { Button.Undo(it.token) }, r.line), speak(r.line, c), r.highlight)
    }

    /** A failure while a question is open keeps the question showing: it is still waiting for an answer. */
    private fun failed(f: Failure, detail: String, c: Context, missing: Requirement? = null): Reply {
        val line = Words.failure(f, detail)
        val asking = pending?.let { Focus.Asking(it.slot.question, it.slot.options) }
        return Reply(asking, Notice(line, f.button(c.source, missing)), speak(line, c))
    }

    private fun said(line: String, c: Context) = Reply(null, Notice(line), speak(line, c))
    private fun speak(line: String, c: Context) = line.takeIf { c.source == Source.VOICE }

    private companion object {
        /** How long "done" or "later" alone still means what just rang: its nags and a little after. */
        val RANG_FRESH: Duration = Duration.ofMinutes(40)
        val QUESTION_LIFETIME: Duration = Duration.ofMinutes(2)
        val CORRECTION_WINDOW: Duration = Duration.ofMinutes(10)
        const val HANDLED_KEPT = 64
    }
}
