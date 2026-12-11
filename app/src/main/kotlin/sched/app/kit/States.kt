@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package sched.app.kit

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameMillis
import kotlin.coroutines.cancellation.CancellationException
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.scaleIn
import androidx.compose.ui.unit.IntOffset
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import sched.engine.Look

/*
 * The states and reactions every element shares (DESIGN.md, States and Behaviour). A state is the engine's [Look]; how it looks
 * is decided here, once, so a selected block, a selected day and a selected choice are the same thing to the eye.
 */

/**
 * The motion vocabulary (DESIGN.md, Interactions): the theme's expressive spring scheme. Spatial springs move size, position
 * and shape; effect springs move colour and fade. Compose follows the phone's animation scale, so reduced motion settles at once.
 */
/**
 * Motion is read when drawing, never while composing (DESIGN.md, Motion): a value that changes every frame then only repaints,
 * instead of rebuilding everything under it. Every moving fade, turn and changing shape goes through these; tools/scan.sh
 * keeps Compose's own alpha, rotate and scale out.
 */
fun Modifier.fade(alpha: () -> Float): Modifier = graphicsLayer { this.alpha = alpha() }
fun Modifier.turned(degrees: () -> Float): Modifier = graphicsLayer { rotationZ = degrees() }
fun Modifier.clipTo(shape: () -> Shape): Modifier = graphicsLayer { this.shape = shape(); clip = true }

object Motion {
    @Composable fun <T> spatial(): FiniteAnimationSpec<T> = MaterialTheme.motionScheme.defaultSpatialSpec()
    @Composable fun <T> fastSpatial(): FiniteAnimationSpec<T> = MaterialTheme.motionScheme.fastSpatialSpec()
    @Composable fun <T> effects(): FiniteAnimationSpec<T> = MaterialTheme.motionScheme.defaultEffectsSpec()
}

/** The one glide (DESIGN.md: glides settle, never rush): back to now, to a block, to a day. A spring that does not bounce. */
@Composable
fun rememberGlide(): AnimationSpec<Float> = remember { spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow) }

/**
 * The glide's way there, for anything that scrolls: more than a [step] away, it jumps to one step short first, then [move]s the
 * rest, so a long way is never a long rush. [jump] and [move] take the position to go to.
 */
suspend fun glide(from: Int, to: Int, step: Int, jump: suspend (Int) -> Unit, move: suspend (Int) -> Unit) {
    if (step > 0 && abs(to - from) > step) jump(if (to > from) to - step else to + step)
    move(to)
}

/** The haptic vocabulary: four, and nothing else vibrates. */
enum class Haptic(val type: HapticFeedbackType) {
    Start(HapticFeedbackType.LongPress), Tick(HapticFeedbackType.SegmentTick), Commit(HapticFeedbackType.Confirm), Reject(HapticFeedbackType.Reject)
}

/** Plays one of the four. The only place the app vibrates. */
@Composable
fun rememberHaptics(): (Haptic) -> Unit {
    val haptic = LocalHapticFeedback.current
    return remember(haptic) { { h: Haptic -> haptic.performHapticFeedback(h.type) } }
}

/**
 * One press, for everything you can press (DESIGN.md: every press looks the same): whether it is held now, which shapes
 * tighten by, and the settle its content shrinks by while held (read when drawing, [settles]).
 */
class Press internal constructor(val source: MutableInteractionSource, pressed: State<Boolean>, settle: State<Float>) {
    val pressed by pressed
    internal val settle by settle
}

@Composable
fun rememberPress(source: MutableInteractionSource? = null): Press {
    val s = source ?: remember { MutableInteractionSource() }
    val pressed = s.collectIsPressedAsState()
    val settle = animateFloatAsState(if (pressed.value) PRESSED_SCALE else 1f, Motion.fastSpatial(), label = "settle")
    return remember(s) { Press(s, pressed, settle) }
}

/** The content of something pressed settles a little smaller while held. */
fun Modifier.settles(press: Press): Modifier = graphicsLayer { scaleX = press.settle; scaleY = press.settle }

/** How much a pressed thing's content settles. */
private const val PRESSED_SCALE = 0.94f

