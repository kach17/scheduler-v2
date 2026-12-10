package sched.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import sched.app.kit.Act
import sched.app.kit.ButtonRow
import sched.app.kit.Glyph
import sched.app.kit.Group
import sched.app.kit.LayerScreen
import sched.app.kit.Role
import sched.app.kit.Space
import sched.app.kit.Tone
import sched.app.kit.Txt
import sched.app.kit.ValueRow
import sched.engine.Requirement
import sched.engine.Words

/** What first run offers, in this order: what voice needs, then what reminders need. Exact alarms come at install (decision 7). */
private val ORDER = listOf(Requirement.MICROPHONE, Requirement.SPEECH_PACK, Requirement.NOTIFICATIONS)

private val GLYPHS = mapOf(Requirement.MICROPHONE to Glyph.MIC, Requirement.SPEECH_PACK to Glyph.MIC, Requirement.NOTIFICATIONS to Glyph.BELL)

/**
 * Shown once (SCREENS.md, First run): one screen, a row for each thing the phone did not allow when the app opened, reason
 * first. A tap asks the phone; the row waits, busy, while it does, and turns into a tick once allowed. Start is always there:
 * nothing here is required, and anything skipped is offered again where it is needed and in Settings.
 */
@Composable
fun FirstRun(screen: Screen) {
    val asked = remember { screen.engine.requirements().filter { !it.met && it.requirement in ORDER }.map { it.requirement }.sortedBy { ORDER.indexOf(it) } }
    val met = screen.requirements().filter { it.met }.map { it.requirement }.toSet()
    LayerScreen(Words.FIRST_RUN, null, screen::close, bottom = {
        ButtonRow(listOf(Act(Words.START, screen::close, Tone.Main)), modifier = Modifier.padding(start = Space.L, end = Space.L, bottom = Space.L))
    }) { body ->
        Column(body.fillMaxSize().padding(horizontal = Space.L), verticalArrangement = Arrangement.spacedBy(Space.L)) {
            Group(null, asked) { r, shape ->
                val allowed = r in met
                ValueRow(
                    r.label, if (allowed) null else Words.ALLOW, shape, { if (!allowed) screen.fix(r) }, detail = r.why,
                    busy = screen.fixing == r, glyph = GLYPHS[r], done = allowed,
                )
            }
            Txt(Words.CHANGE_LATER, Role.Quiet)
            Spacer(Modifier.weight(1f))
        }
    }
}
