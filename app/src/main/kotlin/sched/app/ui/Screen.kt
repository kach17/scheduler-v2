package sched.app.ui

import sched.app.kit.Origin
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import sched.engine.Arrival
import sched.engine.Button
import sched.engine.Command
import sched.engine.Complete
import sched.engine.DayModel
import sched.engine.Delete
import sched.engine.Edit
import sched.engine.Effect
import sched.engine.Engine
import sched.engine.Failure
import sched.engine.Focus
import sched.engine.FormAction
import sched.engine.FormDraft
import sched.engine.FormModel
import sched.engine.Import
import sched.engine.Hint
import sched.engine.Input
import sched.engine.Look
import sched.engine.Messages
import sched.engine.Mode
import sched.engine.Nav
import sched.engine.Moment
import sched.engine.New
import sched.engine.Notice
import sched.engine.Occurrence
import sched.engine.Reply
import sched.engine.Ring
import sched.engine.ToDoModel
import sched.engine.Requirement
import sched.engine.RequirementStatus
import sched.engine.Setting
import sched.engine.Source
import sched.engine.SettingsModel
import sched.engine.Undo
import sched.engine.Words
import sched.engine.Zones
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

/**
 * The screen's state, made from the engine's replies. It decides nothing about meaning: it sends input to the engine, keeps
 * the one [Mode] the app is in (UX rule 1), and hands each screen its model. The zone table says what each part shows.
 */
