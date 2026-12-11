@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package sched.app.kit

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.animate
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.staticCompositionLocalOf
import kotlin.coroutines.cancellation.CancellationException
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics

/*
 * The container contract (BLUEPRINT: containers): everything that opens is held the same way. Back closes it and previews it
 * as it is dragged; it shrinks toward the edge it lives on; it drags back toward that edge to close ([rememberDragClose]); a
 * screen reader is told it opened and reads it as one group. Each
 * container keeps its own shape by its edge; how it grows in and out is the motion's ([Appear], [Swap], [Through]).
 */

/** The edge a container lives on: it shrinks toward it with Back. */
enum class Edge(val origin: TransformOrigin) {
    BOTTOM(TransformOrigin(0.5f, 1f)), TOP(TransformOrigin(0.5f, 0f)), WHOLE(TransformOrigin.Center),
}

/** The contract on one container: Back's preview toward its [edge], and its [title] told when it opens. */
@Composable
fun Modifier.container(edge: Edge, title: String?): Modifier =
    shrinksWithBack(edge.origin).semantics { if (title != null) paneTitle = title; isTraversalGroup = true }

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

/** What Back would close shrinks toward [origin] (its fixed edge) as Back is dragged. Only through [container]. */
@Composable
private fun Modifier.shrinksWithBack(origin: TransformOrigin): Modifier {
    val drag = LocalBack.current
    return graphicsLayer {
        val s = 1f - BACK_SHRINK * drag.floatValue
        scaleX = s; scaleY = s; transformOrigin = origin
    }
}

/** How much smaller something is with Back dragged all the way. */
private const val BACK_SHRINK = 0.1f

/** A container dragged back toward its edge: [follows] goes on the container, [handle] on what the finger takes. */
class DragClose(val follows: Modifier, val handle: Modifier)

/**
 * Dragging a container back toward its [edge] closes it (BLUEPRINT: containers), the same for a sheet, a panel and the capture
 * dock: it follows the finger; past two touch heights a tick says letting go will close it, and letting go there calls
 * [onClose]; short of it, it settles back. Null [onClose]: it cannot be dragged.
 */
@Composable
fun rememberDragClose(edge: Edge, onClose: (() -> Unit)?): DragClose {
    var drag by remember { mutableFloatStateOf(0f) }
    val past = remember { booleanArrayOf(false) }
    val closeAt = with(LocalDensity.current) { Measure.Touch.toPx() * Feel.DRAG_TOUCHES }
    val settle = Motion.press<Float>()
    val haptic = rememberHaptics()
    val close by rememberUpdatedState(onClose)
    // Toward its edge only: down for what lives at the bottom, up for what lives at the top.
    val toward = if (edge == Edge.TOP) -1f else 1f
    val state = rememberDraggableState { d ->
        drag = ((drag + d) * toward).coerceAtLeast(0f) * toward
        val now = abs(drag) > closeAt
        if (now != past[0]) { past[0] = now; haptic(Haptic.Tick) }
    }
    // Gesture: DRAG_CLOSE
    val handle = if (onClose == null) Modifier else Modifier.draggable(
        state = state, orientation = Orientation.Vertical,
        onDragStopped = {
            if (abs(drag) > closeAt) close?.invoke()
            else { past[0] = false; animate(drag, 0f, animationSpec = settle) { v, _ -> drag = v } }
        },
    )
    return DragClose(Modifier.offset { IntOffset(0, drag.roundToInt()) }, handle)
}
