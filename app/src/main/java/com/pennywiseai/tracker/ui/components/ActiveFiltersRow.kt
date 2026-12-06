package com.pennywiseai.tracker.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.ui.effects.edgeFades

/**
 * One filter in force, as [ActiveFiltersRow] shows it; [onRemove] puts just it back
 * to its default (upstream #1592's removable filters). [category]: the one category
 * it narrows to, whose own icon then stands in for [icon].
 */
internal class ActiveFilter(
    val key: String,
    val label: String,
    val icon: ImageVector,
    val category: String? = null,
    /** Spoken before the label ("Account, Savings"), so a bare value still says what it filters. */
    val kind: String? = null,
    val onRemove: () -> Unit
)

/**
 * The filters in force as one scrolling row of removable chips, "Clear filters"
 * first so it's reachable however many there are. The row bleeds to the screen
 * edge like our period chips; the first chip lines up with the content.
 */
@Composable
internal fun ActiveFiltersRow(
    filters: List<ActiveFilter>,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val rowState = rememberLazyListState()
    LazyRow(
        state = rowState,
        modifier = modifier
            .fillMaxWidth()
            .edgeFades(Spacing.xl, start = rowState.canScrollBackward, end = rowState.canScrollForward),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        contentPadding = PaddingValues(horizontal = Dimensions.Padding.content),
        verticalAlignment = Alignment.CenterVertically
    ) {
        item(key = "clearAll") {
            AssistChip(
                onClick = onClearAll,
                label = { Text(stringResource(R.string.txn_list_clear_filters)) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(AssistChipDefaults.IconSize)
                    )
                },
                shape = MaterialTheme.shapes.medium,
                // As tall as the removable chips beside it (their touch-target height).
                modifier = Modifier.heightIn(min = Dimensions.Component.minTouchTarget)
            )
        }
        items(filters.size, key = { filters[it].key }) { index ->
            val filter = filters[index]
            RemovableFilterChip(
                label = filter.label,
                icon = filter.icon,
                onRemove = filter.onRemove,
                modifier = Modifier.animateItem(),
                filterKind = filter.kind,
                maxLines = 1,
                category = filter.category
            )
        }
    }
}
