@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package sched.app.kit

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toPath
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role as SemanticsRole
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.graphics.shapes.Morph
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import sched.engine.Look

/*
 * The dock (BLUEPRINT.md, The parts; SCREENS.md, Dock): the one container at the bottom, for everything said and every answer.
 * At rest and while listening it is one round bar with the mic at its end. Grown, it becomes a sheet square against the
 * bottom edge (a question, an answer, the form). Typing opens the bar into a field. Nothing else is ever drawn at the bottom.
 */

/**
 * A message on show (BLUEPRINT: messages): one line or two, at most one button, how long it stays, and what to call when its
 * time is up. Its time runs only while it is drawn and [running] (not while the app is away); a new `key` starts it again.
 */
data class DockMessage(
    val text: String, val button: String?, val millis: Int, val key: Any, val onButton: () -> Unit, val strong: String? = null,
    val running: Boolean = true, val onGone: () -> Unit = {},
)

/**
 * The dock at rest or listening (SCREENS.md, Dock): Material's floating toolbar with the keyboard, the mic beside it as its main
 * button, and above them the one line: the words being heard (the latest stay in view), or the app's message in its card with
 * its one timed button. While it listens the toolbar folds into the mic, and the foot of the day fades behind the words so they
 * read. [standalone]: on the capture screen it is a container of its own over the (dimmed) home screen.
 */
@Composable
fun Dock(
    heard: String?, message: DockMessage?,
    typeLabel: String, onType: () -> Unit, mic: (@Composable () -> Unit)?, standalone: Boolean = false,
) {
    val ground = Ink.ground
    val veil by animateFloatAsState(if (heard != null) 1f else 0f, Motion.effects(), label = "veil")
    Column(
        Modifier.fillMaxWidth().then(if (standalone) Modifier.container(Edge.BOTTOM, null) else Modifier)
            .drawBehind { if (veil > 0f && !standalone) drawRect(Brush.verticalGradient(listOf(Color.Transparent, ground, ground)), alpha = veil) }
            .padding(start = Space.L, end = Space.L, top = Space.Xl, bottom = Space.L),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.L),
    ) {
        val says = when { heard != null -> 0; message != null -> 1; else -> 2 }
        Swap(says) { who ->
            when (who) {
                // Over the home screen there is no day to fade, so the words sit on a card of their own.
                0 -> if (standalone) Surface(shape = Corners.content, color = Ink.overlay, shadowElevation = Measure.Lift) {
                    Txt(heard.orEmpty(), Role.Said, Modifier.padding(horizontal = Space.L, vertical = Space.M), align = TextAlign.Center, latest = true)
                } else Txt(heard.orEmpty(), Role.Said, Modifier.padding(horizontal = Space.L), align = TextAlign.Center, latest = true)
                1 -> if (message != null) MessageLine(message)
                else -> {}
            }
        }
        // No mic: a message that needs nothing more (the capture screen's result), so there is nothing to press.
        Appear(mic != null) { VoiceControls(typeLabel, onType, listening = heard != null) { mic?.invoke() } }
    }
}

/**
 * The two ways to speak, together wherever speaking is next (the dock, a question): the floating toolbar with the keyboard, and
 * the mic as its main button. While [listening] the toolbar folds into the mic.
 */
@Composable
fun VoiceControls(typeLabel: String, onType: () -> Unit, listening: Boolean, mic: @Composable () -> Unit) =
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.S)) {
        Appear(!listening, sideways = true) {
            Surface(shape = Corners.press, color = Ink.group, shadowElevation = Measure.Lift) {
                Row(Modifier.height(Measure.Toolbar).padding(horizontal = Space.S), verticalAlignment = Alignment.CenterVertically) {
                    GlyphButton(typeLabel, Glyph.KEYBOARD, onType)
                }
            }
        }
        mic()
    }

/**
 * The capture screen's frame: the home screen shows through, the dock (or what it grows into) sits at the bottom edge, and a
 * tap anywhere else closes it.
 */
@Composable
fun CaptureFrame(open: Boolean, onOutside: () -> Unit, onClosed: () -> Unit, content: @Composable ColumnScope.() -> Unit) =
    // Gesture: TAP_OUTSIDE
    Box(Modifier.fillMaxSize().clickable(interactionSource = null, indication = null, onClick = onOutside)) {
        // It grows up from the bottom edge as the screen opens, and folds back into it before the window closes.
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
            Appear(open, onHidden = onClosed) { Column(Modifier.fillMaxWidth().safeDrawingPadding(), content = content) }
        }
    }

