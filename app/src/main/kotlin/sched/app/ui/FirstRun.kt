package sched.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import sched.app.kit.Actions
import sched.app.kit.LayerScreen
import sched.app.kit.Role
import sched.app.kit.Space
import sched.app.kit.Txt
import sched.engine.Requirement
import sched.engine.Words

/** The order first run asks in: what voice needs, then what reminders need. Exact alarms come at install (decision 7). */
private val ORDER = listOf(Requirement.MICROPHONE, Requirement.SPEECH_PACK, Requirement.NOTIFICATIONS)

/**
 * Shown once: one question at a time, only for what the phone does not allow yet, each with its reason first. Declining is
 * fine: the app works without it, and settings (and the feature's own spot) offer the way back.
 */
@Composable
fun FirstRun(screen: Screen) {
    val missing = remember { screen.engine.requirements().filter { !it.met && it.requirement in ORDER }.map { it.requirement }.sortedBy { ORDER.indexOf(it) } }
    var step by remember { mutableIntStateOf(0) }
    // Allow waits inside itself while the phone asks, and moves on when the app comes back.
    var waiting by remember { mutableStateOf(false) }
    LaunchedEffect(screen.resumes) { if (waiting) { waiting = false; step++ } }
    val r = missing.getOrNull(step)
    if (r == null) {
        LaunchedEffect(Unit) { screen.close() }
        return
    }
    LayerScreen(r.label, Words.CLOSE, screen::close) { body ->
        Column(body.fillMaxSize().padding(start = Space.L, end = Space.L, bottom = Space.Xl)) {
            Txt(r.why, Role.Body)
            Spacer(Modifier.weight(1f))
            Actions(Words.ALLOW, { waiting = true; screen.fix(r) }, Words.NOT_NOW, { step++ }, busy = waiting)
        }
    }
}
