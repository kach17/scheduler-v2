package sched.app.kit

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import sched.app.R

/**
 * The app's icons: vector drawables in res/drawable, so the app, the widget and the notifications all use the very same ones.
 * The kind glyph names the engine gives map to a mark in [markOf].
 */
enum class Glyph(val res: Int) {
    MIC(R.drawable.ic_mic), KEYBOARD(R.drawable.ic_keyboard), SEND(R.drawable.ic_send), CLOSE(R.drawable.ic_close),
    CHECK(R.drawable.ic_check), BELL(R.drawable.ic_bell),
    CHEVRON(R.drawable.ic_chevron), CHEVRON_BACK(R.drawable.ic_chevron_back), TUNE(R.drawable.ic_tune), LIST(R.drawable.ic_list);

    companion object {
        /**
         * The one mark an item gets, if any (DESIGN.md, Tokens: an icon means one thing everywhere). The tick means done and nothing
         * else; the bell marks a reminder, a moment rather than a stretch of time. Appointments and tasks need no mark.
         */
        fun markOf(kind: String, done: Boolean): Glyph? = when {
            done -> CHECK
            kind == "bell" -> BELL
            else -> null
        }
    }
}

/**
 * One icon, in the colour of what it sits in unless given one. Decorative: the control around it carries the label.
 * `turn` rotates it in degrees, read when drawing: the one chevron points down for "opens below" and up for "closes".
 */
@Composable
fun GlyphIcon(glyph: Glyph, tint: Color = LocalContentColor.current, size: Dp = Measure.Icon, turn: (() -> Float)? = null) =
    Icon(
        painterResource(glyph.res), contentDescription = null, tint = tint,
        modifier = Modifier.size(size).then(if (turn != null) Modifier.turned(turn) else Modifier),
    )
