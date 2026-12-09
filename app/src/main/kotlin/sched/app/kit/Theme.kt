@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package sched.app.kit

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/**
 * Material 3 Expressive with the wallpaper's colours (dynamic colour is always there: minSdk is 31) and the expressive spring
 * motion. Light or dark follows the phone. No screen picks a colour, radius or type size: they ask the kit.
 */
@Composable
fun SchedTheme(content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val scheme = if (isSystemInDarkTheme()) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
    MaterialExpressiveTheme(colorScheme = scheme, motionScheme = MotionScheme.expressive()) {
        // Text without its own colour takes this one; without it, text is black even in dark mode.
        CompositionLocalProvider(LocalContentColor provides scheme.onSurface, content = content)
    }
}

/** The colours a screen may ask for, by what they mean. */
object Ink {
    val main: Color @Composable get() = MaterialTheme.colorScheme.onSurface
    val muted: Color @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
    val accent: Color @Composable get() = MaterialTheme.colorScheme.primary
    val background: Color @Composable get() = MaterialTheme.colorScheme.surface
    val card: Color @Composable get() = MaterialTheme.colorScheme.surfaceContainerHigh
    val line: Color @Composable get() = MaterialTheme.colorScheme.outlineVariant
    val danger: Color @Composable get() = MaterialTheme.colorScheme.error
}

/** The only place a spacing or size is a number, on a 4 dp grid. */
object Space {
    val Xs = 4.dp
    val S = 8.dp       // between related things
    val M = 12.dp
    val L = 16.dp      // the screen margin, and between groups
    val Xl = 24.dp     // between sections
}

object Measure {
    val Touch = 48.dp  // nothing you press is smaller
    val Row = 56.dp
    val Icon = 24.dp
    val IconSmall = 16.dp
    val Mic = 56.dp
    /** The words heard so far, inside the dock while listening. */
    val Heard = 220.dp
    /** One hour of the timeline. */
    val Hour = 64.dp
    /** The hour labels' column. */
    val Gutter = 52.dp
    /** The smallest a block is drawn, so a five-minute reminder stays tappable. */
    val BlockMin = 32.dp
    val NowLine = 2.dp
    val Hairline = 1.dp
    /** Room left under the timeline so the last block is never hidden behind the bottom stack. */
    val BottomStack = 176.dp
}
