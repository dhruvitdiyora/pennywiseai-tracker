package com.pennywiseai.tracker.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import com.pennywiseai.tracker.ui.theme.isDark

/** Steps in the shared heat scale, not counting the empty level 0. */
const val HEAT_LEVELS = 4

/**
 * The one heat scale for Home's activity grid, the Analytics heatmap and the
 * spending calendar: level 0 is an empty cell on the card, then [levels]
 * shades of `primary` up to full strength. A faint tint of primary all but
 * vanishes on a dark page, so dark starts the scale stronger; light keeps even
 * steps. The legends draw from the same function, so the key always matches.
 */
@Composable
@ReadOnlyComposable
fun heatLevelColor(level: Int, levels: Int = HEAT_LEVELS): Color {
    val colors = MaterialTheme.colorScheme
    if (level <= 0) return colors.surfaceContainerHigh
    val step = level.coerceAtMost(levels)
    val first = if (colors.isDark) DARK_FIRST_SHADE else 1f / levels
    val alpha = if (levels <= 1) 1f else first + (1f - first) * (step - 1) / (levels - 1)
    return colors.primary.copy(alpha = alpha)
}

/** [heatLevelColor]'s level for a share (0..1) of the busiest cell; 0 stays empty. */
fun heatLevelFor(fraction: Float, levels: Int = HEAT_LEVELS): Int =
    if (fraction <= 0f) 0 else (kotlin.math.ceil(fraction.coerceAtMost(1f) * levels).toInt()).coerceIn(1, levels)

/** The lightest shade's opacity in a dark theme, enough to tell from an empty cell. */
private const val DARK_FIRST_SHADE = 0.4f
