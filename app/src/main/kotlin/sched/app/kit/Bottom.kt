@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)

package sched.app.kit

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.ui.graphics.Color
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
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.ui.semantics.dismiss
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
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.sign
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
                0 -> if (standalone) Surface(shape = Corners.content, color = Ink.overlay, shadowElevation = Lift.Floating.shadow) {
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
            Surface(shape = Corners.press, color = Ink.group, shadowElevation = Lift.Floating.shadow) {
                Row(Modifier.height(Measure.Toolbar).padding(horizontal = Space.S), verticalAlignment = Alignment.CenterVertically) {
                    GlyphButton(typeLabel, Glyph.KEYBOARD, onType)
                }
            }
        }
        mic()
    }

/**
 * The capture screen's frame: the home screen shows through, the dock (or what it grows into) sits at the bottom edge, and a
 * tap anywhere else, or dragging it down, closes it. Instead of a grey dim, a light in the accent rises from the bottom edge as it opens, breathes with
 * the voice [level] while [listening], and sinks away first when it closes, quicker than it came: the first thing a tap outside
 * changes.
 */
@Composable
fun CaptureFrame(
    open: Boolean, level: () -> Float, listening: Boolean, onOutside: () -> Unit, onClosed: () -> Unit, content: @Composable ColumnScope.() -> Unit,
) {
    val accent = Ink.accent
    val light by animateFloatAsState(if (open) 1f else 0f, if (open) Motion.effects() else Motion.leave(), label = "light")
    // The voice changes many times a second: it is followed here and drawn, never composed.
    val voice = remember { Animatable(0f) }
    val follow = Motion.pressFast<Float>()
    val still = Motion.still()
    LaunchedEffect(listening, still) {
        if (listening && !still) snapshotFlow { level().coerceIn(0f, 1f) }.collectLatest { voice.animateTo(it, follow) }
        else voice.animateTo(0f, follow)
    }
    // Gesture: TAP_OUTSIDE
    Box(
        Modifier.fillMaxSize().clickable(interactionSource = null, indication = null, onClick = onOutside).drawBehind {
            val a = light * (LIGHT + BREATH * voice.value)
            if (a > 0f) drawRect(Brush.verticalGradient(0f to Color.Transparent, LIGHT_FROM to Color.Transparent, 1f to accent.copy(alpha = a)))
        },
    ) {
        // It grows up from the bottom edge as the screen opens, and folds back into it before the window closes. Dragged down, it
        // closes, as a sheet does.
        val drag = rememberDragClose(Edge.BOTTOM, onOutside)
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().then(drag.follows).then(drag.handle)) {
            Appear(open, onHidden = onClosed) { Column(Modifier.fillMaxWidth().safeDrawingPadding(), content = content) }
        }
    }
}

/** The capture light: how strong at the bottom edge, how much more at the loudest voice, and how far up it starts (of the height). */
private const val LIGHT = 0.4f
private const val BREATH = 0.2f
private const val LIGHT_FROM = 0.4f

/**
 * A message: its line (two at most, announced politely) and its one timed button, held together in one card so it reads as one
 * thing that came and will go. Read, it can be swiped away sideways (a screen reader dismisses it); short of the way it settles
 * back. The dock, the capture screen and settings say it the same way.
 */
@Composable
private fun MessageLine(message: DockMessage) {
    // Its life is its button's fill: one clock for both, running only while it is drawn.
    val left = rememberDrain(message.millis, message.key, message.running, message.onGone)
    val haptic = rememberHaptics()
    val gone by rememberUpdatedState(message.onGone)
    var drag by remember(message.key) { mutableFloatStateOf(0f) }
    val away = with(LocalDensity.current) { Measure.Touch.toPx() * Feel.DRAG_TOUCHES }
    val settle = Motion.press<Float>()
    val leave = Motion.leave<Float>()
    Surface(
        // Gesture: SWIPE_MESSAGE
        Modifier.offset { IntOffset(drag.roundToInt(), 0) }.fade { 1f - (abs(drag) / (away * 2)).coerceIn(0f, 1f) }
            .draggable(
                orientation = Orientation.Horizontal,
                state = rememberDraggableState { d -> drag += d },
                onDragStopped = {
                    if (abs(drag) > away) { haptic(Haptic.Tick); animate(drag, sign(drag) * away * 2, animationSpec = leave) { v, _ -> drag = v }; gone() }
                    else animate(drag, 0f, animationSpec = settle) { v, _ -> drag = v }
                },
            )
            .semantics { dismiss { gone(); true } },
        shape = Corners.content, color = Ink.tonal, contentColor = Ink.onTonal, shadowElevation = Lift.Floating.shadow,
    ) {
        Row(
            Modifier.heightIn(min = Measure.Touch).padding(start = Space.M, end = if (message.button != null) Space.Xs else Space.M, top = Space.Xs, bottom = Space.Xs),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.S),
        ) {
            Txt(message.text, Role.Body, Modifier.weight(1f, fill = false).semantics { liveRegion = LiveRegionMode.Polite }, ink = Color.Unspecified, lines = 2, strong = message.strong)
            if (message.button != null) TimedButton(message.button, left, message.onButton)
        }
    }
}

