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
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow

/** What a piece of text is for (DESIGN.md, Tokens). The kit turns the role into a Material type role and a default ink. */
enum class Role {
    /** A screen's or a question's own title: the day at the top, a question, the permission screen. */ Title,
    /** The next thing on the timeline. */ Next,
    /** A block, a row. */ Item,
    /** A sheet's or a panel's title: the item size, emphasized. */ Heading,
    /** A large button's label. */ Action,
    /** The words being heard, over the mic. */ Said,
    Body,
    /** Status lines, details, values: said quietly. */ Quiet,
    /** Group labels and buttons. */ Label,
    /** Hour labels and the smallest notes. */ Small;

    val style: TextStyle @Composable get() {
        val t = MaterialTheme.typography
        return when (this) {
            Title -> t.headlineSmallEmphasized
            Next -> t.titleLargeEmphasized
            Item -> t.titleMedium
            Heading, Action -> t.titleMediumEmphasized
            Said -> t.titleLarge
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

/**
 * Every piece of text. `heading` marks it for screen readers' heading navigation; `latest` keeps one line and cuts the start,
 * for words still coming; `strong` sets apart the part it names (a message's item), so the line reads at a glance.
 */
@Composable
fun Txt(
    text: String, role: Role = Role.Body, modifier: Modifier = Modifier, ink: Color = role.ink, lines: Int = Int.MAX_VALUE,
    align: TextAlign? = null, heading: Boolean = false, latest: Boolean = false, strong: String? = null,
) {
    val at = strong?.takeIf { it.isNotEmpty() }?.let { text.indexOf(it) } ?: -1
    val words = if (at < 0) AnnotatedString(text) else buildAnnotatedString {
        append(text)
        addStyle(SpanStyle(fontWeight = FontWeight.SemiBold), at, at + strong!!.length)
    }
    Text(
        words, if (heading) modifier.semantics { heading() } else modifier, color = ink, style = role.style, maxLines = if (latest) 1 else lines,
        softWrap = lines != 1 && !latest, overflow = if (latest) TextOverflow.StartEllipsis else TextOverflow.Ellipsis, textAlign = align,
    )
}
