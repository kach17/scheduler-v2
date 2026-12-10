@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package sched.app.kit

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow

/** What a piece of text is for (DESIGN.md, Type). The kit turns the role into a Material type role and a default ink. */
enum class Role {
    /** The day at the top. */ DayTitle,
    /** The next thing on the timeline. */ Next,
    /** A block, a row, a sheet's title. */ Item,
    Body,
    /** Status lines, details, values: said quietly. */ Quiet,
    /** Group labels and buttons. */ Label,
    /** Hour labels and the smallest notes. */ Small;

    val style: TextStyle @Composable get() {
        val t = MaterialTheme.typography
        return when (this) {
            DayTitle -> t.headlineSmall
            Next -> t.titleLargeEmphasized
            Item -> t.titleMedium
            Body -> t.bodyLarge
            Quiet -> t.bodyMedium
            Label -> t.labelLarge
            Small -> t.labelMedium
        }
    }

    val ink: Color @Composable get() = when (this) {
        Quiet, Label, Small -> Ink.quiet
        else -> Color.Unspecified
    }
}

/** Every piece of text. `heading` marks it for screen readers' heading navigation. */
@Composable
fun Txt(
    text: String, role: Role = Role.Body, modifier: Modifier = Modifier, ink: Color = role.ink, lines: Int = Int.MAX_VALUE,
    align: TextAlign? = null, heading: Boolean = false,
) = Text(
    text, if (heading) modifier.semantics { heading() } else modifier, color = ink, style = role.style, maxLines = lines,
    softWrap = lines != 1, overflow = TextOverflow.Ellipsis, textAlign = align,
)
