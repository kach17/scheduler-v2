package sched.app.kit

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * Gestures (BLUEPRINT: gestures, presses, haptics): everything that moves with the finger, in one place. The one table of what
 * each place takes; the shared numbers (Feel); the four haptics; a press and the one hold; the one drag rule (Pull) and
 * dragging a container closed; Back and its preview. What moves on its own is the motion's (Motion.kt).
 */

/**
 * Every gesture the app takes, where it is taken, and what wins when two could (BLUEPRINT: gestures). Each handler in the code
 * names its row (`Gesture: NAME`); tools/scan.sh fails on a handler that names none, or a row no handler names.
 */
enum class Gesture(val where: String, val wins: String) {
    TAP("anything pressed: buttons, rows, blocks, the title, the count", "a hold, once the press passes 250 ms on what can be held"),
    HOLD("anything that can be finished, wherever it shows (a block, a to-do row, a row of an answer): it fills over 700 ms, then finishes", "a scroll that moved before the hold began"),
    MIC("the mic: press to listen, let go after a hold to send, tap to listen until silence, slide off to cancel", "everything: the mic keeps the finger until it lifts"),
    TAP_EMPTY("empty time on the timeline: a new block there", "a block under the finger takes the tap"),
    TAP_DAY_TO_CLOSE("the day while something is open over it: closes that", "everything on the day: nothing under it acts"),
    TAP_OUTSIDE("the capture screen around the dock: closes it", "the dock and what it grew into"),
    SWIPE_DAY("the day, sideways: the next or previous day", "a vertical scroll that started first"),
    SWIPE_MONTH("the month, sideways: the next or previous month", "a day tapped"),
    SCROLL("the timeline, a sheet's list, the top panel, a screen of its own", "a sideways swipe that started first"),
    DRAG_CLOSE("a container back toward its edge: a sheet's handle down, a panel's handle up, the capture dock down; past two touch heights a tick, and letting go closes it; short of it, it settles back", "the container's own scroll, which only its content takes"),
    SWIPE_MESSAGE("a message, sideways: past two touch heights it goes, short of it it settles back", "its button takes a tap"),
    BACK("Back from the edge: previews what is open and closes it", "every other gesture"),
    PRESS_ORIGIN("any press, passively: where it lands is where what it opens grows from", "nothing: it takes nothing from the press"),
}

/**
 * The numbers the gestures share, set once (BLUEPRINT: gestures): what counts as a hold, how long a hold takes to finish
 * something, and how far a drag goes before letting go acts. Nothing else decides these.
 */
object Feel {
    /** A press shorter than this is a tap; longer, a hold: the mic's hold-to-send and a block's hold to finish alike. */
    const val HOLD_AFTER_MS = 250L
    /** How long a hold takes to finish something, once it has begun. */
    const val FINISH_MS = 700
    /** How far, in touch heights, a drag goes before letting go acts: closing a container, swiping a message away. */
    const val DRAG_TOUCHES = 2f
    /** How much of a drag what stays in place follows (the mic slid off, a month swiped): an elastic, seen to give, never leaving. */
    const val ELASTIC = 0.35f
    /** Holding the mic this long in silence is hesitating: the one moment the line says how to cancel. */
    const val HESITATE_MS = 1_000L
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
 * One press, for everything you can press (BLUEPRINT: presses): whether it is held now, which shapes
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
    val settle = animateFloatAsState(if (pressed.value) PRESSED_SCALE else 1f, Motion.pressFast(), label = "settle")
    return remember(s) { Press(s, pressed, settle) }
}

/**
 * A pressed button in a shared row widens while held and its neighbours make room, on the fast press spring: its share of the
 * width ([ButtonRow]).
 */
@Composable
fun rememberWiden(press: Press): State<Float> = animateFloatAsState(if (press.pressed) PRESSED_SHARE else 1f, Motion.pressFast(), label = "share")

/** How much wider a pressed button in a shared row grows while its neighbours make room. */
private const val PRESSED_SHARE = 1.25f

/** A pressed button's corners, in percent: from [round] toward [pressed] while held, on the fast press spring ([Corners.button]). */
@Composable
fun rememberCorner(held: Boolean, round: Int, pressed: Int): State<Int> = animateIntAsState(if (held) pressed else round, Motion.pressFast(), label = "corner")

