package sched.app

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import sched.app.kit.SchedTheme
import sched.engine.Moment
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
        opened(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        opened(intent)
    }

    /** Opened from a reminder: that item's day, with its form open. */
    private fun opened(intent: Intent?) {
        val item = intent?.getLongExtra(ITEM, -1) ?: return
        if (item < 0) return
        screen.openItem(item, if (intent.hasExtra(AT)) Moment(intent.getIntExtra(AT, 0)) else null)
        intent.removeExtra(ITEM)
    }

    override fun onResume() {
        super.onResume()
        watching = App.of(this).engine.observe { runOnUiThread { screen.changed() } }
        ticker.post(tick)
    }

    companion object {
        const val ITEM = "item"
        const val AT = "at"
    }

    override fun onPause() {
        super.onPause()
        watching?.close()
        ticker.removeCallbacks(tick)
        screen.pause()
    }
}
