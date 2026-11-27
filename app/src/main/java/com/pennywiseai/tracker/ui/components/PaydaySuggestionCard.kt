package com.pennywiseai.tracker.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.ui.icons.iconax.Calendar
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import dev.chrisbanes.haze.HazeState

/**
 * One-time Home card: "your salary seems to arrive on day [day], start budgets then?"
 * A [NoticeCard] suggestion.
 */
@Composable
fun PaydaySuggestionCard(
    day: Int,
    onAccept: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    blurEffects: Boolean = false,
    hazeState: HazeState? = null,
) {
    NoticeCard(
        icon = Iconax.Calendar,
        title = stringResource(R.string.home_payday_card_title),
        body = stringResource(R.string.home_payday_card_body, day),
        actionLabel = stringResource(R.string.home_payday_card_action, day),
        onAction = onAccept,
        onDismiss = onDismiss,
        dismissContentDescription = stringResource(R.string.home_payday_card_dismiss),
        blurEffects = blurEffects,
        hazeState = hazeState,
        modifier = modifier,
    )
}
