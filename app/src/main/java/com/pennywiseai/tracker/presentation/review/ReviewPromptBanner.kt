package com.pennywiseai.tracker.presentation.review

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.domain.review.ReviewKind
import com.pennywiseai.tracker.domain.review.ReviewPrompt
import com.pennywiseai.tracker.domain.review.isCalendarMonth
import com.pennywiseai.tracker.ui.components.NoticeCard
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.StatusUp
import com.pennywiseai.tracker.utils.AppDates
import com.pennywiseai.tracker.utils.DateRangeUtils

/**
 * The once-a-month invitation to review a finished cycle, and in January the year.
 *
 * Phrased as something the user gets ("July, summed up") rather than a favour they're
 * being asked for. It appears in the feed rather than as a push notification — a
 * promotional push from an app holding SMS permission is how you get muted, and it would
 * contradict the no-ads positioning. Dismissal is honoured for the whole period.
 */
@Composable
fun ReviewPromptBanner(
    prompt: ReviewPrompt,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isYear = prompt.kind == ReviewKind.YEAR
    val label = if (isYear) {
        prompt.start.year.toString()
    } else if (isCalendarMonth(prompt.start, prompt.end)) {
        prompt.start.format(AppDates.pattern("MMMM"))
    } else {
        // Explicit dates: "October" would be wrong for 25 Sep – 24 Oct.
        DateRangeUtils.formatDateRange(prompt.start, prompt.end)
    }

    NoticeCard(
        icon = Iconax.StatusUp,
        title = stringResource(if (isYear) R.string.review_banner_year_title else R.string.share_banner_title, label),
        body = stringResource(if (isYear) R.string.review_banner_year_subtitle else R.string.share_banner_subtitle),
        onClick = onOpen,
        onDismiss = onDismiss,
        dismissContentDescription = stringResource(R.string.share_banner_dismiss),
        modifier = modifier,
    )
}
