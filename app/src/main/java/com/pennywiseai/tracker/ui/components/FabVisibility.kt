package com.pennywiseai.tracker.ui.components

import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember

/**
 * Whether a floating FAB stack should show over [listState]'s list: at the top, after
 * any scroll up, and at the end. It hides while the user scrolls down, so the rows can
 * be read, and one small scroll up brings it back: adding never needs the end of a list.
 * Hide the whole stack together, never one button of it.
 *
 * The list still pads its end by the stack (`Dimensions.Component.fabScrollClearance`,
 * or `fabStackScrollClearance` for two buttons), so the last row scrolls clear of it.
 */
@Composable
fun rememberFabStackVisible(listState: ScrollableState): State<Boolean> = remember(listState) {
    derivedStateOf {
        !listState.canScrollBackward ||
            !listState.canScrollForward ||
            !listState.lastScrolledForward
    }
}
