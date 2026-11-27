package com.pennywiseai.tracker.ui.components.cards

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pennywiseai.tracker.ui.components.AmountText
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.PennyWiseText
import com.pennywiseai.tracker.ui.theme.Spacing

/**
 * Where a row sits inside a connected group, which decides which of its
 * corners are rounded. See [GroupedList] for the container.
 */
enum class ListItemPosition {
    Top,
    Middle,
    Bottom,
    Single;

    companion object {
        fun from(index: Int, size: Int): ListItemPosition {
            return when {
                size <= 1 -> Single
                index == 0 -> Top
                index == size - 1 -> Bottom
                else -> Middle
            }
        }
    }
}

/**
 * The single source of truth for grouped-row corners. Derived from the theme
 * shape scale so a change to the scale carries through, rather than being
 * re-typed as `RoundedCornerShape(16.dp)` per screen.
 *
 * Cashiro's list geometry: outer corners `largeIncreased` (20dp), interior
 * corners `small` (8dp) — soft enough to read as one block of glass tiles.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ListItemPosition.toShape(): CornerBasedShape {
    val outer = MaterialTheme.shapes.largeIncreased
    val inner = MaterialTheme.shapes.small

    return when (this) {
        ListItemPosition.Top -> outer.copy(
            bottomStart = inner.bottomStart,
            bottomEnd = inner.bottomEnd
        )
        ListItemPosition.Middle -> inner
        ListItemPosition.Bottom -> outer.copy(
            topStart = inner.topStart,
            topEnd = inner.topEnd
        )
        ListItemPosition.Single -> outer
    }
}

/**
 * A transaction-style row: leading avatar, title + one metadata line, trailing
 * amount.
 *
 * The subtitle uses `bodySmall` on purpose — it carries a joined metadata
 * string ("9 Jan · 3:42 PM · Food · Bal ₹1,234"), and a dense single line of
 * facts wants to stay visually subordinate to the merchant name. Rows whose
 * second line is real supporting *prose* should use
 * [RowLabels][com.pennywiseai.tracker.ui.components.cards.RowLabels] instead,
 * which sets it at `bodyMedium`.
 */
@Composable
fun ListItemCardV2(
    title: String,
    subtitle: String,
    amount: String,
    modifier: Modifier = Modifier,
    amountColor: Color = MaterialTheme.colorScheme.onSurface,
    leadingContent: @Composable (() -> Unit)? = null,
    trailingContent: @Composable (() -> Unit)? = null,
    shape: CornerBasedShape = ListItemPosition.Single.toShape(),
    contentPadding: Dp = Dimensions.Padding.cardCompact,
    /**
     * Separate horizontal / vertical insets (e.g. Cashiro's 16 x 12dp Home
     * rows). When set it replaces [contentPadding].
     */
    contentPaddingValues: PaddingValues? = null,
    /** Overrides the card's container colour when set (e.g. for selected state). */
    containerColor: Color? = null,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    /**
     * Optional structured rendering for metadata such as transaction tags.
     * [subtitle] remains the single accessibility sentence so assistive
     * technology does not announce each decorative tag independently.
     */
    subtitleContent: (@Composable () -> Unit)? = null,
) {
    val row: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .then(if (contentPaddingValues != null) Modifier.padding(contentPaddingValues) else Modifier)
                .fillMaxWidth()
                // Keeps a row tappable even when its content is a single short
                // line, without padding out rows that are already tall.
                .defaultMinSize(minHeight = Dimensions.Component.minTouchTarget),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingContent != null) {
                leadingContent()
                Spacer(modifier = Modifier.width(Spacing.smd))
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
            ) {
                Text(
                    text = title,
                    style = PennyWiseText.rowTitle,
                    // Explicit: an inherited content colour from a translucent
                    // parent can resolve dark on dark (seen on Account detail).
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (subtitleContent != null) {
                    Box(
                        modifier = Modifier.clearAndSetSemantics {
                            contentDescription = subtitle
                        }
                    ) {
                        subtitleContent()
                    }
                } else if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        style = PennyWiseText.metadata,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(Spacing.sm))

            if (trailingContent != null) {
                trailingContent()
            } else {
                // Shrinks to fit instead of cutting digits off.
                AmountText(
                    text = amount,
                    style = PennyWiseText.amountRow,
                    color = amountColor
                )
            }
        }
    }
    if (onClick == null) {
        PennyWiseCardV2(
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            contentPadding = if (contentPaddingValues != null) 0.dp else contentPadding,
            containerColor = containerColor,
            // Cashiro rows are bare solid surfaces: no border.
            border = BorderStroke(0.dp, Color.Transparent),
            onLongClick = onLongClick
        ) { row() }
        return
    }
    // Tappable rows are M3 Expressive segmented list items: same resting shape
    // and fill as the card, plus the native press/focus shape morph.
    SegmentedListItem(
        onClick = onClick,
        onLongClick = onLongClick,
        shapes = ListItemDefaults.shapes(shape = shape),
        modifier = modifier.fillMaxWidth(),
        colors = (containerColor ?: MaterialTheme.colorScheme.surfaceContainerLow).let {
            ListItemDefaults.segmentedColors(containerColor = it, contentColor = contentColorFor(it))
        },
        contentPadding = if (contentPaddingValues != null) PaddingValues() else PaddingValues(contentPadding),
        content = row
    )
}
