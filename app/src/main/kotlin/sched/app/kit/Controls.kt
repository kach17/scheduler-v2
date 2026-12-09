@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package sched.app.kit

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow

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

/** How strongly a button speaks. One main action at a time. */
enum class Tone { Main, Quiet, Plain }

@Composable
fun ActionButton(label: String, onClick: () -> Unit, tone: Tone = Tone.Quiet, modifier: Modifier = Modifier) = when (tone) {
    Tone.Main -> Button(onClick, modifier) { Text(label) }
    Tone.Quiet -> FilledTonalButton(onClick, modifier) { Text(label) }
    Tone.Plain -> TextButton(onClick, modifier) { Text(label) }
}

/** A glyph you can press, with its spoken label for screen readers. */
@Composable
fun GlyphButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, glyph: @Composable () -> Unit) =
    IconButton(onClick, modifier.semantics { contentDescription = label }) { glyph() }

/** A raised card: the question sheet, the list to read. */
@Composable
fun Card(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Surface(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge, color = Ink.card, tonalElevation = Space.Xs) {
        Column(Modifier.padding(Space.L), content = content)
    }

/** One line of text entry that sends on the keyboard's action key. */
@Composable
fun InputField(
    value: String, onValue: (String) -> Unit, hint: String, onSend: () -> Unit,
    focus: FocusRequester, modifier: Modifier = Modifier, trailing: @Composable () -> Unit,
) = OutlinedTextField(
    value = value, onValueChange = onValue, modifier = modifier.focusRequester(focus), singleLine = true,
    placeholder = { Text(hint) }, shape = MaterialTheme.shapes.extraLarge,
    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send), keyboardActions = KeyboardActions(onSend = { onSend() }),
    trailingIcon = { Box { trailing() } },
)
