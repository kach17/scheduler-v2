package sched.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import sched.app.kit.SchedTheme
import sched.app.ui.Capture
import sched.app.ui.Shell
import sched.engine.Requirement
import java.io.File
import java.time.LocalTime

/**
 * SCREENS.md's states, drawn by the real screen on the real engine, saved as PNGs to app/build/screenshots (CI uploads them).
 * By default the few that matter now (DESIGN.md, Proof): each state in light at normal size, one dark and one largest-font
 * shot of the busiest day. `-Pshots=all` draws every state in light, dark and the largest font, for milestones.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class Screenshots(private val state: String, private val look: String) {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun shot() {
        val capture = state.startsWith("capture")
        val s = Stage(capture = capture)
        STATES.getValue(state)(s)
        val dark = look == "dark"
        val scale = if (look == "large") LARGEST_FONT else 1f
        compose.mainClock.autoAdvance = false
        compose.setContent {
            val d = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(d.density, scale)) {
                SchedTheme(dark = dark, dynamic = false) { if (capture) Capture(s.screen) {} else Shell(s.screen) }
            }
        }
        compose.mainClock.advanceTimeBy(SETTLE_MS)
        compose.waitForIdle()
        // Compose's own capture first; drawing the window by hand if this Robolectric cannot copy pixels.
        val bitmap = try { compose.onRoot().captureToImage().asAndroidBitmap() } catch (e: Throwable) {
            val root = compose.activity.window.decorView
            Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { root.draw(Canvas(it)) }
        }
        val out = File("build/screenshots/$state-$look.png").apply { parentFile?.mkdirs() }
        out.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    companion object {
        private const val LARGEST_FONT = 2f
        private const val SETTLE_MS = 1_500L

        /** The states of SCREENS.md, each set up from a fresh stage. */
        internal val STATES: Map<String, (Stage) -> Unit> = linkedMapOf(
            "day-before" to { s -> s.usualDay(); s.at(8, 20) },
            "day-during" to { s -> s.usualDay(); s.at(9, 10) },
            "day-free" to { s -> s.usualDay(); s.at(9, 45) },
            "day-empty" to { s -> s.platform.clear("learned") },
            "day-away" to { s -> s.usualDay(); s.screen.chooseDay(MONDAY.plusDays(1)) },
            "night" to { s -> s.usualDay(); s.add("swim tomorrow at 7am"); s.at(23, 30) },
            "todo" to { s -> s.usualDay(); s.at(9, 45); s.screen.openToDo() },
            "listening" to { s -> s.usualDay(); s.at(9, 10); s.screen.micPressed() },
            "mic-busy" to { s -> s.usualDay(); s.at(9, 10); s.screen.micPressed(); s.screen.listening.holdEnded() },
            "message" to { s -> s.usualDay(); s.screen.send("swim tomorrow at 7am") },
            "hint" to { s -> s.usualDay(); s.at(9, 10); s.platform.clear("hintedFinish") },
            "question" to { s -> s.usualDay(); s.screen.send("remind me to call dad") },
            "question-answers" to { s -> s.add("gym every day at 6pm"); s.screen.send("cancel gym") },
            // Asked by voice: the mic listens again by itself, its ring draining, the question still showing.
            "question-listening" to { s ->
                s.usualDay(); s.platform.next += listOf("remind me to call dad", ""); s.platform.sends = "remind me to call dad"
                s.screen.micPressed(); s.screen.listening.holdEnded()
            },
            "answer" to { s -> s.usualDay(); s.add("swim tomorrow at 7am", "lunch with Sam tomorrow at 1pm"); s.screen.send("what's on tomorrow") },
            "form-new" to { s -> s.usualDay(); s.screen.openNew(MONDAY, LocalTime.of(14, 0)) },
            "form-existing" to { s -> s.usualDay(); s.screen.openItem(s.screen.dayModel(MONDAY).blocks.first { it.title.startsWith("Dentist") }.occurrence) },
            "form-changed" to { s ->
                s.usualDay(); s.screen.openItem(s.screen.dayModel(MONDAY).blocks.first { it.title.startsWith("Dentist") }.occurrence)
                s.screen.forms.edit { it.copy(title = "Dentist, bring the card") }
            },
            "form-more" to { s ->
                s.usualDay(); s.screen.openItem(s.screen.dayModel(MONDAY).blocks.first { it.title.startsWith("Dentist") }.occurrence)
                s.screen.forms.toggleMore()
            },
            "typing" to { s -> s.usualDay(); s.screen.startTyping() },
            "month" to { s -> s.usualDay(); s.screen.toggleMonth() },
            "settings" to { s -> s.screen.openSettings() },
            "settings-setup" to { s -> s.missing += Requirement.NOTIFICATIONS; s.screen.openSettings() },
            "capture" to { s -> s.usualDay(); s.screen.micPressed() },
            "capture-todo" to { s -> s.usualDay(); s.at(9, 45); s.screen.openToDo() },
            "capture-result" to { s -> s.usualDay(); s.screen.micPressed(); s.screen.micCancelled(); s.screen.send("dentist on thursday at 3pm") },
            "first-run" to { s -> s.missing += Requirement.MICROPHONE; s.platform.clear("firstRunDone") },
        )

        /** The few drawn by default; the rest of [STATES] only with `-Pshots=all`. */
        private val NOW = listOf(
            "day-before", "day-during", "day-away", "todo", "month", "listening", "mic-busy", "message", "hint",
            "question", "question-listening", "answer", "typing", "form-new", "form-changed", "settings", "first-run", "capture", "capture-result", "capture-todo",
        )

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}-{1}")
        fun params(): List<Array<Any>> =
            if (System.getProperty("shots") == "all") STATES.keys.flatMap { st -> listOf("light", "dark", "large").map { arrayOf<Any>(st, it) } }
            else NOW.map { arrayOf<Any>(it, "light") } + listOf(arrayOf<Any>("day-during", "dark"), arrayOf<Any>("day-during", "large"))
    }
}
