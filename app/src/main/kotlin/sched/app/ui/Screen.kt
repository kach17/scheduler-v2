package sched.app.ui

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
import sched.engine.Input
import sched.engine.Look
import sched.engine.Mode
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
class Screen(val engine: Engine, private val platform: Platform, private val capture: Boolean = false) {
    val listening = Listening(platform, onQuiet = { leaveListening() }) { input ->
        leaveListening()
        if (input is Input.Fault) refused++
        show(engine.handle(input))
    }
    val forms = FormHolder()

    // The capture screen is only the dock: it never shows the permission screen; the mic asks for what it needs when pressed.
    var mode by mutableStateOf<Mode>(if (capture || platform.flag(FIRST_RUN_DONE)) Mode.Day else Mode.FirstRun); private set
    var day by mutableStateOf(engine.today()); private set
    var notice by mutableStateOf<Notice?>(null); private set
    /** Bumped for each new notice, so the same words twice still restart its timer. */
    var noticeCount by mutableIntStateOf(0); private set
    var highlight by mutableStateOf<Long?>(null); private set
    /** The hold label stays in the dock until the first successful add (decision 12). */
    var learned by mutableStateOf(platform.flag(LEARNED)); private set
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
    private var hintedFinish = platform.flag(HINTED_FINISH)
    /** Bumped whenever the engine's state changes; the reads below depend on it, so what uses them redraws by itself. */
    private var version by mutableIntStateOf(0)

    /** Every read from the engine goes through here, so what uses it redraws when the engine changes. */
    private inline fun <T> read(get: () -> T): T { version; return get() }

    val today: LocalDate get() = read { engine.today() }
    val zones: Zones get() = Zones.of(mode, day != today || scrolledAway)

    fun changed() { version++ }
    fun resumed() { fixing = null; away = false; resumes++; version++ }
    /** The app is in the background: a message's time does not run while it cannot be read. */
    var away by mutableStateOf(false); private set

    // ---------------------------------------------------------------- what each screen draws

    fun dayModel(date: LocalDate): DayModel = read { engine.dayModel(date) }
    fun month(ym: YearMonth): Map<LocalDate, Int> = read { engine.month(ym) }
    fun settingsModel(): SettingsModel = read { engine.settingsModel() }
    fun toDo(): ToDoModel = read { engine.toDo() }
    fun formModel(): FormModel? = read { forms.draft?.let { d -> engine.formModel(d, forms.opened ?: d, forms.moreOpen, forms.tried) } }
    fun label(d: LocalDate): String = read { engine.label(d) }
    fun hour(h: Int): String = clock(LocalTime.of(h, 0))
    fun clock(t: LocalTime): String = engine.clock(Moment.of(today, t))
    val clock24: Boolean get() = engine.clock24
    fun requirements(): List<RequirementStatus> = read { engine.requirements() }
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
    private fun handle(input: Input) = show(engine.handle(input))

    fun press(button: Button) {
        when (button) {
            is Button.Undo -> run(Undo(button.token))
            Button.TypeIt -> startTyping()
            is Button.SetUp -> fix(button.requirement)
            Button.Restore -> forms.restore()?.let { mode = Mode.Editing }
            is Button.Done -> run(Complete(button.target))
        }
    }

    fun fix(r: Requirement) { fixing = r; platform.fix(r) }

    /** Held to the end: the block is finished. */
    fun finish(o: Occurrence) = run(Complete(o.target))

    /** A block that can be finished is on screen: the first time, the dock says how (a hint is a message like any other). */
    fun finishable() {
        if (hintedFinish || notice != null || mode != Mode.Day) return
        hintedFinish = true; platform.setFlag(HINTED_FINISH)
        local(Words.HINT_FINISH)
    }

    /** What any row's pick does, carried out in one place (choosing a file needs the screen, so settings does those two). */
    fun apply(e: Effect) {
        when (e) {
            is Effect.Draft -> forms.set(e.draft)
            is Effect.Run -> run(e.command)
            is Effect.Fix -> fix(e.requirement)
            Effect.ToggleMore -> forms.toggleMore()
            Effect.Export, Effect.Import -> {}
        }
    }

