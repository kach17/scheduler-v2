@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package sched.app.kit

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Surface
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp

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

/**
 * Something grown open over the day from an [edge] (BLUEPRINT: containers): the dock into a sheet from the bottom, the top bar
 * into a panel from the top. One container for both, so they look, scroll and close alike: the overlay tone with its shadow,
 * square against its edge and round away from it, its handle on the side away from the edge, dragged toward the edge to close.
 * What does not fit scrolls inside [cap]; [header] stays above what scrolls, [footer] below it. A screen reader is told
 * [label] when it opens and reads it as one group.
 */
@Composable
fun Grown(
    edge: Edge, label: String, onClose: (() -> Unit)?, modifier: Modifier = Modifier, cap: Modifier = Modifier,
    header: @Composable ColumnScope.() -> Unit = {}, footer: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val top = edge == Edge.TOP
    val drag = rememberDragClose(edge, onClose)
    val handle: @Composable () -> Unit = {
        Box(Modifier.fillMaxWidth().then(drag.handle), contentAlignment = Alignment.Center) {
            if (onClose != null) BottomSheetDefaults.DragHandle() else Box(Modifier.padding(top = Space.L))
        }
    }
    Surface(
        modifier.fillMaxWidth().container(edge, label).then(drag.follows),
        shape = if (top) Corners.panel else Corners.sheet, color = Ink.overlay, shadowElevation = Lift.Grown.shadow,
    ) {
        Column(Modifier.padding(start = Space.L, end = Space.L, top = if (top) Space.S else 0.dp, bottom = if (top) 0.dp else Space.M)) {
            if (!top) handle()
            header()
            // Gesture: SCROLL
            Column(Modifier.weight(1f, fill = false).then(cap).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Space.S), content = content)
            // Its message, then its buttons, one under the other: they never share a place.
            if (footer != null) Column(Modifier.padding(top = Space.S), verticalArrangement = Arrangement.spacedBy(Space.S)) { footer() }
            if (top) handle()
        }
    }
}