/**
 * A message: its line (two at most, announced politely) and its one timed button, held together in one soft card so it reads
 * as one thing that came and will go. The dock, the capture screen and settings say it the same way.
 */
@Composable
private fun MessageLine(message: DockMessage) = Surface(shape = Corners.content, color = Ink.tonal, contentColor = Ink.onTonal, shadowElevation = Measure.Lift) {
    // Its life is its button's fill: one clock for both, running only while it is drawn.
    val left = rememberDrain(message.millis, message.key, message.running, message.onGone)
    Row(
        Modifier.heightIn(min = Measure.Touch).padding(start = Space.M, end = if (message.button != null) Space.Xs else Space.M, top = Space.Xs, bottom = Space.Xs),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.S),
    ) {
        Txt(message.text, Role.Body, Modifier.weight(1f, fill = false).semantics { liveRegion = LiveRegionMode.Polite }, ink = Color.Unspecified, lines = 2, strong = message.strong)
        if (message.button != null) TimedButton(message.button, left, message.onButton)
    }
}

/**
 * Typing: the bar opened into a field, ending in Send, filled once there is something to send. The keyboard's own key sends
 * too.
 */
@Composable
fun TypingBar(value: String, onValue: (String) -> Unit, hint: String, sendLabel: String, onSend: () -> Unit, focus: FocusRequester) =
    // The keyboard was chosen, so the bar ends in Send, filled once there is something to send. The mic is in the dock it closes to.
    Box(Modifier.container(Edge.BOTTOM, null)) { Bar(end = { GlyphButton(sendLabel, Glyph.SEND, onSend, filled = value.isNotBlank()) }) {
        Box(Modifier.width(Measure.BarText).padding(horizontal = Space.M), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) Txt(hint, Role.Body, ink = Ink.quiet, lines = 1)
            BasicTextField(
                value = value, onValueChange = onValue, singleLine = true, modifier = Modifier.fillMaxWidth().focusRequester(focus),
                textStyle = Role.Body.style.copy(color = Ink.main), cursorBrush = SolidColor(Ink.accent),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { onSend() }),
            )
        }
    } }

/** A screen with no dock (settings) still answers in the same way: the message with its timed button, centred at the foot. */
@Composable
fun MessageBar(message: DockMessage?) =
    Appear(message != null) {
        Box(Modifier.fillMaxWidth().heightIn(min = Measure.Touch).padding(horizontal = Space.L, vertical = Space.S), contentAlignment = Alignment.Center) {
            if (message != null) MessageLine(message)
        }
    }

/** The round bar, in the toolbar's tone with its shadow; it grows with its words at any text size, the mic at its end. */
@Composable
private fun Bar(end: @Composable () -> Unit, content: @Composable RowScope.() -> Unit) =
    // Only as wide as what it holds, centred, with the mic at its end, even inside a container that spans the screen.
    Surface(Modifier.fillMaxWidth().wrapContentWidth().padding(horizontal = Space.L, vertical = Space.S), shape = Corners.press, color = Ink.group, shadowElevation = Measure.Lift) {
        Row(
            Modifier.heightIn(min = Measure.Toolbar).padding(Space.S),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.Xs),
        ) {
            content()
            end()
        }
    }

/**
 * A message's one button: the one button, its fill draining as the time to use it runs out. The time to undo is time, and
 * time is drawn the same way as every other progress.
 */
@Composable
fun TimedButton(label: String, left: () -> Float, onClick: () -> Unit) = ActionButton(label, onClick, Tone.Plain, fill = left)

/**
 * The dock grown into a sheet: one task at a time (a question, an answer, the form), square against the bottom edge, the
 * overlay tone with its shadow. A question's title is the largest text in it ([titleRole]): the question is the point. Sized by its content (a list by `listRows`); what does not fit scrolls, and its buttons stay
 * in view under it. When it can be closed, its handle drags it down; Back and a tap on the timeline are the screen's one rule
 * for whatever is open. A screen reader is told its title when it opens and reads it as one group.
 */
