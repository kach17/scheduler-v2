package sched.app

import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import sched.app.kit.Ink
import sched.app.kit.SchedTheme

/**
 * DESIGN.md, Tokens: surfaces are told apart by their fill, never by an edge, so the fills must differ from what they sit on,
 * and every word must read on the fill it is drawn on. Checked on the real roles, light and dark, with the tests' fixed palette
 * (a phone's own colours come from its wallpaper).
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [35])
class Contrast(private val dark: Boolean) {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun wordsReadAndFillsShow() {
        var words = emptyList<Triple<String, Color, Color>>()
        var fills = emptyList<Triple<String, Color, Color>>()
        compose.setContent {
            SchedTheme(dark = dark, dynamic = false) {
                words = listOf(
                    Triple("main on ground", Ink.main, Ink.ground), Triple("main on overlay", Ink.main, Ink.overlay),
                    Triple("main on group", Ink.main, Ink.group), Triple("main on option", Ink.main, Ink.option),
                    Triple("main on tonal", Ink.main, Ink.tonal), Triple("quiet on ground", Ink.quiet, Ink.ground),
                    Triple("quiet on overlay", Ink.quiet, Ink.overlay), Triple("quiet on group", Ink.quiet, Ink.group),
                    Triple("quiet on band", Ink.quiet, Ink.band), Triple("on accent", Ink.onAccent, Ink.accent),
                    Triple("on soft accent", Ink.onAccentSoft, Ink.accentSoft), Triple("on tonal", Ink.onTonal, Ink.tonal),
                    Triple("on warm", Ink.onWarm, Ink.warm), Triple("accent on ground", Ink.accent, Ink.ground),
                    Triple("accent on overlay", Ink.accent, Ink.overlay), Triple("accent on tonal", Ink.accent, Ink.tonal),
                )
                fills = listOf(
                    Triple("group on ground", Ink.group, Ink.ground), Triple("option on ground", Ink.option, Ink.ground),
                    Triple("tonal on ground", Ink.tonal, Ink.ground), Triple("soft accent on ground", Ink.accentSoft, Ink.ground),
                    Triple("warm on ground", Ink.warm, Ink.ground), Triple("group on overlay", Ink.group, Ink.overlay),
                    Triple("option on overlay", Ink.option, Ink.overlay),
                )
            }
        }
        compose.waitForIdle()
        val bad = words.filter { ratio(it.second, it.third) < WORDS } .map { "${it.first} ${"%.2f".format(ratio(it.second, it.third))}" } +
            fills.filter { ratio(it.second, it.third) < FILLS }.map { "${it.first} ${"%.3f".format(ratio(it.second, it.third))}" }
        assertTrue("too close (${if (dark) "dark" else "light"}): $bad", bad.isEmpty())
    }

    private fun ratio(a: Color, b: Color): Float {
        val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (hi + 0.05f) / (lo + 0.05f)
    }

    companion object {
        /** WCAG AA for body text. */
        private const val WORDS = 4.5f
        /** Enough for a filled shape to read as a shape on what it sits on, with no edge. */
        private const val FILLS = 1.1f

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "dark={0}")
        fun themes(): List<Array<Any>> = listOf(arrayOf(false), arrayOf(true))
    }
}
