package com.pennywiseai.tracker.ui.components.cards

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.PennyWiseText
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.ui.theme.grey_dark
import com.pennywiseai.tracker.ui.theme.grey_light

/**
 * The app's one grouped-list pattern: sibling rows share a tonal surface and
 * are separated by a 2dp gutter, with the outer corners of the block rounded
 * and the interior corners nearly square. The shape does the grouping, so no
 * dividers are needed.
 *
 * [GroupedList] handles the gutter; each child passes its
 * [ListItemPosition] (use `ListItemPosition.from(index, size)`) so the corners
 * come out right without any per-screen shape maths.
 *
 * ```
 * GroupedList {
 *     items.forEachIndexed { i, item ->
 *         GroupedRow(position = ListItemPosition.from(i, items.size), onClick = …) { … }
 *     }
 * }
 * ```
 */
@Composable
fun GroupedList(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.Layout.groupedListGap),
        content = content
    )
}

/**
 * One row of a [GroupedList].
 *
 * Enforces the two things screens kept getting wrong by hand: a minimum height
 * that keeps the tap target above the accessibility floor even for a
 * single-line row, and consistent inner padding.
 */
@Composable
fun GroupedRow(
    position: ListItemPosition,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    contentPadding: PaddingValues = PaddingValues(
        horizontal = Spacing.md,
        vertical = Dimensions.Padding.listRowVertical
    ),
    minHeight: Dp = Dimensions.Component.minTouchTarget,
    verticalAlignment: Alignment.Vertical = Alignment.CenterVertically,
    horizontalArrangement: Arrangement.Horizontal = Arrangement.spacedBy(Spacing.md),
    /** What TalkBack says a tap does ("Double tap to …"), when the row alone doesn't say it. */
    onClickLabel: String? = null,
    content: @Composable RowScope.() -> Unit
) {
    val row: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = minHeight)
                .padding(contentPadding),
            horizontalArrangement = horizontalArrangement,
            verticalAlignment = verticalAlignment,
            content = content
        )
    }
    if (onClick == null) {
        Surface(
            modifier = modifier.fillMaxWidth(),
            color = containerColor,
            // A see-through container (the glass rows) has no colour of its own, and
            // contentColorFor would hand back whatever sits above it, which was black
            // on the dark theme. Such rows draw on a surface, so use onSurface.
            contentColor = if (containerColor.alpha == 0f) {
                MaterialTheme.colorScheme.onSurface
            } else {
                contentColorFor(containerColor).takeOrElse { MaterialTheme.colorScheme.onSurface }
            },
            shape = position.toShape(),
            content = row
        )
        return
    }
    // M3 Expressive segmented list item: same resting corners as the static
    // row, plus the native press/focus shape morph (to shapes.large) and
    // list-item semantics. Its tokens match ours (extraSmall interior,
    // large outer, 2dp gap), so the block looks identical at rest.
    SegmentedListItem(
        onClick = onClick,
        shapes = ListItemDefaults.shapes(shape = position.toShape()),
        // Our own min height (not the list item's 56dp default) and padding
        // inside the row, so row heights don't change.
        modifier = modifier
            .then(
                if (onClickLabel != null && enabled) {
                    Modifier.semantics { onClick(label = onClickLabel) { onClick(); true } }
                } else {
                    Modifier
                }
            )
            .fillMaxWidth()
            .defaultMinSize(minHeight = minHeight),
        enabled = enabled,
        // Same colours enabled or not: `enabled` only gates the click, as before
        // (disabled rows explain themselves, e.g. an error-coloured subtitle).
        colors = ListItemDefaults.segmentedColors(
            containerColor = containerColor,
            contentColor = contentColorFor(containerColor),
            disabledContainerColor = containerColor,
            disabledContentColor = contentColorFor(containerColor)
        ),
        contentPadding = PaddingValues(),
        content = row
    )
}

/**
 * A column variant of [GroupedRow] for rows whose content stacks (a row plus
 * an expanded dropdown or progress bar underneath).
 */
@Composable
fun GroupedColumn(
    position: ListItemPosition,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    contentPadding: PaddingValues = PaddingValues(
        horizontal = Spacing.md,
        vertical = Dimensions.Padding.listRowVertical
    ),
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(Spacing.smd),
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = containerColor,
        contentColor = contentColorFor(containerColor).takeOrElse { MaterialTheme.colorScheme.onSurface },
        shape = position.toShape()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding),
            verticalArrangement = verticalArrangement,
            content = content
        )
    }
}

