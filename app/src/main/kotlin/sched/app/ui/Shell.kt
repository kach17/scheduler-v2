@file:OptIn(ExperimentalLayoutApi::class)

package sched.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import kotlinx.coroutines.delay
import sched.app.kit.ActionButton
import sched.app.kit.Card
import sched.app.kit.ChevronGlyph
import sched.app.kit.CloseGlyph
import sched.app.kit.FloatingBar
import sched.app.kit.FloatingChip
import sched.app.kit.GlyphButton
import sched.app.kit.Ink
import sched.app.kit.InputField
import sched.app.kit.KeyboardGlyph
import sched.app.kit.Measure
import sched.app.kit.MicButton
import sched.app.kit.NoticePill
import sched.app.kit.Role
import sched.app.kit.SendGlyph
import sched.app.kit.Space
import sched.app.kit.Tone
import sched.app.kit.TuneGlyph
import sched.app.kit.Txt
import sched.engine.Words

/**
 * The app's one screen, in the UX spec's zones: title bar, timeline, and at the bottom, stacked upwards, the dock (or the
 * sheet that takes its place), the notice slot and the chip. Nothing floats on its own; what appears moves the rest.
 */
@Composable
fun Shell(screen: Screen) {
    Box(Modifier.fillMaxSize().safeDrawingPadding()) {
        when (screen.layer) {
            Layer.MONTH -> Month(screen)
            Layer.SETTINGS -> SettingsScreen(screen)
            Layer.FIRST_RUN -> FirstRun(screen)
            Layer.NONE -> Column(Modifier.fillMaxSize()) {
                TitleBar(screen)
                Days(screen, Modifier.weight(1f).alpha(if (screen.listening.active) 0.38f else 1f))
            }
        }
        // Settings has its own controls, so it keeps only the notice slot; first run has neither.
        if (screen.layer != Layer.FIRST_RUN) BottomStack(screen, Modifier.align(Alignment.BottomCenter).padding(Space.L), dock = screen.layer != Layer.SETTINGS)
    }
    FormSheet(screen)
}

/** Where am I in time: the day in view, and the chevron that says the month opens from here. Never carries messages. */
@Composable
private fun TitleBar(screen: Screen) {
    screen.version // read again after any change, so "Today" turns into "Yesterday" at midnight
    Row(Modifier.fillMaxWidth().padding(end = Space.S), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).clickable(onClickLabel = Words.OPEN_MONTH) { screen.open(Layer.MONTH) }.padding(horizontal = Space.L, vertical = Space.M),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Txt(screen.engine.label(screen.day), Role.Title)
            ChevronGlyph(Ink.muted)
        }
        GlyphButton(Words.SETTINGS, { screen.open(Layer.SETTINGS) }) { TuneGlyph() }
    }
}

/** Bottom to top: dock or sheet, notice slot, chip. What is not needed steps aside instead of being covered. */
@Composable
private fun BottomStack(screen: Screen, modifier: Modifier, dock: Boolean) {
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.S)) {
        val quiet = screen.listening.active || screen.typing || screen.asking != null || !dock
        AnimatedVisibility(screen.awayFromToday && !quiet && screen.layer == Layer.NONE) { FloatingChip(Words.TODAY, screen::today) }
        if (dock) screen.reading?.let { ReadingCard(screen, it) }
        NoticeSlot(screen, hidden = screen.listening.active)
        if (dock) when {
            screen.typing -> TypingBar(screen)
            screen.asking != null -> QuestionSheet(screen)
            else -> Dock(screen)
        }
    }
}

/** One notice at a time, for 6 or 10 seconds. After it fades, its Undo stays as a small row until the next change. */
@Composable
private fun ColumnScope.NoticeSlot(screen: Screen, hidden: Boolean) {
    val n = screen.notice
    val count = screen.noticeCount
    LaunchedEffect(count) {
        if (n != null) { delay(n.seconds * 1000L); screen.noticeGone(count) }
    }
    AnimatedVisibility(n != null && !hidden) {
        if (n != null) NoticePill(n.text, n.button?.label, { n.button?.let(screen::press) })
    }
    val undo = screen.lastUndo
    AnimatedVisibility(n == null && undo != null && !hidden) {
        if (undo != null) ActionButton(undo.label, { screen.press(undo) }, Tone.Plain)
    }
}

/** Adding starts here: the keyboard and the mic in one floating bar. While listening it shows the words as they come. */
@Composable
private fun Dock(screen: Screen) {
    FloatingBar(fab = { Mic(screen) }) {
        val heard = screen.listening.heard
        when {
            heard != null -> Txt(heard.ifEmpty { Words.LISTENING }, Role.Body, Modifier.padding(horizontal = Space.M).width(Measure.Heard), lines = 2)
            else -> {
                GlyphButton(Words.TYPE, screen::startTyping) { KeyboardGlyph() }
                if (!screen.learned) Txt(Words.HOLD_TO_TALK, Role.Small, Modifier.padding(end = Space.S))
            }
        }
    }
}

/** The mic, wired once for wherever it appears: the dock and the question sheet. */
@Composable
private fun Mic(screen: Screen) {
    val l = screen.listening
    MicButton(Words.TALK, l.active, screen::micPressed, l::holdEnded, l::tapped, l::cancel)
}

/** A detail is missing: one question, its options, and the mic. Nothing else (UX: Asking). */
@Composable
private fun QuestionSheet(screen: Screen) {
    val q = screen.asking ?: return
    Card {
        Txt(q.question, Role.Heading)
        if (q.options.isNotEmpty()) FlowRow(Modifier.padding(top = Space.M), horizontalArrangement = Arrangement.spacedBy(Space.S)) {
            q.options.forEachIndexed { i, label -> ActionButton(label, { screen.pick(i) }, if (i == 0) Tone.Main else Tone.Quiet) }
        }
        Row(Modifier.fillMaxWidth().padding(top = Space.M), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            screen.listening.heard?.let { Txt(it.ifEmpty { Words.LISTENING }, Role.Small, Modifier.weight(1f), Ink.muted, lines = 2) }
            GlyphButton(Words.TYPE, screen::startTyping) { KeyboardGlyph() }
            Mic(screen)
        }
    }
}

/** The keyboard: replaces the dock (UX: Editing). Answers an open question too. */
@Composable
private fun TypingBar(screen: Screen) {
    var text by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    fun send() { val t = text; text = ""; screen.send(t) }
    Card {
        screen.asking?.let { Txt(it.question, Role.Heading, Modifier.padding(bottom = Space.S)) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            InputField(text, { text = it }, Words.TYPE_HINT, ::send, focus, Modifier.weight(1f)) {
                GlyphButton(Words.SEND, ::send) { SendGlyph() }
            }
            GlyphButton(Words.CLOSE, screen::stopTyping) { CloseGlyph() }
        }
    }
}

/** A list to read: the answer to "what's on tomorrow?". */
@Composable
private fun ReadingCard(screen: Screen, r: sched.engine.Focus.Reading) {
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Txt(r.title, Role.Heading, Modifier.weight(1f))
            GlyphButton(Words.CLOSE, screen::closeReading) { CloseGlyph() }
        }
        if (r.entries.isEmpty()) Txt(Words.NOTHING_PLANNED, color = Ink.muted)
        r.entries.take(8).forEach { o ->
            Txt(listOfNotNull(o.start?.let { screen.engine.label(it) }, o.item.title).joinToString("  "), Role.Body, lines = 1)
        }
    }
}