@Composable
fun Sheet(
    title: String?, onClose: (() -> Unit)?, modifier: Modifier = Modifier, listRows: Float? = null, spoken: String? = title,
    titleRole: Role = Role.Heading, actions: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit,
) {
    // A list stops at three and a half rows: the half row shows there is more.
    val cap = listRows?.let { Modifier.heightIn(max = (Measure.Touch + Space.S + Space.Xxs) * it) } ?: Modifier
    // Dragged down far enough it closes from where the finger left it; not far enough, it settles back.
    var drag by remember { mutableFloatStateOf(0f) }
    val closeAt = with(LocalDensity.current) { Measure.Touch.toPx() * 2 }
    val settle = Motion.spatial<Float>()
    // Gesture: DRAG_SHEET
    val dragging = if (onClose == null) Modifier else Modifier.draggable(
        orientation = Orientation.Vertical,
        state = rememberDraggableState { d -> drag = (drag + d).coerceAtLeast(0f) },
        onDragStopped = { if (drag > closeAt) onClose() else animate(drag, 0f, animationSpec = settle) { v, _ -> drag = v } },
    )
    Surface(
        modifier.fillMaxWidth().container(Edge.BOTTOM, spoken ?: "").offset { IntOffset(0, drag.roundToInt()) },
        shape = Corners.sheet, color = Ink.overlay, shadowElevation = Measure.Lift,
    ) {
        Column(Modifier.padding(start = Space.L, end = Space.L, bottom = Space.M)) {
            Box(Modifier.fillMaxWidth().then(dragging), contentAlignment = Alignment.Center) {
                if (onClose != null) BottomSheetDefaults.DragHandle() else Box(Modifier.padding(top = Space.L))
            }
            if (title != null) Txt(title, titleRole, Modifier.padding(bottom = Space.S), heading = true)
            // Gesture: SCROLL
            Column(Modifier.weight(1f, fill = false).then(cap).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Space.S), content = content)
            if (actions != null) Box(Modifier.padding(top = Space.S)) { actions() }
        }
    }
}

/** What the mic is doing; it shows each in itself (BLUEPRINT: touches). */
enum class MicState { Idle, Listening, Busy }

/** How long a press must last to count as holding; anything shorter is a tap. */
private const val HOLD_MS = 350L

/**
 * The mic. Hold and tap both work (decision 3): a press starts listening at once; releasing after a hold sends, a tap keeps
 * listening until silence or the next tap. At rest it is a rounded square in the accent, with [label] beside its icon until the
 * first add ([extended]). It shows the five beats in itself, staying in the accent throughout: pressed, it morphs and gives the
 * start haptic; listening, it turns into the cookie and its shape follows the voice [level]; sliding away, it turns to cancel before the finger lifts; after release, the
 * loading indicator sits inside it; refused (or unavailable, when it is also faded), it shakes whenever [refused] changes.
 * A screen reader's activation is a tap. Listening by itself for an answer ([window]), it gives the start haptic as a press
 * does, and a ring around it drains over the time left; empty, it stops.
 */
