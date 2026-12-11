package sched.app

import android.net.Uri
import sched.app.ui.Platform
import sched.app.ui.Screen
import sched.app.ui.VoiceControl
import sched.engine.Device
import sched.engine.Engine
import sched.engine.Input
import sched.engine.Source
import sched.engine.MemoryTables
import sched.engine.Requirement
import sched.engine.TableStore
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** The Monday every shot is drawn on. */
val MONDAY: LocalDate = LocalDate.of(2026, 12, 7)

/** One engine with a fixed clock, a phone stand-in, and the screen on top: a test sets the scene through them. */
class Stage(unmet: Set<Requirement> = emptySet(), capture: Boolean = false) {
    var now: LocalDateTime = MONDAY.atTime(8, 0)
    val missing = unmet.toMutableSet()
    val platform = FakePlatform()
    val engine = Engine(TableStore(MemoryTables()), { now }, object : Device {
        override fun has(r: Requirement) = r !in missing
    })
    /** The screen, following the engine as it does in front: every change and new minute reaches it. */
    val screen by lazy { Screen(engine, platform, capture).also { it.watch() } }
    private var seq = 0

    fun add(vararg sentences: String) = sentences.forEach { engine.handle(Input.Text("seed${seq++}", it)) }
    /** A usual day: a call at nine, the dentist at eleven, the gym in the evening, two tasks without a time. */
    fun usualDay() = add("call mom at 9am", "dentist appointment at 11am", "gym at 6pm", "buy milk", "pay rent")
    /** The clock moves, and the engine is told, as the app's ticker tells it each minute. */
    fun at(h: Int, m: Int) { now = MONDAY.atTime(LocalTime.of(h, m)); engine.handle(Input.Tick("at$h:$m")) }
}

class FakePlatform : Platform {
    private val flags = mutableSetOf("firstRunDone", "hintedFinish")
    var hearing = "Dentist on Thursday at 3"
    /** Words the next sessions hear, in order, before [hearing]; and what a session sends when it is stopped, said aloud. */
    val next = ArrayDeque<String>()
    var sends: String? = null
    override fun flag(name: String) = name in flags
    override fun setFlag(name: String) { flags += name }
    fun clear(name: String) { flags -= name }
    override val micAllowed = true
    override fun fix(r: Requirement) {}
    override fun voice(hearing: (String) -> Unit, level: (Float) -> Unit, heard: (Input) -> Unit) = object : VoiceControl {
        override fun start(favour: List<String>) { hearing(next.removeFirstOrNull() ?: this@FakePlatform.hearing); level(0.7f) }
        override fun stop() { sends?.let { sends = null; heard(Input.Text("voice${it.hashCode()}", it, Source.VOICE)) } }
        override fun cancel() {}
    }
    override fun whenQuiet(then: () -> Unit) = then()
    override fun hush() {}
    override val screenReader = false
    override fun readTime(millis: Int, hasButton: Boolean) = millis
    override fun write(uri: Uri, text: String) = true
    override fun read(uri: Uri): String? = null
}
