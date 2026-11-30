package com.pennywiseai.tracker.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButtonColors
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SelectableChipColors
import androidx.compose.material3.ToggleButtonColors
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupProperties
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.isAppInDarkTheme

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
 * The checked colours for a connected toggle-button group ([ConnectedChoiceRow]):
 * the same calm `secondaryContainer` as [pennyWiseChipColors]. Material's default
 * checked fill is solid `primary`, a white slab in dark and a black one in light
 * under a monochrome palette (the Net worth currency and range pickers).
 */
@Composable
fun pennyWiseToggleButtonColors(): ToggleButtonColors = ToggleButtonDefaults.colors(
    checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
    checkedContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
)

/**
 * Segmented-button colours with the same selected fill as [pennyWiseChipColors],
 * borderless on a quiet [inactiveContainerColor]. A `primaryContainer` active
 * segment was the light-grey slab in dark under a monochrome palette.
 */
@Composable
fun pennyWiseSegmentedButtonColors(
    inactiveContainerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
): SegmentedButtonColors = SegmentedButtonDefaults.colors(
    activeContainerColor = MaterialTheme.colorScheme.secondaryContainer,
    activeContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    activeBorderColor = Color.Transparent,
    inactiveContainerColor = inactiveContainerColor,
    inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    inactiveBorderColor = Color.Transparent,
)

/**
 * The app's dropdown menu: Material's [DropdownMenu] with `shapes.large` corners on a
 * `surfaceContainerHigh` container, a step above the cards it opens over, with the
 * dialog shadow and, in dark, a hairline edge: on a dark page a menu on the cards' own
 * tone had no edge at all. No elevation tint. Same slots as [DropdownMenu]; use it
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
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = Dimensions.Elevation.none,
        shadowElevation = Dimensions.Elevation.dialog,
        border = if (isAppInDarkTheme()) {
            BorderStroke(Dimensions.Component.hairline, MaterialTheme.colorScheme.outlineVariant)
        } else {
            null
        },
        content = content,
    )
}

/**
 * The fill for every floating action button. `primaryContainer` is the light-grey
 * tone-85 slab under a monochrome (Dynamic) palette in dark, and FABs glared on
 * every list; `secondaryContainer` is Material's tonal fill and stays calm in both
 * themes and every palette. Pair it with [pennyWiseFabContentColor].
 */
val pennyWiseFabContainerColor: Color
    @Composable get() = MaterialTheme.colorScheme.secondaryContainer

/** The glyph and label colour on [pennyWiseFabContainerColor]. */
val pennyWiseFabContentColor: Color
    @Composable get() = MaterialTheme.colorScheme.onSecondaryContainer

/**
 * The fill of a selected tile or choice card (an account, a loan event, a currency):
 * the selected-chip role, with no outline. A primary rim drew a hard white (or black)
 * ring in the grey palettes, unlike the calm chips beside it (#427).
 */
@Composable
fun pennyWiseSelectedTileColor(): Color = MaterialTheme.colorScheme.secondaryContainer

/** Text and icons on [pennyWiseSelectedTileColor]. */
@Composable
fun pennyWiseOnSelectedTileColor(): Color = MaterialTheme.colorScheme.onSecondaryContainer

/**
 * Colours for a full-width call to action (Share, Settle, Pay, Apply…). A solid
 * `primary` slab across the screen is pure white in dark and pure black in light
 * under a monochrome palette; the tonal fill keeps the action clear without the
 * glare. Small inline buttons keep Material's default.
 */
@Composable
fun pennyWiseWideButtonColors(): ButtonColors = ButtonDefaults.buttonColors(
    containerColor = MaterialTheme.colorScheme.secondaryContainer,
    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
)
