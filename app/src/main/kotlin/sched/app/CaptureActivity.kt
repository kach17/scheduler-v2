package sched.app

import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Rect
import sched.app.kit.Origin
import sched.app.ui.Capture

/**
 * The widget's mic and its to-do count (SCREENS.md, Capture): the app's own dock over the home screen, listening at once, or
 * with the to-do list grown from it. It is a see-through screen rather than the widget itself because Android lets an app use
 * the microphone only while one of its screens is open. Same engine, same components, same words as the app; it closes by
 * itself once the reply has had its time.
 */
class CaptureActivity : ScreenActivity(capture = true) {
    @Composable override fun Content() = Capture(screen, onDone = ::finish)

    override fun opened(intent: Intent?) {
        // The launcher says where on the home screen the tap was: the dock grows out of the widget's mic (or its count) there.
        intent?.sourceBounds?.let { b -> Origin.pressedOutside(Rect(b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat())) }
        if (intent?.getBooleanExtra(Open.TODO, false) == true) screen.openToDo() else screen.micPressed()
    }
}
