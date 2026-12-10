@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package sched.app.kit

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.unit.Dp
import sched.app.R

/**
 * Material 3 Expressive with the phone's own colours (minSdk 31 always has them) and the expressive springs. `dark` follows the
 * Theme setting; `dynamic` is off only in the screenshot tests, which need one fixed palette. DESIGN.md, Tokens.
 */
@Composable
fun SchedTheme(dark: Boolean, dynamic: Boolean = true, content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val scheme = when {
        dynamic && dark -> dynamicDarkColorScheme(ctx)
        dynamic -> dynamicLightColorScheme(ctx)
        dark -> darkColorScheme()
        else -> lightColorScheme()
    }
    MaterialExpressiveTheme(colorScheme = scheme, motionScheme = MotionScheme.expressive()) {
        CompositionLocalProvider(LocalContentColor provides scheme.onSurface, content = content)
    }
}

/**
 * Every colour, by what it means (DESIGN.md, Colour). The accent marks only the now-line, the next thing, what is selected and
 * the one primary button. The widget's res/values/colors.xml carries the same roles.
 */
object Ink {
    val ground: Color @Composable get() = MaterialTheme.colorScheme.surface
    val raised: Color @Composable get() = MaterialTheme.colorScheme.surfaceContainerLow
    val group: Color @Composable get() = MaterialTheme.colorScheme.surfaceContainer
    val block: Color @Composable get() = MaterialTheme.colorScheme.surfaceContainerHigh
    val accent: Color @Composable get() = MaterialTheme.colorScheme.primary
    val onAccent: Color @Composable get() = MaterialTheme.colorScheme.onPrimary
    val accentSoft: Color @Composable get() = MaterialTheme.colorScheme.primaryContainer
    val onAccentSoft: Color @Composable get() = MaterialTheme.colorScheme.onPrimaryContainer
    val warm: Color @Composable get() = MaterialTheme.colorScheme.tertiaryContainer
    val onWarm: Color @Composable get() = MaterialTheme.colorScheme.onTertiaryContainer
    val remove: Color @Composable get() = MaterialTheme.colorScheme.error
    val main: Color @Composable get() = MaterialTheme.colorScheme.onSurface
    val quiet: Color @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
}

/** Spacing, from res/values/dimens.xml: the one place these numbers live, shared with the widget. */
object Space {
    val Xxs: Dp @Composable get() = dimensionResource(R.dimen.space_xxs)
    val Xs: Dp @Composable get() = dimensionResource(R.dimen.space_xs)
    val S: Dp @Composable get() = dimensionResource(R.dimen.space_s)
    val M: Dp @Composable get() = dimensionResource(R.dimen.space_m)
    val L: Dp @Composable get() = dimensionResource(R.dimen.space_l)
    val Xl: Dp @Composable get() = dimensionResource(R.dimen.space_xl)
}

/** Sizes, from res/values/dimens.xml. */
object Measure {
    val Touch: Dp @Composable get() = dimensionResource(R.dimen.touch)
    val Icon: Dp @Composable get() = dimensionResource(R.dimen.icon)
    val IconSmall: Dp @Composable get() = dimensionResource(R.dimen.icon_small)
    val Mic: Dp @Composable get() = dimensionResource(R.dimen.mic)
    val Heard: Dp @Composable get() = dimensionResource(R.dimen.heard)
    val Hour: Dp @Composable get() = dimensionResource(R.dimen.hour)
    val Gutter: Dp @Composable get() = dimensionResource(R.dimen.gutter)
    val BlockMin: Dp @Composable get() = dimensionResource(R.dimen.block_min)
    val NowLine: Dp @Composable get() = dimensionResource(R.dimen.now_line)
    val NowDot: Dp @Composable get() = dimensionResource(R.dimen.now_dot)
    val Dot: Dp @Composable get() = dimensionResource(R.dimen.dot)
    val DayCell: Dp @Composable get() = dimensionResource(R.dimen.day_cell)
}

/** How far a stepped-back thing (past, done) fades. */
const val FADED = 0.5f
/** How far the timeline dims while something else has the focus. */
const val DIMMED = 0.38f
