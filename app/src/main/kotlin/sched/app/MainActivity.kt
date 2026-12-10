package sched.app

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import sched.app.kit.SchedTheme
import sched.app.ui.Screen
import sched.engine.Event
import sched.app.ui.Shell

/** Hosts the one screen. The engine lives in [App]; this only connects it to what is drawn and keeps the minute moving. */
class MainActivity : ComponentActivity() {
    private lateinit var screen: Screen
    private var watching: AutoCloseable? = null
    private var pulses: AutoCloseable? = null
    private val ticker = Handler(Looper.getMainLooper())
    /** The app's one clock while it is open: it wakes as each minute turns, not on a loop, so the now-line is never late. */
    private val tick = object : Runnable {
        override fun run() {
            App.of(this@MainActivity).engine.tick()
            ticker.postDelayed(this, MINUTE_MS - System.currentTimeMillis() % MINUTE_MS + TURN_SLACK_MS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        screen = Screen(App.of(this).engine, AndroidPlatform(this))
        setContent {
            val dark = screen.dark(isSystemInDarkTheme())
            // The bar icons follow the app's theme, not the phone's: a dark app on a light phone keeps light icons.
            SideEffect { bars(dark) }
            SchedTheme(dark = dark) { Shell(screen) }
        }
        // Recreated after Android closed the app in the background: what opened it was already handled.
        if (savedInstanceState == null) opened(intent)
    }

    private var barsDark: Boolean? = null
    private fun bars(dark: Boolean) {
        if (dark == barsDark) return
        barsDark = dark
        val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        opened(intent)
    }

    /** Opened from outside: a reminder opens its item's day with the form open; a shortcut listens or opens the to-do list. */
    private fun opened(intent: Intent?) {
        when (val to = Open.read(intent)) {
            is Destination.Item -> screen.openItem(to.id, to.at)
            Destination.Talk -> screen.shortcut(talk = true)
            Destination.ToDo -> screen.shortcut(talk = false)
            Destination.Home -> {}
        }
    }

    override fun onResume() {
        super.onResume()
        watching = App.of(this).engine.observe { runOnUiThread { screen.changed() } }
        pulses = App.of(this).engine.events { e -> if (e is Event.Rang) runOnUiThread { screen.rang(e.ring) } }
        screen.resumed()
        ticker.post(tick)
    }

    override fun onPause() {
        super.onPause()
        watching?.close()
        pulses?.close()
        ticker.removeCallbacks(tick)
        screen.pause()
    }
}

private const val MINUTE_MS = 60_000L

/** Wakes just after the minute turns, so the clock it reads has already turned. */
private const val TURN_SLACK_MS = 50L
