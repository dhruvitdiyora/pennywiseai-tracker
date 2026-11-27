package com.pennywiseai.tracker.presentation.home

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.ui.components.NoticeCard
import com.pennywiseai.tracker.ui.components.NoticeTone
import com.pennywiseai.tracker.ui.components.cards.GlassCard
import com.pennywiseai.tracker.ui.components.cards.SectionHeaderV2
import com.pennywiseai.tracker.ui.icons.iconax.Category2
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.theme.*

// What each Home section shows. HomeScreen owns the order, the data guards
// and the entrance stagger; these are the bodies it places in the list.

/** How many unsorted rows one tap on the "Needs a category" card walks, oldest first. */
internal const val UNSORTED_WALK_SIZE = 20

/**
 * "3 transactions this month need a category": a count only, no amounts. Tapping walks
 * the oldest [UNSORTED_WALK_SIZE] in the category picker, as the evening recap does.
 */
@Composable
internal fun HomeUnsortedCard(
    count: Int,
    onSort: () -> Unit,
    modifier: Modifier = Modifier,
) {
    NoticeCard(
        icon = Iconax.Category2,
        title = pluralStringResource(R.plurals.home_unsorted_title, count, count),
        body = pluralStringResource(R.plurals.home_unsorted_body, count),
        tone = NoticeTone.Neutral,
        actionLabel = when {
            count > UNSORTED_WALK_SIZE -> stringResource(R.string.home_unsorted_action_batch, UNSORTED_WALK_SIZE)
            count > 1 -> stringResource(R.string.notif_daily_action_sort_all)
            else -> stringResource(R.string.notif_daily_action_sort)
        },
        onAction = onSort,
        onClick = onSort,
        modifier = modifier,
    )
}

/**
 * The two insights that matter most, in any currency; the card opens the Insights page.
 * [homeCurrency] is the one the rest of Home shows.
 */
@Composable
internal fun HomeInsightsSection(
    insights: List<com.pennywiseai.tracker.domain.insights.Insight>,
    homeCurrency: String,
    onNavigateToInsights: () -> Unit
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(Spacing.Layout.headerToContent)
    ) {
        SectionHeaderV2(
            title = stringResource(R.string.home_section_insights),
            modifier = Modifier.padding(horizontal = Dimensions.Padding.content),
            action = {
                TextButton(onClick = onNavigateToInsights, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(R.string.home_view_all))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        modifier = Modifier.size(Dimensions.Icon.small)
                    )
                }
            }
        )
        GlassCard(
            onClick = onNavigateToInsights,
            shape = MaterialTheme.shapes.large,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Dimensions.Padding.content)
        ) {
            // Titles like "Your money would last 4 months" don't name a currency, so say
            // which each is once any isn't the one Home shows.
            val showCurrency = insights.any { it.currency != homeCurrency }
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.smd)) {
                insights.forEach { insight ->
                    val (icon, color) = com.pennywiseai.tracker.presentation.insights.severityStyle(insight.severity)
                    // Without section headers here, the icon says how much it matters: "Needs attention, …".
                    Row(
                        modifier = Modifier.semantics(mergeDescendants = true) {},
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.smd)
                    ) {
                        Icon(
                            icon,
                            contentDescription = com.pennywiseai.tracker.presentation.insights.severityLabel(insight.severity),
                            tint = color,
                            modifier = Modifier.size(Dimensions.Icon.medium)
                        )
                        Text(
                            text = com.pennywiseai.tracker.presentation.insights.insightText(insight).title,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f)
                        )
                        if (showCurrency) {
                            Text(
                                text = insight.currency,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
