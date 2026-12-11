package sched.app.ui

import android.net.Uri
import sched.engine.Input
import sched.engine.Requirement

/** Speech, started and stopped by the listening state. */
interface VoiceControl {
    fun start()
    fun stop()
    fun cancel()
}

/**
 * What the screen needs from the phone, behind one interface, so the screenshot tests can run the real screen with a stand-in:
 * small remembered flags, permissions and their fixes, speech, and the files the person picks.
 */
interface Platform {
    fun flag(name: String): Boolean
    fun setFlag(name: String)
    val micAllowed: Boolean
    fun fix(r: Requirement)
    /** Speech: `hearing` gets the words so far, `level` how loud the voice is (0 to 1), `heard` the one input at the end. */
    fun voice(hearing: (String) -> Unit, level: (Float) -> Unit, heard: (Input) -> Unit): VoiceControl
    /** Runs [then] once the app has finished saying something aloud; at once when it is saying nothing. */
    fun whenQuiet(then: () -> Unit)
    /** A screen reader is on: it reads the screen aloud, so the mic never opens by itself to hear it. */
    val screenReader: Boolean
    /** How long something that disappears by itself should stay: `millis`, stretched to the phone's own accessibility setting. */
    fun readTime(millis: Int, hasButton: Boolean): Int
    fun write(uri: Uri, text: String): Boolean
    fun read(uri: Uri): String?
}
