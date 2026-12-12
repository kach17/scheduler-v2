@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalSharedTransitionApi::class)

package sched.app.kit

import androidx.compose.animation.AnimatedContent
import java.lang.ref.WeakReference
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.roundToInt
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.layout.offset
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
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
    /** Leaving, for size and place: the theme's fast spatial pace without its bounce, so what closes moves as quickly as it fades. */
    fun <T> leaveMove(): FiniteAnimationSpec<T> = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = LEAVE_STIFFNESS)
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
 * What was pressed last (BLUEPRINT.md, The parts: things grow from where they were asked for). Two kinds of opening, two answers:
 * a button opens something that grows from it ([source]: asked where it is when needed, never tracked), and an item becomes its
 * detail ([becoming]: a block or a row turning into its form, the framework's shared element, [becomes]). Nothing here costs
 * anything until a press: cost follows what is happening, not what exists (BLUEPRINT: performance).
 */
object Origin {
    /** Where the last press was, in the window. */
    var point: Offset? = null
    /**
     * What the last press grows things from: where it is now, asked only while something opens or closes. It holds the thing
     * pressed weakly, so a screen that has closed is never kept alive by it (BLUEPRINT: lifetimes).
     */
    var source: (() -> Rect?)? = null
    /** The item the last press turns into its detail, if it was one. */
    var becoming: Any? = null

    /** A press outside the app opened it (the widget's mic, its to-do count), at [r] on the screen: what opens grows from there. */
    fun pressedOutside(r: Rect) { source = { r }; becoming = null; point = r.center }
}

/**
 * Makes a press on this thing the [Origin] of whatever it opens; with [becoming], the item that turns into what it opens. It takes
 * nothing from the press and does nothing until one: no work as it is laid out or scrolled.
 */
fun Modifier.marksOrigin(becoming: Any? = null): Modifier = this then OriginElement(becoming)

private data class OriginElement(val becoming: Any?) : ModifierNodeElement<OriginNode>() {
    override fun create() = OriginNode(becoming)
    override fun update(node: OriginNode) { node.becoming = becoming }
}

/**
 * A pressable thing's part in [Origin]: on a press it hands itself over; asked later, it says where it is now (a thing that has
 * left the screen answers with where it was last seen, so what it opened can still close into that place).
 */
private class OriginNode(var becoming: Any?) : Modifier.Node(), PointerInputModifierNode {
    private var last: Rect? = null

    fun place(): Rect? {
        if (isAttached) requireLayoutCoordinates().takeIf { it.isAttached }?.let { last = it.boundsInWindow() }
        return last
    }

    // Gesture: PRESS_ORIGIN
    override fun onPointerEvent(pointerEvent: PointerEvent, pass: PointerEventPass, bounds: IntSize) {
        if (pass != PointerEventPass.Initial || pointerEvent.type != PointerEventType.Press) return
        val b = becoming
        if (b != null) { Origin.becoming = b; Origin.source = null } else { Origin.becoming = null; Origin.source = Pressed(this)::place }
        Origin.point = place()?.center
    }

    override fun onCancelPointerInput() {}
}

/** A pressed thing, held weakly: where it is while it is there, and where it was last seen once it has gone. */
private class Pressed(node: OriginNode) {
    private val node = WeakReference(node)
    private var last: Rect? = node.place()
    fun place(): Rect? = node.get()?.place()?.also { last = it } ?: last
}

/** The one space in which an item can become its detail ([SharedSpace]); none outside it. */
val LocalShared = staticCompositionLocalOf<SharedTransitionScope?> { null }
/** The coming and going this content is part of (from [Appear] and [Swap]), for an item becoming its detail. */
val LocalShownScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/** Where items can become their details: around a whole screen, so a block on the day and its form at the foot share it. */
@Composable
fun SharedSpace(content: @Composable () -> Unit) = SharedTransitionLayout { CompositionLocalProvider(LocalShared provides this) { content() } }

/**
 * An item becoming its detail (M3's container transform, by the framework's shared element): the same [key] on the item and on
 * what it opens, and as one leaves and the other comes, one turns into the other, drawn above everything on the way, and back
 * again wherever the item is by then (a block saved at a new time closes into its new place). Only the one becoming shows it:
 * the item is hidden while its detail is open. Null [key], or outside a [SharedSpace]: nothing.
 */
@Composable
fun Modifier.becomes(key: Any?): Modifier {
    val shared = LocalShared.current
    val shown = LocalShownScope.current
    if (key == null || shared == null || shown == null) return this
    return with(shared) {
        this@becomes.sharedBounds(
            rememberSharedContentState(key), shown, enter = fadeIn(Motion.effects()), exit = fadeOut(Motion.leave()),
            boundsTransform = BoundsTransform { _, _ -> Motion.settle() }, resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds,
        )
    }
}

/**
 * Where what is open grew from, inside it (0 to 1 each way): Back's preview shrinks it toward there ([container]), so dragging
 * Back starts the way home. Set while it is drawn; empty when it grew from its edge.
 */
val LocalGrownFrom = staticCompositionLocalOf<Array<TransformOrigin?>> { arrayOf(null) }

/**
 * The container transform (M3: what you press becomes what opens): the container starts as the thing pressed, [from] (in the
 * window), and stretches into its own place as [progress] goes to 1; closing, it shrinks back into it, wherever that is by
 * then. Its contents are revealed, never stretched. With nothing to grow from (gone, off the screen), it does nothing, and the
 * caller unfolds it from its edge instead.
 */
@Composable
private fun Modifier.transformed(progress: () -> Float, from: () -> Rect?, grownFrom: Array<TransformOrigin?>): Modifier {
    val self = remember { arrayOfNulls<Rect>(1) }
    val window = LocalWindowInfo.current.containerSize
    val round = with(LocalDensity.current) { Space.L.toPx() }
    return onGloballyPositioned { self[0] = it.boundsInWindow() }.graphicsLayer {
        val s = self[0]
        val f = onScreen(from(), window)
        if (s == null || f == null || s.width <= 0f || s.height <= 0f) { grownFrom[0] = null; return@graphicsLayer }
        grownFrom[0] = TransformOrigin(((f.center.x - s.left) / s.width).coerceIn(0f, 1f), ((f.center.y - s.top) / s.height).coerceIn(0f, 1f))
        val p = progress().coerceIn(0f, 1f)
        if (p >= 1f) return@graphicsLayer
        val q = 1f - p
        translationX = (f.left - s.left) * q
        translationY = (f.top - s.top) * q
        shape = Revealed(f.width + (s.width - f.width) * p, f.height + (s.height - f.height) * p, minOf(round, f.height / 2) * q)
        clip = true
    }
}

/** A place in the window, if any of it is on the screen. */
private fun onScreen(r: Rect?, window: IntSize): Rect? =
    r?.takeIf { it.width > 0f && it.height > 0f && it.overlaps(Rect(0f, 0f, window.width.toFloat(), window.height.toFloat())) }

/** Whether something opening or closing now has a thing on the screen to grow from or return into. */
private fun canTransform(source: (() -> Rect?)?, window: IntSize): Boolean = onScreen(source?.invoke(), window) != null

/** The part of a container shown while it transforms: its top-start corner, [w] by [h], rounded by [r]. */
private class Revealed(private val w: Float, private val h: Float, private val r: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density) =
        Outline.Rounded(RoundRect(0f, 0f, w, h, CornerRadius(r)))
}

