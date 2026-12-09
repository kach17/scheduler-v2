@file:OptIn(ExperimentalLayoutApi::class)

package sched.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.delay
import sched.app.kit.ActionButton
import sched.app.kit.Empty
import sched.app.kit.FloatingBar
import sched.app.kit.FloatingChip
import sched.app.kit.Glyph
import sched.app.kit.GlyphButton
import sched.app.kit.Header
import sched.app.kit.InputField
import sched.app.kit.Ink
import sched.app.kit.ItemLabel
import sched.app.kit.Measure
import sched.app.kit.MicButton
import sched.app.kit.NoticePill
import sched.app.kit.Role
import sched.app.kit.Sheet
import sched.app.kit.Space
import sched.app.kit.Tone
import sched.app.kit.Txt
import sched.engine.Bottom
import sched.engine.Focus
import sched.engine.Layer
import sched.engine.Words

/**
 * The app's one screen, in the UX spec's zones: title bar, timeline, and at the bottom, stacked upwards, the dock (or the sheet
 * that takes its place), the notice slot and the chip. What each zone shows comes from one table, [sched.engine.Zones].
 */
@Composable
fun Shell(screen: Screen) {
    val z = screen.zones
    Box(Modifier.fillMaxSize().safeDrawingPadding()) {
        when (z.layer) {
            Layer.MONTH -> Month(screen)
            Layer.SETTINGS -> SettingsScreen(screen)
            Layer.FIRST_RUN -> FirstRun(screen)
            null -> Column(Modifier.fillMaxSize().alpha(if (z.dimmed) 0.38f else 1f)) {
                TitleBar(screen)
                NeedsYou(screen)
                Days(screen, Modifier.weight(1f))
            }
        }
        if (z.layer != Layer.FIRST_RUN) BottomStack(screen, Modifier.align(Alignment.BottomCenter))
    }
}

/** Where am I in time: the day in view (it opens the month), and settings. Never carries messages. */
@Composable
private fun TitleBar(screen: Screen) =
    Header(screen.label(screen.day), Role.Title, Modifier.padding(start = Space.L, end = Space.S), onTitle = screen::openMonth,
        titleLabel = Words.OPEN_MONTH, chevron = true) {
        GlyphButton(Words.SETTINGS, Glyph.TUNE, screen::openSettings)
    }

/**
 * What needs the person, in one row (the UX audit's fix for "the same need in three places"): missed, overdue, happening
 * now, overlapping. Tapping one opens its form, where Done is the first button.
 */
@Composable
private fun NeedsYou(screen: Screen) {
    val a = screen.attention()
    if (a.entries.isEmpty()) return
    FlowRow(Modifier.fillMaxWidth().padding(horizontal = Space.L), horizontalArrangement = Arrangement.spacedBy(Space.S)) {
        a.entries.take(3).forEach { e ->
            ActionButton("${e.reason}: ${e.occurrence.item.title}", { screen.openItem(e.occurrence) }, Tone.Quiet)
        }
        if (a.total > 3) Txt("+${a.total - 3}", Role.Small, Modifier.padding(Space.S), Ink.muted)
    }
}

/** Bottom to top: dock or the sheet in its place, the notice slot, the chip. What is not needed steps aside. */
@Composable
private fun BottomStack(screen: Screen, modifier: Modifier) {
    val z = screen.zones
    val density = LocalDensity.current
    Column(
        modifier.fillMaxWidth().padding(Space.L).onSizeChanged { with(density) { screen.measuredStack(it.height.toDp()) } },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.S),
    ) {
        AnimatedVisibility(z.chip) { FloatingChip(Words.TODAY, screen::today) }
        z.reading?.let { ReadingSheet(screen, it) }
        NoticeSlot(screen, shown = z.notice)
        when (z.bottom) {
            Bottom.DOCK, Bottom.LISTENING_BAR -> Dock(screen)
            Bottom.QUESTION -> QuestionSheet(screen, z.question!!)
            Bottom.KEYBOARD -> TypingSheet(screen, z.question)
            Bottom.FORM -> FormSheet(screen)
            Bottom.NONE -> {}
        }
    }
}