/** The container of a thing in this state; `base` is its resting colour. */
@Composable
fun Look.container(base: Color): Color = when (this) {
    Look.SELECTED -> Ink.accent
    Look.NEEDS_YOU -> Ink.warm
    else -> base
}

/** Its content colour; `base` is the resting one. */
@Composable
fun Look.content(base: Color): Color = when (this) {
    Look.SELECTED -> Ink.onAccent
    Look.NEEDS_YOU -> Ink.onWarm
    else -> base
}

/** What a row's value is drawn in: the accent once it has changed. */
@Composable
fun Look.valueInk(): Color = when (this) {
    Look.CHANGED -> Ink.accent
    Look.SELECTED -> Ink.onAccent
    Look.NEEDS_YOU -> Ink.onWarm
    else -> Ink.quiet
}

/** Past, done, outside the month, unavailable: one fade. */
val Look.fade: Float get() = if (this == Look.STEPPED_BACK || this == Look.UNAVAILABLE) FADED else 1f

/**
 * Everything tappable that is not a button: a row, a pill, a block, a day, the date. Its shape is its kind's ([Corners]); a
 * state never changes it. One press (the shape tightens while held, the ripple, a light haptic), one way each state looks,
 * colours that settle instead of snapping, and one short pulse when it has just changed. An unavailable thing still answers a
 * tap, to say why.
 *
 * With [onHold], it also has the one hold (DESIGN.md, Interactions: finish it): a short press is still a tap; held, it fills from
 * the start edge with a start haptic and light ticks along the way; let go early and the fill drains back and nothing happens;
 * held to the end it commits, shows the tick (done), and then calls [onHold]. A screen reader gets the hold as a named action,
 * [holdLabel].
 */
@Composable
fun Tap(
    onClick: () -> Unit, modifier: Modifier = Modifier, look: Look = Look.REST, base: Color = Ink.group, baseContent: Color = Ink.main,
    shape: Shape = Corners.content, label: String? = null, onHold: (() -> Unit)? = null, holdLabel: String? = null,
    content: @Composable () -> Unit,
) {
    val haptic = rememberHaptics()
    val press = rememberPress()
    var held by remember { mutableStateOf(false) }
    val container by animateColorAsState(look.container(base), Motion.effects(), label = "container")
    val ink by animateColorAsState(look.content(baseContent), Motion.effects(), label = "content")
    val pulse = remember { Animatable(1f) }
    val spring = Motion.spatial<Float>()
    LaunchedEffect(look) { if (look == Look.JUST_HAPPENED) { pulse.animateTo(PULSE, spring); pulse.animateTo(1f, spring) } }

    val fill = remember { Animatable(0f) }
    var done by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val hold by rememberUpdatedState(onHold)
    val tap by rememberUpdatedState(onClick)
    LaunchedEffect(done) { if (done) { delay(DONE_SHOWN_MS); hold?.invoke(); done = false; fill.snapTo(0f) } }

    val outer = modifier.marksOrigin().graphicsLayer { scaleX = pulse.value; scaleY = pulse.value; alpha = look.fade }
        .then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier)
    val inner: @Composable () -> Unit = {
        Box(Modifier.drawWithContent {
            drawContent()
            if (fill.value > 0f) drawRect(ink.copy(alpha = FILL), size = size.copy(width = size.width * fill.value))
        }) {
            Box(Modifier.fade { if (done) 0f else 1f }) { content() }
            if (done) Box(Modifier.matchParentSize(), contentAlignment = Alignment.Center) { GlyphIcon(Glyph.CHECK) }
        }
    }
    if (onHold == null) Surface(
        onClick = { haptic(Haptic.Tick); onClick() }, modifier = outer, shape = if (press.pressed) Corners.pressed else shape,
        color = container, contentColor = ink, interactionSource = press.source, content = inner,
    ) else Surface(
        modifier = outer
            .pointerInput(Unit) {
                awaitEachGesture {
                    // Taken here, so the timeline under it does not also read the tap as one on empty time.
                    awaitFirstDown().consume()
                    held = true
                    var holding = false
                    val job = scope.launch {
                        delay(TAP_MS)
                        holding = true
                        haptic(Haptic.Start)
                        var ticks = 0
                        fill.runFor(HOLD_MS, 1f) { v ->
                            val step = (v * HOLD_TICKS).toInt()
                            if (step > ticks && v < 1f) { ticks = step; haptic(Haptic.Tick) }
                        }
                        haptic(Haptic.Commit)
                        done = true
                    }
                    val up = waitForUpOrCancellation()
                    up?.consume()
                    held = false
                    if (!done) {
                        job.cancel()
                        if (!holding && up != null) { haptic(Haptic.Tick); tap() }
                        else scope.launch { fill.animateTo(0f, tween(DRAIN_MS)) }
                    }
                }
            }
            .semantics {
                onClick(label = null) { tap(); true }
                if (holdLabel != null) customActions = listOf(CustomAccessibilityAction(holdLabel) { hold?.invoke(); true })
            },
        shape = if (held) Corners.pressed else shape, color = container, contentColor = ink, content = inner,
    )
}

