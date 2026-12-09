package sched.app.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import sched.app.Fixes
import sched.engine.Attention
import sched.engine.Button
import sched.engine.Command
import sched.engine.Complete
import sched.engine.Delete
import sched.engine.Edit
import sched.engine.Engine
import sched.engine.Failure
import sched.engine.Import
import sched.engine.Input
import sched.engine.Item
import sched.engine.Mode
import sched.engine.Moment
import sched.engine.New
import sched.engine.Notice
import sched.engine.Occurrence
import sched.engine.Reply
import sched.engine.Requirement
import sched.engine.RequirementStatus
import sched.engine.Settings
import sched.engine.Target
import sched.engine.Undo
import sched.engine.Words
import sched.engine.Zones
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

/**
 * What the screen shows, made from the engine's replies. It decides nothing about meaning: it sends input to the engine,
 * keeps the one [Mode] the app is in (UX rule 1), and the zone table says what each part of the screen shows for it.
 */
class Screen(private val activity: Activity, val engine: Engine) {
    private val prefs = activity.getSharedPreferences("screen", Context.MODE_PRIVATE)
    private val fixes = Fixes(activity)
    val listening = Listening(activity) { input -> leaveListening(); show(engine.handle(input)) }
    val forms = FormHolder()

    var mode by mutableStateOf<Mode>(if (prefs.getBoolean(FIRST_RUN_DONE, false)) Mode.Day else Mode.FirstRun); private set
    var day by mutableStateOf(LocalDate.now()); private set
    var notice by mutableStateOf<Notice?>(null); private set
    /** Bumped for each new notice, so the same words twice still restart its timer. */
    var noticeCount by mutableIntStateOf(0); private set
    /** The last change stays undoable, from a small row, until the next change (decision 1). */
    var lastUndo by mutableStateOf<Button.Undo?>(null); private set
    var highlight by mutableStateOf<Long?>(null); private set
    /** The hold label stays in the dock until the first successful add (decision 12). */
    var learned by mutableStateOf(prefs.getBoolean(LEARNED, false)); private set
    /** The height the bottom stack takes, measured, so the timeline and settings keep their last lines clear of it. */
    var stackHeight by mutableStateOf(0.dp); private set
    /** Bumped whenever the engine's state changes; the reads below depend on it, so what uses them redraws by itself. */
    private var version by mutableIntStateOf(0)

    val zones: Zones get() = Zones.of(mode, day != LocalDate.now())

    fun changed() { version++ }
    fun measuredStack(height: Dp) { stackHeight = height }

    // ---------------------------------------------------------------- reads that redraw by themselves

    fun day(date: LocalDate): List<Occurrence> { version; return engine.day(date) }
    fun anytime(): List<Item> { version; return engine.anytime() }
    fun month(ym: YearMonth): Map<LocalDate, Int> { version; return engine.month(ym) }
    fun attention(): Attention { version; return engine.attention() }
    fun settings(): Settings { version; return engine.settings() }
    fun requirements(): List<RequirementStatus> { version; return engine.requirements() }
    fun label(d: LocalDate): String { version; return engine.label(d) }

    // ---------------------------------------------------------------- input

    fun send(text: String) { if (text.isNotBlank()) show(engine.handle(Input.Text(Input.id(), text.trim()))) }
    fun pick(index: Int) = show(engine.handle(Input.Pick(Input.id(), index)))
    fun run(command: Command) = show(engine.handle(Input.Run(Input.id(), command)))

    fun press(button: Button) {
        when (button) {
            is Button.Undo -> run(Undo(button.token))
            Button.TypeIt -> startTyping()
            is Button.SetUp -> fix(button.requirement)
            Button.Restore -> forms.restore()?.let { mode = Mode.Editing }
        }
    }

    fun fix(r: Requirement) = fixes.apply(r)

    fun startTyping() {
        listening.cancel()
        mode = Mode.Typing((mode as? Mode.Asking)?.question ?: (mode as? Mode.Listening)?.let { (it.over as? Mode.Asking)?.question })
    }

    /** Back to the day from a sheet or layer; first run is remembered as done. */
    fun close() {
        if (mode == Mode.FirstRun) prefs.edit().putBoolean(FIRST_RUN_DONE, true).apply()
        if (mode == Mode.Editing) forms.close()
        listening.cancel()
        // Closing the keyboard while it answers a question goes back to the question, which is still waiting.
        mode = (mode as? Mode.Typing)?.question?.let { Mode.Asking(it) } ?: Mode.Day
    }

    // ---------------------------------------------------------------- voice

