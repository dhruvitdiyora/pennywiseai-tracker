package com.pennywiseai.tracker.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.RefreshCircle
import dev.chrisbanes.haze.HazeState

/**
 * Home's compact entry to the Subscriptions screen's "Suggested" list:
 * "2 possible recurring bills — Netflix, Orange". A [NoticeCard] suggestion.
 */
@Composable
fun RecurringSuggestionsCard(
    merchantNames: List<String>,
    onReview: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    blurEffects: Boolean = false,
    hazeState: HazeState? = null,
) {
    val count = merchantNames.size
    val names = merchantNames.take(MAX_NAMES).joinToString(", ")
    NoticeCard(
        icon = Iconax.RefreshCircle,
        title = pluralStringResource(R.plurals.home_recurring_card_title, count, count),
        body = if (count > MAX_NAMES) {
            stringResource(R.string.home_recurring_card_body_more, names, count - MAX_NAMES)
        } else {
            stringResource(R.string.home_recurring_card_body, names)
        },
        actionLabel = stringResource(R.string.home_recurring_card_action),
        onAction = onReview,
        onDismiss = onDismiss,
        dismissContentDescription = stringResource(R.string.home_recurring_card_dismiss),
        onClick = onReview,
        blurEffects = blurEffects,
        hazeState = hazeState,
        modifier = modifier,
    )
}

private const val MAX_NAMES = 2
