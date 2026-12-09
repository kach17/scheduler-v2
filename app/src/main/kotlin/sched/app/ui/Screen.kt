package sched.app.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import sched.app.Voice
import sched.engine.Button
import sched.engine.Engine
import sched.engine.Failure
import sched.engine.Focus
import sched.engine.Input
import sched.engine.Notice
import sched.engine.Reply
import sched.engine.Requirement
import sched.engine.Undo
import sched.engine.Words
import java.time.LocalDate
import java.util.UUID

/**
 * What the screen shows, made from the engine's replies. It decides nothing about meaning: it sends input to the engine and
 * puts each part of the reply in its zone. One focus at a time (UX rule 1): listening, asking, reading, typing or the day.
 */
class Screen(private val activity: Activity, val engine: Engine) : Voice.Listener {
    private val prefs = activity.getSharedPreferences("screen", Context.MODE_PRIVATE)
    private val voice = Voice(activity, this)

    var day by mutableStateOf(LocalDate.now()); private set
    var notice by mutableStateOf<Notice?>(null); private set
    /** Bumped for each new notice, so the same words twice still restart its timer. */
    var noticeCount by mutableIntStateOf(0); private set
    /** The last change stays undoable, from a small row, until the next change (decision 1). */
    var lastUndo by mutableStateOf<Button.Undo?>(null); private set
    var asking by mutableStateOf<Focus.Asking?>(null); private set
    var reading by mutableStateOf<Focus.Reading?>(null); private set
    /** Null when not listening; otherwise the words heard so far. */
    var heard by mutableStateOf<String?>(null); private set
    var typing by mutableStateOf(false); private set
    var highlight by mutableStateOf<Long?>(null); private set
    /** Bumped whenever the engine's state changes, so lists read it again. */
    var version by mutableIntStateOf(0); private set
    /** The hold label stays in the dock until the first successful add (decision 12). */
    var learned by mutableStateOf(prefs.getBoolean(LEARNED, false)); private set

    val listening get() = heard != null
    val awayFromToday get() = day != LocalDate.now()

    fun changed() { version++ }

    // ---------------------------------------------------------------- input

    fun send(text: String) {
        if (text.isBlank()) return
        show(engine.handle(Input.Text(id(), text.trim())))
    }

    fun pick(index: Int) = show(engine.handle(Input.Pick(id(), index)))

    fun press(button: Button) = when (button) {
        is Button.Undo -> show(engine.handle(Input.Run(id(), Undo(button.token))))
        Button.TypeIt -> startTyping()
        is Button.SetUp -> fix(Requirement.valueOf(button.what))
        Button.Restore -> {}
    }

    fun startTyping() { stopListening(); typing = true }
    fun stopTyping() { typing = false }
    fun closeReading() { reading = null }
    fun today() { day = LocalDate.now(); highlight = null }

    // ---------------------------------------------------------------- voice

    /** Pressed: listen now. Asking for the microphone happens here, at the press, with the reason shown first. */
    fun micPressed() {
        if (activity.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            show(engine.handle(Input.Fault(id(), Failure.PERMISSION_MISSING, Requirement.MICROPHONE)))
            return
        }
        if (listening) { secondPress = true; return }
        typing = false
        heard = ""
        secondPress = false
        voice.start()
    }

    /** The press that began this session, or a later one that means "stop". */
    private var secondPress = false

    /** Released after a hold: send what was heard. */
    fun micReleased() { if (listening) voice.stop() }

    /** A tap: a tap while listening stops and sends; a tap to start keeps listening until silence or the next tap. */
    fun micTapped() { if (listening && secondPress) voice.stop() }

    /** Slid away: cancel, nothing is said. */
    fun micCancelled() = stopListening()

    private fun stopListening() { voice.cancel(); heard = null }

    override fun hearing(words: String) { if (listening) heard = words }

    override fun heard(input: Input) {
        heard = null
        show(engine.handle(input))
    }

    fun pause() = stopListening()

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
            notice = n
            noticeCount++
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

    /** Each requirement's one fix. */
    private fun fix(r: Requirement) {
        when (r) {
            Requirement.MICROPHONE -> ask(Manifest.permission.RECORD_AUDIO)
            Requirement.NOTIFICATIONS -> ask(Manifest.permission.POST_NOTIFICATIONS)
            Requirement.EXACT_ALARMS -> activity.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${activity.packageName}")))
            Requirement.SPEECH_PACK -> activity.startActivity(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS))
        }
    }

    /** Asks once; after a refusal Android stops asking, so the app's settings page opens instead. */
    private fun ask(permission: String) {
        if (activity.shouldShowRequestPermissionRationale(permission) || !prefs.getBoolean("asked:$permission", false)) {
            prefs.edit().putBoolean("asked:$permission", true).apply()
            activity.requestPermissions(arrayOf(permission), 1)
        } else {
            activity.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${activity.packageName}")))
        }
    }

    private fun id() = UUID.randomUUID().toString()

    private companion object { const val LEARNED = "learned" }
}