/** One notice at a time, for 6 or 10 seconds. After it fades, its Undo stays as a small row until the next change. */
@Composable
private fun ColumnScope.NoticeSlot(screen: Screen, shown: Boolean) {
    val n = screen.notice
    val count = screen.noticeCount
    LaunchedEffect(count) {
        if (n != null) { delay(n.seconds * 1000L); screen.noticeGone(count) }
    }
    AnimatedVisibility(n != null && shown) {
        if (n != null) NoticePill(n.text, n.button?.label, { n.button?.let(screen::press) })
    }
    val undo = screen.lastUndo
    AnimatedVisibility(n == null && undo != null && shown) {
        if (undo != null) ActionButton(undo.label, { screen.press(undo) }, Tone.Plain)
    }
}

/** The mic, wired once for wherever it appears: the dock and the question sheet. */
@Composable
private fun Mic(screen: Screen) {
    val l = screen.listening
    MicButton(Words.TALK, l.active, screen::micPressed, l::holdEnded, l::tapped, screen::micCancelled)
}

/** Adding starts here: the keyboard and the mic in one floating bar. While listening it shows the words as they come. */
@Composable
private fun Dock(screen: Screen) {
    FloatingBar(fab = { Mic(screen) }) {
        val heard = screen.listening.heard
        if (heard != null) Txt(heard.ifEmpty { Words.LISTENING }, Role.Body, Modifier.padding(horizontal = Space.M).width(Measure.Heard), lines = 2)
        else {
            GlyphButton(Words.TYPE, Glyph.KEYBOARD, screen::startTyping)
            if (!screen.learned) Txt(Words.HOLD_TO_TALK, Role.Small, Modifier.padding(end = Space.S))
        }
    }
}

/** A detail is missing: one question, its options, and the mic. Nothing else (UX: Asking). */
@Composable
private fun QuestionSheet(screen: Screen, q: Focus.Asking) =
    Sheet(q.question, onClose = null) {
        if (q.options.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.S)) {
            q.options.forEachIndexed { i, label -> ActionButton(label, { screen.pick(i) }, if (i == 0) Tone.Main else Tone.Quiet) }
        }
        Row(Modifier.fillMaxWidth().padding(top = Space.M), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            screen.listening.heard?.let { Txt(it.ifEmpty { Words.LISTENING }, Role.Small, Modifier.weight(1f), Ink.muted, lines = 2) }
            GlyphButton(Words.TYPE, Glyph.KEYBOARD, screen::startTyping)
            Mic(screen)
        }
    }

/** The keyboard, in the dock's place (UX: Editing). It answers an open question too. */
@Composable
private fun TypingSheet(screen: Screen, q: Focus.Asking?) {
    var text by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    fun send() { val t = text; text = ""; screen.send(t) }
    Sheet(q?.question, onClose = screen::close) {
        InputField(text, { text = it }, Words.TYPE_HINT, ::send, focus, Modifier.fillMaxWidth())
    }
}

/** A list to read: the answer to "what's on tomorrow?". */
@Composable
private fun ReadingSheet(screen: Screen, r: Focus.Reading) =
    Sheet(r.title, onClose = screen::close) {
        if (r.entries.isEmpty()) Empty(Words.NOTHING_PLANNED)
        r.entries.take(8).forEach { o -> ItemLine(screen, o, withDay = true, modifier = Modifier.padding(vertical = Space.Xs)) }
    }

/** One occurrence, wherever it is drawn: the kit's item label, filled from the engine's words. Done shows a tick. */
@Composable
fun ItemLine(screen: Screen, o: sched.engine.Occurrence, withDay: Boolean = false, faded: Boolean = o.done || o.skipped, modifier: Modifier = Modifier) =
    ItemLabel(if (o.done) Glyph.CHECK else Glyph.ofKind(o.item.kind.glyph), screen.engine.timeOf(o, withDay), o.item.title, faded, modifier)
