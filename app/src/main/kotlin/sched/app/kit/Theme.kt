@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package sched.app.kit

import androidx.compose.animation.core.animateIntAsState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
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
 * Every colour, by what it means (DESIGN.md, Tokens). The accent marks only the now-line, the next thing, what is selected and
 * the one primary button. The widget's res/values/colors.xml carries the same roles.
 */
object Ink {
    val ground: Color @Composable get() = MaterialTheme.colorScheme.surface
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
    /** The edge of a quiet (outlined) button. */
    val outline: Color @Composable get() = MaterialTheme.colorScheme.outlineVariant
    /** A container grown open (the top bar into a panel, the dock into a sheet) and the dock's bar: one tone, with a shadow. */
    val overlay: Color @Composable get() = MaterialTheme.colorScheme.surfaceContainerLow
}

/**
 * The three shapes (DESIGN.md, Tokens), chosen by what a thing is, never by its state.
 */
object Corners {
    /** Anything you press: buttons, the mic, the dock's bar, days. Fully round. */
    val press: Shape = CircleShape
    /** Anything that holds content: blocks, row groups, fields. One radius. */
    val content: CornerBasedShape @Composable get() = MaterialTheme.shapes.large
    /** The dock grown into a sheet: large top corners, square against the bottom edge. */
    val sheet: Shape @Composable get() = MaterialTheme.shapes.extraLarge.copy(bottomStart = CornerSize(0), bottomEnd = CornerSize(0))
    /** The top bar, grown or not: large bottom corners, square against the top edge. */
    val panel: Shape @Composable get() = MaterialTheme.shapes.extraLarge.copy(topStart = CornerSize(0), topEnd = CornerSize(0))
    /** The press reaction: a held thing tightens to this, whatever its shape. */
    val pressed: Shape @Composable get() = MaterialTheme.shapes.medium

    /**
     * A button's shape, as it is pressed: fully round at rest, morphing toward the pressed corners while held; in a connected
     * group ([index] of [count]) round at the group's ends and tight where it meets its neighbours.
     */
    @Composable
    fun button(pressed: Boolean, index: Int = 0, count: Int = 1): Shape {
        val outer by animateIntAsState(if (pressed) PRESSED_PERCENT else ROUND_PERCENT, Motion.fastSpatial(), label = "corner")
        fun corner(end: Boolean) = CornerSize(if (end) outer else minOf(INNER_PERCENT, outer))
        return RoundedCornerShape(
            topStart = corner(index == 0), bottomStart = corner(index == 0),
            topEnd = corner(index == count - 1), bottomEnd = corner(index == count - 1),
        )
    }

    private const val ROUND_PERCENT = 50
    private const val PRESSED_PERCENT = 25
    private const val INNER_PERCENT = 12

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
    /** The dock's mic, centred: the main action, and the largest thing you press. */
    val MicLarge: Dp @Composable get() = dimensionResource(R.dimen.mic_large)
    /** The permission screen's hero shape. */
    val Hero: Dp @Composable get() = dimensionResource(R.dimen.hero)
    val BarText: Dp @Composable get() = dimensionResource(R.dimen.bar_text)
    val Hour: Dp @Composable get() = dimensionResource(R.dimen.hour)
    val Gutter: Dp @Composable get() = dimensionResource(R.dimen.gutter)
    val BlockMin: Dp @Composable get() = dimensionResource(R.dimen.block_min)
    val NowLine: Dp @Composable get() = dimensionResource(R.dimen.now_line)
    val NowDot: Dp @Composable get() = dimensionResource(R.dimen.now_dot)
    val Dot: Dp @Composable get() = dimensionResource(R.dimen.dot)
    val DayCell: Dp @Composable get() = dimensionResource(R.dimen.day_cell)
    val Lift: Dp @Composable get() = dimensionResource(R.dimen.lift)
    val PanelMax: Dp @Composable get() = dimensionResource(R.dimen.panel_max)
    /** A button in a bar or a row; a sheet's own buttons are large. */
    val Button: Dp @Composable get() = dimensionResource(R.dimen.button)
    val ButtonLarge: Dp @Composable get() = dimensionResource(R.dimen.button_large)
    val Outline: Dp @Composable get() = dimensionResource(R.dimen.outline)
}

/** How far a stepped-back thing (past, done) fades. */
const val FADED = 0.5f
/** How far the timeline dims while something else has the focus. */
const val DIMMED = 0.38f
