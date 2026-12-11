package sched.app

import android.content.Intent
import androidx.compose.runtime.Composable
import sched.app.ui.Shell

/** The app: the day, its two containers and everything that grows from them. */
class MainActivity : ScreenActivity(capture = false) {
    @Composable override fun Content() = Shell(screen)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        opened(intent)
    }

    /** Opened from outside: it lands where the engine's arrival table says (Nav.arrive). */
    override fun opened(intent: Intent?) {
        Open.read(intent)?.let(screen::arrive)
    }
}
