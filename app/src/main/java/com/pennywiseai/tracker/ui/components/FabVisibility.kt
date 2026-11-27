package com.pennywiseai.tracker.ui.components

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember

/**
 * Whether a floating FAB stack should show over [listState]'s list: hidden while
 * the user scrolls forward (so it never rests on a row's trailing amount), back on
 * any scroll up, at the top, and at the end — where the list's bottom padding
 * (`Dimensions.Component.fabStackScrollClearance`) already lets the last row clear
 * the stack. Hide the whole stack together, never one button of it.
 */
@Composable
fun rememberFabStackVisible(listState: LazyListState): State<Boolean> = remember(listState) {
    derivedStateOf {
        !listState.canScrollBackward ||
            !listState.canScrollForward ||
            !listState.lastScrolledForward
    }
}