/**
 * Typing: the keyboard button opened into a field that sits on the keyboard and rides it, ending in Send, filled once there is
 * something to send. The keyboard's own key sends too. Hiding the keyboard (its own key, or Back) closes the field
 * ([onKeyboardHidden]): a field never sits alone at the bottom.
 */
@Composable
fun TypingBar(
    value: String, onValue: (String) -> Unit, hint: String, sendLabel: String, onSend: () -> Unit, focus: FocusRequester, onKeyboardHidden: () -> Unit,
) {
    val shown = WindowInsets.isImeVisible
    val seen = remember { booleanArrayOf(false) }
    val hidden by rememberUpdatedState(onKeyboardHidden)
    LaunchedEffect(shown) { if (shown) seen[0] = true else if (seen[0]) hidden() }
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
}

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
    Surface(Modifier.fillMaxWidth().wrapContentWidth().padding(horizontal = Space.L, vertical = Space.S), shape = Corners.press, color = Ink.group, shadowElevation = Lift.Floating.shadow) {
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
    val drag = rememberDragClose(Edge.BOTTOM, onClose)
    Surface(
        modifier.fillMaxWidth().container(Edge.BOTTOM, spoken ?: "").then(drag.follows),
        shape = Corners.sheet, color = Ink.overlay, shadowElevation = Lift.Grown.shadow,
    ) {
        Column(Modifier.padding(start = Space.L, end = Space.L, bottom = Space.M)) {
            Box(Modifier.fillMaxWidth().then(drag.handle), contentAlignment = Alignment.Center) {
                if (onClose != null) BottomSheetDefaults.DragHandle() else Box(Modifier.padding(top = Space.L))
            }
            if (title != null) Txt(title, titleRole, Modifier.padding(bottom = Space.S), heading = true)
            // Gesture: SCROLL
            Column(Modifier.weight(1f, fill = false).then(cap).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Space.S), content = content)
            // Its message, then its buttons, one under the other: they never share a place.
            if (actions != null) Column(Modifier.padding(top = Space.S), verticalArrangement = Arrangement.spacedBy(Space.S)) { actions() }
        }
    }
}

/** What the mic is doing; it shows each in itself (BLUEPRINT: touches). */
enum class MicState { Idle, Listening, Busy }


/**
 * The mic. Hold and tap both work (decision 3): a press starts listening at once; releasing after a hold sends, a tap keeps
 * listening until silence or the next tap. At rest it is a rounded square in the accent, with [label] beside its icon until the
 * first add ([extended]). It shows the five beats in itself, staying in the accent throughout: pressed, it morphs and gives the
 * start haptic; listening, it turns into the cookie and its shape follows the voice [level]; sliding away, it follows the finger on
 * an elastic, stepping back as it goes (fading, its shape settling), and turns to cancel at the point, before the finger lifts,
 * telling [onFinger] so the line can say so; let go there, it springs back; after release, the
 * loading indicator sits inside it; refused (or unavailable, when it is also faded), it shakes whenever [refused] changes.
 * A screen reader's activation is a tap. Listening by itself for an answer ([window]), it gives the start haptic as a press
 * does, and a ring around it drains over the time left; empty, it stops.
 */
