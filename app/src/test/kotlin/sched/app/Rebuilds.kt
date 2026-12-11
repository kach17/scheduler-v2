package sched.app

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import sched.app.kit.LocalRebuilds
import sched.app.kit.SchedTheme
import sched.app.ui.Shell
import java.io.File

/**
 * BLUEPRINT: performance. A change redraws only what it changed: the real screen on the real engine, with every day page and
 * every block counting its rebuilds, through a new minute, a message, turning to the next day and moving one item. The counts
 * are written beside the screenshots (rebuilds.txt) so each run shows them; the budgets below are what the design promises.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class Rebuilds {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val counts = HashMap<String, Int>()
    private val report = StringBuilder()

    @Test
    fun onlyWhatChanged() {
        val s = Stage().apply { usualDay(); at(8, 20) }
        compose.mainClock.autoAdvance = false
        compose.setContent { CompositionLocalProvider(LocalRebuilds provides counts) { SchedTheme(dark = false, dynamic = false) { Shell(s.screen) } } }
        settle()

        val minute = during("a new minute") { s.at(8, 21) }
        val message = during("a message") { s.screen.send("what is the capital of france") }
        val nextDay = during("turning to the next day") { s.screen.nextDay() }
        val back = during("back to today") { s.screen.backToToday() }
        val moved = during("moving one item") { s.screen.send("move the dentist to 4pm") }

        File("build/screenshots/rebuilds.txt").apply { parentFile?.mkdirs() }.writeText(report.toString())

        val bad = buildList {
            if ((minute["day"] ?: 0) > 1) add("a new minute redrew ${minute["day"]} day pages; only today's may change")
            if (message.isNotEmpty()) add("a message redrew $message; it changes no day")
            if (nextDay.keys.any { it == "block:Call mom" || it == "block:Gym" }) add("turning the day redrew Monday's blocks: $nextDay")
            if (back.keys.any { it.startsWith("block:") }) add("coming back to a prepared day redrew blocks: $back")
            if (moved.keys.any { it == "block:Call mom" || it == "block:Gym" }) add("moving the dentist redrew other blocks: $moved")
        }
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }

    /** What was rebuilt while [change] happened and settled. */
    private fun during(what: String, change: () -> Unit): Map<String, Int> {
        counts.clear()
        compose.runOnUiThread(change)
        settle()
        val seen = counts.toSortedMap()
        report.appendLine("$what: ${if (seen.isEmpty()) "nothing" else seen.entries.joinToString { "${it.key} ${it.value}" }}")
        return seen
    }

    private fun settle() { compose.mainClock.advanceTimeBy(SETTLE_MS); compose.waitForIdle() }

    private companion object { const val SETTLE_MS = 2_000L }
}
