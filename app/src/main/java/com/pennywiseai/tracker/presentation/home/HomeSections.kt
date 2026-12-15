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
import com.pennywiseai.tracker.data.database.entity.AccountBalanceEntity
import com.pennywiseai.tracker.domain.spending.CardTotals
import com.pennywiseai.tracker.presentation.accounts.displayName
import com.pennywiseai.tracker.presentation.reimbursements.pendingByCurrency
import com.pennywiseai.tracker.ui.components.AmountByCurrency
import com.pennywiseai.tracker.ui.components.NoticeCard
import com.pennywiseai.tracker.ui.components.NoticeTone
import com.pennywiseai.tracker.ui.components.cards.GlassCard
import com.pennywiseai.tracker.ui.components.cards.SectionHeaderV2
import com.pennywiseai.tracker.ui.icons.iconax.Card
import com.pennywiseai.tracker.ui.icons.iconax.Category2
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.ReceiptItem
import com.pennywiseai.tracker.ui.theme.*

// What each Home section shows. HomeScreen owns the order, the data guards
// and the entrance stagger; these are the bodies it places in the list.

/**
 * "3 transactions this month need a category": a count only, no amounts. Tapping walks
 * all of them in the category picker, oldest first, as the evening recap does.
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
            count > 1 -> stringResource(R.string.notif_daily_action_sort_all)
            else -> stringResource(R.string.notif_daily_action_sort)
        },
        onAction = onSort,
        onClick = onSort,
        modifier = modifier,
    )
}

/**
 * The cards' unused limit (#1393), per currency, over the cards with a limit set: one glass
 * row under Home's account cards, opening Accounts where the cards' totals are. Each card
 * shows what it owes on its own card; only the total lives here. Nothing when no card has
 * a limit. Hidden amounts follow Home's eye (the formatter masks them).
 */
@Composable
internal fun HomeUnusedCardLimitRow(
    creditCards: List<AccountBalanceEntity>,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    blurEffects: Boolean = com.pennywiseai.tracker.ui.effects.LocalBlurEffects.current,
    hazeState: dev.chrisbanes.haze.HazeState? = null,
) {
    val cardsWithLimit = creditCards.count(CardTotals::hasLimit)
    if (cardsWithLimit == 0) return
    GlassCard(
        onClick = onOpen,
        shape = MaterialTheme.shapes.large,
        blurEffects = blurEffects,
        hazeState = hazeState,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.smd),
            modifier = Modifier.semantics(mergeDescendants = true) {},
        ) {
            Icon(
                imageVector = Iconax.Card,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(Dimensions.Icon.inline),
            )
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.home_accounts_unused_limit),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
                Text(
                    text = pluralStringResource(R.plurals.home_accounts_unused_limit_cards, cardsWithLimit, cardsWithLimit),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            // One currency per line: on one line, three currencies left the title no room.
            AmountByCurrency(
                totals = CardTotals.unusedLimit(creditCards),
                style = PennyWiseText.amountRow,
                color = MaterialTheme.colorScheme.onSurface,
                horizontalAlignment = Alignment.End,
            )
        }
    }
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
                    val (icon, color) = com.pennywiseai.tracker.presentation.insights.insightStyle(insight)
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

/**
 * Money still to be paid back (#1789): one header-less glass row, the total per currency at
 * the end (never one figure across currencies); the card opens Reimbursements.
 */
@Composable
internal fun HomeReimbursementsSection(
    pending: List<com.pennywiseai.tracker.data.database.entity.TransactionEntity>,
    onNavigateToReimbursements: () -> Unit,
    modifier: Modifier = Modifier,
    blurEffects: Boolean = com.pennywiseai.tracker.ui.effects.LocalBlurEffects.current,
    hazeState: dev.chrisbanes.haze.HazeState? = null,
) {
    val totals = remember(pending) { pendingByCurrency(pending) }
    GlassCard(
        onClick = onNavigateToReimbursements,
        shape = MaterialTheme.shapes.large,
        blurEffects = blurEffects,
        hazeState = hazeState,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.smd),
            modifier = Modifier.semantics(mergeDescendants = true) {},
        ) {
            Icon(
                imageVector = Iconax.ReceiptItem,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(Dimensions.Icon.inline),
            )
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.reimburse_waiting_label),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
                Text(
                    text = pluralStringResource(R.plurals.reimburse_pending_count, pending.size, pending.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            AmountByCurrency(
                totals = totals,
                style = PennyWiseText.amountRow,
                color = MaterialTheme.colorScheme.onSurface,
                horizontalAlignment = Alignment.End,
            )
        }
    }
}