/** The transform's progress, from this content's own coming and going: 0 before it enters and after it leaves. */
@Composable
private fun AnimatedVisibilityScope.shown(): State<Float> = transition.animateFloat(
    transitionSpec = { if (targetState == EnterExitState.Visible) Motion.settle() else Motion.leaveMove() }, label = "transform",
) { if (it == EnterExitState.Visible) 1f else 0f }

/** What grows, held so it transforms from [source]; the point it grew from goes to Back's preview. */
@Composable
private fun AnimatedVisibilityScope.Grows(source: () -> (() -> Rect?)?, content: @Composable () -> Unit) {
    val p by shown()
    val grownFrom = remember { arrayOfNulls<TransformOrigin>(1) }
    CompositionLocalProvider(LocalGrownFrom provides grownFrom, LocalShownScope provides this) {
        Box(Modifier.transformed({ p }, { source()?.invoke() }, grownFrom)) { content() }
    }
}

/** What an [Appear] keeps between frames, written only once a frame is applied. */
private class Kept(var visible: Boolean) {
    var source: (() -> Rect?)? = null
    var seen = visible
}

/**
 * Everything that comes and goes does it this one way: it fades and unfolds, and leaves the way it came, only quicker and
 * without the bounce. With [grow], it is a container transform instead: it starts as what was pressed ([Origin]) and stretches
 * into its place, and closes back into it; coming back (closing what was over it), it returns from what it first grew from.
 * [sideways] in a row.
 */
