@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package sched.app.kit

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import sched.engine.Look

/*
 * Presses (BLUEPRINT: presses, haptics): how anything pressed looks and feels, the four haptics, holding to finish, and the
 * refused shake.
 */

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
    val settle = animateFloatAsState(if (pressed.value) PRESSED_SCALE else 1f, Motion.fastSpatial(), label = "settle")
    return remember(s) { Press(s, pressed, settle) }
}

/** The content of something pressed settles a little smaller while held. */
fun Modifier.settles(press: Press): Modifier = graphicsLayer { scaleX = press.settle; scaleY = press.settle }

/** How much a pressed thing's content settles. */
private const val PRESSED_SCALE = 0.94f


/**
 * Everything tappable that is not a button: a row, a pill, a block, a day, the date. Its shape is its kind's ([Corners]); a
 * state never changes it. One press (the shape tightens while held, the ripple, a light haptic), one way each state looks,
 * colours that settle instead of snapping, and one short pulse when it has just changed. An unavailable thing still answers a
 * tap, to say why.
 *
 * With [onHold], it also has the one hold (BLUEPRINT: touches): a short press is still a tap; held, it fills from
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
            // Gesture: TAP, HOLD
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


/** A press shorter than this is a tap; longer, a hold begins. */
private const val TAP_MS = 250L
/** How long the hold takes to finish something, once it has begun. */
private const val HOLD_MS = 700
/** Light ticks along the way. */
private const val HOLD_TICKS = 3
private const val DRAIN_MS = 250
/** How long the tick shows before the finished thing leaves. */
private const val DONE_SHOWN_MS = 450L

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
