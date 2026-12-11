package sched.app.ui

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
import sched.app.kit.BackToClose
import sched.app.kit.CaptureFrame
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
import sched.app.kit.TopPanel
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
fun Shell(screen: Screen) = Closes(screen) { Body(screen) }

/** The one Back rule: it closes whatever is open; on the day itself, Back is the phone's own. */
@Composable
private fun Closes(screen: Screen, content: @Composable () -> Unit) = BackToClose(!screen.nav.atRest, screen.mode, screen::close, content)

@Composable
private fun Body(screen: Screen) {
    val z = screen.zones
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
                model.title, model.status, screen.day.toEpochDay(), Words.OPEN_MONTH, screen::toggleMonth,
                today = if (z.today) Words.TODAY else null, onToday = screen::backToToday,
                todo = ToDoButton(todo.count, todo.warm, Words.todo(todo.count), screen::toggleToDo),
                settingsLabel = if (screen.needsSetup) Words.SETTINGS_SETUP else Words.SETTINGS, dot = screen.needsSetup, onSettings = screen::openSettings,
                open = z.top != Top.REST, monthOpen = z.top == Top.MONTH,
            )
        },
        stepBack = z.stepBack,
        onBodyTap = if (z.tapCloses) screen::close else null,
        bottom = { DockArea(screen, standalone = false) },
        // What the top bar grows into lies over the day, under the bar; the day stays where it is.
        overlay = {
            TopPanel(z.top != Top.REST, if (grown == Top.TODO) Words.TODO else Words.OPEN_MONTH) {
                when (grown) {
                    Top.MONTH -> MonthPanelOf(screen)
                    Top.TODO -> ToDoList(screen, todo)
                    Top.REST -> {}
                }
            }
        },
    ) { Days(screen) }
}

/**
 * The capture screen (SCREENS.md, Capture): the same dock over the home screen, listening at once or with the to-do list
 * open. It closes by itself once the reply has had its time, and at a tap outside it or Back. A question, the keyboard or a
 * form grows from it as in the app.
 */
@Composable
fun Capture(screen: Screen, onDone: () -> Unit) = Closes(screen) {
    val l = screen.listening
    // Done once nothing is open, heard, on its way or still on show; never in the moment between hearing and the reply.
    val busy = l.active || l.busy || screen.waiting > 0 || !screen.nav.atRest || screen.notice != null
    var started by remember { mutableStateOf(false) }
    if (busy) started = true
    val idle = started && !busy
    LaunchedEffect(idle) { if (idle) onDone() }
    // There is no top bar here, so the to-do list grows from the dock: it appears where it was asked for.
    CaptureFrame(onOutside = onDone) {
        Swap(screen.mode == Mode.ToDo, grow = true) { list ->
            if (list) Sheet(Words.TODO, onClose = screen::close) { ToDoList(screen, screen.toDo()) }
            else DockArea(screen, standalone = true)
        }
    }
}

/** The dock, in whatever it has grown into; [standalone] on the capture screen. Listening is the dock itself, so it does not swap. */
@Composable
private fun DockArea(screen: Screen, standalone: Boolean) {
    val z = screen.zones
    val message = message(screen, z.message)
    // The time to answer by voice without a press: when it is up with nothing said, listening stops quietly.
    val window = screen.listening.window
    LaunchedEffect(window) { window?.let { delay(it.millis.toLong()); screen.listening.windowEnded(it) } }
    val mic: @Composable () -> Unit = { Mic(screen, large = true) }
    // Listening and the capture screen's message are the dock itself, so they do not swap.
    Swap(z.dock, key = { if (it == DockState.LISTENING || it == DockState.MESSAGE) DockState.REST else it }, grow = true) { dock ->
        when (dock) {
            DockState.REST, DockState.LISTENING, DockState.MESSAGE -> Dock(
                heard = if (dock == DockState.LISTENING) heard(screen) else null,
                message = message,
                hint = if (screen.learned || dock == DockState.MESSAGE) null else Words.HOLD_TO_TALK,
                standalone = standalone,
                typeLabel = Words.TYPE, onType = screen::startTyping, mic = mic.takeIf { dock != DockState.MESSAGE },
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
 * The message the dock shows now, if any: the last reply's line with its one button, for its time ([Screen.messageMillis]);
 * the button goes with it. Its time does not run while the app is away, and starts again in full when it is back, so it is
 * never gone unread. Settings shows the same.
 */
@Composable
fun message(screen: Screen, shown: Boolean): DockMessage? {
    val n = screen.notice
    val count = screen.noticeCount
    val millis = n?.let(screen::messageMillis) ?: 0
    val key = count to screen.resumes
    LaunchedEffect(key, screen.away) { if (n != null && !screen.away) { delay(millis.toLong()); screen.noticeGone(count) } }
    if (n == null || !shown) return null
    return DockMessage(n.text, n.button?.label, millis, key, { n.button?.let(screen::press) }, n.subject)
}

/** The bottom of a screen with no dock: its message, said as the dock says it. */
@Composable
fun MessageArea(screen: Screen) {
    val m = message(screen, shown = true)
    MessageBar(m)
}

/** What the line says while listening: the words so far, then, until the reply lands, what was heard. */
private fun heard(screen: Screen): String = screen.listening.line ?: screen.echo ?: Words.LISTENING

/** The mic, wired once for wherever it appears: large in the dock, its usual size at the foot of a question. */
@Composable
private fun Mic(screen: Screen, large: Boolean = false) {
    val l = screen.listening
    val state = when { l.busy || screen.waiting > 0 -> MicState.Busy; l.active -> MicState.Listening; else -> MicState.Idle }
    MicButton(
        Words.TALK, Words.LET_GO_TO_CANCEL, state, { l.level }, screen.micLook, screen.refused, screen::micPressed, l::holdEnded, l::tapped, screen::micCancelled,
        large, l.window,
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
        TypingBar(text, { text = it }, Words.TYPE_HINT, Words.SEND, ::send, focus)
    }
}

/** An answer to something said or typed ("what's on tomorrow"): the dock grows into it, to read; closed, the dock is back. */
@Composable
private fun ReadingSheet(screen: Screen, r: Focus.Reading) =
    Sheet(r.title, onClose = screen::close, listRows = 3.5f) {
        if (r.entries.isEmpty()) Empty(Words.NOTHING_PLANNED)
        // A list about one day says the day once, in its title; its rows say only the time.
        else Group(null, r.entries) { o, shape ->
            ValueRow(o.item.title, screen.timeOf(o, withDay = r.day == null || o.start?.date != r.day), shape, { screen.openItem(o) })
        }
    }

/** A question's two ways to answer, at its foot: what is heard so far, the keyboard and the mic. */
@Composable
private fun VoiceRow(screen: Screen) =
    Row(verticalAlignment = Alignment.CenterVertically) {
        (screen.listening.line ?: screen.echo)?.let { Txt(it, Role.Quiet, Modifier.weight(1f), latest = true) } ?: Spacer(Modifier.weight(1f))
        GlyphButton(Words.TYPE, Glyph.KEYBOARD, screen::startTyping)
        Mic(screen)
    }
