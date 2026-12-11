package sched.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import sched.engine.Words
import sched.engine.Input
import sched.engine.Failure
import sched.app.kit.AnswerWindow

/**
 * One voice session at a time. Hold and tap both work (decision 3): a press starts listening; releasing after a hold sends;
 * a tap keeps listening until silence or the next press; sliding away cancels and nothing is said.
 * What was heard goes to `onInput` as one [Input], the same as typed text. After a spoken question it can also listen by
 * itself for one short [window] ([follow]); silence then ends it quietly (`onQuiet`), with no "didn't catch that".
 */
class Listening(
    platform: Platform, private val onQuiet: () -> Unit, private val favour: () -> List<String> = { emptyList() },
    /** Whether the person already knows sliding off cancels: then it is never taught again. */
    private val knowsCancel: () -> Boolean = { false },
    private val onInput: (Input) -> Unit,
) {
    private val voice = platform.voice(
        { words -> if (active) { heard = words; if (words.isNotEmpty()) window = null } },
        { l -> if (active) level = l },
        { input ->
            // Late is dropped (DESIGN.md, Principles): cancelled, nothing that comes after is reported.
            if (heard == null) return@voice
            val silent = window != null && input is Input.Fault && input.failure == Failure.NOTHING_HEARD
            heard = null; busy = false; level = 0f; window = null
            if (silent) onQuiet() else onInput(input)
        },
    )
    /** Listening by itself for an answer: the time left to start it. Gone once words are heard. */
    var window by mutableStateOf<AnswerWindow?>(null); private set
    private var windows = 0

    /** Null when not listening; otherwise the words heard so far. */
    var heard by mutableStateOf<String?>(null); private set
    val active get() = heard != null
    /** How loud the voice is, 0 to 1, while listening. */
    var level by mutableFloatStateOf(0f); private set
    /** The finger is on the mic, and whether it has slid off far enough that letting go cancels. */
    var held by mutableStateOf(false); private set
    var away by mutableStateOf(false); private set
    /** Held a moment with nothing said: the one time someone might want out, so the line says how. */
    private var hesitating by mutableStateOf(false)
    fun finger(held: Boolean, away: Boolean) { this.held = held; this.away = away; if (!held) hesitating = false }
    fun hesitated() { if (held && heard.isNullOrEmpty()) hesitating = true }

    /**
     * What the dock shows while it listens: past the point, that letting go cancels; held a moment in silence, how to cancel,
     * until the person has done it once (guidance fades); then the words heard so far. The listening mic says it is listening.
     * Nothing when it is not listening.
     */
    val line: String? get() = when {
        heard == null -> null
        away -> Words.LET_GO_TO_CANCEL
        held && hesitating && heard.isNullOrEmpty() && !knowsCancel() -> Words.SLIDE_OFF_TO_CANCEL
        else -> heard
    }
    /** Let go, and the words are being turned into text: the mic shows it is busy. */
    var busy by mutableStateOf(false); private set
    /** A press while already listening means "stop" when it is let go. */
    private var pressedAgain = false

    fun press() {
        if (active) { pressedAgain = true; return }
        window = null
        heard = ""
        pressedAgain = false
        voice.start(favour())
    }

    /** Listens as a tap does, for an answer, without a press; nothing said within [millis] ends it quietly. */
    fun follow(millis: Int) {
        if (active) return
        press()
        window = AnswerWindow(millis, ++windows)
    }

    /** The window's time is up: if nothing has been said, listening stops and nothing is sent. */
    fun windowEnded(w: AnswerWindow) {
        if (window != w) return
        window = null
        if (heard.isNullOrEmpty()) { cancel(); onQuiet() }
    }

    fun holdEnded() { if (active) { busy = true; voice.stop() } }
    fun tapped() { if (active && pressedAgain) { busy = true; voice.stop() } }
    fun cancel() { voice.cancel(); heard = null; busy = false; level = 0f; window = null }
}