class Screen(
    private val engine: Engine, private val platform: Platform, private val capture: Boolean = false,
    /** Where the screen's data is worked out after a change: the engine's own thread in the app; at once in tests. */
    private val background: (() -> Unit) -> Unit = { it() },
    /** How a result reaches the main thread: posted in the app; at once in tests. */
    private val onMain: (() -> Unit) -> Unit = { it() },
    /** How input reaches the engine: on its own thread in the app, the reply back on the main thread; at once in tests. */
    private val send: (Input, (Reply) -> Unit) -> Unit = { input, then -> then(engine.handle(input)) },
) {
    /** What the screens read, each piece its own value, worked out off the main thread (BLUEPRINT: performance). */
    private val reads = Reads(engine, background, onMain)
    val listening = Listening(platform, onQuiet = { leaveListening() }, favour = { engine.voiceWords() }, knowsCancel = { slidOff }) { input ->
        if (input is Input.Fault) refused++
        // Listening stays on screen, with the words heard, until the reply lands: nothing flashes in between.
        echo = (input as? Input.Text)?.text
        waiting++
        // Late is dropped (DESIGN.md, Principles): if the person moved on before the reply landed, it says its result but does
        // not turn the screen.
        val asked = nav
        send(input) { r -> waiting--; echo = null; if (nav == asked) show(r, voice = input.source == Source.VOICE) else show(r.copy(focus = null)) }
    }
    /** The person has slid off the mic to cancel once: how to is never taught again (guidance fades). */
    private var slidOff = platform.flag(Hint.SLIDE_OFF.key)
    /** Replies still to come for what was said: the mic is busy, and the capture screen does not close. */
    var waiting by mutableIntStateOf(0); private set
    /** What was heard, kept on the line while its reply is on its way. */
    var echo by mutableStateOf<String?>(null); private set
    val forms = FormHolder()

    // The capture screen is only the dock: it never shows the permission screen; the mic asks for what it needs when pressed.
    /** Where the person is: what is open, over what. Every move goes through [Nav], so each behaves the same from everywhere. */
    private var place by mutableStateOf(if (capture || platform.flag(FIRST_RUN_DONE)) Nav.DAY else Nav.FIRST_RUN)
    var nav: Nav
        get() = place
        private set(v) {
            // A step back to something already there (closing what was over it), not opening anew.
            returning = v.stack.size < place.stack.size && place.stack.take(v.stack.size) == v.stack
            place = v
        }
    /** The last move went back to what was there: it returns from where it first grew, and its rows do not come in again. */
    var returning by mutableStateOf(false); private set
    val mode: Mode get() = nav.top
    var day by mutableStateOf(engine.today()); private set
    /** The messages waiting to be said, the first on show (BLUEPRINT: interruptions). */
    var messages by mutableStateOf(Messages()); private set
    /** The message on show, if any. */
    val notice: Notice? get() = messages.current?.notice
    var highlight by mutableStateOf<Long?>(null); private set
    /** The hold label stays in the dock until the first successful add (decision 12). */
    var learned by mutableStateOf(platform.flag(Hint.HOLD_TO_TALK.key)); private set
    /** Today's timeline is scrolled away from now: the top bar offers the way back. */
    var scrolledAway by mutableStateOf(false); private set
    /** Asks the open day to glide back to now; bumped by Today. */
    var backToNow by mutableIntStateOf(0); private set
    /** Bumped when the mic refuses a press (no permission, no speech): the mic shakes. */
    var refused by mutableIntStateOf(0); private set
    /** The requirement whose fix the phone is showing now: its row waits, busy, until the app comes back. */
    var fixing by mutableStateOf<Requirement?>(null); private set
    /** Bumped each time the app comes back to the front, after a permission dialog or the phone's settings. */
    var resumes by mutableIntStateOf(0); private set
    /** "Hold a block to finish it" is said once, the first time a block that can be finished is on screen. */
    private var hintedFinish = platform.flag(Hint.FINISH.key)
    val today: LocalDate get() = reads.today()
    /** The question the engine holds: it owns it, the screen only shows it. */
    private val asking: Focus.Asking? get() = reads.asking()
    val zones: Zones get() = Zones.of(nav, day != today || scrolledAway, asking, capture, finished = notice?.failed == false)

    /** The day the screen last saw as today: when the date turns while it is open, the day in view turns with it. */
    private var seenToday = engine.today()
    private var leftAt: java.time.LocalDateTime? = null

    /**
     * The engine changed, or a minute passed: the pieces in use are worked out again off the main thread, and only those that
     * differ are replaced. Then what no longer holds (a ring for something since finished) leaves the line, and a new date
     * turns the day in view with it.
     */
    fun changed() = reads.refresh {
        messages = messages.settle(engine::holds)
        val t = reads.today()
        if (t != seenToday) { if (day == seenToday) day = t; seenToday = t }
    }

    /** Follows the engine while the screen is in front: after every change or new minute, [changed]. Close it when away. */
    fun watch(): AutoCloseable = engine.observe { onMain { changed() } }

    /** The day in view is [d]: the days beside it are prepared ahead, so a swipe lands on a day already worked out. */
    fun prepareAround(d: LocalDate) = reads.around(d)

    /**
     * Kept across Android closing the app (BLUEPRINT: surviving): where you were, the day in view, and a form being filled in.
     * Typed text is kept by the field itself.
     */
    fun saved(): Map<String, String> = forms.saved() + mapOf("nav" to nav.saved(), "day" to "$day")

    /** Back after Android closed the app: as it was left, minus what may be stale; a form whose item is gone is not restored. */
    fun restore(m: Map<String, String>) {
        val place = m["nav"]?.let(Nav::restore) ?: return
        m["day"]?.let { runCatching { day = LocalDate.parse(it) } }
        val form = forms.restore(m) && forms.draft?.id?.let { engine.item(it) != null } != false
        if (!form) forms.close()
        nav = if (form) place else place.without(Mode.Editing)
    }

    /** Back in front. After a new day or a while away it comes back at today and now ([Nav.resume]). */
    fun resumed() {
        fixing = null; away = false; resumes++
        // What the phone allows may have changed while away (its settings, a permission dialog).
        changed()
        val left = leftAt ?: return
        leftAt = null
        val now = engine.time()
        if (now.toLocalDate() != left.toLocalDate() || java.time.Duration.between(left, now).toMinutes() >= Nav.STALE_MINUTES) {
            nav = nav.resume()
            seenToday = now.toLocalDate()
            backToToday()
            scrolledAway = false
        }
    }
    /** The app is in the background: a message's time does not run while it cannot be read. */
    var away by mutableStateOf(false); private set

    // ---------------------------------------------------------------- what each screen draws

    fun dayModel(date: LocalDate): DayModel = reads.day(date)
    fun month(ym: YearMonth): Map<LocalDate, Int> = reads.month(ym)
    fun settingsModel(): SettingsModel = reads.settings()
    fun toDo(): ToDoModel = reads.toDo()
    fun formModel(): FormModel? = reads.live { forms.draft?.let { d -> engine.formModel(d, forms.opened ?: d, forms.moreOpen, forms.tried) } }
    fun label(d: LocalDate): String = reads.live { engine.label(d) }
    /** When an occurrence is ("15:00", "Thu 15:00"), for a list of them. */
    fun timeOf(o: Occurrence, withDay: Boolean): String? = reads.live { engine.timeOf(o, withDay) }
    fun hour(h: Int): String = clock(LocalTime.of(h, 0))
    fun clock(t: LocalTime): String = engine.clock(Moment.of(today, t))
    val clock24: Boolean get() = engine.clock24
    fun requirements(): List<RequirementStatus> = reads.requirements()
    val needsSetup: Boolean get() = requirements().any { !it.met }
    /** The mic looks unavailable while the phone cannot listen; a press still says why and offers the fix. */
    val micLook: Look get() {
        val ok = platform.micAllowed && requirements().none { !it.met && (it.requirement == Requirement.MICROPHONE || it.requirement == Requirement.SPEECH_PACK) }
        return if (ok) Look.REST else Look.UNAVAILABLE
    }

    // ---------------------------------------------------------------- input

    fun send(text: String) { if (text.isNotBlank()) handle(Input.Text(Input.id(), text.trim())) }
    /** A ready answer tapped: it answers, and any listening for one stops. */
    fun pick(index: Int) { if (listening.active) micCancelled(); handle(Input.Pick(Input.id(), index)) }
    fun run(command: Command) = handle(Input.Run(Input.id(), command))
    private fun handle(input: Input) = send(input) { show(it) }

    fun press(button: Button) {
        when (button) {
            is Button.Undo -> run(Undo(button.token))
            Button.TypeIt -> startTyping()
            is Button.SetUp -> fix(button.requirement)
            Button.Restore -> forms.restore()?.let { nav = nav.open(Mode.Editing) }
            is Button.Done -> run(Complete(button.target))
        }
    }

    fun fix(r: Requirement) { fixing = r; platform.fix(r) }

    /** Held to the end: the block is finished. */
    fun finish(o: Occurrence) = run(Complete(o.target))

    /** A block that can be finished is on screen: the first time, the dock says how (a hint is a message like any other). */
    fun finishable() {
        if (hintedFinish || mode != Mode.Day) return
        messages = messages.hint(Notice(Hint.FINISH.words)) ?: return
        hintedFinish = true; platform.setFlag(Hint.FINISH.key)
    }

    /** What any row's pick does, carried out in one place (choosing a file needs the screen, so settings does those two). */
    fun apply(e: Effect) {
        when (e) {
            is Effect.Draft -> forms.set(e.draft)
            // A setting changed on its row shows its new value right there, and the row changes it back: no message, unless it failed.
            is Effect.Run -> if (mode == Mode.Settings) send(Input.Run(Input.id(), e.command)) { r -> show(r.copy(notice = r.notice?.takeIf { it.failed })) }
                else run(e.command)
            is Effect.Fix -> fix(e.requirement)
            Effect.ToggleMore -> forms.toggleMore()
            Effect.Export, Effect.Import -> {}
        }
    }

    /** The keyboard was hidden (its own key, or Back) while typing: the field closes with it. After a send it is already gone. */
    fun keyboardHidden() { if (mode == Mode.Typing) close() }

    fun startTyping() {
        listening.cancel()
        nav = nav.heard().open(Mode.Typing)
    }

    /**
     * The one way to close what is on top, whatever it is: Back, a tap outside, a sheet dragged down, Cancel. A form with changes
     * offers them back; first run is remembered as done; closing the keyboard over a question goes back to the question.
     */
    fun close() {
        when (mode) {
            Mode.Editing -> return dismissForm()
            Mode.FirstRun -> platform.setFlag(FIRST_RUN_DONE)
            // A question closed is a question dropped: the engine, which holds it, is told, so nothing waits for an answer.
            Mode.Asking -> send(Input.Drop(Input.id())) {}
            else -> {}
        }
        listening.cancel()
        nav = nav.close()
    }

    // ---------------------------------------------------------------- voice

    /** Pressed: listen now. The microphone is asked for here, at the press, with the reason shown first. */
    fun micPressed() {
        if (!platform.micAllowed) {
            refused++
            handle(Input.Fault(Input.id(), Failure.PERMISSION_MISSING, Requirement.MICROPHONE))
            return
        }
        // The person acts: anything still being said stops, so the mic never hears the app.
        platform.hush()
        nav = nav.listen()
        listening.press()
    }

    fun micCancelled() { listening.cancel(); leaveListening() }

    /** Slid off the mic: cancelled, and from now on the person knows how, so the line never teaches it again. */
    fun micSlidOff() {
        micCancelled()
        if (!slidOff) { slidOff = true; platform.setFlag(Hint.SLIDE_OFF.key) }
    }

    /**
     * A way in from outside (a reminder, the widget, a shortcut, the missed list): it lands where [Nav.arrive] says. A form with
     * changes is never lost to it: it is offered back, as closing it any other way does.
     */
    fun arrive(a: Arrival) {
        val next = nav.arrive(a) ?: return
        when (a) {
            is Arrival.Item -> {
                val o = engine.occurrence(a.id, a.at) ?: return failed(Failure.GONE)
                if (mode == Mode.Editing && forms.dismiss()) local(Words.DISCARDED, Button.Restore)
                listening.cancel()
                o.start?.date?.let { day = it }
                forms.open(FormDraft.of(o, day))
                nav = next
            }
            Arrival.Today -> { listening.cancel(); nav = next; backToToday() }
            Arrival.Talk -> { nav = next.heard(); micPressed() }
            Arrival.ToDo -> { listening.cancel(); nav = next }
        }
    }

    fun pause() { listening.cancel(); leaveListening(); away = true; leftAt = engine.time() }

    private fun leaveListening() { nav = nav.heard() }

    // ---------------------------------------------------------------- where the person is

    /** Today in the top bar: today at now, gliding back if already on today. */
    fun backToToday() { day = today; highlight = null; backToNow++ }
    /** The pager settled on a day. The one navigate rule: the day in view is this value (decision 10). */
    /** Today's ending: tomorrow, turned to as a swipe would. */
    fun nextDay() { day = day.plusDays(1) }
    fun showDay(d: LocalDate) { if (d != day) { day = d; scrolledAway = false } }
    fun scrolled(away: Boolean) { if (away != scrolledAway) scrolledAway = away }
    fun clearHighlight() { highlight = null }
    /** A reminder rang while the app is open: its block pulses and the dock says it, with Done when it can be finished. */
    fun rang(ring: Ring) {
        highlight = ring.item
        local(ring.heading, Button.Done(ring.target).takeIf { ring.finishable }, subject = ring.title, ring = true)
    }
    /** What opened it closes it (BLUEPRINT.md, The parts): the title for the month, the count for the to-do list. */
    private fun fromBar(m: Mode) { listening.cancel(); nav = nav.fromBar(m) }
    fun toggleMonth() = fromBar(Mode.Month)
    fun openSettings() = fromBar(Mode.Settings)
    fun chooseDay(d: LocalDate) { day = d; nav = nav.close() }
    fun monthToday() = backToToday()

    /** The capture screen's to-do count: the list grows from the dock. */
    fun openToDo() { nav = nav.open(Mode.ToDo) }
    fun toggleToDo() = fromBar(Mode.ToDo)

    // ---------------------------------------------------------------- the form

    fun openNew(date: LocalDate, time: LocalTime?) { turned = null; openForm(FormDraft.new(date, time)) }
    fun openItem(o: Occurrence) {
        // Pressed as a block or a row, that item turns into its form; opened any other way, the form just comes.
        turned = Origin.becoming.takeIf { it == blockOrigin(o) || it == rowOrigin(o) }
        Origin.becoming = null
        openForm(FormDraft.of(o, day))
    }

    /**
     * The item turned into the open form, hidden where it was until the form closes back into it (Motion: [becomes]): only while
     * the form is open, however it closes.
     */
    val becoming: Any? get() = turned.takeIf { mode == Mode.Editing }
    private var turned by mutableStateOf<Any?>(null)

    /** Opened from what is showing (the day, the to-do list, an answer): closing it goes back there. */
    private fun openForm(d: FormDraft) { listening.cancel(); forms.open(d); nav = nav.open(Mode.Editing) }

    /** Dragged down, Back, a tap on the timeline or Cancel: if anything changed, say so and offer it back. */
    fun dismissForm() {
        nav = nav.close()
        if (forms.dismiss()) local(Words.DISCARDED, Button.Restore)
    }

    fun primary() { formModel()?.let { act(it.primary) } }
    fun secondary() { formModel()?.secondary?.let(::act) }

    /** A form button, by what the model says it does. */
    private fun act(a: FormAction) {
        val f = forms.draft ?: return
        when (a) {
            FormAction.DONE -> f.target?.let { submit(Complete(it)) }
            FormAction.CLOSE -> closeForm()
            FormAction.CANCEL -> dismissForm()
            FormAction.ADD, FormAction.SAVE -> {
                val ok = forms.validated() ?: return
                val target = ok.target
                submit(if (target == null) New(ok.fields()) else Edit(target, ok.fields()))
            }
        }
    }

    fun deleteForm() { forms.draft?.target?.let { submit(Delete(it)) } }

    private fun closeForm() { forms.close(); if (mode == Mode.Editing) nav = nav.close() }

    /** The form closes when the engine took it or asks a question; a failure keeps it open, with the notice. */
    private fun submit(command: Command) = send(Input.Run(Input.id(), command)) { r ->
        if (r.notice?.button is Button.Undo || r.focus != null) closeForm()
        show(r)
    }

    // ---------------------------------------------------------------- your data

    fun exportTo(uri: Uri) = background {
        val ok = platform.write(uri, engine.export())
        onMain { if (ok) local(Words.EXPORTED) else failed(Failure.STORAGE_FAILED) }
    }

    /** Replaces everything with the chosen file, as one change the notice can undo. */
    fun importFrom(uri: Uri) = background {
        val text = platform.read(uri)
        onMain { if (text != null) run(Import(text)) else failed(Failure.STORAGE_FAILED) }
    }

    // ---------------------------------------------------------------- the reply, into its zones

    /** The reply to something this screen sent. [voice]: it was spoken, so a question listens for its answer. */
    private fun show(r: Reply, voice: Boolean = false) {
        val (next, turn) = nav.after(r, holdsQuestion = engine.asking() != null)
        nav = next
        turn?.let { day = it }
        // A change's Undo lasts as long as its message: when the fill has drained, the button goes. Saying or typing "undo"
        // still takes the last change back at any time.
        r.notice?.let { n ->
            // The capture screen shows no day, so it says the whole line; the app says what is not already in view.
            say(if (capture) n.copy(text = n.full) else n, spoken = r.spoken != null)
            if (n.button is Button.Undo && !learned) { learned = true; platform.setFlag(Hint.HOLD_TO_TALK.key) }
        }
        highlight = r.highlight ?: highlight
        if (r.focus is Focus.Asking && voice) listenForAnswer()
    }

    /**
     * Asked something after speaking: once the question has been said, the mic listens again by itself for one short window.
     * Never after typing or a result, never with a screen reader on (it would hear it), never while away.
     */
    private fun listenForAnswer() {
        if (!platform.micAllowed || platform.screenReader || away) return
        if (mode != Mode.Asking) return
        val asked = nav
        platform.whenQuiet {
            if (nav == asked && !away && !listening.active) {
                nav = nav.listen()
                listening.follow(platform.readTime(ANSWER_MS, hasButton = false))
            }
        }
    }

    /** The message on show has had its time, and its button goes with it; the next in line comes. */
    fun messageGone(id: Int) { messages = messages.gone(id) }

    private fun say(n: Notice, spoken: Boolean = false, ring: Boolean = false) { messages = messages.add(n, spoken, nav.top, ring) }
    private fun local(text: String, button: Button? = null, subject: String? = null, ring: Boolean = false) = say(Notice(text, button, subject = subject), ring = ring)

    /** The form says only its own replies (a save that could not go through) and a ring; anything else waits for the dock. */
    val formSays: Boolean get() = messages.current?.let { it.where == Mode.Editing || it.ring } == true

    /** Something the app itself could not do (a file, a gone item): a fault, worded and said as every failure is. */
    private fun failed(f: Failure) = handle(Input.Fault(Input.id(), f, source = Source.KEYBOARD))

    /**
     * How long the message stays (BLUEPRINT: messages): its own time (longer with a button and for a long line), plus the time to
     * say it when it is spoken, stretched to the phone's own accessibility setting for time to act.
     */
    fun messageMillis(m: Messages.Shown): Int {
        val speaking = if (m.spoken) m.notice.full.split(' ').size * SPOKEN_WORD_MS else 0
        return platform.readTime(m.notice.seconds * 1000 + speaking, m.notice.button != null)
    }

    /** Dark, from the Theme setting; System follows the phone. */
    fun dark(system: Boolean): Boolean =
        when (reads.theme()) { Words.THEME_DARK -> true; Words.THEME_LIGHT -> false; else -> system }

    private companion object {
        const val FIRST_RUN_DONE = "firstRunDone"
        /** Roughly how long a spoken word takes. */
        const val SPOKEN_WORD_MS = 400
    }
}

/** How long the mic listens by itself for an answer before it stops quietly. */
private const val ANSWER_MS = 6_000
