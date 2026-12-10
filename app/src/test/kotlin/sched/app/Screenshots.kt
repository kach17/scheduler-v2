package sched.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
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
import sched.app.ui.Platform
import sched.app.ui.Screen
import sched.app.ui.Shell
import sched.app.ui.VoiceControl
import sched.engine.Device
import sched.engine.Engine
import sched.engine.Input
import sched.engine.MemoryTables
import sched.engine.Requirement
import sched.engine.TableStore
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Every state in SCREENS.md, drawn by the real screen on the real engine, in light, dark and the largest font, saved as PNGs to
 * app/build/screenshots (CI uploads them). This is how a screen is looked at before anyone else sees it (DESIGN.md, Proof).
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class Screenshots(private val state: String, private val look: String) {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun shot() {
        val s = Stage()
        STATES.getValue(state)(s)
        val dark = look == "dark"
        val scale = if (look == "large") LARGEST_FONT else 1f
        compose.mainClock.autoAdvance = false
        compose.setContent {
            val d = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(d.density, scale)) {
                SchedTheme(dark = dark, dynamic = false) { Shell(s.screen) }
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

    /** One engine with a fixed clock, a phone stand-in, and the screen on top: a test sets the scene through them. */
    class Stage(unmet: Set<Requirement> = emptySet()) {
        var now: LocalDateTime = MONDAY.atTime(8, 0)
        val missing = unmet.toMutableSet()
        val platform = FakePlatform()
        val engine = Engine(TableStore(MemoryTables()), { now }, object : Device {
            override fun has(r: Requirement) = r !in missing
        })
        val screen by lazy { Screen(engine, platform) }
        private var seq = 0

        fun add(vararg sentences: String) = sentences.forEach { engine.handle(Input.Text("seed${seq++}", it)) }
        /** A usual day: a call at nine, the dentist at eleven, the gym in the evening, two tasks without a time. */
        fun usualDay() = add("call mom at 9am", "dentist appointment at 11am", "gym at 6pm", "buy milk", "pay rent")
        fun at(h: Int, m: Int) { now = MONDAY.atTime(LocalTime.of(h, m)) }
    }

    class FakePlatform : Platform {
        private val flags = mutableSetOf("firstRunDone")
        var hearing = "Dentist on Thursday at 3"
        override fun flag(name: String) = name in flags
        override fun setFlag(name: String) { flags += name }
        fun clear(name: String) { flags -= name }
        override val micAllowed = true
        override fun fix(r: Requirement) {}
        override fun voice(hearing: (String) -> Unit, heard: (Input) -> Unit) = object : VoiceControl {
            override fun start() = hearing(this@FakePlatform.hearing)
            override fun stop() {}
            override fun cancel() {}
        }
        override fun write(uri: Uri, text: String) = true
        override fun read(uri: Uri): String? = null
    }

    companion object {
        private val MONDAY: LocalDate = LocalDate.of(2026, 12, 7)
        private const val LARGEST_FONT = 2f
        private const val SETTLE_MS = 1_500L

        /** The states of SCREENS.md, each set up from a fresh stage. */
        private val STATES: Map<String, (Stage) -> Unit> = linkedMapOf(
            "day-before" to { s -> s.usualDay(); s.at(8, 20) },
            "day-during" to { s -> s.usualDay(); s.at(9, 10) },
            "day-free" to { s -> s.usualDay(); s.at(9, 45) },
            "day-empty" to { s -> s.platform.clear("learned") },
            "day-other" to { s -> s.usualDay(); s.screen.chooseDay(MONDAY.plusDays(1)) },
            "listening" to { s -> s.usualDay(); s.at(9, 10); s.screen.micPressed() },
            "notice-and-chip" to { s -> s.usualDay(); s.screen.send("swim tomorrow at 7am") },
            "question" to { s -> s.usualDay(); s.screen.send("remind me to call dad") },
            "list-waiting" to { s -> s.usualDay(); s.at(9, 45); s.screen.openWaiting() },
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
            "month" to { s -> s.usualDay(); s.screen.openMonth() },
            "settings" to { s -> s.screen.openSettings() },
            "settings-setup" to { s -> s.missing += Requirement.NOTIFICATIONS; s.screen.openSettings() },
            "first-run" to { s -> s.missing += Requirement.MICROPHONE; s.platform.clear("firstRunDone") },
        )

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}-{1}")
        fun params(): List<Array<Any>> = STATES.keys.flatMap { st -> listOf("light", "dark", "large").map { arrayOf<Any>(st, it) } }
    }
}
