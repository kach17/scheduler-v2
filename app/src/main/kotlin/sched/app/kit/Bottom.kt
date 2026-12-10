@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package sched.app.kit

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallExtendedFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role as SemanticsRole
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.toPath
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import kotlin.math.roundToInt
import sched.engine.Look

/**
 * The dock: the only place adding starts, always there on the day, in the same place. Material's floating toolbar: the keyboard
 * and the hold label until the first add; while listening, the words as they are heard; the mic in its action slot.
 */
@Composable
fun Dock(heard: String?, hint: String?, typeLabel: String, onType: () -> Unit, mic: @Composable () -> Unit) =
    HorizontalFloatingToolbar(
        expanded = true, floatingActionButton = mic, modifier = Modifier.padding(bottom = Space.S),
        colors = FloatingToolbarDefaults.standardFloatingToolbarColors(toolbarContainerColor = Ink.overlay),
    ) {
        if (heard != null) Txt(heard, Role.Body, Modifier.padding(horizontal = Space.M).widthIn(max = Measure.BarText), lines = 2)
        else {
            GlyphButton(typeLabel, Glyph.KEYBOARD, onType)
            if (hint != null) Txt(hint, Role.Label, Modifier.padding(end = Space.S), lines = 1)
        }
    }

/**
 * Typing: the dock opened into a field, in the same toolbar. The field has no box of its own. Its action slot holds one thing
 * with two purposes: the mic while the field is empty, send (the one primary) once there is something to send. The keyboard's
 * own key sends too.
 */
@Composable
fun TypingBar(value: String, onValue: (String) -> Unit, hint: String, sendLabel: String, onSend: () -> Unit, focus: FocusRequester, mic: @Composable () -> Unit) =
    HorizontalFloatingToolbar(
        expanded = true, modifier = Modifier.padding(bottom = Space.S),
        colors = FloatingToolbarDefaults.standardFloatingToolbarColors(toolbarContainerColor = Ink.overlay),
        floatingActionButton = {
            Swap(value.isBlank()) { empty ->
                if (empty) mic()
                else FilledIconButton(onClick = onSend, modifier = Modifier.size(Measure.Mic).semantics { contentDescription = sendLabel }, shape = Corners.press) {
                    GlyphIcon(Glyph.SEND)
                }
            }
        },
    ) {
        Box(Modifier.width(Measure.BarText).padding(horizontal = Space.M), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) Txt(hint, Role.Body, ink = Ink.quiet, lines = 1)
            BasicTextField(
                value = value, onValueChange = onValue, singleLine = true, modifier = Modifier.fillMaxWidth().focusRequester(focus),
                textStyle = Role.Body.style.copy(color = Ink.main), cursorBrush = SolidColor(Ink.accent),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { onSend() }),
            )
        }
    }

/** What the mic is doing; it shows each in itself (DESIGN.md, Interactions: the mic). */
enum class MicState { Idle, Listening, Busy }

/** How long a press must last to count as holding; anything shorter is a tap. */
private const val HOLD_MS = 350L

/**
 * The mic. Hold and tap both work (decision 3): a press starts listening at once; releasing after a hold sends, a tap keeps
 * listening until silence or the next tap. It shows the five beats in itself: pressed, it morphs and gives the start haptic;
 * listening, its shape follows the voice [level]; sliding away, it turns to cancel before the finger lifts; after release, the
 * loading indicator sits inside it; refused (or unavailable, when it is also faded), it shakes whenever [refused] changes.
 * A screen reader's activation is a tap.
 */
@Composable
fun MicButton(
    label: String, cancelLabel: String, state: MicState, level: Float, look: Look, refused: Int,
    onPress: () -> Unit, onHoldEnd: () -> Unit, onTap: () -> Unit, onSlideAway: () -> Unit,
) {
    val haptic = rememberHaptics()
    val press by rememberUpdatedState(onPress)
    val holdEnd by rememberUpdatedState(onHoldEnd)
    val tap by rememberUpdatedState(onTap)
    val slide by rememberUpdatedState(onSlideAway)
    val size = Measure.Mic
    val reach = with(LocalDensity.current) { size.toPx() * 1.5f }
    var away by remember { mutableStateOf(false) }
    // Round at rest; while listening it moves toward the cookie shape with the voice, so you can see it hears you.
    val morph = remember { Morph(MaterialShapes.Circle, MaterialShapes.Cookie9Sided) }
    val amount by animateFloatAsState(
        if (state == MicState.Listening && !away) LISTENING_SHAPE + (1f - LISTENING_SHAPE) * level.coerceIn(0f, 1f) else 0f,
        Motion.fastSpatial(), label = "mic",
    )
    val container by animateColorAsState(
        when { away -> Ink.block; state == MicState.Idle -> Ink.accent; else -> Ink.accentSoft }, Motion.effects(), label = "micColor",
    )
    val ink = when { away -> Ink.main; state == MicState.Idle -> Ink.onAccent; else -> Ink.onAccentSoft }
    Box(
        Modifier.size(size).shake(refused).alpha(look.fade).clip(MorphShape(morph, amount)).background(container)
            .semantics { contentDescription = if (away) cancelLabel else label; role = SemanticsRole.Button; onClick(null) { tap(); true } }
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
            state == MicState.Busy -> Busy(ink)
            else -> GlyphIcon(Glyph.MIC, ink)
        }
    }
}

