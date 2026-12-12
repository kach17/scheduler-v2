package sched.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import sched.app.kit.SchedTheme
import sched.app.ui.Capture
import sched.app.ui.Shell
import sched.engine.Hint
import sched.engine.Words
import java.io.File
import java.time.LocalTime

/**
 * DESIGN.md, Principles 4: feel is checked as feel. Each motion the design specifies, drawn frame by frame through its change
 * with the animation clock held, as one strip in app/build/screenshots, so CI compares it with the last run like a still: a
 * clip, a bounce or a motion that does not happen shows. Informational, as the screenshots are.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class Motions(private val name: String) {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun strip() {
        val motion = MOTIONS.getValue(name)
        val s = Stage(capture = motion.capture)
        motion.setup(s)
        compose.mainClock.autoAdvance = false
        compose.setContent { SchedTheme(dark = false, dynamic = false) { if (motion.capture) Capture(s.screen) {} else Shell(s.screen) } }
        val frames = ArrayList<Bitmap>()
        // What opens with the screen itself (the capture screen) is drawn from its first frame; anything else settles first.
        if (!motion.capture) { compose.mainClock.advanceTimeBy(SETTLE_MS); compose.waitForIdle() }
        if (motion.slideOffMic) {
            // Until the first add the mic says how to use it; after, just what it is.
            val mic = compose.onNode(hasContentDescription(Hint.HOLD_TO_TALK.words) or hasContentDescription(Words.TALK))
            mic.performTouchInput { down(center) }
            frames += frame()
            repeat(STEPS) { mic.performTouchInput { moveBy(Offset(SLIDE_PX / STEPS, 0f)) }; compose.mainClock.advanceTimeBy(STEP_MS); frames += frame() }
            mic.performTouchInput { up() }
            for (t in listOf(STEP_MS, STEP_MS * 3, STEP_MS * 8)) { compose.mainClock.advanceTimeBy(t); frames += frame() }
        } else {
            compose.runOnUiThread { motion.change(s) }
            var at = 0L
            for (t in TIMES) { compose.mainClock.advanceTimeBy(t - at); at = t; frames += frame() }
        }
        val out = File("build/screenshots/motion-$name.png").apply { parentFile?.mkdirs() }
        out.outputStream().use { strip(frames).compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** One frame, a third of its size: Compose's own capture first, drawing the window by hand if this Robolectric cannot copy pixels. */
    private fun frame(): Bitmap {
        val full = try { compose.onRoot().captureToImage().asAndroidBitmap() } catch (e: Throwable) {
            val root = compose.activity.window.decorView
            Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { root.draw(Canvas(it)) }
        }
        return Bitmap.createScaledBitmap(full, full.width / SHRINK, full.height / SHRINK, true)
    }

    private fun strip(frames: List<Bitmap>): Bitmap {
        val w = frames.first().width
        val h = frames.maxOf { it.height }
        return Bitmap.createBitmap(w * frames.size, h, Bitmap.Config.ARGB_8888).also { b ->
            val c = Canvas(b)
            frames.forEachIndexed { i, f -> c.drawBitmap(f, (i * w).toFloat(), 0f, null) }
        }
    }

    /** One motion: how its stage is set, what changes, or a finger sliding off the mic; on the capture screen, its opening. */
    class Moving(val setup: (Stage) -> Unit = {}, val change: (Stage) -> Unit = {}, val capture: Boolean = false, val slideOffMic: Boolean = false)

    companion object {
        private const val SETTLE_MS = 1_500L
        /** When each frame is taken after the change: dense at first, where clipping and bounce show, then settling. */
        private val TIMES = listOf(0L, 40L, 80L, 120L, 180L, 260L, 400L, 700L)
        private const val STEPS = 5
        private const val STEP_MS = 32L
        private const val SLIDE_PX = 600f
        private const val SHRINK = 3

        /** The motions DESIGN.md and SCREENS.md specify. */
        internal val MOTIONS: Map<String, Moving> = linkedMapOf(
            "message-arrives" to Moving({ it.usualDay() }, { it.screen.send("swim tomorrow at 7am") }),
            "listening-starts" to Moving({ it.usualDay(); it.at(9, 10) }, { it.screen.micPressed() }),
            "mic-slides-off" to Moving({ it.usualDay(); it.at(9, 10) }, slideOffMic = true),
            "question-opens" to Moving({ it.usualDay() }, { it.screen.send("remind me to call dad") }),
            "todo-opens" to Moving({ it.usualDay(); it.at(9, 45) }, { it.screen.toggleToDo() }),
            "month-opens" to Moving({ it.usualDay() }, { it.screen.toggleMonth() }),
            "form-opens" to Moving({ it.usualDay() }, { it.screen.openNew(MONDAY, LocalTime.of(14, 0)) }),
            "typing-opens" to Moving({ it.usualDay() }, { it.screen.startTyping() }),
            "day-slides" to Moving({ it.usualDay() }, { it.screen.nextDay() }),
            "capture-opens" to Moving({ it.usualDay(); it.screen.micPressed() }, capture = true),
        )

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun params(): List<Array<Any>> = MOTIONS.keys.map { arrayOf<Any>(it) }
    }
}
