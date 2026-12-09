package sched.app.ui

import android.app.Activity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import sched.app.Voice
import sched.engine.Input

/**
 * One voice session at a time. Hold and tap both work (decision 3): a press starts listening; releasing after a hold sends;
 * a tap keeps listening until silence or the next press; sliding away cancels and nothing is said.
 * What was heard goes to `onInput` as one [Input], the same as typed text.
 */
class Listening(activity: Activity, private val onInput: (Input) -> Unit) : Voice.Listener {
    private val voice = Voice(activity, this)

    /** Null when not listening; otherwise the words heard so far. */
    var heard by mutableStateOf<String?>(null); private set
    val active get() = heard != null
    /** A press while already listening means "stop" when it is let go. */
    private var pressedAgain = false

    fun press() {
        if (active) { pressedAgain = true; return }
        heard = ""
        pressedAgain = false
        voice.start()
    }

    fun holdEnded() { if (active) voice.stop() }
    fun tapped() { if (active && pressedAgain) voice.stop() }
    fun cancel() { voice.cancel(); heard = null }

    override fun hearing(words: String) { if (active) heard = words }
    override fun heard(input: Input) { heard = null; onInput(input) }
}