@Composable
fun Appear(
    visible: Boolean, fromTop: Boolean = false, grow: Boolean = false, sideways: Boolean = false, onHidden: (() -> Unit)? = null,
    enters: Boolean = false, content: @Composable () -> Unit,
) {
    val edge = if (fromTop) Alignment.Top else Alignment.Bottom
    // What it grows from: worked out from what was last applied, and kept only once this frame is applied (no side effects
    // while composing, BLUEPRINT: lifetimes).
    val kept = remember { Kept(visible) }
    val source = if (grow && visible && !kept.visible && !LocalReturn.current) Origin.source else kept.source
    SideEffect { kept.visible = visible; kept.source = source }
    val window = LocalWindowInfo.current.containerSize
    val transforms = grow && canTransform(source, window)
    // Already there when first drawn, it simply is, unless it [enters]: something new on a surface already showing.
    val state = remember { MutableTransitionState(visible && !enters) }
    state.targetState = visible
    // Gone once it has finished leaving: what closes after it (the capture window) waits for the motion.
    val hidden by rememberUpdatedState(onHidden)
    SideEffect { if (state.currentState) kept.seen = true }
    LaunchedEffect(state.isIdle, state.currentState) { if (kept.seen && state.isIdle && !state.currentState) hidden?.invoke() }
    // In a row, the neighbours make room sideways; anywhere else it unfolds from its edge, unless it transforms. Never clipped:
    // the fade covers the in-between, and a shadow or a ring drawn outside the box stays whole.
    val enter = fadeIn(Motion.effects()) + when {
        transforms -> EnterTransition.None
        sideways -> expandHorizontally(Motion.settle(), clip = false)
        else -> expandVertically(Motion.settle(), expandFrom = edge, clip = false)
    }
    val exit = fadeOut(Motion.leave()) + when {
        transforms -> ExitTransition.None
        sideways -> shrinkHorizontally(Motion.leaveMove(), clip = false)
        else -> shrinkVertically(Motion.leaveMove(), shrinkTowards = edge, clip = false)
    }
    AnimatedVisibility(state, enter = enter, exit = exit) {
        if (grow) Grows({ kept.source }) { content() } else CompositionLocalProvider(LocalShownScope provides this) { content() }
    }
}

/**
 * True while what shows is coming back (what was over it closed), not opening anew: it returns from where it first grew, and
 * its rows do not come in again. The shell provides it from the place it is moving to.
 */
val LocalReturn = compositionLocalOf { false }

/**
 * A screen of its own replacing another (the day, settings, first run), in depth (M3's shared axis): going in ([depth] larger),
 * the new one comes forward as the old one steps back behind it; coming out, the exact reverse. So in and out are told apart.
 */
@Composable
fun <T> Through(target: T, depth: (T) -> Int, content: @Composable (T) -> Unit) {
    val fade = Motion.effects<Float>()
    val scaling = Motion.settle<Float>()
    AnimatedContent(
        target,
        transitionSpec = {
            val inward = depth(targetState) > depth(initialState)
            val enter = fadeIn(fade) + scaleIn(scaling, if (inward) THROUGH_FRONT else THROUGH_BACK)
            val exit = fadeOut(fade) + scaleOut(scaling, if (inward) THROUGH_BACK else THROUGH_FRONT)
            (enter togetherWith exit using SizeTransform(clip = false)).apply { targetContentZIndex = if (inward) 1f else -1f }
        },
        label = "through",
    ) { content(it) }
}

/** In depth: the nearer screen starts this small as it comes forward; the one behind grows to this as it steps back. */
private const val THROUGH_FRONT = 0.92f
private const val THROUGH_BACK = 1.06f

/**
 * One pulse whenever [key] changes after the first time, when it [pulses]: a count that changed, a pill that grew, a block or a
 * row that has just changed. The one way something says "this just happened".
 */
@Composable
fun Modifier.pulseOn(key: Any?, pulses: Boolean = true): Modifier {
    val pulse = remember { Animatable(1f) }
    val spring = Motion.press<Float>()
    var seen by remember { mutableStateOf(false) }
    LaunchedEffect(key) { if (seen) { if (pulses) { pulse.animateTo(PULSE, spring); pulse.animateTo(1f, spring) } } else seen = true }
    return graphicsLayer { scaleX = pulse.value; scaleY = pulse.value }
}

/** A turn that changes (a chevron opening): it settles there, the way anything moves that was not pressed. */
@Composable
fun rememberTurn(degrees: Float, label: String): State<Float> = animateFloatAsState(degrees, Motion.settle(), label = label)