/** How far toward the cookie the mic moves as soon as it listens, before any voice. */
private const val LISTENING_SHAPE = 0.2f

/** A shape between two of Material's shapes: [morph] at [progress], scaled to the size it is drawn in. */
private class MorphShape(private val morph: Morph, private val progress: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = morph.toPath(progress)
        path.transform(Matrix().apply { scale(size.width, size.height) })
        return Outline.Generic(path)
    }
}

/**
 * The one notice: one line (two at most) and at most one button, in the inverse colours Android uses for this. Announced
 * politely to a screen reader. Laid out as text then button, so the button can never sit on the words.
 */
@Composable
fun Notice(text: String, button: String?, seconds: Int, key: Int, onButton: () -> Unit) {
    // Its remaining time drains along its bottom edge: an Undo window is time, and time is made visible.
    val left = remember { Animatable(1f) }
    LaunchedEffect(key) { left.snapTo(1f); left.animateTo(0f, tween(seconds * 1000, easing = LinearEasing)) }
    val bar = Ink.noticeAction
    Surface(
        Modifier.fillMaxWidth().padding(horizontal = Space.L).semantics { liveRegion = LiveRegionMode.Polite }
            .drawWithContent {
                drawContent()
                val h = DRAIN_BAR.toPx()
                drawRect(bar.copy(alpha = DRAIN_ALPHA), topLeft = Offset(0f, size.height - h), size = Size(size.width * left.value, h))
            },
        shape = Corners.content, color = Ink.notice, contentColor = Ink.onNotice,
    ) {
        Row(Modifier.padding(start = Space.L, end = Space.Xs).heightIn(min = Measure.Touch), verticalAlignment = Alignment.CenterVertically) {
            Txt(text, Role.Body, Modifier.weight(1f).padding(vertical = Space.M), ink = Color.Unspecified, lines = 2)
            if (button != null) TextButton(onButton, colors = ButtonDefaults.textButtonColors(contentColor = Ink.noticeAction)) { Text(button) }
        }
    }
}

private val DRAIN_BAR = 3.dp
private const val DRAIN_ALPHA = 0.7f

/** The way back to now, above the notice (both can show at once). Its arrow points the way: up to now, or back or on to today. */
@Composable
fun BackChip(label: String, way: Glyph, turn: Float, onClick: () -> Unit) =
    SmallExtendedFloatingActionButton(onClick = onClick, shape = Corners.press, containerColor = Ink.accentSoft, contentColor = Ink.onAccentSoft) {
        GlyphIcon(way, turn = turn)
        Spacer(Modifier.width(Space.S))
        Text(label)
    }

/**
 * A sheet: one task at a time, risen from the bottom edge in the dock's place (the bottom holds one surface). Sized by its content (a list by `listRows`); what does not fit scrolls, and its buttons stay in view under it. When it
 * can be closed, its handle drags it down; Back and a tap outside are the screen's one rule for whatever is on top. A screen reader is
 * told its title when it opens and reads it as one group.
 */
@Composable
fun Sheet(
    title: String?, onClose: (() -> Unit)?, modifier: Modifier = Modifier, listRows: Float? = null, spoken: String? = title,
    actions: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit,
) {
    // A list stops at three and a half rows: the half row shows there is more.
    val cap = listRows?.let { Modifier.heightIn(max = (Measure.Touch + Space.S + Space.Xxs) * it) } ?: Modifier
    var drag by remember { mutableFloatStateOf(0f) }
    val closeAt = with(LocalDensity.current) { Measure.Touch.toPx() * 2 }
    val dragging = if (onClose == null) Modifier else Modifier.draggable(
        orientation = Orientation.Vertical,
        state = rememberDraggableState { d -> drag = (drag + d).coerceAtLeast(0f) },
        onDragStopped = { if (drag > closeAt) onClose(); drag = 0f },
    )
    Surface(
        modifier.fillMaxWidth().offset { IntOffset(0, drag.roundToInt()) }.semantics { paneTitle = spoken ?: ""; isTraversalGroup = true },
        shape = Corners.sheet, color = Ink.overlay, shadowElevation = Measure.Lift,
    ) {
        Column(Modifier.padding(start = Space.L, end = Space.L, bottom = Space.M)) {
            Box(Modifier.fillMaxWidth().then(dragging), contentAlignment = Alignment.Center) {
                if (onClose != null) BottomSheetDefaults.DragHandle() else Box(Modifier.padding(top = Space.L))
            }
            if (title != null) Txt(title, Role.Item, Modifier.padding(bottom = Space.S), heading = true)
            Column(Modifier.weight(1f, fill = false).then(cap).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Space.S), content = content)
            if (actions != null) actions()
        }
    }
}