/**
 * The tinted circle that leads a settings-style row. Kept here so every screen
 * uses the same circle size and the same glyph size inside it — a glyph that
 * is 24dp in one row and 20dp in the next is one of the tells that makes a
 * list look hand-assembled.
 */
@Composable
fun IconTile(
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = Dimensions.Icon.avatarLarge,
    glyphSize: Dp = Dimensions.Icon.medium,
    contentDescription: String? = null,
    shape: Shape = CircleShape,
) {
    // Cashiro's tinted tile: on a dark surface the pastel container becomes a
    // low-alpha wash of the glyph colour so the circles don't glare on dark glass.
    // The wash takes the lighter of the pair: with a dark on-colour (a monochrome
    // palette's onPrimaryContainer is near-black in dark) a wash of the glyph colour
    // was dark on dark and the whole tile vanished.
    val surface = MaterialTheme.colorScheme.surface
    val dark = surface.luminance() < 0.5f
    val ink = if (contentColor.luminance() >= containerColor.luminance()) contentColor else containerColor
    // In a light theme a tile is a pale disc. A caller's theme role can be a dark slab
    // there (a grey palette's primaryContainer is black, its secondaryContainer mid
    // grey under a black glyph): those fall back to the neutral tonal pair (#302).
    val slab = !dark && containerColor.compositeOver(surface).isGreySlab()
    val tileColor = when {
        dark -> ink.copy(alpha = 0.18f)
        slab -> grey_light
        else -> containerColor
    }
    val glyphColor = when {
        dark -> lerp(ink, Color.White, 0.35f)
        slab -> grey_dark
        else -> contentColor
    }
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = size, minHeight = size)
            .clip(shape)
            .background(tileColor),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = glyphColor,
            modifier = Modifier.size(glyphSize)
        )
    }
}

/**
 * Title + supporting text for a list row, weighted to fill the space between
 * the leading and trailing slots.
 *
 * Supporting text is `bodyMedium`/`onSurfaceVariant` rather than `bodySmall`:
 * at 12sp the second line of a two-line row is genuinely hard to read, and
 * the colour role already carries the "this is secondary" signal without
 * shrinking it.
 */
@Composable
fun RowScope.RowLabels(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    subtitleColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    titleMaxLines: Int = 1,
    subtitleMaxLines: Int = 2
) {
    Column(
        modifier = modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
    ) {
        Text(
            text = title,
            style = PennyWiseText.rowTitle,
            color = titleColor,
            maxLines = titleMaxLines,
            overflow = TextOverflow.Ellipsis
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = PennyWiseText.rowSubtitle,
                color = subtitleColor,
                maxLines = subtitleMaxLines,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * A grey (colourless) fill dark enough to read as a slab on a light page rather than a
 * tonal disc. Coloured fills are the caller's choice and are left alone.
 */
internal fun Color.isGreySlab(): Boolean =
    maxOf(red, green, blue) - minOf(red, green, blue) < GREY_TILE_CHROMA && luminance() < LIGHT_TILE_MIN_LUMINANCE

/** Below this luminance a light theme's grey tile reads as a dark slab. */
private const val LIGHT_TILE_MIN_LUMINANCE = 0.45f

/** Channel spread under which a tile fill counts as grey. */
private const val GREY_TILE_CHROMA = 0.08f

/**
 * The fill of a neutral icon or initials disc (#302): a pale grey in light themes, a
 * soft lift of the text colour in dark ones. Never a palette container role, which in
 * a grey palette is a black or mid-grey slab.
 */
@Composable
fun neutralDiscFill(): Color {
    val scheme = MaterialTheme.colorScheme
    return if (scheme.surface.luminance() < 0.5f) scheme.onSurface.copy(alpha = 0.14f) else grey_light
}

/** The glyph or text on a [neutralDiscFill] disc. */
@Composable
fun neutralDiscInk(): Color {
    val scheme = MaterialTheme.colorScheme
    return if (scheme.surface.luminance() < 0.5f) scheme.onSurfaceVariant else grey_dark
}
