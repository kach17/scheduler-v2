package sched.app.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import sched.app.kit.Act
import sched.app.kit.ButtonRow
import sched.app.kit.CentredScreen
import sched.app.kit.Glyph
import sched.app.kit.Group
import sched.app.kit.Hero
import sched.app.kit.Role
import sched.app.kit.Space
import sched.app.kit.StepRow
import sched.app.kit.Tone
import sched.app.kit.Txt
import sched.engine.Requirement
import sched.engine.Words

/** What the permission screen offers, in this order: what voice needs, then what reminders need. Exact alarms come at install. */
private val ORDER = listOf(Requirement.MICROPHONE, Requirement.SPEECH_PACK, Requirement.NOTIFICATIONS)

private val GLYPHS = mapOf(Requirement.MICROPHONE to Glyph.MIC, Requirement.SPEECH_PACK to Glyph.MIC, Requirement.NOTIFICATIONS to Glyph.BELL)

/**
 * The permission screen, shown once (SCREENS.md, First run). One centred group: the hero shape, the title, one line saying
 * nothing here is required, and a card for each thing the phone did not allow when the app opened. Allow asks the phone and
 * waits, busy, while it does; the card turns soft accent with a tick once allowed. Start is always there.
 */
@Composable
fun FirstRun(screen: Screen) {
    val asked = remember { screen.engine.requirements().filter { !it.met && it.requirement in ORDER }.map { it.requirement }.sortedBy { ORDER.indexOf(it) } }
    val met = screen.requirements().filter { it.met }.map { it.requirement }.toSet()
    CentredScreen(bottom = {
        ButtonRow(listOf(Act(Words.START, screen::close, Tone.Main)), modifier = Modifier.padding(start = Space.L, end = Space.L, bottom = Space.L))
    }) {
        Hero(Glyph.MIC)
        Txt(Words.FIRST_RUN, Role.Title, align = TextAlign.Center, heading = true)
        Txt(Words.CHANGE_LATER, Role.Quiet, align = TextAlign.Center)
        Group(null, asked) { r, shape ->
            val allowed = r in met
            StepRow(
                r.label, r.why, Words.ALLOW, shape, { if (!allowed) screen.fix(r) }, { screen.fix(r) },
                glyph = GLYPHS[r], busy = screen.fixing == r, done = allowed,
            )
        }
    }
}