@Composable
fun MicButton(
    label: String, cancelLabel: String, state: MicState, level: () -> Float, look: Look, refused: Int,
    onPress: () -> Unit, onHoldEnd: () -> Unit, onTap: () -> Unit, onSlideAway: () -> Unit, large: Boolean = false,
    window: AnswerWindow? = null, onWindowEnd: (AnswerWindow) -> Unit = {}, extended: Boolean = false,
    onFinger: (held: Boolean, away: Boolean) -> Unit = { _, _ -> },
    onHesitate: () -> Unit = {},
) {
    val size = if (large) Measure.MicLarge else Measure.Mic
    val haptic = rememberHaptics()
    val press by rememberUpdatedState(onPress)
    val holdEnd by rememberUpdatedState(onHoldEnd)
    val tap by rememberUpdatedState(onTap)
    val slide by rememberUpdatedState(onSlideAway)
    val windowEnd by rememberUpdatedState(onWindowEnd)
    val finger by rememberUpdatedState(onFinger)
    val hesitate by rememberUpdatedState(onHesitate)
    // Held a moment (the line may then say how to cancel, if nothing has been said).
    var holding by remember { mutableStateOf(false) }
    LaunchedEffect(holding) { if (holding) { delay(Feel.HESITATE_MS); hesitate() } }
    val reach = with(LocalDensity.current) { size.toPx() * 1.5f }
    var away by remember { mutableStateOf(false) }
    // How far the finger has slid off it: followed in drawing only. [pull] is 0 at the mic, 1 at the point where it cancels.
    var pullX by remember { mutableFloatStateOf(0f) }
    var pullY by remember { mutableFloatStateOf(0f) }
    val pull = { (sqrt(pullX * pullX + pullY * pullY) / reach).coerceIn(0f, 1f) }
    val scope = rememberCoroutineScope()
    val springBack = Motion.press<Float>()
    val lift = with(LocalDensity.current) { Lift.Floating.shadow.toPx() }
    // A rounded square at rest; while listening it moves toward the cookie shape with the voice, so you can see it hears you.
    val morph = remember { Morph(MaterialShapes.Square, MaterialShapes.Cookie9Sided) }
    val rest = Corners.mic
    // The voice level changes many times a second: it is followed here and drawn, never composed.
    val amount = remember { Animatable(0f) }
    val follow = Motion.pressFast<Float>()
    val listening = state == MicState.Listening && !away
    LaunchedEffect(listening) {
        if (listening) snapshotFlow { LISTENING_SHAPE + (1f - LISTENING_SHAPE) * level().coerceIn(0f, 1f) }.collectLatest { amount.animateTo(it, follow) }
        else amount.animateTo(0f, follow)
    }
    // It stays in the accent throughout: sliding off steps it back with the one fade, never a colour of its own.
    val container = Ink.accent
    val ink = Ink.onAccent
    // The label shows only at rest: pressed, the mic folds to its square and listens.
    val wide = extended && state == MicState.Idle && !away
    // The time to answer in: real time, so it keeps its pace with the phone's animations off.
    val left = remember { Animatable(0f) }
    LaunchedEffect(window) {
        // Its ring is the window's one clock: empty, the window is over.
        if (window == null) left.snapTo(0f) else { haptic(Haptic.Start); left.snapTo(1f); left.runFor(window.millis, 0f); windowEnd(window) }
    }
    val ringInk = Ink.accent
    val ring = with(LocalDensity.current) { Measure.Ring.toPx() to Measure.RingGap.toPx() }
    // Room for the answer ring is kept around the mic at all times, so it never covers what is beside it or moves the layout.
    Box(Modifier.padding(Measure.RingGap + Measure.Ring), contentAlignment = Alignment.Center) { Box(
        Modifier.marksOrigin().offset { IntOffset((pullX * ELASTIC).roundToInt(), (pullY * ELASTIC).roundToInt()) }
            .shake(refused)
            // What draws outside the mic (the answer ring, its shadow) comes before the resize, which clips what it holds.
            .drawWithContent {
                drawContent()
                val f = left.value
                if (f > 0f) {
                    val (w, gap) = ring
                    val r = this.size.minDimension / 2 + gap + w / 2
                    drawArc(ringInk, -90f, 360f * f, false, topLeft = center - Offset(r, r), size = Size(r * 2, r * 2), style = Stroke(w, cap = StrokeCap.Round))
                }
            }
            .fade { look.fade * (1f - (1f - FADED) * pull()) }
            // Its shadow follows its shape (the cookie, the slide): the same floating lift as the toolbar beside it.
            // Pulled off, it stretches toward the finger like rubber; only its shape, so the icon stays as it is.
            .graphicsLayer {
                val p = pull()
                shape = if (wide) rest else MorphShape(morph, amount.value * (1f - p), STRETCH * p, atan2(pullY, pullX))
                clip = true; shadowElevation = lift
            }
            .resizes()
            .then(if (wide) Modifier.height(size).widthIn(min = size) else Modifier.size(size))
            .background(container)
            .semantics { contentDescription = if (away) cancelLabel else label; role = SemanticsRole.Button; onClick(null) { press(); tap(); true } }
            // Gesture: MIC
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val startedAt = System.currentTimeMillis()
                    haptic(Haptic.Start)
                    press()
                    away = false
                    holding = true
                    finger(true, false)
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        // The mic keeps the finger until it lifts: nothing around it (the capture dock's drag) takes the move.
                        change.consume()
                        val moved = change.position - down.position
                        pullX = moved.x; pullY = moved.y
                        val nowAway = moved.getDistance() > reach
                        if (nowAway != away) { away = nowAway; haptic(Haptic.Tick); finger(true, nowAway) }
                        if (!change.pressed) break
                    }
                    when {
                        away -> { haptic(Haptic.Reject); slide() }
                        System.currentTimeMillis() - startedAt >= Feel.HOLD_AFTER_MS -> holdEnd()
                        else -> tap()
                    }
                    away = false
                    holding = false
                    finger(false, false)
                    // Let go anywhere, it springs back to its place.
                    val fromX = pullX; val fromY = pullY
                    scope.launch { animate(1f, 0f, animationSpec = springBack) { v, _ -> pullX = fromX * v; pullY = fromY * v } }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        BusyOr(state == MicState.Busy, ink) {
            when {
                // The mic's icon gives way to the cancel mark over the last part of the slide, so the point is seen coming.
                state == MicState.Listening -> Box(contentAlignment = Alignment.Center) {
                    Box(Modifier.fade { 1f - turned(pull()) }) { GlyphIcon(Glyph.MIC, ink) }
                    Box(Modifier.fade { turned(pull()) }) { GlyphIcon(Glyph.CLOSE, ink) }
                }
                wide -> Row(Modifier.padding(horizontal = Space.Xl), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.M)) {
                    GlyphIcon(Glyph.MIC, ink)
                    Txt(label, Role.Action, ink = ink, lines = 1)
                }
                else -> GlyphIcon(Glyph.MIC, ink)
            }
        }
    } }
}

