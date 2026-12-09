@file:OptIn(ExperimentalLayoutApi::class)

package sched.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import sched.app.kit.CheckGlyph
import sched.app.kit.CloseGlyph
import sched.app.kit.FloatingBar
import sched.app.kit.FloatingChip
import sched.app.kit.GlyphButton
import sched.app.kit.Ink
import sched.app.kit.InputField
import sched.app.kit.KeyboardGlyph
import sched.app.kit.KindGlyph
import sched.app.kit.Measure
import sched.app.kit.MicButton
import sched.app.kit.NoticePill
import sched.app.kit.Role
import sched.app.kit.SendGlyph
import sched.app.kit.Space
import sched.app.kit.Tone
import sched.app.kit.Txt
import sched.engine.Occurrence
import sched.engine.Words

/**
 * The app's one screen, in the UX spec's zones: title bar, timeline, and at the bottom, stacked upwards, the dock (or the
 * sheet that takes its place), the notice slot and the chip. Nothing floats on its own; what appears moves the rest.
 */
@Composable
fun Shell(screen: Screen) {
    Box(Modifier.fillMaxSize().safeDrawingPadding()) {
        Column(Modifier.fillMaxSize()) {
            TitleBar(screen)
            Timeline(screen, Modifier.weight(1f).alpha(if (screen.listening) 0.38f else 1f))
        }
        BottomStack(screen, Modifier.align(Alignment.BottomCenter).padding(Space.L))
    }
}

/** Where am I in time. Never carries messages. Slice 2 adds the swipe and the month chevron; slice 5 the settings. */
@Composable
private fun TitleBar(screen: Screen) {
    screen.version // read again after any change, so "Today" turns into "Yesterday" at midnight
    Txt(screen.engine.label(screen.day), Role.Title, Modifier.padding(horizontal = Space.L, vertical = Space.M))
}

/** What is planned on the day in view. A plain list until slice 2 draws the real timeline. */
@Composable
private fun Timeline(screen: Screen, modifier: Modifier) {
    screen.version
    val entries = screen.engine.day(screen.day)
    if (entries.isEmpty()) {
        Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Txt(Words.NOTHING_PLANNED, color = Ink.muted) }
        return
    }
    LazyColumn(modifier.fillMaxWidth(), contentPadding = PaddingValues(start = Space.L, end = Space.L, bottom = Measure.BottomStack)) {
        items(entries, key = { "${it.id}@${it.at?.minutes}" }) { o -> Entry(screen, o) }
    }
}

@Composable
private fun Entry(screen: Screen, o: Occurrence) {
    val muted = o.done || o.skipped
    Row(Modifier.fillMaxWidth().padding(vertical = Space.S), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(Measure.Icon), contentAlignment = Alignment.Center) {
            if (o.done) CheckGlyph(Ink.muted) else KindGlyph(o.item.kind.glyph, if (o.id == screen.highlight) Ink.accent else Ink.muted)
        }
        Txt(o.start?.let { screen.engine.clock(it) } ?: "", Role.Small, Modifier.width(Measure.Row).padding(start = Space.S), Ink.muted)
        Txt(o.item.title, Role.Body, Modifier.weight(1f), color = if (muted) Ink.muted else Ink.main, lines = 2)
    }
}

/** Bottom to top: dock or sheet, notice slot, chip. What is not needed steps aside instead of being covered. */
@Composable
private fun BottomStack(screen: Screen, modifier: Modifier) {
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.S)) {
        val quiet = screen.listening || screen.typing || screen.asking != null
        AnimatedVisibility(screen.awayFromToday && !quiet) { FloatingChip(Words.TODAY, screen::today) }
        screen.reading?.let { ReadingCard(screen, it) }
        NoticeSlot(screen, hidden = screen.listening)
        when {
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
    FloatingBar(fab = {
        MicButton(Words.TALK, screen.listening, screen::micPressed, screen::micReleased, screen::micTapped, screen::micCancelled)
    }) {
        val heard = screen.heard
        when {
            heard != null -> Txt(heard.ifEmpty { Words.LISTENING }, Role.Body, Modifier.padding(horizontal = Space.M).width(Measure.Heard), lines = 2)
            else -> {
                GlyphButton(Words.TYPE, screen::startTyping) { KeyboardGlyph() }
                if (!screen.learned) Txt(Words.HOLD_TO_TALK, Role.Small, Modifier.padding(end = Space.S))
            }
        }
    }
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
            screen.heard?.let { Txt(it.ifEmpty { Words.LISTENING }, Role.Small, Modifier.weight(1f), Ink.muted, lines = 2) }
            GlyphButton(Words.TYPE, screen::startTyping) { KeyboardGlyph() }
            MicButton(Words.TALK, screen.listening, screen::micPressed, screen::micReleased, screen::micTapped, screen::micCancelled)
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
