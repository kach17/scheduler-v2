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
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.unit.Dp
import sched.app.R

/**
 * Material 3 Expressive with the wallpaper's colours (dynamic colour is always there: minSdk is 31) and the expressive spring
 * motion. Light or dark follows the phone. No screen picks a colour, size or type style: it asks the kit by role.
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

/**
 * Every colour, by what it means. The widget's res/values/colors.xml carries the same roles (ink_background, ink_main,
 * ink_muted, ink_accent) from the same dynamic palette, so app and widget agree.
 */
object Ink {
    val background: Color @Composable get() = MaterialTheme.colorScheme.surface
    val main: Color @Composable get() = MaterialTheme.colorScheme.onSurface
    val muted: Color @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
    val accent: Color @Composable get() = MaterialTheme.colorScheme.primary
    val onAccent: Color @Composable get() = MaterialTheme.colorScheme.onPrimary
    val listening: Color @Composable get() = MaterialTheme.colorScheme.tertiary
    val onListening: Color @Composable get() = MaterialTheme.colorScheme.onTertiary
    val card: Color @Composable get() = MaterialTheme.colorScheme.surfaceContainerHigh
    val block: Color @Composable get() = MaterialTheme.colorScheme.secondaryContainer
    val onBlock: Color @Composable get() = MaterialTheme.colorScheme.onSecondaryContainer
    val notice: Color @Composable get() = MaterialTheme.colorScheme.inverseSurface
    val onNotice: Color @Composable get() = MaterialTheme.colorScheme.inverseOnSurface
    val noticeAction: Color @Composable get() = MaterialTheme.colorScheme.inversePrimary
    val chip: Color @Composable get() = MaterialTheme.colorScheme.primaryContainer
    val onChip: Color @Composable get() = MaterialTheme.colorScheme.onPrimaryContainer
    val danger: Color @Composable get() = MaterialTheme.colorScheme.error
    val dangerContainer: Color @Composable get() = MaterialTheme.colorScheme.errorContainer
    val onDangerContainer: Color @Composable get() = MaterialTheme.colorScheme.onErrorContainer
    val line: Color @Composable get() = MaterialTheme.colorScheme.outlineVariant
    val now: Color @Composable get() = MaterialTheme.colorScheme.error
}

/** Spacing, from res/values/dimens.xml: the one place these numbers live, shared with the widget. */
object Space {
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
    val Hairline: Dp @Composable get() = dimensionResource(R.dimen.hairline)
    val NowLine: Dp @Composable get() = dimensionResource(R.dimen.now_line)
    val SheetMax: Dp @Composable get() = dimensionResource(R.dimen.sheet_max)
}
