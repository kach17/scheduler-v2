@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)

package sched.app.kit

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import sched.engine.Words

/** What a piece of text is for. The kit turns a role into a type style; screens never pick sizes or weights. */
enum class Role { Title, Heading, Body, Small }

@Composable
fun Txt(text: String, role: Role = Role.Body, modifier: Modifier = Modifier, color: Color = Color.Unspecified, lines: Int = Int.MAX_VALUE) {
    val t = MaterialTheme.typography
    val style = when (role) {
        Role.Title -> t.titleLargeEmphasized
        Role.Heading -> t.titleMediumEmphasized
        Role.Body -> t.bodyLarge
        Role.Small -> t.bodyMedium
    }
    Text(text, modifier, color = color, style = style, maxLines = lines, overflow = TextOverflow.Ellipsis)
}

/** The label of a group of controls: a settings section, a form's "Length". One style for the one role. */
@Composable
fun Caption(text: String, modifier: Modifier = Modifier) = Txt(text, Role.Small, modifier.padding(top = Space.L, bottom = Space.Xs), Ink.accent)

/** What shows where there is nothing: one line, in the engine's words. */
@Composable
fun Empty(text: String, modifier: Modifier = Modifier) = Txt(text, Role.Small, modifier.padding(horizontal = Space.L, vertical = Space.S), Ink.muted)

/** How strongly a button speaks. One main action at a time; Danger takes something away. */
enum class Tone { Main, Quiet, Plain, Danger }

/**
 * Every button. Each press answers at once with its pressed state and a haptic (UX rule 2); a press that commits (Main,
 * Danger) feels firmer than one that only opens or chooses.
 */
@Composable
fun ActionButton(label: String, onClick: () -> Unit, tone: Tone = Tone.Quiet, modifier: Modifier = Modifier) {
    val haptic = LocalHapticFeedback.current
    val press = {
        haptic.performHapticFeedback(if (tone == Tone.Main || tone == Tone.Danger) HapticFeedbackType.Confirm else HapticFeedbackType.VirtualKey)
        onClick()
    }
    when (tone) {
        Tone.Main -> Button(press, modifier) { Text(label) }
        Tone.Quiet -> FilledTonalButton(press, modifier) { Text(label) }
        Tone.Plain -> TextButton(press, modifier) { Text(label) }
        Tone.Danger -> FilledTonalButton(press, modifier,
            colors = ButtonDefaults.filledTonalButtonColors(containerColor = Ink.dangerContainer, contentColor = Ink.onDangerContainer)) { Text(label) }
    }
}

/** An icon you can press, with its spoken label for screen readers. */
@Composable
fun GlyphButton(label: String, glyph: Glyph, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val haptic = LocalHapticFeedback.current
    IconButton({ haptic.performHapticFeedback(HapticFeedbackType.VirtualKey); onClick() }, modifier.semantics { contentDescription = label }) { GlyphIcon(glyph) }
}

/** One choice among a few. */
@Composable
fun Chip(label: String, selected: Boolean, onClick: () -> Unit, glyph: Glyph? = null) {
    val haptic = LocalHapticFeedback.current
    FilterChip(
        selected = selected,
        onClick = { haptic.performHapticFeedback(if (selected) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn); onClick() },
        label = { Text(label) },
        leadingIcon = if (glyph != null) ({ GlyphIcon(glyph, size = Measure.IconSmall) }) else null,
    )
}

/** A caption and a row of chips with one chosen: the form's kind, length and repeat, and every numeric setting. */
@Composable
fun <T> ChoiceRow(caption: String?, options: List<T>, chosen: (T) -> Boolean, label: (T) -> String, onPick: (T) -> Unit, glyph: (T) -> Glyph? = { null }) {
    Column(Modifier.fillMaxWidth()) {
        if (caption != null) Caption(caption)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.S)) {
            options.forEach { o -> Chip(label(o), chosen(o), { onPick(o) }, glyph(o)) }
        }
    }
}

/**
 * A title with what acts on it to the right: the title bar, a layer's or sheet's header. `onTitle` makes the title itself
 * pressable (the day opens the month); `onClose` adds the one close button every layer and sheet has.
 */
@Composable
fun Header(
    title: String, role: Role = Role.Heading, modifier: Modifier = Modifier, onTitle: (() -> Unit)? = null, titleLabel: String? = null,
    chevron: Boolean = false, onClose: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {},
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        val press = if (onTitle != null) Modifier.clickable(onClickLabel = titleLabel, onClick = onTitle) else Modifier
        Row(Modifier.weight(1f).then(press).padding(vertical = Space.S), verticalAlignment = Alignment.CenterVertically) {
            Txt(title, role, lines = 1)
            if (chevron) GlyphIcon(Glyph.CHEVRON, Ink.muted)
        }
        actions()
        if (onClose != null) GlyphButton(Words.CLOSE, Glyph.CLOSE, onClose)
    }
}

/** A label, an optional line under it, and its control on the right: settings rows, requirement rows, data rows. */
@Composable
fun ListRow(label: String, detail: String? = null, modifier: Modifier = Modifier, trailing: @Composable () -> Unit) =
    Row(modifier.fillMaxWidth().padding(vertical = Space.S), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Txt(label)
            if (detail != null) Txt(detail, Role.Small, color = Ink.muted)
        }
        trailing()
    }

/** A text field with a label; `error` marks it in place and says why. */
@Composable
fun Field(value: String, onValue: (String) -> Unit, label: String, error: String?, modifier: Modifier = Modifier) =
    OutlinedTextField(
        value = value, onValueChange = onValue, modifier = modifier.fillMaxWidth(), singleLine = true,
        label = { Text(label) }, isError = error != null, supportingText = if (error != null) ({ Text(error) }) else null,
        shape = MaterialTheme.shapes.large,
    )

/** One line of text entry that sends on the keyboard's action key. */
@Composable
fun InputField(value: String, onValue: (String) -> Unit, hint: String, onSend: () -> Unit, focus: FocusRequester, modifier: Modifier = Modifier) =
    OutlinedTextField(
        value = value, onValueChange = onValue, modifier = modifier.focusRequester(focus), singleLine = true,
        placeholder = { Text(hint) }, shape = MaterialTheme.shapes.extraLarge,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send), keyboardActions = KeyboardActions(onSend = { onSend() }),
        trailingIcon = { GlyphButton(Words.SEND, Glyph.SEND, onSend) },
    )
