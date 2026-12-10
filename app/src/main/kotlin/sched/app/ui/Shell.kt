package sched.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import kotlinx.coroutines.delay
import sched.app.kit.ActionButton
import sched.app.kit.Appear
import sched.app.kit.Answers
import sched.app.kit.BackChip
import sched.app.kit.Chevron
import sched.app.kit.Dock
import sched.app.kit.Empty
import sched.app.kit.Frame
import sched.app.kit.Glyph
import sched.app.kit.GlyphButton
import sched.app.kit.Group
import sched.app.kit.MicButton
import sched.app.kit.MicState
import sched.app.kit.Notice
import sched.app.kit.Pill
import sched.app.kit.PillRow
import sched.app.kit.Role
import sched.app.kit.Space
import sched.app.kit.Sheet
import sched.app.kit.Swap
import sched.app.kit.Tone
import sched.app.kit.TopBar
import sched.app.kit.TopPanel
import sched.app.kit.TypingBar
import sched.app.kit.Txt
import sched.app.kit.ValueRow
import sched.engine.Bottom
import sched.engine.Focus
import sched.engine.Layer
import sched.engine.Mode
import sched.engine.Words

/**
 * The app's one screen, in the UX spec's zones: the top bar, the timeline, and the bottom area (chip, notice, then the dock or
 * the sheet in its place). What each zone shows comes from one table, [sched.engine.Zones]; the frame lays them out so that
 * nothing covers anything.
 */
@Composable
fun Shell(screen: Screen) {
    val z = screen.zones
    // The one Back rule: it closes whatever is on top (UX spec, Back). On the day itself, Back leaves the app.
    BackHandler(enabled = screen.mode != Mode.Day) { screen.close() }
    when (z.layer) {
        Layer.SETTINGS -> return SettingsScreen(screen)
        Layer.FIRST_RUN -> return FirstRun(screen)
        else -> {}
    }
    val model = screen.dayModel(screen.day)
    Frame(
        top = {
            TopBar(
                model.title, model.status, Words.OPEN_MONTH, screen::openMonth,
                if (screen.needsSetup) Words.SETTINGS_SETUP else Words.SETTINGS, Glyph.TUNE, screen.needsSetup, screen::openSettings,
            )
            // Pills come and go with the one motion: a count that reaches zero shrinks away.
            Appear(model.waiting != null || model.untimed != null) {
                PillRow {
                    model.waiting?.let { Pill(it, warm = true, onClick = screen::openWaiting) }
                    model.untimed?.let { Pill(it, warm = false, onClick = screen::openUntimed) }
                }
            }
        },
        dimmed = z.dimmed,
        onBodyTap = if (z.tapCloses) screen::close else null,
        bottom = { BottomArea(screen) },
        // Opened from the top, it drops down at the top: the month from the date, a list from its pill.
        overlay = {
            Appear(z.layer == Layer.MONTH, fromTop = true) { MonthOverlay(screen) }
            Appear(z.layer == Layer.LIST, fromTop = true) { z.reading?.let { ListPanel(screen, it) } }
        },
    ) { Days(screen) }
}

/** Bottom to top on screen: the chip, the reading sheet, the notice, then the dock or the sheet in its place. */
@Composable
private fun ColumnScope.BottomArea(screen: Screen) {
    val z = screen.zones
    // The chip's arrow points the way: up to now on today (today starts at now), back or on to today from another day.
    val onToday = screen.day == screen.today
    val (way, turn) = when {
        onToday -> Glyph.CHEVRON to Chevron.Up.turn
        screen.day > screen.today -> Glyph.CHEVRON_BACK to 0f
        else -> Glyph.CHEVRON to 0f
    }
    Appear(z.chip) { BackChip(if (onToday) Words.BACK_TO_NOW else Words.BACK_TO_TODAY, way, turn, screen::backToToday) }
    NoticeSlot(screen, shown = z.notice)
    // One surface at a time: the dock, or what takes its place, swapped with the one motion. Listening is the dock itself.
    Swap(z.bottom) { bottom ->
        when (bottom) {
            Bottom.DOCK -> Dock(
                heard = screen.listening.heard?.ifEmpty { Words.LISTENING },
                hint = if (screen.learned) null else Words.HOLD_TO_TALK,
                typeLabel = Words.TYPE, onType = screen::startTyping, mic = { Mic(screen) },
            )
            Bottom.QUESTION -> z.question?.let { QuestionSheet(screen, it) }
            Bottom.READING -> z.reading?.let { ReadingSheet(screen, it) }
            Bottom.KEYBOARD -> Typing(screen, z.question)
            Bottom.FORM -> FormSheet(screen)
            Bottom.NONE -> {}
        }
    }
}

