package sched.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import sched.app.kit.ActionButton
import sched.app.kit.Ink
import sched.app.kit.Layer
import sched.app.kit.Role
import sched.app.kit.Space
import sched.app.kit.Tone
import sched.app.kit.Txt
import sched.engine.Requirement
import sched.engine.Words

/** The order first run asks in: what voice needs, then what reminders need. */
private val ORDER = listOf(Requirement.MICROPHONE, Requirement.NOTIFICATIONS, Requirement.EXACT_ALARMS, Requirement.SPEECH_PACK)

/**
 * Shown once: one question at a time, only for what the phone does not allow yet, each with its reason first. Declining is
 * fine: the app works without it, and settings (and the feature's own spot) offer the way back. Closing it skips the rest.
 */
@Composable
fun FirstRun(screen: Screen) {
    val missing = remember { screen.requirements().filter { !it.met }.map { it.requirement }.sortedBy { ORDER.indexOf(it) } }
    var step by remember { mutableIntStateOf(0) }
    val r = missing.getOrNull(step)
    if (r == null) {
        LaunchedEffect(Unit) { screen.close() }
        return
    }
    Layer(r.label, onClose = screen::close) {
        Txt(r.why, Role.Body, Modifier.padding(top = Space.S), Ink.muted)
        Spacer(Modifier.weight(1f))
        Row(Modifier.fillMaxWidth().padding(bottom = Space.Xl), horizontalArrangement = Arrangement.spacedBy(Space.S, Alignment.End)) {
            ActionButton(Words.NOT_NOW, { step++ }, Tone.Plain)
            ActionButton(Words.ALLOW, { screen.fix(r); step++ }, Tone.Main)
        }
    }
}
