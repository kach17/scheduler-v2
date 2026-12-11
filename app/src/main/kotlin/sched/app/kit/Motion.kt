@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package sched.app.kit

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.abs
import kotlinx.coroutines.delay
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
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
import android.provider.Settings
import androidx.compose.ui.platform.LocalContext

/*
 * Motion (BLUEPRINT: motion): the theme's springs, the one way to appear, swap and slide, the one glide, and where things
 * grow from.
 */

/**
 * The motion vocabulary (BLUEPRINT: motion): the theme's expressive spring scheme. Spatial springs move size, position
 * and shape; effect springs move colour and fade. Compose follows the phone's animation scale, so reduced motion settles at once.
 */
/**
 * Motion is read when drawing, never while composing (BLUEPRINT: performance): a value that changes every frame then only repaints,
 * instead of rebuilding everything under it. Every moving fade, turn and changing shape goes through these; tools/scan.sh
 * keeps Compose's own alpha, rotate and scale out.
 */
fun Modifier.fade(alpha: () -> Float): Modifier = graphicsLayer { this.alpha = alpha() }
fun Modifier.turned(degrees: () -> Float): Modifier = graphicsLayer { rotationZ = degrees() }
fun Modifier.clipTo(shape: () -> Shape): Modifier = graphicsLayer { this.shape = shape(); clip = true }

object Motion {
    /**
     * The theme's expressive spatial springs, which bounce: only for a press and what answers a press directly (the shape
     * tightening, a pulse, a dragged thing springing back, the mic following the voice). Everything else settles ([settle]).
     */
    @Composable fun <T> press(): FiniteAnimationSpec<T> = MaterialTheme.motionScheme.defaultSpatialSpec()
    @Composable fun <T> pressFast(): FiniteAnimationSpec<T> = MaterialTheme.motionScheme.fastSpatialSpec()
    @Composable fun <T> effects(): FiniteAnimationSpec<T> = MaterialTheme.motionScheme.defaultEffectsSpec()
    /** Leaving: quicker and simpler than arriving, with no bounce, so closing feels instant. */
    @Composable fun <T> leave(): FiniteAnimationSpec<T> = MaterialTheme.motionScheme.fastEffectsSpec()
    /**
     * Anything that moves or resizes without being pressed (something growing in, a row folding away, a day sliding, rows coming
     * in): the theme's spatial pace without its bounce. Only presses bounce (BLUEPRINT: motion): a bouncing size is briefly
     * smaller than what it holds and cuts it, and a bouncing slide reads as a wobble.
     */
    fun <T> settle(): FiniteAnimationSpec<T> = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = SETTLE_STIFFNESS)

    /** The phone's animations are turned off: what would move all the time (the capture light breathing) stays still. */
    @Composable fun still(): Boolean {
        val resolver = LocalContext.current.contentResolver
        return remember { Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
    }
}

/** The one glide (BLUEPRINT: motion): back to now, to a block, to a day. A spring that does not bounce. */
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


/** How far a thing grows in its one pulse. */
internal const val PULSE = 1.04f

/**
 * Where the last press was, in the window. What opens next grows from there (BLUEPRINT.md, The parts: things grow from where they were asked
 * for). Plain, not state: it is read only when something opens, never drawn.
 */
object Origin { var point: Offset? = null }

