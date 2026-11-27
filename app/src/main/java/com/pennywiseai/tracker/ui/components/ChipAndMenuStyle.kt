package com.pennywiseai.tracker.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.SelectableChipColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupProperties

/*
 * One selected-chip colour and one menu look for the whole app. Before these, the app
 * had five selected-chip fills (secondary, tertiary and primary containers, solid
 * primary, per-field colours) and menus with three different shapes.
 */

/**
 * The colours every filter / choice chip uses: a quiet unselected chip, and the
 * selected one filled with `secondaryContainer` (Material's own selected-chip role) so
 * a row of chips reads as one set with one clear selection. Pass it to `FilterChip`
 * with `shapes = FilterChipDefaults.shapes()`; `ExpressiveFilterChip` and
 * `PeriodFilterChip` already do.
 */
@Composable
fun pennyWiseChipColors(): SelectableChipColors = FilterChipDefaults.filterChipColors(
    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
    selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
    selectedLeadingIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
    selectedTrailingIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
)

/**
 * The app's dropdown menu: Material's [DropdownMenu] with `shapes.large` corners on the
 * default menu container, no extra elevation tint. Same slots as [DropdownMenu]; use it
 * for every overflow, action and picker menu. Single-choice items still use
 * `SelectableDropdownMenuItem` with `MenuDefaults.itemShape(index, count)`.
 */
@Composable
fun PennyWiseDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    offset: DpOffset = DpOffset(0.dp, 0.dp),
    scrollState: ScrollState = rememberScrollState(),
    properties: PopupProperties = PopupProperties(focusable = true),
    content: @Composable ColumnScope.() -> Unit,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        offset = offset,
        scrollState = scrollState,
        properties = properties,
        shape = MaterialTheme.shapes.large,
        containerColor = MenuDefaults.containerColor,
        content = content,
    )
}