/**
 * Runs a fill to [to] over [millis] of real time, calling [step] each frame. A fill that means time (a hold, the time left to
 * undo) keeps its pace with the phone's animations turned off, which would otherwise run it out at once.
 */
suspend fun Animatable<Float, AnimationVector1D>.runFor(millis: Int, to: Float, step: (Float) -> Unit = {}) {
    val from = value
    val start = withFrameMillis { it }
    var part = 0f
    while (part < 1f) {
        part = if (millis <= 0) 1f else ((withFrameMillis { it } - start).toFloat() / millis).coerceAtMost(1f)
        snapTo(from + (to - from) * part)
        step(value)
    }
}

/** How far Back has been dragged (0 to 1) while something can be closed. */
private val LocalBack = staticCompositionLocalOf<FloatState> { mutableFloatStateOf(0f) }

/**
 * The one Back rule (DESIGN.md): while something is [open], Back closes it, and dragging Back from the edge shrinks it first
 * ([shrinksWithBack]), so letting go is no surprise. With nothing open, Back is the phone's own: it leaves, showing where to.
 * [what] is what is open: something new opening starts at full size.
 */
@Composable
fun BackToClose(open: Boolean, what: Any?, onBack: () -> Unit, content: @Composable () -> Unit) {
    val drag = remember { mutableFloatStateOf(0f) }
    // Closed by Back, it folds away from where the drag left it; only what opens next starts again at full size.
    LaunchedEffect(what) { if (open) drag.floatValue = 0f }
    PredictiveBackHandler(open) { events ->
        try {
            events.collect { drag.floatValue = it.progress }
            onBack()
        } catch (e: CancellationException) {
            drag.floatValue = 0f
            throw e
        }
    }
    CompositionLocalProvider(LocalBack provides drag, content = content)
}

/** What Back would close shrinks toward [origin] (its fixed edge) as Back is dragged. */
@Composable
fun Modifier.shrinksWithBack(origin: TransformOrigin): Modifier {
    val drag = LocalBack.current
    return graphicsLayer {
        val s = 1f - BACK_SHRINK * drag.floatValue
        scaleX = s; scaleY = s; transformOrigin = origin
    }
}

/** How much smaller something is with Back dragged all the way. */
private const val BACK_SHRINK = 0.1f

/** A press shorter than this is a tap; longer, a hold begins. */
private const val TAP_MS = 250L
/** How long the hold takes to finish something, once it has begun. */
private const val HOLD_MS = 700
/** Light ticks along the way. */
private const val HOLD_TICKS = 3
private const val DRAIN_MS = 250
/** How long the tick shows before the finished thing leaves. */
private const val DONE_SHOWN_MS = 450L
/**
 * The one fill (DESIGN.md: a fill means progress): how strongly it tints whatever it fills, whether a hold, a block happening
 * now, or the time left to undo.
 */
const val FILL = 0.16f

/** How far a thing grows in its one pulse. */
private const val PULSE = 1.04f

/**
 * Where the last press was, in the window. What opens next grows from there (DESIGN.md: things grow from where they were asked
 * for). Plain, not state: it is read only when something opens, never drawn.
 */
object Origin { var point: Offset? = null }