    fun startTyping() {
        listening.cancel()
        mode = Mode.Typing((mode as? Mode.Asking)?.question ?: (mode as? Mode.Listening)?.let { (it.over as? Mode.Asking)?.question })
    }

    /**
     * The one way to close what is on top, whatever it is: Back, a tap outside, a sheet dragged down, Cancel. A form with changes
     * offers them back; first run is remembered as done; closing the keyboard over a question goes back to the question.
     */
    fun close() {
        if (mode == Mode.Editing) return dismissForm()
        if (mode == Mode.FirstRun) platform.setFlag(FIRST_RUN_DONE)
        listening.cancel()
        // Closing the keyboard while it answers a question goes back to the question, which is still waiting.
        mode = (mode as? Mode.Typing)?.question?.let { Mode.Asking(it) } ?: Mode.Day
    }

    // ---------------------------------------------------------------- voice

    /** Pressed: listen now. The microphone is asked for here, at the press, with the reason shown first. */
    fun micPressed() {
        if (!platform.micAllowed) {
            refused++
            handle(Input.Fault(Input.id(), Failure.PERMISSION_MISSING, Requirement.MICROPHONE))
            return
        }
        if (mode !is Mode.Listening) mode = Mode.Listening(if (mode is Mode.Asking) mode else Mode.Day)
        listening.press()
    }

    fun micCancelled() { listening.cancel(); leaveListening() }

    /** The app icon's shortcuts: listen, or open the to-do list; not over first run or a form being filled in. */
    fun shortcut(talk: Boolean) {
        if (mode == Mode.FirstRun || mode == Mode.Editing) return
        if (talk) micPressed() else openToDo()
    }

    fun pause() { listening.cancel(); leaveListening(); away = true }

    private fun leaveListening() { (mode as? Mode.Listening)?.let { mode = it.over } }

    // ---------------------------------------------------------------- where the person is

    /** Today in the top bar: today at now, gliding back if already on today. */
    fun backToToday() { day = today; highlight = null; backToNow++ }
    /** The pager settled on a day. The one navigate rule: the day in view is this value (decision 10). */
    fun showDay(d: LocalDate) { if (d != day) { day = d; scrolledAway = false } }
    fun scrolled(away: Boolean) { if (away != scrolledAway) scrolledAway = away }
    fun clearHighlight() { highlight = null }
    /** A reminder rang while the app is open: its block pulses and the dock says it, with Done when it can be finished. */
    fun rang(ring: Ring) {
        highlight = ring.item
        local(ring.heading, Button.Done(ring.target).takeIf { ring.finishable })
    }
    /** What opened it closes it (DESIGN.md, rule 2): the title for the month, the count for the to-do list. */
    private fun toggle(m: Mode) { if (mode == m) close() else mode = m }
    fun toggleMonth() = toggle(Mode.Month)
    fun openSettings() { mode = Mode.Settings }
    fun chooseDay(d: LocalDate) { day = d; mode = Mode.Day }
    fun monthToday() { mode = Mode.Day; backToToday() }

    /** The to-do button: the list grows from it. */
    fun openToDo() { mode = Mode.ToDo }
    fun toggleToDo() = toggle(Mode.ToDo)

    // ---------------------------------------------------------------- the form

    fun openNew(date: LocalDate, time: LocalTime?) = openForm(FormDraft.new(date, time))
    fun openItem(o: Occurrence) = openForm(FormDraft.of(o, day))

    /** From a notification: the item's day with its form open; if it is gone, the day and a notice. */
    fun openItem(id: Long, at: Moment?) {
        val o = engine.occurrence(id, at) ?: return failed(Failure.GONE)
        o.start?.date?.let { day = it }
        openItem(o)
    }

    private fun openForm(d: FormDraft) { listening.cancel(); forms.open(d); mode = Mode.Editing }

    /** Dragged down, Back, a tap on the timeline or Cancel: if anything changed, say so and offer it back. */
    fun dismissForm() {
        mode = Mode.Day
        if (forms.dismiss()) local(Words.DISCARDED, Button.Restore)
    }

