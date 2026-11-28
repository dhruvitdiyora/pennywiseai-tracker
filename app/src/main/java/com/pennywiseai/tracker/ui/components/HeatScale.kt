package com.pennywiseai.tracker.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import com.pennywiseai.tracker.ui.theme.isDark
import com.pennywiseai.tracker.ui.theme.warning

/** Steps in the shared heat scale, not counting the empty level 0. */
const val HEAT_LEVELS = 4

/**
 * The one heat scale for Home's activity grid, the Analytics heatmap and the
 * spending calendar: level 0 is an empty cell on the card, then [levels]
 * shades of `primary` up to full strength. A faint tint all but vanishes next
 * to the empty grey cells, so both themes start the scale at a clearly coloured
 * shade (light a little lower than dark, which needs more to show on a dark page). The legends draw from the same function, so the key always matches.
 *
 * A grey `primary` (monochrome wallpaper palettes) made every level a grey that
 * was hard to tell apart from the next and from the empty cells, so then the
 * scale takes the warm `warning` hue instead: heat, in colour.
 */
@Composable
@ReadOnlyComposable
fun heatLevelColor(level: Int, levels: Int = HEAT_LEVELS): Color {
    val colors = MaterialTheme.colorScheme
    if (level <= 0) return colors.surfaceContainerHigh
    val step = level.coerceAtMost(levels)
    val first = if (colors.isDark) DARK_FIRST_SHADE else LIGHT_FIRST_SHADE
    val alpha = if (levels <= 1) 1f else first + (1f - first) * (step - 1) / (levels - 1)
    return chromaticOr(colors.primary, colors.warning).copy(alpha = alpha)
}

/**
 * [primary] unless it is (nearly) grey, then [fallback]. A monochrome theme's primary
 * is near white in dark: a fill drawn in it reads as an empty, plain-white bar.
 */
internal fun chromaticOr(primary: Color, fallback: Color): Color {
    val max = maxOf(primary.red, primary.green, primary.blue)
    val min = minOf(primary.red, primary.green, primary.blue)
    return if (max - min < GREY_CHROMA) fallback else primary
}

/** Channel spread under which a colour reads as grey. */
private const val GREY_CHROMA = 0.08f

/** [heatLevelColor]'s level for a share (0..1) of the busiest cell; 0 stays empty. */
fun heatLevelFor(fraction: Float, levels: Int = HEAT_LEVELS): Int =
    if (fraction <= 0f) 0 else (kotlin.math.ceil(fraction.coerceAtMost(1f) * levels).toInt()).coerceIn(1, levels)

/** The lightest shade's opacity in a dark theme, enough to tell from an empty cell. */
private const val DARK_FIRST_SHADE = 0.4f

/**
 * The lightest shade's opacity in light: a 25% amber wash was a beige barely apart
 * from the empty cells' grey.
 */
private const val LIGHT_FIRST_SHADE = 0.35f