/** A colour that changes settles to its new one on the effects spring, never snapping: the one way a colour changes. */
@Composable
fun rememberTone(target: Color, label: String): State<Color> = animateColorAsState(target, Motion.effects(), label = label)

/**
 * A fade or a strength that changes (the day stepping back, the words' veil, the capture light): on the effects spring, and
 * quicker going out than coming in, as everything that leaves.
 */
@Composable
fun rememberFade(target: Float, label: String): State<Float> =
    animateFloatAsState(target, if (target == 0f) Motion.leave() else Motion.effects(), label = label)

/**
 * The voice, followed (the mic's cookie, the capture light): its [level] while [listening], from [floor] up, on the fast press
 * spring; back to rest when it stops. Read when drawing, never composed. With the phone's animations off, it holds at its
 * floor while listening: what would move all the time does not.
 */
@Composable
fun rememberVoice(level: () -> Float, listening: Boolean, floor: Float = 0f): () -> Float {
    val voice = remember { Animatable(0f) }
    val follow = Motion.pressFast<Float>()
    val still = Motion.still()
    LaunchedEffect(listening, still) {
        when {
            listening && !still -> snapshotFlow { floor + (1f - floor) * level().coerceIn(0f, 1f) }.collectLatest { voice.animateTo(it, follow) }
            // Still: listening still shows, at its floor, but does not follow the voice.
            listening -> voice.snapTo(floor)
            else -> voice.animateTo(0f, follow)
        }
    }
    return { voice.value }
}

/**
 * Things in a list or on a surface, each by its [id], where change shows as movement (BLUEPRINT: motion): one that is new comes
 * in where it lands, one that went folds away where it was, kept as it last was until it has; what is there when first drawn
 * simply is. In a list the others make room as it comes and goes; on a surface [around] places each (a block, [movesTo]).
 * [content] gets each with its place among those shown and how many there are, for its shape. One not [shown] for now (an
 * item turned into its open form) steps out and comes back.
 */
@Composable
fun <T> Changing(
    items: List<T>, id: (T) -> Any, shown: (T) -> Boolean = { true }, around: @Composable (T, @Composable () -> Unit) -> Unit = { _, c -> c() },
    content: @Composable (item: T, index: Int, count: Int) -> Unit,
) {
    // What was last applied: what showed, what is still folding away, and in what order. Read here, written only once a frame
    // is applied, so composing has no side effects (BLUEPRINT: lifetimes).
    val kept = remember { ChangingKept<T>() }
    var gone by remember { mutableIntStateOf(0) }
    if (gone < 0) return
    val current = LinkedHashMap<Any, T>().apply { items.forEach { put(id(it), it) } }
    val leaving = HashMap<Any, T>()
    for ((k, v) in kept.leaving) if (k !in current && k !in kept.folded) leaving[k] = v
    for ((k, v) in kept.previous) if (k !in current) leaving[k] = v
    // What leaves stays where it was among the rest while it folds away.
    val display = ArrayList<Any>()
    var i = 0
    for (k in current.keys) {
        val at = kept.order.indexOf(k)
        if (at >= i) { while (i < at) { kept.order[i].let { if (it in leaving && it !in display) display += it }; i++ }; i = at + 1 }
        display += k
    }
    while (i < kept.order.size) { kept.order[i].let { if (it in leaving && it !in display) display += it }; i++ }
    leaving.keys.filter { it !in display }.forEach { display += it }
    SideEffect { kept.previous = current; kept.leaving = leaving; kept.order = display; kept.folded = emptySet(); kept.first = false }
    display.forEachIndexed { n, k ->
        // By presence, not by value: an item may itself be null (the form's leading row).
        @Suppress("UNCHECKED_CAST")
        val item = (if (k in current) current[k] else leaving[k]) as T
        key(k) {
            val enters = remember { !kept.first }
            around(item) {
                Appear(k in current && shown(item), enters = enters, onHidden = { if (k !in kept.previous) { kept.folded = kept.folded + k; gone++ } }) {
                    content(item, n, display.size)
                }
            }
        }
    }
}

/** What a [Changing] list keeps between frames, written only once a frame is applied (and when a leaving one has folded away). */
private class ChangingKept<T> {
    var previous: Map<Any, T> = emptyMap()
    var leaving: Map<Any, T> = emptyMap()
    var order: List<Any> = emptyList()
    var folded: Set<Any> = emptySet()
    var first = true
}

/**
 * One thing in a place replaced by another (the dock by what it grows into), with the same motion. With [grow], the new one is a
 * container transform out of what was pressed ([Origin]), and the old one returns into what it came from, wherever that is
 * now; with nothing on the screen to grow from, it unfolds from its edge.
 */