/**
 * One notice at a time, for 6 or 10 seconds. After it fades, its Undo stays as a small row until the next change. Settings
 * shows it too, so a change made there has its Undo.
 */
@Composable
fun ColumnScope.NoticeSlot(screen: Screen, shown: Boolean) {
    val n = screen.notice
    val count = screen.noticeCount
    LaunchedEffect(count) { if (n != null) { delay(n.seconds * 1000L); screen.noticeGone(count) } }
    Appear(n != null && shown) { if (n != null) Notice(n.text, n.button?.label, n.seconds, count) { n.button?.let(screen::press) } }
    val undo = screen.lastUndo
    Appear(n == null && undo != null && shown) { if (undo != null) ActionButton(undo.label, { screen.press(undo) }, Tone.Plain) }
}

/** The mic, wired once for wherever it appears: the dock and the question sheet. */
@Composable
private fun Mic(screen: Screen) {
    val l = screen.listening
    val state = when { l.busy -> MicState.Busy; l.active -> MicState.Listening; else -> MicState.Idle }
    MicButton(Words.TALK, Words.LET_GO_TO_CANCEL, state, l.level, screen.micLook, screen.refused, screen::micPressed, l::holdEnded, l::tapped, screen::micCancelled)
}

/** A detail is missing: the question, up to three answers as one connected group (the first the primary), and the mic. Nothing else. */
@Composable
private fun QuestionSheet(screen: Screen, q: Focus.Asking) =
    Sheet(q.question, onClose = screen::close, actions = { VoiceRow(screen) }) {
        if (q.options.isNotEmpty()) Answers(q.options, screen::pick)
    }

/** Typing: the dock opened into a field, answering an open question when there is one (its words sit just above). */
@Composable
private fun Typing(screen: Screen, q: Focus.Asking?) {
    var text by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    fun send() { val t = text; text = ""; screen.send(t) }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (q != null) Txt(q.question, Role.Item, Modifier.padding(horizontal = Space.L, vertical = Space.S), heading = true)
        TypingBar(text, { text = it }, Words.TYPE_HINT, Words.SEND, ::send, focus) { Mic(screen) }
    }
}

/** A list asked for at the bottom (an answer to "what's on tomorrow"), risen from there, with the mic to say what next. */
@Composable
private fun ReadingSheet(screen: Screen, r: Focus.Reading) =
    Sheet(r.title, onClose = screen::close, listRows = 3.5f, actions = { VoiceRow(screen) }) { Entries(screen, r) }

/**
 * The dock's two ways in, at the foot of a sheet that took its place: what is heard so far, the keyboard and the mic. A sheet
 * that waits for an answer keeps them, since the bottom holds one surface.
 */
@Composable
private fun VoiceRow(screen: Screen) =
    Row(verticalAlignment = Alignment.CenterVertically) {
        screen.listening.heard?.let { Txt(it.ifEmpty { Words.LISTENING }, Role.Quiet, Modifier.weight(1f), lines = 2) } ?: Spacer(Modifier.weight(1f))
        GlyphButton(Words.TYPE, Glyph.KEYBOARD, screen::startTyping)
        Mic(screen)
    }

/** A list opened from its pill, dropped down from the top where the pill is. */
@Composable
private fun ListPanel(screen: Screen, r: Focus.Reading) = TopPanel(r.title) { Entries(screen, r) }

/** The rows of a list, the same wherever the list is: each opens its form. */
@Composable
private fun Entries(screen: Screen, r: Focus.Reading) {
    if (r.entries.isEmpty()) Empty(Words.NOTHING_PLANNED)
    else Group(null, r.entries) { o, shape -> ValueRow(o.item.title, screen.engine.timeOf(o, withDay = true), shape, { screen.openItem(o) }) }
}
