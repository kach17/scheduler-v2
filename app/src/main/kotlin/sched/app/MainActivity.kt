package sched.app

import android.app.Activity
import android.os.Bundle
import android.widget.TextView
import sched.engine.Engine
import java.time.LocalDateTime

/** Phase 0: shows that the app builds and reaches the parser through the engine. Replaced by the real UI in phase 4. */
class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val view = TextView(this).apply {
            setPadding(48, 96, 48, 48)
            text = Engine.describe("remind me to call mom tomorrow at 5pm", LocalDateTime.now())
        }
        setContentView(view)
    }
}