/** Records this thing's place, so a press on it becomes the [Origin] of whatever it opens. It takes nothing from the press. */
@Composable
fun Modifier.marksOrigin(): Modifier {
    val box = remember { arrayOfNulls<Rect>(1) }
    return onGloballyPositioned { box[0] = it.boundsInWindow() }
        .pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false); box[0]?.let { Origin.point = it.center } } }
}

/** The point inside `box` nearest the last press: what grows there scales out from it. */
private fun pivotOf(box: Rect?, fromTop: Boolean): TransformOrigin {
    val edge = if (fromTop) 0f else 1f
    val p = Origin.point
    if (p == null || box == null || box.width <= 0f) return TransformOrigin(0.5f, edge)
    val x = ((p.x - box.left) / box.width).coerceIn(0f, 1f)
    val y = if (box.height <= 0f) edge else ((p.y - box.top) / box.height).coerceIn(0f, 1f)
    return TransformOrigin(x, y)
}

/**
 * Everything that comes and goes does it this one way: it fades and unfolds, and leaves the way it came. With [grow], it also
 * scales out of where it was asked for ([Origin]) and back into it; [sideways] in a row.
 */
@Composable
fun Appear(visible: Boolean, fromTop: Boolean = false, grow: Boolean = false, sideways: Boolean = false, content: @Composable () -> Unit) {
    val edge = if (fromTop) Alignment.Top else Alignment.Bottom
    val box = remember { arrayOfNulls<Rect>(1) }
    val pivot = remember { arrayOf(TransformOrigin(0.5f, if (fromTop) 0f else 1f)) }
    if (grow && visible) pivot[0] = pivotOf(box[0], fromTop)
    val scaling = Motion.spatial<Float>()
    // In a row, the neighbours make room sideways; anywhere else it unfolds from its edge.
    val enter = fadeIn(Motion.effects()) + if (sideways) expandHorizontally(Motion.spatial()) else expandVertically(Motion.spatial(), expandFrom = edge)
    val exit = fadeOut(Motion.effects()) + if (sideways) shrinkHorizontally(Motion.spatial()) else shrinkVertically(Motion.spatial(), shrinkTowards = edge)
    Box(if (grow) Modifier.fillMaxWidth().onGloballyPositioned { box[0] = it.boundsInWindow() } else Modifier) {
        AnimatedVisibility(
            visible,
            enter = if (grow) enter + scaleIn(scaling, GROW_FROM, pivot[0]) else enter,
            exit = if (grow) exit + scaleOut(scaling, GROW_FROM, pivot[0]) else exit,
        ) { content() }
    }
}

/** One pulse whenever `key` changes after the first time: a count that changed, a pill that grew. */
@Composable
fun Modifier.pulseOn(key: Any?): Modifier {
    val pulse = remember { Animatable(1f) }
    val spring = Motion.spatial<Float>()
    var seen by remember { mutableStateOf(false) }
    LaunchedEffect(key) { if (seen) { pulse.animateTo(PULSE, spring); pulse.animateTo(1f, spring) } else seen = true }
    return graphicsLayer { scaleX = pulse.value; scaleY = pulse.value }
}

/**
 * One thing in a place replaced by another (the dock by what it grows into), with the same motion. With [grow], the new one
 * scales out of where it was asked for ([Origin]), and the old one back into where it came from.
 */
@Composable
fun <T> Swap(target: T, key: (T) -> Any? = { it }, grow: Boolean = false, content: @Composable (T) -> Unit) {
    val fade = Motion.effects<Float>()
    val size = Motion.spatial<IntSize>()
    val scaling = Motion.spatial<Float>()
    val box = remember { arrayOfNulls<Rect>(1) }
    val pivots = remember { HashMap<Any?, TransformOrigin>() }
    AnimatedContent(
        target, if (grow) Modifier.fillMaxWidth().onGloballyPositioned { box[0] = it.boundsInWindow() } else Modifier,
        contentKey = key,
        transitionSpec = {
            val enter = fadeIn(fade) + expandVertically(size)
            val exit = fadeOut(fade) + shrinkVertically(size)
            if (!grow) enter togetherWith exit
            else {
                val from = pivotOf(box[0], fromTop = false).also { pivots[key(targetState)] = it }
                val back = pivots[key(initialState)] ?: from
                (enter + scaleIn(scaling, GROW_FROM, from)) togetherWith (exit + scaleOut(scaling, GROW_FROM, back))
            }
        },
        label = "swap",
    ) { content(it) }
}

