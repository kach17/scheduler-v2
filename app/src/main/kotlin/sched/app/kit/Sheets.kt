@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package sched.app.kit

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color

/**
 * One task at a time: a form in a sheet. Swiping it down or pressing Back both close it through `onDismiss`, which decides
 * whether anything was discarded.
 */
@Composable
fun Sheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = Ink.card) {
        Column(Modifier.fillMaxWidth().padding(start = Space.L, end = Space.L, bottom = Space.Xl), content = content)
    }
}

/** One choice among a few, shown as chips. */
@Composable
fun Chip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, leading: (@Composable () -> Unit)? = null) =
    FilterChip(selected = selected, onClick = onClick, label = { Text(label) }, modifier = modifier, leadingIcon = leading)

/** Delete and other actions that take something away: tonal red, labelled with what they do. */
@Composable
fun DangerButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    FilledTonalButton(onClick, modifier, colors = ButtonDefaults.filledTonalButtonColors(containerColor = cs.errorContainer, contentColor = cs.onErrorContainer)) {
        Text(label)
    }
}

/** A text field with a label; `error` marks it in place and says why. */
@Composable
fun Field(value: String, onValue: (String) -> Unit, label: String, error: String?, modifier: Modifier = Modifier) =
    OutlinedTextField(
        value = value, onValueChange = onValue, modifier = modifier.fillMaxWidth(), singleLine = true,
        label = { Text(label) }, isError = error != null, supportingText = if (error != null) ({ Text(error) }) else null,
        shape = MaterialTheme.shapes.large,
    )

/** One item in the timeline. `strong` marks the one just changed; `faded` past and done ones. */
@Composable
fun Block(strong: Boolean, faded: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(
        modifier.clickable(onClick = onClick).alpha(if (faded) 0.55f else 1f),
        shape = MaterialTheme.shapes.medium,
        color = cs.secondaryContainer,
        contentColor = cs.onSecondaryContainer,
        border = if (strong) BorderStroke(Space.Xs / 2, cs.primary) else null,
    ) { Box(Modifier.padding(horizontal = Space.S, vertical = Space.Xs)) { content() } }
}

/** The now-line's colour, and the hour lines'. */
object Lines {
    val now: Color @Composable get() = MaterialTheme.colorScheme.error
    val hour: Color @Composable get() = MaterialTheme.colorScheme.outlineVariant
}

/** A full-screen layer over the title and timeline, for the month. */
@Composable
fun Overlay(content: @Composable ColumnScope.() -> Unit) =
    Surface(Modifier.fillMaxSize(), color = Ink.background) { Column(Modifier.fillMaxSize().padding(Space.L), content = content) }
