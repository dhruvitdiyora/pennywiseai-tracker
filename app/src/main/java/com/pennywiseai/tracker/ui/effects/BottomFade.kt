package com.pennywiseai.tracker.ui.effects

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection

fun Modifier.bottomFade(
    fadeHeightPercentage: Float = 0.3f
): Modifier = this
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()
        drawRect(
            brush = Brush.verticalGradient(
                0f to Color.Black,
                (1f - fadeHeightPercentage) to Color.Black,
                1f to Color.Transparent
            ),
            blendMode = BlendMode.DstIn
        )
    }

/**
 * Fades the trailing [width] of a horizontally scrolling row while [enabled], so
 * content running past the edge reads as "more this way" rather than clipped.
 * Mirrors in right-to-left layouts.
 */
fun Modifier.endFade(width: Dp, enabled: Boolean = true): Modifier = if (!enabled) this else this
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()
        val fade = width.toPx().coerceAtMost(size.width)
        val rtl = layoutDirection == LayoutDirection.Rtl
        val edge = if (rtl) 0f else size.width
        val inner = if (rtl) fade else size.width - fade
        drawRect(
            brush = Brush.horizontalGradient(
                colors = listOf(Color.Black, Color.Transparent),
                startX = inner,
                endX = edge,
            ),
            blendMode = BlendMode.DstIn
        )
    }

/**
 * Fades the leading and/or trailing [width] of a horizontally scrolling row, so
 * content running past either edge reads as "more this way" rather than clipped.
 * Pass the row's `canScrollBackward` / `canScrollForward`. Mirrors in right-to-left layouts.
 */
fun Modifier.edgeFades(width: Dp, start: Boolean, end: Boolean): Modifier = if (!start && !end) this else this
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()
        val fade = width.toPx().coerceAtMost(size.width / 2f)
        val rtl = layoutDirection == LayoutDirection.Rtl
        val fadeLeft = if (rtl) end else start
        val fadeRight = if (rtl) start else end
        val left = if (fadeLeft) fade / size.width else 0f
        val right = if (fadeRight) 1f - fade / size.width else 1f
        drawRect(
            brush = Brush.horizontalGradient(
                0f to (if (fadeLeft) Color.Transparent else Color.Black),
                left to Color.Black,
                right to Color.Black,
                1f to (if (fadeRight) Color.Transparent else Color.Black),
            ),
            blendMode = BlendMode.DstIn
        )
    }

/**
 * Fades the top [height] of scrolling content while [enabled] (it has scrolled), so
 * a row passing under a fixed header dissolves instead of sitting flush against it.
 */
fun Modifier.topFade(height: Dp, enabled: Boolean = true): Modifier = if (!enabled) this else this
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()
        val fade = height.toPx().coerceAtMost(size.height)
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color.Transparent, Color.Black),
                startY = 0f,
                endY = fade,
            ),
            blendMode = BlendMode.DstIn
        )
    }
