package sched.app

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import sched.app.kit.SchedTheme
import sched.app.ui.Capture
import sched.app.ui.Shell

/**
 * BLUEPRINT: accessibility, on the real screens: everything that can be tapped says what it is, and is at least 48 dp to the
 * finger. The states are SCREENS.md's, set up as the screenshots set them up.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class Accessibility(private val state: String) {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun labelledAndLargeEnough() {
        val capture = state.startsWith("capture")
        val s = Stage(capture = capture)
        Screenshots.STATES.getValue(state)(s)
        compose.mainClock.autoAdvance = false
        compose.setContent { SchedTheme(dark = false, dynamic = false) { if (capture) Capture(s.screen) {} else Shell(s.screen) } }
        compose.mainClock.advanceTimeBy(SETTLE_MS)
        compose.waitForIdle()
        val least = TOUCH_DP * compose.activity.resources.displayMetrics.density - 1f
        val bad = compose.onAllNodes(hasClickAction()).fetchSemanticsNodes().mapNotNull { n ->
            val said = n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() +
                n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
            val box = n.touchBoundsInRoot
            // Its own size, not what shows of it: a row half scrolled out of a list is still its full size to the finger.
            val w = maxOf(box.width, n.size.width.toFloat())
            val h = maxOf(box.height, n.size.height.toFloat())
            when {
                // Off the screen (a block further down the day, a neighbouring page): nothing a finger can reach now.
                box.width <= 0f || box.height <= 0f -> null
                said.isEmpty() -> "unlabelled at $box"
                w < least || h < least -> "smaller than $TOUCH_DP dp: ${said.first()} ($box)"
                else -> null
            }
        }
        check(bad.isEmpty()) { "$state:\n" + bad.joinToString("\n") }
    }

    companion object {
        private const val TOUCH_DP = 48f
        private const val SETTLE_MS = 1_500L

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun states(): List<Array<Any>> =
            listOf("day-during", "todo", "question-answers", "answer", "form-existing", "month", "settings", "capture-result").map { arrayOf(it) }
    }
}
