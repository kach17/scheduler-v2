package sched.app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import sched.app.kit.SchedTheme
import sched.app.ui.Screen
import sched.engine.Event
import sched.engine.Input
import sched.engine.Output

/**
 * A window onto the one [Screen]: the app and the capture screen are both one. The engine lives in [App]; this connects it to
 * what is drawn while it is in front (changes, rings, the minute) and lets go when it is not.
 */
abstract class ScreenActivity(private val capture: Boolean) : ComponentActivity() {
    protected lateinit var screen: Screen
        private set
    private var links: List<AutoCloseable> = emptyList()
    private val ticker = Handler(Looper.getMainLooper())

    /** The one clock while it is open: it wakes as each minute turns, not on a loop, so the now-line is never late. */
    private val tick = object : Runnable {
        override fun run() {
            // The minute is an input like any other; the same minute twice is handled once.
            App.of(this@ScreenActivity).writer.send(Input.Tick("tick@${System.currentTimeMillis() / MINUTE_MS}"))
            ticker.postDelayed(this, MINUTE_MS - System.currentTimeMillis() % MINUTE_MS + TURN_SLACK_MS)
        }
    }

    /** What it draws of the screen. */
    @Composable protected abstract fun Content()

    /** Where the intent that opened it wants to go. Not called again when Android recreates it: that was already handled. */
    protected abstract fun opened(intent: Intent?)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = App.of(this)
        // The screen's data is worked out on the engine's thread and handed back to the main thread (BLUEPRINT: performance).
        // Its few saved flags are read once, as it opens: the main thread's one allowed read (DebugWatch.starting).
        screen = DebugWatch.starting {
            Screen(app.engine, AndroidPlatform(this), capture, background = { app.writer.later(it) }, onMain = { runOnUiThread(it) }) { input, then ->
                app.writer.send(input, then)
            }
        }
        DebugWatch.frames(this)
        setContent {
            val dark = screen.dark(isSystemInDarkTheme())
            // The bar icons follow the app's theme, not the phone's: a dark app on a light phone keeps light icons.
            SideEffect { bars(dark) }
            SchedTheme(dark = dark) { Content() }
            // BLUEPRINT: performance. The phone measures the time to the first full screen from here.
            LaunchedEffect(Unit) { reportFullyDrawn() }
        }
        // Back after Android closed the app (BLUEPRINT: surviving): as it was left. The capture screen is a moment, never restored.
        if (savedInstanceState == null) opened(intent)
        else if (!capture) screen.restore(
            savedInstanceState.keySet().filter { it.startsWith(SAVED) }.associate { it.removePrefix(SAVED) to savedInstanceState.getString(it).orEmpty() },
        )
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (!capture) screen.saved().forEach { (k, v) -> outState.putString(SAVED + k, v) }
    }

    private var barsDark: Boolean? = null
    private fun bars(dark: Boolean) {
        if (dark == barsDark) return
        barsDark = dark
        val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    }

    override fun onResume() {
        super.onResume()
        val engine = App.of(this).engine
        links = listOf(
            screen.watch(),
            // A ring while open: the dock says it too (the runner posts the notification).
            engine.events { e -> if (e is Event.Did) e.outputs.filterIsInstance<Output.Ring>().forEach { runOnUiThread { screen.rang(it.ring) } } },
        )
        screen.resumed()
        ticker.post(tick)
    }

    override fun onPause() {
        super.onPause()
        links.forEach { it.close() }
        links = emptyList()
        ticker.removeCallbacks(tick)
        screen.pause()
    }
}

private const val MINUTE_MS = 60_000L

/** The app's own keys among Android's in the saved state. */
private const val SAVED = "sched:"

/** Wakes just after the minute turns, so the clock it reads has already turned. */
private const val TURN_SLACK_MS = 50L
