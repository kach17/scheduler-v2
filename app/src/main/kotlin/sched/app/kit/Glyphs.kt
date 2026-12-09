package sched.app.kit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp

/** Small drawn icons, so the app needs no icon library. They take the colour of what they sit in unless given one. */

@Composable
fun MicGlyph(color: Color = LocalContentColor.current, size: Dp = Measure.Icon) = Canvas(Modifier.size(size)) {
    val w = this.size.width; val h = this.size.height
    drawRoundRect(color, Offset(w * 0.35f, 0f), Size(w * 0.3f, h * 0.55f), CornerRadius(w * 0.15f))
    drawArc(color, 0f, 180f, false, Offset(w * 0.18f, h * 0.18f), Size(w * 0.64f, h * 0.5f), style = Stroke(w * 0.08f, cap = StrokeCap.Round))
    drawLine(color, Offset(w * 0.5f, h * 0.68f), Offset(w * 0.5f, h * 0.92f), w * 0.08f, StrokeCap.Round)
}

@Composable
fun KeyboardGlyph(color: Color = LocalContentColor.current, size: Dp = Measure.Icon) = Canvas(Modifier.size(size)) {
    val w = this.size.width; val h = this.size.height; val sw = w * 0.08f
    drawRoundRect(color, Offset(w * 0.06f, h * 0.24f), Size(w * 0.88f, h * 0.52f), CornerRadius(w * 0.12f), style = Stroke(sw))
    listOf(0.27f, 0.42f, 0.57f, 0.72f).forEach { x -> drawCircle(color, sw * 0.7f, Offset(w * x, h * 0.42f)) }
    drawLine(color, Offset(w * 0.28f, h * 0.60f), Offset(w * 0.72f, h * 0.60f), sw, StrokeCap.Round)
}

@Composable
fun SendGlyph(color: Color = LocalContentColor.current, size: Dp = Measure.Icon) = Canvas(Modifier.size(size)) {
    val w = this.size.width; val h = this.size.height; val sw = w * 0.09f
    drawLine(color, Offset(w * 0.5f, h * 0.82f), Offset(w * 0.5f, h * 0.2f), sw, StrokeCap.Round)
    drawLine(color, Offset(w * 0.24f, h * 0.44f), Offset(w * 0.5f, h * 0.18f), sw, StrokeCap.Round)
    drawLine(color, Offset(w * 0.76f, h * 0.44f), Offset(w * 0.5f, h * 0.18f), sw, StrokeCap.Round)
}

@Composable
fun CloseGlyph(color: Color = LocalContentColor.current, size: Dp = Measure.Icon) = Canvas(Modifier.size(size)) {
    val w = this.size.width; val h = this.size.height; val sw = w * 0.09f
    drawLine(color, Offset(w * 0.25f, h * 0.25f), Offset(w * 0.75f, h * 0.75f), sw, StrokeCap.Round)
    drawLine(color, Offset(w * 0.75f, h * 0.25f), Offset(w * 0.25f, h * 0.75f), sw, StrokeCap.Round)
}

@Composable
fun ChevronGlyph(color: Color = LocalContentColor.current, size: Dp = Measure.Icon, back: Boolean = false) = Canvas(Modifier.size(size)) {
    val w = this.size.width; val h = this.size.height; val sw = w * 0.09f
    val (a, b) = if (back) 0.62f to 0.36f else 0.38f to 0.64f
    drawLine(color, Offset(w * a, h * 0.2f), Offset(w * b, h * 0.5f), sw, StrokeCap.Round)
    drawLine(color, Offset(w * b, h * 0.5f), Offset(w * a, h * 0.8f), sw, StrokeCap.Round)
}

@Composable
fun TuneGlyph(color: Color = LocalContentColor.current, size: Dp = Measure.Icon) = Canvas(Modifier.size(size)) {
    val w = this.size.width; val h = this.size.height; val sw = w * 0.08f
    drawLine(color, Offset(w * 0.16f, h * 0.3f), Offset(w * 0.84f, h * 0.3f), sw, StrokeCap.Round)
    drawLine(color, Offset(w * 0.16f, h * 0.7f), Offset(w * 0.84f, h * 0.7f), sw, StrokeCap.Round)
    drawCircle(color, w * 0.11f, Offset(w * 0.62f, h * 0.3f))
    drawCircle(color, w * 0.11f, Offset(w * 0.38f, h * 0.7f))
}

@Composable
fun CheckGlyph(color: Color = LocalContentColor.current, size: Dp = Measure.IconSmall) = Canvas(Modifier.size(size)) {
    val w = this.size.width; val h = this.size.height; val sw = w * 0.14f
    drawLine(color, Offset(w * 0.18f, h * 0.52f), Offset(w * 0.42f, h * 0.76f), sw, StrokeCap.Round)
    drawLine(color, Offset(w * 0.42f, h * 0.76f), Offset(w * 0.84f, h * 0.26f), sw, StrokeCap.Round)
}

@Composable
fun BellGlyph(color: Color = LocalContentColor.current, size: Dp = Measure.IconSmall) = Canvas(Modifier.size(size)) {
    val w = this.size.width; val h = this.size.height; val sw = w * 0.1f
    drawArc(color, 180f, 180f, false, Offset(w * 0.25f, h * 0.15f), Size(w * 0.5f, h * 0.5f), style = Stroke(sw, cap = StrokeCap.Round))
    drawLine(color, Offset(w * 0.25f, h * 0.4f), Offset(w * 0.25f, h * 0.68f), sw, StrokeCap.Round)
    drawLine(color, Offset(w * 0.75f, h * 0.4f), Offset(w * 0.75f, h * 0.68f), sw, StrokeCap.Round)
    drawLine(color, Offset(w * 0.16f, h * 0.7f), Offset(w * 0.84f, h * 0.7f), sw, StrokeCap.Round)
    drawLine(color, Offset(w * 0.42f, h * 0.86f), Offset(w * 0.58f, h * 0.86f), sw, StrokeCap.Round)
}

@Composable
fun CalendarGlyph(color: Color = LocalContentColor.current, size: Dp = Measure.IconSmall) = Canvas(Modifier.size(size)) {
    val w = this.size.width; val h = this.size.height; val sw = w * 0.1f
    drawRoundRect(color, Offset(w * 0.12f, h * 0.2f), Size(w * 0.76f, h * 0.68f), CornerRadius(w * 0.12f), style = Stroke(sw))
    drawLine(color, Offset(w * 0.12f, h * 0.42f), Offset(w * 0.88f, h * 0.42f), sw)
    drawLine(color, Offset(w * 0.34f, h * 0.1f), Offset(w * 0.34f, h * 0.28f), sw, StrokeCap.Round)
    drawLine(color, Offset(w * 0.66f, h * 0.1f), Offset(w * 0.66f, h * 0.28f), sw, StrokeCap.Round)
}

/** The kind's glyph, by the name the engine gives it (decision 5: colour alone never carries meaning). */
@Composable
fun KindGlyph(name: String, color: Color = LocalContentColor.current) = when (name) {
    "bell" -> BellGlyph(color)
    "calendar" -> CalendarGlyph(color)
    else -> CheckGlyph(color)
}