@Composable
fun <T> Swap(target: T, key: (T) -> Any? = { it }, grow: Boolean = false, content: @Composable (T) -> Unit) {
    val fade = Motion.effects<Float>()
    val size = Motion.settle<IntSize>()
    val leave = Motion.leaveMove<IntSize>()
    // What each state first grew from: opening anew, the press; coming back, still what it first grew from.
    // Kept once each frame is applied, never while composing (BLUEPRINT: lifetimes).
    val sources = remember { HashMap<Any?, (() -> Rect?)?>() }
    val last = remember { arrayOf(key(target)) }
    val returning = LocalReturn.current
    val window = LocalWindowInfo.current.containerSize
    val k = key(target)
    val opening = grow && k != last[0] && !returning
    val incoming = if (opening) Origin.source else sources[k]
    SideEffect { if (opening) sources[k] = incoming; last[0] = k }
    AnimatedContent(
        target, if (grow) Modifier.fillMaxWidth() else Modifier,
        contentKey = key,
        transitionSpec = {
            val sizing = SizeTransform(clip = false) { _, _ -> size }
            val inward = grow && canTransform(if (key(targetState) == k) incoming else sources[key(targetState)], window)
            val outward = grow && canTransform(sources[key(initialState)], window)
            // Never clipped, never bouncing: the fade covers the in-between, and shadows and rings stay whole.
            val enter = fadeIn(fade) + if (inward) EnterTransition.None else expandVertically(size, clip = false)
            val exit = fadeOut(fade) + if (outward) ExitTransition.None else shrinkVertically(leave, clip = false)
            enter togetherWith exit using sizing
        },
        label = "swap",
    ) { t -> if (grow) Grows({ sources[key(t)] }) { content(t) } else CompositionLocalProvider(LocalShownScope provides this) { content(t) } }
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



/**
 * A thing placed on a surface ([x], [y], [width], [height] in pixels) moves to its new place when that changes, and changes its
 * size the same way: a block whose time changed slides there, its neighbours make room. Where it is first drawn it simply is.
 * Read when laying out, so moving rebuilds nothing.
 */
@Composable
fun Modifier.movesTo(x: Float, y: Float, width: Float, height: Float): Modifier {
    val spring = Motion.settle<Float>()
    val at = remember { listOf(Animatable(x), Animatable(y), Animatable(width), Animatable(height)) }
    listOf(x, y, width, height).forEachIndexed { i, v -> LaunchedEffect(v) { at[i].animateTo(v, spring) } }
    return offset { IntOffset(at[0].value.roundToInt(), at[1].value.roundToInt()) }.layout { m, _ ->
        val w = at[2].value.roundToInt().coerceAtLeast(0)
        val h = at[3].value.roundToInt().coerceAtLeast(0)
        val placeable = m.measure(Constraints.fixed(w, h))
        layout(w, h) { placeable.place(0, 0) }
    }
}

/**
 * The one way a thing changes size in place (a label coming or going, a row folding away): smooth, without a bounce. It clips
 * what it holds while it changes, so anything drawn outside (a shadow, a ring) goes before it in the modifier chain.
 */
@Composable
fun Modifier.resizes(): Modifier = animateContentSize(Motion.settle())

/** The spatial pace of what settles, as the theme's default spatial spring, without its bounce. */
private const val SETTLE_STIFFNESS = 380f
/** The pace of what leaves, as the theme's fast spatial spring, without its bounce. */
private const val LEAVE_STIFFNESS = 800f

/**
 * Time running out (BLUEPRINT: time running out): everything that drains (a message's life, its Undo, the answer ring, a hold)
 * runs on this one real-time clock, so it keeps its pace with the phone's animations turned off, which would otherwise run it
 * out at once.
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

/**
 * Drains from full to empty over [millis] while [running], then calls [onDone]; a new [key], or running again after a pause,
 * starts it full again. What is left (1 to 0) is read when drawing, so the drain never rebuilds anything.
 */
@Composable
fun rememberDrain(millis: Int, key: Any?, running: Boolean, onDone: () -> Unit): () -> Float {
    val left = remember(key) { Animatable(1f) }
    val done by rememberUpdatedState(onDone)
    LaunchedEffect(key, running) {
        if (!running) return@LaunchedEffect
        left.snapTo(1f)
        left.runFor(millis, 0f)
        done()
    }
    return { left.value }
}

/** A refused press: the thing shakes once, sideways, whenever `key` changes (BLUEPRINT: motion). */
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
