package sched.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import sched.app.kit.SchedTheme
import sched.app.ui.Capture
import sched.app.ui.Screen

/**
 * The widget's mic and its to-do count (SCREENS.md, Capture): the app's own dock over the home screen, listening at once, or
 * with the to-do list grown from it. It is a see-through
 * screen rather than the widget itself because Android lets an app use the microphone only while one of its screens is
 * open. Same engine, same components, same words as the app; it closes by itself once the reply has had its time.
 */
class CaptureActivity : ComponentActivity() {
    private lateinit var screen: Screen
    private var watching: AutoCloseable? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        screen = Screen(App.of(this).engine, AndroidPlatform(this), capture = true)
        setContent { SchedTheme(dark = screen.dark(isSystemInDarkTheme())) { Capture(screen, onDone = ::finish) } }
        if (savedInstanceState == null) { if (intent.getBooleanExtra(Open.TODO, false)) screen.openToDo() else screen.listenNow() }
    }

    override fun onResume() {
        super.onResume()
        watching = App.of(this).engine.observe { runOnUiThread { screen.changed() } }
        screen.resumed()
    }

    override fun onPause() {
        super.onPause()
        watching?.close()
        screen.pause()
    }
}