@Composable
fun MicButton(
    label: String, cancelLabel: String, state: MicState, level: () -> Float, look: Look, refused: Int,
    onPress: () -> Unit, onHoldEnd: () -> Unit, onTap: () -> Unit, onSlideAway: () -> Unit, large: Boolean = false,
    window: AnswerWindow? = null, onWindowEnd: (AnswerWindow) -> Unit = {}, extended: Boolean = false,
) {
    val size = if (large) Measure.MicLarge else Measure.Mic
    val haptic = rememberHaptics()
    val press by rememberUpdatedState(onPress)
    val holdEnd by rememberUpdatedState(onHoldEnd)
    val tap by rememberUpdatedState(onTap)
    val slide by rememberUpdatedState(onSlideAway)
    val windowEnd by rememberUpdatedState(onWindowEnd)
    val reach = with(LocalDensity.current) { size.toPx() * 1.5f }
    var away by remember { mutableStateOf(false) }
    // A rounded square at rest; while listening it moves toward the cookie shape with the voice, so you can see it hears you.
    val morph = remember { Morph(MaterialShapes.Square, MaterialShapes.Cookie9Sided) }
    val rest = Corners.mic
    // The voice level changes many times a second: it is followed here and drawn, never composed.
    val amount = remember { Animatable(0f) }
    val follow = Motion.fastSpatial<Float>()
    val listening = state == MicState.Listening && !away
    LaunchedEffect(listening) {
        if (listening) snapshotFlow { LISTENING_SHAPE + (1f - LISTENING_SHAPE) * level().coerceIn(0f, 1f) }.collectLatest { amount.animateTo(it, follow) }
        else amount.animateTo(0f, follow)
    }
    val container by animateColorAsState(
        if (away) Ink.group else Ink.accent, Motion.effects(), label = "micColor",
    )
    val ink = if (away) Ink.main else Ink.onAccent
    // The label shows only at rest: pressed, the mic folds to its square and listens.
    val wide = extended && state == MicState.Idle && !away
    // The time to answer in: real time, so it keeps its pace with the phone's animations off.
    val left = remember { Animatable(0f) }
    LaunchedEffect(window) {
        // Its ring is the window's one clock: empty, the window is over.
        if (window == null) left.snapTo(0f) else { haptic(Haptic.Start); left.snapTo(1f); left.runFor(window.millis, 0f); windowEnd(window) }
    }
    val ringInk = Ink.accent
    val ring = with(LocalDensity.current) { RING_WIDTH.toPx() to RING_GAP.toPx() }
    // Busy shows only if interpreting takes noticeable time: a quick result never flashes the indicator.
    var slow by remember { mutableStateOf(false) }
    LaunchedEffect(state) { slow = false; if (state == MicState.Busy) { delay(BUSY_AFTER_MS); slow = true } }
    // Room for the answer ring is kept around the mic at all times, so it never covers what is beside it or moves the layout.
    Box(Modifier.padding(RING_GAP + RING_WIDTH), contentAlignment = Alignment.Center) { Box(
        Modifier.marksOrigin().shake(refused).animateContentSize(Motion.spatial())
            .then(if (wide) Modifier.height(size).widthIn(min = size) else Modifier.size(size))
            .drawWithContent {
                drawContent()
                val f = left.value
                if (f > 0f) {
                    val (w, gap) = ring
                    val r = this.size.minDimension / 2 + gap + w / 2
                    drawArc(ringInk, -90f, 360f * f, false, topLeft = center - Offset(r, r), size = Size(r * 2, r * 2), style = Stroke(w, cap = StrokeCap.Round))
                }
            }
            .fade { look.fade }.clipTo { if (wide) rest else MorphShape(morph, amount.value) }.background(container)
            .semantics { contentDescription = if (away) cancelLabel else label; role = SemanticsRole.Button; onClick(null) { press(); tap(); true } }
            // Gesture: MIC
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val startedAt = System.currentTimeMillis()
                    haptic(Haptic.Start)
                    press()
                    away = false
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        val nowAway = (change.position - down.position).getDistance() > reach
                        if (nowAway != away) { away = nowAway; haptic(Haptic.Tick) }
                        if (!change.pressed) break
                    }
                    when {
                        away -> { haptic(Haptic.Reject); slide() }
                        System.currentTimeMillis() - startedAt >= HOLD_MS -> holdEnd()
                        else -> tap()
                    }
                    away = false
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        when {
            away -> GlyphIcon(Glyph.CLOSE, ink)
            state == MicState.Busy && slow -> Busy(ink)
            wide -> Row(Modifier.padding(horizontal = Space.Xl), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.M)) {
                GlyphIcon(Glyph.MIC, ink)
                Txt(label, Role.Action, ink = ink, lines = 1)
            }
            else -> GlyphIcon(Glyph.MIC, ink)
        }
    } }
}

/** Busy shows after this long, and not before. */
private const val BUSY_AFTER_MS = 300L

/** A short time to answer in, by voice, without a press: drawn as a ring that drains around the mic. [key]: each window anew. */
data class AnswerWindow(val millis: Int, val key: Int)

private val RING_WIDTH = 3.dp
private val RING_GAP = 4.dp

/** How far toward the cookie the mic moves as soon as it listens, before any voice. */
private const val LISTENING_SHAPE = 0.2f

/** A shape between two of Material's shapes: [morph] at [progress], scaled to the size it is drawn in. The mic and the hero use it. */
internal class MorphShape(private val morph: Morph, private val progress: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = morph.toPath(progress)
        path.transform(Matrix().apply { scale(size.width, size.height) })
        return Outline.Generic(path)
    }
}

