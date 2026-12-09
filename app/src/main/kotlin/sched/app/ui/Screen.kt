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
import sched.app.Fixes
import sched.engine.Button
import sched.engine.Command
import sched.engine.Complete
import sched.engine.Delete
import sched.engine.Edit
import sched.engine.Engine
import sched.engine.Failure
import sched.engine.Focus
import sched.engine.Import
import sched.engine.Input
import sched.engine.Moment
import sched.engine.New
import sched.engine.Notice
import sched.engine.Occurrence
import sched.engine.Reply
import sched.engine.Requirement
import sched.engine.Target
import sched.engine.Undo
import sched.engine.Words
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

/** Which full-screen layer covers the title and timeline. */
enum class Layer { NONE, MONTH, SETTINGS, FIRST_RUN }

/**
 * What the screen shows, made from the engine's replies. It decides nothing about meaning: it sends input to the engine and
 * puts each part of the reply in its zone. One focus at a time (UX rule 1): listening, asking, reading, typing or the day.
 */
class Screen(private val activity: Activity, val engine: Engine) {
    private val prefs = activity.getSharedPreferences("screen", Context.MODE_PRIVATE)
    private val fixes = Fixes(activity)
    val listening = Listening(activity) { show(engine.handle(it)) }
    val forms = FormHolder()

    var day by mutableStateOf(LocalDate.now()); private set
    var notice by mutableStateOf<Notice?>(null); private set
    /** Bumped for each new notice, so the same words twice still restart its timer. */
    var noticeCount by mutableIntStateOf(0); private set
    /** The last change stays undoable, from a small row, until the next change (decision 1). */
    var lastUndo by mutableStateOf<Button.Undo?>(null); private set
    var asking by mutableStateOf<Focus.Asking?>(null); private set
    var reading by mutableStateOf<Focus.Reading?>(null); private set
    var typing by mutableStateOf(false); private set
    var highlight by mutableStateOf<Long?>(null); private set
    /** Bumped whenever the engine's state changes, so what is drawn reads it again. */
    var version by mutableIntStateOf(0); private set
    /** The hold label stays in the dock until the first successful add (decision 12). */
    var learned by mutableStateOf(prefs.getBoolean(LEARNED, false)); private set
    var layer by mutableStateOf(if (prefs.getBoolean(FIRST_RUN_DONE, false)) Layer.NONE else Layer.FIRST_RUN); private set

    val awayFromToday get() = day != LocalDate.now()

    fun changed() { version++ }

    // ---------------------------------------------------------------- input

    fun send(text: String) { if (text.isNotBlank()) show(engine.handle(Input.Text(id(), text.trim()))) }
    fun pick(index: Int) = show(engine.handle(Input.Pick(id(), index)))
    fun run(command: Command) = show(engine.handle(Input.Run(id(), command)))

    fun press(button: Button) {
        when (button) {
            is Button.Undo -> run(Undo(button.token))
            Button.TypeIt -> startTyping()
            is Button.SetUp -> fix(Requirement.valueOf(button.what))
            Button.Restore -> forms.restore()?.let { stopInput() }
        }
    }

    fun fix(r: Requirement) = fixes.apply(r)

    fun startTyping() { listening.cancel(); typing = true }
    fun stopTyping() { typing = false }
    fun closeReading() { reading = null }

    /** Pressed: listen now. The microphone is asked for here, at the press, with the reason shown first. */
    fun micPressed() {
        if (activity.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            show(engine.handle(Input.Fault(id(), Failure.PERMISSION_MISSING, Requirement.MICROPHONE)))
            return
        }
        typing = false
        listening.press()
    }

    fun pause() = listening.cancel()

    // ---------------------------------------------------------------- where the person is

    fun today() { day = LocalDate.now(); highlight = null }
    /** The pager settled on a day. The one navigate rule: the day in view is this value (decision 10). */
    fun showDay(d: LocalDate) { if (d != day) day = d }
    fun clearHighlight() { highlight = null }

    fun open(l: Layer) { layer = l }
    fun close() {
        if (layer == Layer.FIRST_RUN) prefs.edit().putBoolean(FIRST_RUN_DONE, true).apply()
        layer = Layer.NONE
    }
    fun chooseDay(d: LocalDate) { day = d; close() }
    fun monthToday() { today(); close() }

    // ---------------------------------------------------------------- the form

    fun openNew(date: LocalDate, time: LocalTime?) { stopInput(); forms.open(FormDraft.new(date, time)) }
    fun openItem(o: Occurrence) { stopInput(); forms.open(FormDraft.of(o)) }

    /** From a notification: the item's day with its form open; if it is gone, the day and a notice. */
    fun openItem(id: Long, at: Moment?) {
        val o = engine.occurrence(id, at) ?: return local(Words.failure(Failure.GONE, ""))
        o.start?.date?.let { day = it }
        openItem(o)
    }

    /** Swiped down or Back: if anything changed, say so and offer it back. */
    fun dismissForm() { if (forms.dismiss()) local(Words.DISCARDED, Button.Restore) }

    fun saveForm() {
        val f = forms.validated() ?: return
        submit(if (f.id == null) New(f.fields()) else Edit(Target.Id(f.id, f.at), f.fields()))
    }

    fun doneForm() { forms.draft?.id?.let { submit(Complete(Target.Id(it, forms.draft?.at))) } }
    fun deleteForm() { forms.draft?.id?.let { submit(Delete(Target.Id(it, forms.draft?.at))) } }

    /** The form closes when the engine took it or asks a question; a failure keeps it open, with the notice. */
    private fun submit(command: Command) {
        val r = engine.handle(Input.Run(id(), command))
        if (r.notice?.button is Button.Undo || r.focus != null) forms.close()
        show(r)
    }

    private fun stopInput() { listening.cancel(); typing = false }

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
        when (val f = r.focus) {
            is Focus.Day -> { day = f.date; asking = null; reading = null }
            is Focus.Asking -> { asking = f; reading = null }
            is Focus.Reading -> { reading = f; asking = null }
            null -> asking = null
        }
        // Answering a question by keyboard keeps the keyboard open; anything else gives the dock back.
        typing = typing && r.focus is Focus.Asking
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

    private fun id() = UUID.randomUUID().toString()

    private companion object {
        const val LEARNED = "learned"
        const val FIRST_RUN_DONE = "firstRunDone"
    }
}