/** The content of something pressed settles a little smaller while held. */
fun Modifier.settles(press: Press): Modifier = graphicsLayer { scaleX = press.settle; scaleY = press.settle }

/** How much a pressed thing's content settles. */
private const val PRESSED_SCALE = 0.94f

/**
 * The one hold (BLUEPRINT: touches), for anything that can be finished wherever it shows: a short press is still a tap
 * ([onTap]); held past [Feel.HOLD_AFTER_MS], it [fill]s from the start edge with a start haptic and light ticks along the way;
 * let go early and the fill drains back and nothing happens; held to the end it commits, shows as [done] for a moment, and
 * then [onHold] runs. [held] while the finger is down. Put [gesture] on what is held.
 */
@Stable
class Hold internal constructor(val fill: () -> Float, done: State<Boolean>, held: State<Boolean>, val gesture: Modifier) {
    val done by done
    val held by held
}

@Composable
fun rememberHold(onTap: () -> Unit, onHold: () -> Unit): Hold {
    val haptic = rememberHaptics()
    val fill = remember { Animatable(0f) }
    val done = remember { mutableStateOf(false) }
    val held = remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val hold by rememberUpdatedState(onHold)
    val tap by rememberUpdatedState(onTap)
    LaunchedEffect(done.value) { if (done.value) { delay(DONE_SHOWN_MS); hold(); done.value = false; fill.snapTo(0f) } }
    // Gesture: TAP, HOLD
    val gesture = Modifier.pointerInput(Unit) {
        awaitEachGesture {
            // Taken here, so the timeline under it does not also read the tap as one on empty time.
            awaitFirstDown().consume()
            held.value = true
            var holding = false
            val job = scope.launch {
                delay(Feel.HOLD_AFTER_MS)
                holding = true
                haptic(Haptic.Start)
                var ticks = 0
                fill.runFor(Feel.FINISH_MS, 1f) { v ->
                    val step = (v * HOLD_TICKS).toInt()
                    if (step > ticks && v < 1f) { ticks = step; haptic(Haptic.Tick) }
                }
                haptic(Haptic.Commit)
                done.value = true
            }
            val up = waitForUpOrCancellation()
            up?.consume()
            held.value = false
            if (!done.value) {
                job.cancel()
                if (!holding && up != null) { haptic(Haptic.Tick); tap() }
                else scope.launch { fill.animateTo(0f, tween(DRAIN_MS)) }
            }
        }
    }
    return remember { Hold({ fill.value }, done, held, gesture) }
}

/** Light ticks along the way. */
private const val HOLD_TICKS = 3
private const val DRAIN_MS = 250
/** How long the tick shows before the finished thing leaves. */
private const val DONE_SHOWN_MS = 450L

/** How far Back has been dragged (0 to 1) while something can be closed. */
private val LocalBack = staticCompositionLocalOf<FloatState> { mutableFloatStateOf(0f) }

/**
 * The one Back rule (BLUEPRINT: containers): while something is [open], Back closes it, and dragging Back from the edge shrinks it first
 * ([shrinksWithBack]), so letting go is no surprise. With nothing open, Back is the phone's own: it leaves, showing where to.
 * [what] is what is open: something new opening starts at full size.
 */
