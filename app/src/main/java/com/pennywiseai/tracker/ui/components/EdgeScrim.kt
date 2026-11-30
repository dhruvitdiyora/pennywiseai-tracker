package com.pennywiseai.tracker.ui.components

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp

/*
 * The scrim under a pinned bar (#101, #301): content that scrolls up to a bar's bottom
 * edge dissolves into the page colour instead of being sliced, so the lower half of a
 * cut header never stays legible at full contrast.
 *
 * It is drawn by the bar's own outermost node, outside any graphics layer: a scrim
 * drawn inside the bar's animated, blurred layer is clipped to the bar's bounds on a
 * device (the layer is rendered offscreen at its own size), which is how the previous
 * below-the-bar fade never showed on the phone.
 */

/** How far below a pinned bar its scrim reaches into the content. */
val PinnedEdgeScrimHeight = 28.dp

/**
 * Page-colour alpha along the scrim, top to bottom. It holds near-solid through the
 * first 12dp (0.43 of its depth), so a line cut by the bar is at most a faint trace
 * there, then eases out so the content below reads normally.
 */
private val SCRIM_STOPS = arrayOf(
    0f to 1f,
    0.25f to 0.94f,
    0.43f to 0.8f,
    0.7f to 0.36f,
    1f to 0f,
)

/** Draws the scrim from [top] down, in [color] at [alpha]. */
private fun DrawScope.drawPinnedEdgeScrim(color: Color, top: Float, alpha: Float) {
    if (alpha <= 0f) return
    val depth = PinnedEdgeScrimHeight.toPx()
    drawRect(
        brush = Brush.verticalGradient(
            colorStops = SCRIM_STOPS.map { (at, a) -> at to color.copy(alpha = color.alpha * a) }.toTypedArray(),
            startY = top,
            endY = top + depth,
        ),
        topLeft = Offset(0f, top),
        size = Size(size.width, depth),
        alpha = alpha.coerceIn(0f, 1f),
    )
}

/**
 * For a pinned bar: after drawing the bar, draws the scrim just below its bottom edge,
 * over the content scrolling beneath it. [alpha] is read at draw time (the bar's
 * collapsed fraction), so scrolling never recomposes for it.
 */
fun Modifier.scrimBelow(color: Color, alpha: () -> Float): Modifier = drawWithContent {
    drawContent()
    drawPinnedEdgeScrim(color, top = size.height, alpha = alpha())
}

/**
 * For a list under a fixed header (Transactions' search field): draws the scrim over
 * the top edge of the list itself, at [alpha].
 */
fun Modifier.scrimAtTop(color: Color, alpha: () -> Float): Modifier = drawWithContent {
    drawContent()
    drawPinnedEdgeScrim(color, top = 0f, alpha = alpha())
}

/**
 * 1 while the list's top edge cuts through an item, 0 while the topmost item starts at
 * or below it (including a sticky header pinned flush to the edge), easing in over the
 * first [easePx] pixels of the cut so the scrim never pops.
 */
fun LazyListState.topEdgeCutFraction(easePx: Float): Float {
    val info = layoutInfo
    val start = info.viewportStartOffset
    // The item drawn at the edge: a pinned sticky header sits over the rows scrolling
    // under it, and is the one with the greatest offset among those spanning the edge.
    val atEdge = info.visibleItemsInfo
        .filter { it.offset <= start && it.offset + it.size > start }
        .maxByOrNull { it.offset }
        ?: return 0f
    val cut = (start - atEdge.offset).toFloat()
    return if (easePx <= 0f) (if (cut > 0f) 1f else 0f) else (cut / easePx).coerceIn(0f, 1f)
}

/**
 * For a sticky header (#401): 1 while rows that follow the header with [key] are
 * scrolling under it, 0 while they sit at or below its bottom edge (the header at
 * rest, or not visible), easing in over the first [easePx] pixels of overlap.
 */
fun LazyListState.stickyHeaderOverlapFraction(key: Any, easePx: Float): Float {
    val items = layoutInfo.visibleItemsInfo
    val header = items.firstOrNull { it.key == key } ?: return 0f
    val nextTop = items.filter { it.index > header.index }.minOfOrNull { it.offset } ?: return 0f
    val overlap = (header.offset + header.size - nextTop).toFloat()
    return if (easePx <= 0f) (if (overlap > 0f) 1f else 0f) else (overlap / easePx).coerceIn(0f, 1f)
}
