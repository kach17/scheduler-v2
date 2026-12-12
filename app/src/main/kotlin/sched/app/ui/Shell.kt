package sched.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.style.TextAlign
import sched.app.kit.Answers
import sched.app.kit.LocalReturn
import sched.app.kit.Through
import sched.app.kit.BackToClose
import sched.app.kit.CaptureFrame
import sched.app.kit.Dock
import sched.app.kit.DockMessage
import sched.app.kit.Empty
import sched.app.kit.Frame
import sched.app.kit.Group
import sched.app.kit.MessageBar
import sched.app.kit.MicButton
import sched.app.kit.MicState
import sched.app.kit.Role
import sched.app.kit.Sheet
import sched.app.kit.Space
import sched.app.kit.SharedSpace
import sched.app.kit.Swap
import sched.app.kit.ToDoButton
import sched.app.kit.TopBar
import sched.app.kit.TopPanel
import sched.app.kit.Txt
import sched.app.kit.TypingSheet
import sched.app.kit.VoiceArea
import sched.app.kit.ValueRow
import sched.engine.Focus
import sched.engine.Hint
import sched.engine.Layer
import sched.engine.Mode
import sched.engine.Top
import sched.engine.Words
import sched.engine.Dock as DockState

/**
 * The app's one screen (BLUEPRINT.md, The parts): the top bar, the timeline, the dock. Nothing else is ever drawn. What each
 * container shows, and which one is grown, comes from one table, [sched.engine.Zones].
 */
@Composable
fun Shell(screen: Screen) = Closes(screen) {
    // A screen of its own (settings, first run) and the day replace each other the one way (BLUEPRINT: containers).
    CompositionLocalProvider(LocalReturn provides screen.returning) { SharedSpace { Through(screen.zones.layer, depth = ::depthOf) { layer -> Body(screen, layer) } } }
}

/** How deep a screen of its own lies: settings in front of the day; first run before it, so leaving it goes on into the app. */
private fun depthOf(layer: Layer?): Int = when (layer) { Layer.SETTINGS -> 1; Layer.FIRST_RUN -> -1; null -> 0 }

/** The one Back rule: it closes whatever is open; on the day itself, Back is the phone's own. */
@Composable
private fun Closes(screen: Screen, content: @Composable () -> Unit) = BackToClose(!screen.nav.atRest, screen.mode, screen::close, content)