    /** The form's one primary button, by what the model says it does. */
    fun primary() {
        val f = forms.draft ?: return
        val m = formModel() ?: return
        when (m.primary) {
            FormAction.DONE -> f.target?.let { submit(Complete(it)) }
            FormAction.CLOSE -> closeForm()
            FormAction.ADD, FormAction.SAVE -> {
                val ok = forms.validated() ?: return
                val target = ok.target
                submit(if (target == null) New(ok.fields()) else Edit(target, ok.fields()))
            }
        }
    }

    fun deleteForm() { forms.draft?.target?.let { submit(Delete(it)) } }

    private fun closeForm() { forms.close(); mode = Mode.Day }

    /** The form closes when the engine took it or asks a question; a failure keeps it open, with the notice. */
    private fun submit(command: Command) {
        val r = engine.handle(Input.Run(Input.id(), command))
        if (r.notice?.button is Button.Undo || r.focus != null) closeForm()
        show(r)
    }

    // ---------------------------------------------------------------- your data

    fun exportTo(uri: Uri) = if (platform.write(uri, engine.export())) local(Words.EXPORTED) else failed(Failure.STORAGE_FAILED)

    /** Replaces everything with the chosen file, as one change the notice can undo. */
    fun importFrom(uri: Uri) = platform.read(uri)?.let { run(Import(it)) } ?: failed(Failure.STORAGE_FAILED)

    // ---------------------------------------------------------------- the reply, into its zones

    private fun show(r: Reply) {
        (r.focus as? Focus.Day)?.let { day = it.date }
        mode = mode.after(r)
        // A change's Undo lasts as long as its message: when the fill has drained, the button goes. Saying or typing "undo"
        // still takes the last change back at any time.
        r.notice?.let { n ->
            // The capture screen shows no day, so it says the whole line; the app says what is not already in view.
            local(if (capture) n.full else n.text, n.button, spoken = r.spoken != null && engine.settings()[Setting.SPOKEN])
            if (n.button is Button.Undo && !learned) { learned = true; platform.setFlag(LEARNED) }
        }
        highlight = r.highlight ?: highlight
        if (r.focus is Focus.Asking && r.spoken != null) listenForAnswer()
    }

    /**
     * Asked something after speaking: once the question has been said, the mic listens again by itself for one short window.
     * Never after typing or a result, never with a screen reader on (it would hear it), never while away.
     */
    private fun listenForAnswer() {
        if (!platform.micAllowed || platform.screenReader || away) return
        val asked = mode as? Mode.Asking ?: return
        platform.whenQuiet {
            if (mode == asked && !away && !listening.active) {
                mode = Mode.Listening(asked)
                listening.follow(platform.readTime(ANSWER_MS, hasButton = false))
            }
        }
    }

    /** The notice has had its time, and its button goes with it. */
    fun noticeGone(count: Int) { if (count == noticeCount) notice = null }

    private fun local(text: String, button: Button? = null, spoken: Boolean = false) {
        notice = Notice(text, button); noticeCount++; noticeSpoken = spoken
    }

    /** Something the app itself could not do (a file, a gone item), said as the engine says a failure. */
    private fun failed(f: Failure) = local(Words.failure(f, ""))

    /** The last notice is also being said aloud: its time starts once the words have been spoken. */
    private var noticeSpoken = false

    /**
     * How long the message stays (DESIGN.md, timing): its own time (longer with a button and for a long line), plus the time to
     * say it when it is spoken, stretched to the phone's own accessibility setting for time to act.
     */
    fun messageMillis(n: Notice): Int {
        val speaking = if (noticeSpoken) n.full.split(' ').size * SPOKEN_WORD_MS else 0
        return platform.readTime(n.seconds * 1000 + speaking, n.button != null)
    }

    /** Dark, from the Theme setting; System follows the phone. */
    fun dark(system: Boolean): Boolean =
        when (read { engine.settings()[Setting.THEME] }) { Words.THEME_DARK -> true; Words.THEME_LIGHT -> false; else -> system }

    private companion object {
        const val LEARNED = "learned"
        const val FIRST_RUN_DONE = "firstRunDone"
        const val HINTED_FINISH = "hintedFinish"
        /** Roughly how long a spoken word takes. */
        const val SPOKEN_WORD_MS = 400
    }
}

/** How long the mic listens by itself for an answer before it stops quietly. */
private const val ANSWER_MS = 6_000