/** Records this thing's place, so a press on it becomes the [Origin] of whatever it opens. It takes nothing from the press. */
@Composable
fun Modifier.marksOrigin(): Modifier {
    val box = remember { arrayOfNulls<Rect>(1) }
    return onGloballyPositioned { box[0] = it.boundsInWindow() }
        // Gesture: PRESS_ORIGIN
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
 * Everything that comes and goes does it this one way: it fades and unfolds, and leaves the way it came, only quicker and
 * without the bounce. With [grow], it also scales out of where it was asked for ([Origin]) and back into it; [sideways] in a row.
 */
@Composable
fun Appear(
    visible: Boolean, fromTop: Boolean = false, grow: Boolean = false, sideways: Boolean = false, onHidden: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val edge = if (fromTop) Alignment.Top else Alignment.Bottom
    val box = remember { arrayOfNulls<Rect>(1) }
    val pivot = remember { arrayOf(TransformOrigin(0.5f, if (fromTop) 0f else 1f)) }
    // Coming back (closing what was over it), it grows from where it first grew, not from the last press.
    if (grow && visible && !LocalReturn.current) pivot[0] = pivotOf(box[0], fromTop)
    val state = remember { MutableTransitionState(visible) }
    state.targetState = visible
    // Gone once it has finished leaving: what closes after it (the capture window) waits for the motion.
    val hidden by rememberUpdatedState(onHidden)
    val seen = remember { booleanArrayOf(visible) }
    if (state.currentState) seen[0] = true
    LaunchedEffect(state.isIdle, state.currentState) { if (seen[0] && state.isIdle && !state.currentState) hidden?.invoke() }
    val scaling = Motion.settle<Float>()
    // In a row, the neighbours make room sideways; anywhere else it unfolds from its edge. Never clipped: the fade covers the
    // in-between, and a shadow or a ring drawn outside the box stays whole.
    val enter = fadeIn(Motion.effects()) +
        if (sideways) expandHorizontally(Motion.settle(), clip = false) else expandVertically(Motion.settle(), expandFrom = edge, clip = false)
    val exit = fadeOut(Motion.leave()) +
        if (sideways) shrinkHorizontally(Motion.leave(), clip = false) else shrinkVertically(Motion.leave(), shrinkTowards = edge, clip = false)
    Box(if (grow) Modifier.fillMaxWidth().onGloballyPositioned { box[0] = it.boundsInWindow() } else Modifier) {
        AnimatedVisibility(
            state,
            enter = if (grow) enter + scaleIn(scaling, GROW_FROM, pivot[0]) else enter,
            exit = if (grow) exit + scaleOut(Motion.leave(), GROW_FROM, pivot[0]) else exit,
        ) { content() }
    }
}

/**
 * True while what shows is coming back (what was over it closed), not opening anew: it returns from where it first grew, and
 * its rows do not come in again. The shell provides it from the place it is moving to.
 */
val LocalReturn = compositionLocalOf { false }

/**
 * A screen of its own replacing another (the day, settings, first run): the old one fades out as the new one fades in and
 * settles to its size, and back the same way.
 */
@Composable
fun <T> Through(target: T, content: @Composable (T) -> Unit) {
    val fade = Motion.effects<Float>()
    val scaling = Motion.settle<Float>()
    AnimatedContent(
        target,
        transitionSpec = { (fadeIn(fade) + scaleIn(scaling, THROUGH_FROM)) togetherWith fadeOut(fade) using SizeTransform(clip = false) },
        label = "through",
    ) { content(it) }
}

/** How small a screen of its own starts as it comes in. */
private const val THROUGH_FROM = 0.92f

/** One pulse whenever `key` changes after the first time: a count that changed, a pill that grew. */
@Composable
fun Modifier.pulseOn(key: Any?): Modifier {
    val pulse = remember { Animatable(1f) }
    val spring = Motion.press<Float>()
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
    val size = Motion.settle<IntSize>()
    val leave = Motion.leave<IntSize>()
    val scaling = Motion.settle<Float>()
    val box = remember { arrayOfNulls<Rect>(1) }
    val pivots = remember { HashMap<Any?, TransformOrigin>() }
    val returning = LocalReturn.current
    AnimatedContent(
        target, if (grow) Modifier.fillMaxWidth().onGloballyPositioned { box[0] = it.boundsInWindow() } else Modifier,
        contentKey = key,
        transitionSpec = {
            // Never clipped, never bouncing: the fade covers the in-between, and shadows and rings stay whole.
            val enter = fadeIn(fade) + expandVertically(size, clip = false)
            val exit = fadeOut(fade) + shrinkVertically(leave, clip = false)
            val sizing = SizeTransform(clip = false) { _, _ -> size }
            if (!grow) enter togetherWith exit using sizing
            else {
                // Coming back, it grows from where it first grew; opening anew, from the press.
                val from = pivots[key(targetState)].takeIf { returning } ?: pivotOf(box[0], fromTop = false).also { pivots[key(targetState)] = it }
                val back = pivots[key(initialState)] ?: from
                (enter + scaleIn(scaling, GROW_FROM, from)) togetherWith (exit + scaleOut(scaling, GROW_FROM, back)) using sizing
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
    val move = Motion.settle<IntOffset>()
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
    val spring = Motion.settle<Float>()
    val lift = with(LocalDensity.current) { Space.S.toPx() }
    // Once per opening: coming back to a list, its rows are simply there.
    val returning = LocalReturn.current
    LaunchedEffect(Unit) { if (returning) shown.snapTo(1f) else { delay(index.coerceAtMost(STAGGER_MAX) * STAGGER_MS); shown.animateTo(1f, spring) } }
    return graphicsLayer { alpha = shown.value; translationY = (1f - shown.value) * lift }
}

private const val STAGGER_MS = 30L
private const val STAGGER_MAX = 8


/** Something new grows out of where it was asked for: it starts small and settles to its size, once, when it first appears. */
@Composable
fun Modifier.growIn(): Modifier {
    val grow = remember { Animatable(GROW_FROM) }
    val spring = Motion.settle<Float>()
    LaunchedEffect(Unit) { grow.animateTo(1f, spring) }
    return graphicsLayer { scaleX = grow.value; scaleY = grow.value; alpha = ((grow.value - GROW_FROM) / (1f - GROW_FROM)).coerceIn(0f, 1f) }
}

private const val GROW_FROM = 0.6f

/**
 * The one way a thing changes size in place (a label coming or going, a row folding away): smooth, without a bounce. It clips
 * what it holds while it changes, so anything drawn outside (a shadow, a ring) goes before it in the modifier chain.
 */
@Composable
fun Modifier.resizes(): Modifier = animateContentSize(Motion.settle())

/** The spatial pace of what settles, as the theme's default spatial spring, without its bounce. */
private const val SETTLE_STIFFNESS = 380f
