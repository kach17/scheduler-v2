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

    /** Opened from outside: a reminder opens its item's day with the form open; a shortcut listens or opens the to-do list. */
    override fun opened(intent: Intent?) {
        when (val to = Open.read(intent)) {
            is Destination.Item -> screen.openItem(to.id, to.at)
            Destination.Talk -> screen.shortcut(talk = true)
            Destination.ToDo -> screen.shortcut(talk = false)
            Destination.Home -> {}
        }
    }
}