@Composable
private fun Body(screen: Screen, layer: Layer?) {
    when (layer) {
        Layer.SETTINGS -> return SettingsScreen(screen)
        Layer.FIRST_RUN -> return FirstRun(screen)
        null -> {}
    }
    val z = screen.zones
    val model = screen.dayModel(screen.day)
    val todo = screen.toDo()
    // What the top bar grew into stays drawn while it folds away.
    var grown by remember { mutableStateOf(Top.MONTH) }
    if (z.top != Top.REST) grown = z.top
    Frame(
        top = {
            TopBar(
                model.title, model.status, screen.day.toEpochDay(), Words.OPEN_MONTH, screen::toggleMonth,
                // On today, scrolled away, it goes back to now; on another day, to today.
                today = if (!z.today) null else if (screen.day == screen.today) Words.NOW else Words.TODAY, onToday = screen::backToToday,
                todo = ToDoButton(todo.count, todo.warm, Words.todo(todo.count), screen::toggleToDo),
                settingsLabel = if (screen.needsSetup) Words.SETTINGS_SETUP else Words.SETTINGS, dot = screen.needsSetup, onSettings = screen::openSettings,
                open = z.top != Top.REST, monthOpen = z.top == Top.MONTH,
            )
        },
        stepBack = z.stepBack,
        onBodyTap = if (z.tapCloses) screen::close else null, bodyTapLabel = Words.CLOSE,
        bottom = { DockArea(screen, standalone = false) },
        floats = true,
        // What the top bar grows into lies over the day, under the bar; the day stays where it is.
        overlay = {
            TopPanel(z.top != Top.REST, if (grown == Top.TODO) Words.TODO else Words.OPEN_MONTH, screen::close) {
                // The month and the to-do list replace each other in place, the one way things swap.
                Swap(grown) { g ->
                    Column(verticalArrangement = Arrangement.spacedBy(Space.S)) {
                        when (g) {
                            Top.MONTH -> MonthPanelOf(screen)
                            Top.TODO -> ToDoList(screen, todo)
                            Top.REST -> {}
                        }
                    }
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
fun Capture(screen: Screen, onDone: () -> Unit) = Closes(screen) { SharedSpace {
    val l = screen.listening
    // Done once nothing is open, heard, on its way or still on show; never in the moment between hearing and the reply.
    val busy = l.active || l.busy || screen.waiting > 0 || !screen.nav.atRest || screen.notice != null
    var started by remember { mutableStateOf(false) }
    if (busy) started = true
    // It grows up as it opens; done, or tapped outside, it folds away first, and only then does the window close.
    var shown by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    LaunchedEffect(started && !busy) { if (started && !busy) leaving = true }
    // There is no top bar here, so the to-do list grows from the dock: it appears where it was asked for.
    CaptureFrame(open = shown && !leaving, level = { l.level }, listening = l.active, onOutside = { leaving = true }, onClosed = onDone) {
        Swap(screen.mode == Mode.ToDo, grow = true) { list ->
            if (list) Sheet(Words.TODO, onClose = screen::close) { ToDoList(screen, screen.toDo()) }
            else DockArea(screen, standalone = true)
        }
    }
} }

/** The dock, in whatever it has grown into; [standalone] on the capture screen. Listening is the dock itself, so it does not swap. */
@Composable
private fun DockArea(screen: Screen, standalone: Boolean) {
    val z = screen.zones
    val message = message(screen, z.message)
    val mic: @Composable () -> Unit = { Mic(screen, extended = !screen.learned && z.dock == DockState.REST) }
    // Listening and the capture screen's message are the dock itself, so they do not swap.
    Swap(z.dock, key = { if (it == DockState.LISTENING || it == DockState.MESSAGE) DockState.REST else it }, grow = true) { dock ->
        when (dock) {
            DockState.REST, DockState.LISTENING, DockState.MESSAGE -> Dock(
                heard = if (dock == DockState.LISTENING) heard(screen) else null,
                message = message,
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
 * The message on show, if any (BLUEPRINT: messages, interruptions): the first in line, with its one button, for its time
 * ([Screen.messageMillis]). Its time runs only while it is drawn and the app is in front, and starts again in full when it is
 * back, so it is never gone unread; then the next in line comes. Settings and the form say it the same way.
 */
@Composable
fun message(screen: Screen, shown: Boolean): DockMessage? {
    val m = screen.messages.current ?: return null
    if (!shown) return null
    val n = m.notice
    return DockMessage(
        n.text, n.button?.label, screen.messageMillis(m), m.id to screen.resumes, { n.button?.let(screen::press) }, n.subject,
        running = !screen.away, onGone = { screen.messageGone(m.id) },
    )
}

/** The bottom of a screen with no dock: its message, said as the dock says it. */
@Composable
fun MessageArea(screen: Screen) {
    val m = message(screen, shown = true)
    MessageBar(m)
}

/** What the line says while listening: the words so far, then, until the reply lands, what was heard. */
private fun heard(screen: Screen): String = screen.listening.line ?: screen.echo ?: ""

/**
 * The mic, wired once for wherever it appears: the dock and a question. [extended]: until the first add it says how to use it,
 * "Hold to talk", beside its icon.
 */
@Composable
private fun Mic(screen: Screen, extended: Boolean = false) {
    val l = screen.listening
    val state = when { l.busy || screen.waiting > 0 -> MicState.Busy; l.active -> MicState.Listening; else -> MicState.Idle }
    MicButton(
        if (extended) Hint.HOLD_TO_TALK.words else Words.TALK, Words.LET_GO_TO_CANCEL, state, { l.level }, screen.micLook, screen.refused, screen::micPressed, l::holdEnded, l::tapped, screen::micSlidOff,
        large = true, window = l.window, onWindowEnd = l::windowEnded, extended = extended, onFinger = l::finger, onHesitate = l::hesitated,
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
    // Kept by the field itself across Android closing the app (BLUEPRINT: surviving).
    var text by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    fun send() { val t = text; text = ""; screen.send(t) }
    TypingSheet(q?.question, text, { text = it }, Words.TYPE_HINT, Words.SEND, ::send, focus, screen::keyboardHidden)
}

/** An answer to something said or typed ("what's on tomorrow"): the dock grows into it, to read; closed, the dock is back. */
@Composable
private fun ReadingSheet(screen: Screen, r: Focus.Reading) =
    Sheet(r.title, onClose = screen::close, listRows = 3.5f) {
        if (r.entries.isEmpty()) Empty(Words.NOTHING_PLANNED)
        // A list about one day says the day once, in its title; its rows say only the time.
        else Group(null, r.entries, id = { rowOrigin(it) }, shown = { rowOrigin(it) != screen.becoming }) { o, shape ->
            ValueRow(
                o.item.title, screen.timeOf(o, withDay = r.day == null || o.start?.date != r.day), shape, { screen.openItem(o) },
                onFinish = finishing(screen, o), finishLabel = Words.FINISH, becomes = rowOrigin(o),
            )
        }
    }

/** A question's two ways to answer, at its foot: the dock's own voice area, what is heard so far, then the toolbar and the mic. */
@Composable
private fun VoiceRow(screen: Screen) = Box(Modifier.padding(top = Space.M)) {
    VoiceArea(screen.listening.line ?: screen.echo, screen.listening.active, null, Words.TYPE, screen::startTyping, { Mic(screen) }, gap = Space.S)
}