@Composable
fun BackToClose(open: Boolean, what: Any?, onBack: () -> Unit, content: @Composable () -> Unit) {
    val drag = remember { mutableFloatStateOf(0f) }
    // Closed by Back, it folds away from where the drag left it; only what opens next starts again at full size.
    LaunchedEffect(what) { if (open) drag.floatValue = 0f }
    // Gesture: BACK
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

/**
 * What Back would close shrinks as Back is dragged: toward what it grew from ([LocalGrownFrom]), so the preview starts the way
 * home, or else toward [origin], its fixed edge. Only through [container].
 */
@Composable
internal fun Modifier.shrinksWithBack(origin: TransformOrigin): Modifier {
    val drag = LocalBack.current
    val grownFrom = LocalGrownFrom.current
    return graphicsLayer {
        val s = 1f - BACK_SHRINK * drag.floatValue
        scaleX = s; scaleY = s; transformOrigin = grownFrom[0] ?: origin
    }
}

/** How much smaller something is with Back dragged all the way. */
private const val BACK_SHRINK = 0.1f

/** Which way a drag may go: toward a container's edge only, either way along one line, or anywhere (the mic). */
enum class Way { DOWN, UP, SIDEWAYS, ANYWHERE }

/**
 * The one drag rule (BLUEPRINT: touches), for everything that is dragged: a container toward its edge, a message sideways, the
 * month, the mic slid off. It follows the finger; crossing [at] gives a tick either way, so the point is felt before letting go;
 * let go past it, it acts and stays where it was let go; short of it, it springs back. [offset] is read when drawing, so
 * following the finger rebuilds nothing; [past] changes only at the point.
 */
@Stable
class Pull internal constructor(
    /** The point, in pixels from rest. */
    val at: Float, private val way: Way, private val haptic: (Haptic) -> Unit, private val settle: AnimationSpec<Float>,
    private val scope: CoroutineScope,
) {
    var offset by mutableStateOf(Offset.Zero); private set
    var past by mutableStateOf(false); private set
    /** 0 at rest, 1 at the point. */
    val progress: Float get() = (offset.getDistance() / at).coerceIn(0f, 1f)
    private var moving: Job? = null

    /** The finger moved [by]: followed along its way; true when it just crossed the point. */
    fun drag(by: Offset): Boolean {
        moving?.cancel()
        val o = offset + by
        offset = when (way) {
            Way.DOWN -> Offset(0f, o.y.coerceAtLeast(0f))
            Way.UP -> Offset(0f, o.y.coerceAtMost(0f))
            Way.SIDEWAYS -> Offset(o.x, 0f)
            Way.ANYWHERE -> o
        }
        val now = offset.getDistance() > at
        if (now == past) return false
        past = now
        haptic(Haptic.Tick)
        return true
    }

    /** Let go: past the point, [onPast]; short of it, back to rest. */
    fun release(onPast: () -> Unit) = if (past) onPast() else back()

    /** Back to rest, springing from wherever it is. */
    fun back() {
        past = false
        val from = offset
        moving = scope.launch { animate(1f, 0f, animationSpec = settle) { v, _ -> offset = from * v } }
    }

    /** At rest at once: what it moved has been replaced (a month turned). */
    fun reset() { moving?.cancel(); past = false; offset = Offset.Zero }

    /** On along the way it was dragged, to twice the point, with [spec]; then [then] (a message swiped off). */
    fun away(spec: AnimationSpec<Float>, then: () -> Unit) {
        val from = offset
        val to = if (from == Offset.Zero) from else from * (at * 2 / from.getDistance())
        moving = scope.launch { animate(0f, 1f, animationSpec = spec) { v, _ -> offset = from + (to - from) * v }; then() }
    }
}

/** A [Pull] that acts at [at] pixels, by default the one point for every drag ([dragPoint]); a new [key] starts it at rest. */
@Composable
fun rememberPull(way: Way, at: Float = dragPoint(), key: Any? = null): Pull {
    val haptic = rememberHaptics()
    val settle = Motion.press<Float>()
    val scope = rememberCoroutineScope()
    return remember(at, way, key) { Pull(at, way, haptic, settle, scope) }
}

/** How far a drag goes before letting go acts, in pixels: [Feel.DRAG_TOUCHES] touch heights. */
@Composable
fun dragPoint(): Float = with(LocalDensity.current) { Measure.Touch.toPx() * Feel.DRAG_TOUCHES }

/** A container dragged back toward its edge: [follows] goes on the container, [handle] on what the finger takes. */
class DragClose(val follows: Modifier, val handle: Modifier)

/**
 * Dragging a container back toward its [edge] closes it (BLUEPRINT: containers), the same for a sheet, a panel and the capture
 * dock, by the one drag rule ([Pull]). Null [onClose]: it cannot be dragged.
 */
@Composable
fun rememberDragClose(edge: Edge, onClose: (() -> Unit)?): DragClose {
    // Toward its edge only: down for what lives at the bottom, up for what lives at the top.
    val pull = rememberPull(if (edge == Edge.TOP) Way.UP else Way.DOWN)
    val close by rememberUpdatedState(onClose)
    val state = rememberDraggableState { d -> pull.drag(Offset(0f, d)) }
    // Gesture: DRAG_CLOSE
    val handle = if (onClose == null) Modifier else Modifier.draggable(
        state = state, orientation = Orientation.Vertical, onDragStopped = { pull.release { close?.invoke() } },
    )
    return DragClose(Modifier.offset { IntOffset(0, pull.offset.y.roundToInt()) }, handle)
}
