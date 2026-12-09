package sched.app

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import sched.app.kit.SchedTheme
import sched.app.ui.Screen
import sched.app.ui.Shell

/** Hosts the one screen. The engine lives in [App]; this only connects it to what is drawn and keeps the minute moving. */
class MainActivity : ComponentActivity() {
    private lateinit var screen: Screen
    private var watching: AutoCloseable? = null
    private val ticker = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() { App.of(this@MainActivity).engine.tick(); ticker.postDelayed(this, 30_000) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        screen = Screen(this, App.of(this).engine)
        setContent { SchedTheme { Shell(screen) } }
    }

    override fun onResume() {
        super.onResume()
        watching = App.of(this).engine.observe { runOnUiThread { screen.changed() } }
        ticker.post(tick)
    }

    override fun onPause() {
        super.onPause()
        watching?.close()
        ticker.removeCallbacks(tick)
        screen.pause()
    }
}
