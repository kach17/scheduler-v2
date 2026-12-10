package sched.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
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
import sched.app.kit.Answers
import sched.app.kit.Dock
import sched.app.kit.DockMessage
import sched.app.kit.Empty
import sched.app.kit.Frame
import sched.app.kit.Glyph
import sched.app.kit.GlyphButton
import sched.app.kit.Group
import sched.app.kit.MessageBar
import sched.app.kit.MicButton
import sched.app.kit.MicState
import sched.app.kit.Role
import sched.app.kit.Sheet
import sched.app.kit.Space
import sched.app.kit.Swap
import sched.app.kit.ToDoButton
import sched.app.kit.TopBar
import sched.app.kit.Txt
import sched.app.kit.TypingBar
import sched.app.kit.ValueRow
import sched.engine.Focus
import sched.engine.Layer
import sched.engine.Mode
import sched.engine.Top
import sched.engine.Words
import sched.engine.Dock as DockState

/**
 * The app's one screen (DESIGN.md, The system): the top bar, the timeline, the dock. Nothing else is ever drawn. What each
 * container shows, and which one is grown, comes from one table, [sched.engine.Zones].
 */
@Composable
fun Shell(screen: Screen) {
    val z = screen.zones
    // The one Back rule: it closes whatever is open. On the day itself, Back leaves the app.
    BackHandler(enabled = screen.mode != Mode.Day) { screen.close() }
    when (z.layer) {
        Layer.SETTINGS -> return SettingsScreen(screen)
        Layer.FIRST_RUN -> return FirstRun(screen)
        null -> {}
    }
    val model = screen.dayModel(screen.day)
    val todo = screen.toDo()
    // What the top bar grew into stays drawn while it folds away.
    var grown by remember { mutableStateOf(Top.MONTH) }
    if (z.top != Top.REST) grown = z.top
    Frame(
        top = {
            TopBar(
                model.title, model.status, Words.OPEN_MONTH, screen::openMonth,
                today = if (z.today) Words.TODAY else null, onToday = screen::backToToday,
                todo = ToDoButton(todo.count, todo.warm, Words.todo(todo.count), screen::openToDo),
                settingsLabel = if (screen.needsSetup) Words.SETTINGS_SETUP else Words.SETTINGS, dot = screen.needsSetup, onSettings = screen::openSettings,
                open = z.top != Top.REST,
            ) {
                when (grown) {
                    Top.MONTH -> MonthPanelOf(screen)
                    Top.TODO -> ToDoList(screen, todo)
                    Top.REST -> {}
                }
            }
        },
        stepBack = z.stepBack,
        onBodyTap = if (z.tapCloses) screen::close else null,
        bottom = { DockArea(screen) },
    ) { Days(screen) }
}

/** The dock, in whatever it has grown into. Listening is the dock itself, so it does not swap. */
@Composable
private fun ColumnScope.DockArea(screen: Screen) {
    val z = screen.zones
    val message = message(screen, z.message)
    Swap(z.dock, key = { if (it == DockState.LISTENING) DockState.REST else it }, grow = true) { dock ->
        when (dock) {
            DockState.REST, DockState.LISTENING -> Dock(
                heard = if (dock == DockState.LISTENING) screen.listening.heard?.ifEmpty { Words.LISTENING } ?: Words.LISTENING else null,
                message = message,
                hint = if (screen.learned) null else Words.HOLD_TO_TALK,
                undo = screen.lastUndo?.label, onUndo = { screen.lastUndo?.let(screen::press) },
                typeLabel = Words.TYPE, onType = screen::startTyping, mic = { Mic(screen, large = true) },
            )
            DockState.QUESTION -> z.question?.let { QuestionSheet(screen, it) }
            DockState.ANSWER -> z.reading?.let { ReadingSheet(screen, it) }
            DockState.TYPING -> Typing(screen, z.question)
            DockState.FORM -> FormSheet(screen)
            DockState.NONE -> {}
        }
    }
}

/**
 * The message the dock shows now, if any: the last reply's line with its one button, for 6 or 10 seconds. After it, its
 * Undo stays in the dock until the next change. Settings shows the same, in the same bar.
 */
@Composable
fun message(screen: Screen, shown: Boolean): DockMessage? {
    val n = screen.notice
    val count = screen.noticeCount
    LaunchedEffect(count) { if (n != null) { delay(n.seconds * 1000L); screen.noticeGone(count) } }
    if (n == null || !shown) return null
    return DockMessage(n.text, n.button?.label, n.seconds, count) { n.button?.let(screen::press) }
}

/** The bottom of a screen with no dock: its message, or the last Undo, in the dock's bar. */
@Composable
fun MessageArea(screen: Screen) {
    val m = message(screen, shown = true)
    MessageBar(m, screen.lastUndo?.label?.takeIf { m == null }) { screen.lastUndo?.let(screen::press) }
}

/** The mic, wired once for wherever it appears: large in the dock, its usual size at the foot of a question or the field. */
@Composable
private fun Mic(screen: Screen, large: Boolean = false) {
    val l = screen.listening
    val state = when { l.busy -> MicState.Busy; l.active -> MicState.Listening; else -> MicState.Idle }
    MicButton(
        Words.TALK, Words.LET_GO_TO_CANCEL, state, l.level, screen.micLook, screen.refused, screen::micPressed, l::holdEnded, l::tapped, screen::micCancelled,
        large,
    )
}

/** A detail is missing: the dock grows into the question, up to three answers (the first the primary), and the mic. */
@Composable
private fun QuestionSheet(screen: Screen, q: Focus.Asking) =
    Sheet(q.question, onClose = screen::close, titleRole = Role.Title, actions = { VoiceRow(screen) }) {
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
        if (q != null) Txt(q.question, Role.Heading, Modifier.padding(horizontal = Space.L, vertical = Space.S), heading = true)
        TypingBar(text, { text = it }, Words.TYPE_HINT, Words.SEND, ::send, focus) { Mic(screen) }
    }
}

/** An answer to something said or typed ("what's on tomorrow"): the dock grows into it, with the mic to say what next. */
@Composable
private fun ReadingSheet(screen: Screen, r: Focus.Reading) =
    Sheet(r.title, onClose = screen::close, listRows = 3.5f, actions = { VoiceRow(screen) }) {
        if (r.entries.isEmpty()) Empty(Words.NOTHING_PLANNED)
        // A list about one day says the day once, in its title; its rows say only the time.
        else Group(null, r.entries) { o, shape ->
            ValueRow(o.item.title, screen.engine.timeOf(o, withDay = r.day == null || o.start?.date != r.day), shape, { screen.openItem(o) })
        }
    }

/** The dock's two ways in, at the foot of what it grew into: what is heard so far, the keyboard and the mic. */
@Composable
private fun VoiceRow(screen: Screen) =
    Row(verticalAlignment = Alignment.CenterVertically) {
        screen.listening.heard?.let { Txt(it.ifEmpty { Words.LISTENING }, Role.Quiet, Modifier.weight(1f), latest = true) } ?: Spacer(Modifier.weight(1f))
        GlyphButton(Words.TYPE, Glyph.KEYBOARD, screen::startTyping)
        Mic(screen)
    }
