package sched.app

import android.app.Activity
import android.os.Bundle
import android.widget.TextView
import sched.engine.Engine
import sched.engine.Input
import sched.engine.MemoryStore
import java.time.LocalDateTime

/** Placeholder until phase 4: shows that the app reaches the engine and gets a reply. */
class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val engine = Engine(MemoryStore()) { LocalDateTime.now() }
        val reply = engine.handle(Input.Text("first", "remind me to call mom tomorrow at 5pm"))
        val view = TextView(this).apply {
            setPadding(48, 96, 48, 48)
            text = reply.notice?.text ?: ""
        }
        setContentView(view)
    }
}