/**
 * One thing replaced by the next in an order (a day by the next day, a month by the next month): the new one slides in from
 * the side it lies on, the old one out the other way, so change goes the way it was asked for. [order] places each; [key]
 * says when it is a different thing at all, so a change within the same thing (a status line's minute) does not slide.
 */
@Composable
fun <T> Slide(target: T, order: (T) -> Long, key: (T) -> Any? = order, content: @Composable (T) -> Unit) {
    val move = Motion.spatial<IntOffset>()
    val fade = Motion.effects<Float>()
    AnimatedContent(
        target, contentKey = key,
        transitionSpec = {
            val forward = order(targetState) > order(initialState)
            (slideInHorizontally(move) { w -> if (forward) w else -w } + fadeIn(fade)) togetherWith
                (slideOutHorizontally(move) { w -> if (forward) -w else w } + fadeOut(fade)) using SizeTransform(clip = true)
        },
        label = "slide",
    ) { content(it) }
}

/**
 * When a container opens, its rows come in one after another, once: the cause is the opening. Nothing comes in again on a
 * later change.
 */
@Composable
fun Modifier.staggerIn(index: Int): Modifier {
    val shown = remember { Animatable(0f) }
    val spring = Motion.spatial<Float>()
    val lift = with(LocalDensity.current) { Space.S.toPx() }
    LaunchedEffect(Unit) { delay(index.coerceAtMost(STAGGER_MAX) * STAGGER_MS); shown.animateTo(1f, spring) }
    return graphicsLayer { alpha = shown.value; translationY = (1f - shown.value) * lift }
}

private const val STAGGER_MS = 30L
private const val STAGGER_MAX = 8

/** A refused press: the thing shakes once, sideways, whenever `key` changes (DESIGN.md: a refused press shakes). */
@Composable
fun Modifier.shake(key: Int): Modifier {
    val offset = remember { Animatable(0f) }
    val reach = with(LocalDensity.current) { Space.S.toPx() }
    LaunchedEffect(key) {
        if (key == 0) return@LaunchedEffect
        for (x in listOf(reach, -reach, reach / 2, -reach / 2, 0f)) offset.animateTo(x, tween(SHAKE_STEP_MS))
    }
    return graphicsLayer { translationX = offset.value }
}

private const val SHAKE_STEP_MS = 45

/** Something new grows out of where it was asked for: it starts small and settles to its size, once, when it first appears. */
@Composable
fun Modifier.growIn(): Modifier {
    val grow = remember { Animatable(GROW_FROM) }
    val spring = Motion.spatial<Float>()
    LaunchedEffect(Unit) { grow.animateTo(1f, spring) }
    return graphicsLayer { scaleX = grow.value; scaleY = grow.value; alpha = ((grow.value - GROW_FROM) / (1f - GROW_FROM)).coerceIn(0f, 1f) }
}

private const val GROW_FROM = 0.6f

/** Busy: Material's loading indicator, inside the thing that was touched. */
@Composable
fun Busy(color: Color, modifier: Modifier = Modifier) = LoadingIndicator(modifier.size(Measure.Icon + Space.S), color = color)

/** The one line shown where there is nothing. */
@Composable
fun Empty(text: String, modifier: Modifier = Modifier) = Txt(text, Role.Quiet, modifier)

/** Which way the one chevron points: on to something, opens below, closes up. */
enum class Chevron(val turn: Float) { Forward(0f), Down(90f), Up(270f) }

/** The chevron turns to its new way rather than flipping: opening and closing are the same motion, both ways. */
@Composable
fun ChevronIcon(way: Chevron) {
    val turn by animateFloatAsState(way.turn, Motion.fastSpatial(), label = "chevron")
    GlyphIcon(Glyph.CHEVRON, Ink.quiet, turn = { turn })
}
