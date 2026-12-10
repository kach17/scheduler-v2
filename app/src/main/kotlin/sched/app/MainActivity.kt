package sched.app

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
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
    private val tick = object : Runnable {
        override fun run() { App.of(this@MainActivity).engine.tick(); ticker.postDelayed(this, 30_000) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        screen = Screen(App.of(this).engine, AndroidPlatform(this))
        setContent { SchedTheme(dark = screen.dark(isSystemInDarkTheme())) { Shell(screen) } }
        opened(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        opened(intent)
    }

    /** Opened from outside: the widget's mic listens at once; a reminder opens its item's day with the form open. */
    private fun opened(intent: Intent?) {
        when (val to = Open.read(intent)) {
            Destination.Listen -> screen.listenNow()
            Destination.Waiting -> screen.openWaiting()
            is Destination.Item -> screen.openItem(to.id, to.at)
            Destination.Home -> {}
        }
    }

    override fun onResume() {
        super.onResume()
        watching = App.of(this).engine.observe { runOnUiThread { screen.changed() } }
        pulses = App.of(this).engine.events { e -> if (e is Event.Pulse) runOnUiThread { screen.pulse(e.item) } }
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