/** A short time to answer in, by voice, without a press: drawn as a ring that drains around the mic. [key]: each window anew. */
data class AnswerWindow(val millis: Int, val key: Int)


/** How much of the finger's slide the mic follows: an elastic, so it can be seen to give without leaving its place. */
private const val ELASTIC = 0.35f

/** How far into the slide (0 to 1) the cancel mark has replaced the mic's icon. It starts turning at [TURN_FROM]. */
private fun turned(pull: Float) = ((pull - TURN_FROM) / (1f - TURN_FROM)).coerceIn(0f, 1f)
private const val TURN_FROM = 0.6f

/** How far toward the cookie the mic moves as soon as it listens, before any voice. */
private const val LISTENING_SHAPE = 0.2f

/** A shape between two of Material's shapes: [morph] at [progress], scaled to the size it is drawn in. The mic and the hero use it. */
internal class MorphShape(
    private val morph: Morph, private val progress: Float, private val stretch: Float = 0f, private val toward: Float = 0f,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = morph.toPath(progress)
        path.transform(Matrix().apply { scale(size.width, size.height) })
        if (stretch > 0f) path.transform(stretched(size.width / 2, size.height / 2))
        return Outline.Generic(path)
    }

    /**
     * Pulled like rubber: longer by [stretch] along the direction [toward] (radians, as the finger went) and narrower across
     * it, about the centre. Written out as one matrix, so there is no question of which way its parts apply.
     */
    private fun stretched(cx: Float, cy: Float): Matrix {
        val along = 1f + stretch
        val across = 1f - stretch * NARROWS
        val c = cos(toward)
        val s = sin(toward)
        val a = along * c * c + across * s * s
        val b = (along - across) * c * s
        val d = along * s * s + across * c * c
        return Matrix().apply {
            values[Matrix.ScaleX] = a; values[Matrix.SkewY] = b
            values[Matrix.SkewX] = b; values[Matrix.ScaleY] = d
            values[Matrix.TranslateX] = cx - (a * cx + b * cy)
            values[Matrix.TranslateY] = cy - (b * cx + d * cy)
        }
    }
}

/** How much narrower across the pull the mic gets for its stretch along it: it keeps roughly its area. */
private const val NARROWS = 0.6f
/** How far the mic stretches at the point where letting go cancels. */
private const val STRETCH = 0.22f

