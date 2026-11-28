package com.pennywiseai.tracker.ui.components

import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember

/**
 * Whether a floating FAB stack should show over [listState]'s list. Hide the
 * whole stack together, never one button of it.
 *
 * With [overRows] (the default, for dashboards whose cards carry no trailing
 * figure) it hides while the user scrolls forward and comes back on any scroll
 * up, at the top, and at the end.
 *
 * Without it (lists whose rows end in an amount or a control) it shows only
 * where nothing sits under it: at the end of the list, where the bottom padding
 * (`Dimensions.Component.fabStackScrollClearance`) leaves the band below the last
 * row empty, or on a list too short to reach the band. So it never rests on a
 * row's trailing amount, not even at the top of a long list.
 */
@Composable
fun rememberFabStackVisible(
    listState: ScrollableState,
    overRows: Boolean = true,
): State<Boolean> = remember(listState, overRows) {
    derivedStateOf {
        if (overRows) {
            !listState.canScrollBackward ||
                !listState.canScrollForward ||
                !listState.lastScrolledForward
        } else {
            !listState.canScrollForward
        }
    }
}
