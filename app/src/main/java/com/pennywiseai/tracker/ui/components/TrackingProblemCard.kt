package com.pennywiseai.tracker.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.ui.icons.iconax.Danger
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.utils.TrackingProblem

/** Home warning while something stops SMS tracking: a [NoticeCard] in the warning tone. */
@Composable
fun TrackingProblemCard(
    problem: TrackingProblem,
    onFix: () -> Unit,
    modifier: Modifier = Modifier,
    /** Null where the card can't be put off (a challenge waits on it). */
    onDismiss: (() -> Unit)? = null,
    /** Opens the SMS check-up, a second action: Fix stays the one tap to the fix itself. */
    onCheckup: (() -> Unit)? = null,
) {
    NoticeCard(
        icon = Iconax.Danger,
        title = stringResource(R.string.home_tracking_card_title),
        body = stringResource(problem.bodyRes),
        tone = NoticeTone.Warning,
        actionLabel = stringResource(R.string.home_tracking_card_fix),
        onAction = onFix,
        secondaryActionLabel = onCheckup?.let { stringResource(R.string.sms_checkup_title) },
        onSecondaryAction = onCheckup,
        onDismiss = onDismiss,
        dismissContentDescription = stringResource(R.string.home_tracking_card_dismiss),
        onClick = onFix,
        modifier = modifier,
    )
}
