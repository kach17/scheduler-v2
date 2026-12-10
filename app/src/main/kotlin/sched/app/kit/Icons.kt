package sched.app.kit

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import sched.app.R

/**
 * The app's icons: vector drawables in res/drawable, so the app, the widget and the notifications all use the very same ones.
 * The kind glyph names the engine gives ("bell", "check", "calendar") map here.
 */
enum class Glyph(val res: Int) {
    MIC(R.drawable.ic_mic), KEYBOARD(R.drawable.ic_keyboard), SEND(R.drawable.ic_send), CLOSE(R.drawable.ic_close),
    CHECK(R.drawable.ic_check), BELL(R.drawable.ic_bell), CALENDAR(R.drawable.ic_calendar),
    CHEVRON(R.drawable.ic_chevron), CHEVRON_BACK(R.drawable.ic_chevron_back), TUNE(R.drawable.ic_tune);

    companion object {
        fun ofKind(name: String) = when (name) { "bell" -> BELL; "calendar" -> CALENDAR; else -> CHECK }
    }
}

/**
 * One icon, in the colour of what it sits in unless given one. Decorative: the control around it carries the label.
 * `turn` rotates it in degrees: the one chevron points down for "opens below" and up for "closes".
 */
@Composable
fun GlyphIcon(glyph: Glyph, tint: Color = LocalContentColor.current, size: Dp = Measure.Icon, turn: Float = 0f) =
    Icon(painterResource(glyph.res), contentDescription = null, modifier = Modifier.size(size).rotate(turn), tint = tint)