    /** Pressed: listen now. The microphone is asked for here, at the press, with the reason shown first. */
    fun micPressed() {
        if (activity.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            show(engine.handle(Input.Fault(Input.id(), Failure.PERMISSION_MISSING, Requirement.MICROPHONE)))
            return
        }
        if (mode !is Mode.Listening) mode = Mode.Listening(if (mode is Mode.Asking) mode else Mode.Day)
        listening.press()
    }

    fun micCancelled() { listening.cancel(); leaveListening() }

    /** From the widget's mic: listen as a tap does, so it stops by itself at the end of the sentence. */
    fun listenNow() = micPressed()

    fun pause() { listening.cancel(); leaveListening() }

    private fun leaveListening() { (mode as? Mode.Listening)?.let { mode = it.over } }

    // ---------------------------------------------------------------- where the person is

    fun today() { day = LocalDate.now(); highlight = null }
    /** The pager settled on a day. The one navigate rule: the day in view is this value (decision 10). */
    fun showDay(d: LocalDate) { if (d != day) day = d }
    fun clearHighlight() { highlight = null }
    fun openMonth() { mode = Mode.Month }
    fun openSettings() { mode = Mode.Settings }
    fun chooseDay(d: LocalDate) { day = d; mode = Mode.Day }
    fun monthToday() { today(); mode = Mode.Day }

    // ---------------------------------------------------------------- the form

    fun openNew(date: LocalDate, time: LocalTime?) = openForm(FormDraft.new(date, time))
    fun openItem(o: Occurrence) = openForm(FormDraft.of(o))

    /** From a notification: the item's day with its form open; if it is gone, the day and a notice. */
    fun openItem(id: Long, at: Moment?) {
        val o = engine.occurrence(id, at) ?: return local(Words.failure(Failure.GONE, ""))
        o.start?.date?.let { day = it }
        openItem(o)
    }

    private fun openForm(d: FormDraft) { listening.cancel(); forms.open(d); mode = Mode.Editing }

    /** Dragged down, Back or closed: if anything changed, say so and offer it back. */
    fun dismissForm() {
        mode = Mode.Day
        if (forms.dismiss()) local(Words.DISCARDED, Button.Restore)
    }

    fun saveForm() {
        val f = forms.validated() ?: return
        submit(if (f.id == null) New(f.fields()) else Edit(Target.Id(f.id, f.at), f.fields()))
    }

    fun doneForm() { forms.draft?.let { f -> f.id?.let { submit(Complete(Target.Id(it, f.at))) } } }
    fun deleteForm() { forms.draft?.let { f -> f.id?.let { submit(Delete(Target.Id(it, f.at))) } } }

    /** The form closes when the engine took it or asks a question; a failure keeps it open, with the notice. */
    private fun submit(command: Command) {
        val r = engine.handle(Input.Run(Input.id(), command))
        if (r.notice?.button is Button.Undo || r.focus != null) { forms.close(); mode = Mode.Day }
        show(r)
    }

    // ---------------------------------------------------------------- your data

    /** Writes everything to the file the person chose. */
    fun exportTo(uri: Uri) {
        val ok = try { activity.contentResolver.openOutputStream(uri)?.use { it.write(engine.export().toByteArray()) } != null } catch (e: Exception) { false }
        local(if (ok) Words.EXPORTED else Words.failure(Failure.STORAGE_FAILED, ""))
    }

    /** Replaces everything with the chosen file, as one change the notice can undo. */
    fun importFrom(uri: Uri) {
        val text = try { activity.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } } catch (e: Exception) { null }
        if (text == null) local(Words.failure(Failure.STORAGE_FAILED, "")) else run(Import(text))
    }

    // ---------------------------------------------------------------- the reply, into its zones

    private fun show(r: Reply) {
        (r.focus as? sched.engine.Focus.Day)?.let { day = it.date }
        mode = mode.after(r)
        r.notice?.let { n ->
            local(n.text, n.button)
            when (val b = n.button) {
                is Button.Undo -> {
                    lastUndo = b
                    if (!learned) { learned = true; prefs.edit().putBoolean(LEARNED, true).apply() }
                }
                else -> if (n.text == Words.UNDONE) lastUndo = null
            }
        }
        highlight = r.highlight ?: highlight
    }

    /** The notice has had its time. Its Undo, if any, stays as the small row. */
    fun noticeGone(count: Int) { if (count == noticeCount) notice = null }

    private fun local(text: String, button: Button? = null) { notice = Notice(text, button); noticeCount++ }

    private companion object {
        const val LEARNED = "learned"
        const val FIRST_RUN_DONE = "firstRunDone"
    }
}
