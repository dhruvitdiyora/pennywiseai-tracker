package com.pennywiseai.tracker.presentation.accounts.rewards

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.repository.CardRewards
import com.pennywiseai.tracker.domain.rewards.CapUnit
import com.pennywiseai.tracker.domain.rewards.GoalProgress
import com.pennywiseai.tracker.domain.rewards.RewardPeriods
import com.pennywiseai.tracker.domain.rewards.SpendGoalKind
import com.pennywiseai.tracker.domain.spending.CardBills
import com.pennywiseai.tracker.domain.spending.CardDueStatus
import com.pennywiseai.tracker.ui.components.cards.BudgetCardCaption
import com.pennywiseai.tracker.ui.components.cards.BudgetProgressTrack
import com.pennywiseai.tracker.ui.components.chromaticOr
import com.pennywiseai.tracker.ui.icons.iconax.Calendar
import com.pennywiseai.tracker.ui.icons.iconax.CalendarEdit
import com.pennywiseai.tracker.ui.icons.iconax.Card
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.PennyWiseText
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.ui.theme.credit
import com.pennywiseai.tracker.ui.theme.success
import com.pennywiseai.tracker.ui.theme.warning
import com.pennywiseai.tracker.utils.CurrencyFormatter
import java.time.LocalDate

/*
 * The rewards half of a credit card tile: statement and due dates, then a
 * soft inset panel with what the current cycle has earned against its cap and
 * the fee-waiver (or next) spend goal, in the budget cards' caption / figure /
 * track language. All figures are in the card's own currency; nothing here
 * sums across currencies.
 */

/** Indian issuers give 15 to 20 days after the statement; the app stores no due day. */
private const val ESTIMATED_DUE_DAYS = 18L

/** Credit used as a small ring with the percentage inside. */
@Composable
internal fun UtilisationRing(percent: Int, color: Color, modifier: Modifier = Modifier) {
    val description = stringResource(R.string.card_tile_utilisation_description, percent)
    Box(
        modifier = modifier
            .size(Dimensions.Component.goalRingSmall)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(
            progress = { (percent / 100f).coerceIn(0f, 1f) },
            modifier = Modifier.size(Dimensions.Component.goalRingSmall),
            color = color,
            strokeWidth = Dimensions.Component.goalRingSmallStroke,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            strokeCap = StrokeCap.Round,
        )
        Text(
            text = "$percent%",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = color,
            maxLines = 1,
        )
    }
}

/** A small tonal pill with a leading glyph, the tile's one action style. */
@Composable
internal fun TilePill(icon: ImageVector, text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = Dimensions.Alpha.divider),
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = Spacing.smd, vertical = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(Dimensions.Icon.small))
            Spacer(Modifier.width(Spacing.sm))
            Text(text = text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** What the card tile says about its bill: one to pay by [CardTileDates.due], one past due, or the next one. */
internal enum class CardTileBill { DUE, OVERDUE, NEXT }

/**
 * The dates the card tile shows. A bill still to pay comes first, due or overdue by
 * Card bills' own rule ([CardDueStatus]), with the next close after it; otherwise the
 * next close and its due date. [dueIsEstimate] is true when the card has no due day
 * and the date is a typical gap after the close (#424): a bill is never called
 * overdue on an estimate, so once that passes the next close leads.
 */
internal data class CardTileDates(
    val nextClose: LocalDate,
    val due: LocalDate,
    val dueIsEstimate: Boolean,
    val bill: CardTileBill,
)

internal fun cardTileDates(statementDay: Int, dueDay: Int?, today: LocalDate, status: CardDueStatus): CardTileDates {
    fun dueAfter(close: LocalDate): LocalDate =
        dueDay?.let { CardBills.dueDate(close, it) } ?: close.plusDays(ESTIMATED_DUE_DAYS)
    val lastClose = CardBills.statementDate(statementDay, today)
    val lastDue = (status as? CardDueStatus.Due)?.date ?: dueAfter(lastClose)
    val bill = when {
        status is CardDueStatus.Overdue -> CardTileBill.OVERDUE
        status is CardDueStatus.Due && !lastDue.isBefore(today) -> CardTileBill.DUE
        else -> CardTileBill.NEXT
    }
    // On the day a statement closes its own bill is the one to pay; the next close is a month on.
    val from = if (bill != CardTileBill.NEXT && lastClose == today) today.plusDays(1) else today
    val nextClose = RewardPeriods.statementCycle(from, statementDay).end
    return CardTileDates(
        nextClose = nextClose,
        due = if (bill == CardTileBill.NEXT) dueAfter(nextClose) else lastDue,
        dueIsEstimate = dueDay == null,
        bill = bill,
    )
}

/**
 * "Bill due Dec 13 · Next statement Dec 24" ("Bill overdue" once it is, or "Statement Dec 24 · Due Jan 13") with a
 * calendar glyph, or a pill to set the statement day.
 */
@Composable
internal fun StatementDatesLine(
    statementDay: Int?,
    onSetStatementDay: () -> Unit,
    dueDay: Int? = null,
    dueStatus: CardDueStatus = CardDueStatus.NothingToPay,
    today: LocalDate = LocalDate.now(),
) {
    val scheme = MaterialTheme.colorScheme
    if (statementDay == null) {
        TilePill(
            icon = Iconax.CalendarEdit,
            text = stringResource(R.string.card_tile_set_statement),
            onClick = onSetStatementDay,
        )
        return
    }
    val dates = cardTileDates(statementDay, dueDay, today, dueStatus)
    val overdue = dates.bill == CardTileBill.OVERDUE
    val color = if (overdue) scheme.error else scheme.onSurfaceVariant
    val dueText = when {
        overdue -> stringResource(R.string.card_tile_bill_overdue)
        dates.bill == CardTileBill.DUE -> stringResource(R.string.card_tile_bill_due, shortDate(dates.due))
        dates.dueIsEstimate -> stringResource(R.string.card_tile_due, shortDate(dates.due))
        else -> stringResource(R.string.card_tile_due_exact, shortDate(dates.due))
    }
    val line = if (dates.bill == CardTileBill.NEXT) {
        stringResource(R.string.card_tile_statement, shortDate(dates.nextClose)) + " · " + dueText
    } else {
        dueText + " · " + stringResource(R.string.card_tile_next_statement, shortDate(dates.nextClose))
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            Iconax.Calendar,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(Dimensions.Icon.small),
        )
        Spacer(Modifier.width(Spacing.sm))
        Text(
            text = line,
            style = MaterialTheme.typography.bodySmall,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * The credit card tile's lower area: statement dates, then the rewards inset.
 * When neither is set up, the two set-up pills share one row instead of
 * stacking.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun CardTileRewardsArea(
    statementDay: Int?,
    onSetStatementDay: () -> Unit,
    dueDay: Int? = null,
    /** Where the card's bill stands, as Card bills works it out. */
    dueStatus: CardDueStatus = CardDueStatus.NothingToPay,
    rewards: CardRewards?,
    onSetUp: () -> Unit,
) {
    val noProgram = rewards == null || !rewards.hasProgram
    val keptGoal = rewards?.snapshot?.goals?.let(::headlineGoal)
    if (statementDay == null && noProgram && keptGoal == null) {
        androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            TilePill(Iconax.CalendarEdit, stringResource(R.string.card_tile_set_statement), onSetStatementDay)
            TilePill(Iconax.Card, stringResource(R.string.card_tile_setup_cta), onSetUp)
        }
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.smd)) {
        StatementDatesLine(statementDay = statementDay, onSetStatementDay = onSetStatementDay, dueDay = dueDay, dueStatus = dueStatus)
        CardRewardsTileSection(rewards = rewards, onSetUp = onSetUp)
    }
}

/**
 * Earned this cycle against the cap, the needs-input count and the headline
 * spend goal. Shows a "Track rewards" pill when the card has no program.
 */
@Composable
internal fun CardRewardsTileSection(
    rewards: CardRewards?,
    onSetUp: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    if (rewards == null || !rewards.hasProgram) {
        Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            // Goals kept without a reward program still show their progress.
            rewards?.snapshot?.goals?.let(::headlineGoal)?.let { goal ->
                RewardsInset { GoalBlock(goal, rewards.currency, rewards.card.annualFee) }
            }
            TilePill(icon = Iconax.Card, text = stringResource(R.string.card_tile_setup_cta), onClick = onSetUp)
        }
        return
    }
    val snapshot = rewards.snapshot
    val currency = snapshot.currency
    val bucket = snapshot.headlineBucket?.takeIf { it.limit.signum() > 0 }
    val capFull = bucket != null && bucket.remaining.signum() == 0

    RewardsInset(modifier = modifier) {
        // Captions on one line, figures on one baseline (#309): bottom-aligned columns
        // of different type sizes set "Earned" and "Cap left" at different heights.
        if (bucket != null && snapshot.needsInputCount > 0) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                NeedsInputBadge(snapshot.needsInputCount)
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            BudgetCardCaption(stringResource(R.string.card_rewards_earned_label), modifier = Modifier.weight(1f))
            if (bucket != null) BudgetCardCaption(stringResource(R.string.card_rewards_cap_left_label))
        }
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f).alignByBaseline()) {
                Text(
                    text = rewardText(snapshot.earnedInCycle, snapshot.unit, currency),
                    style = PennyWiseText.amountMedium,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                    maxLines = 1,
                )
            }
            if (bucket != null) {
                Column(horizontalAlignment = Alignment.End, modifier = Modifier.alignByBaseline()) {
                    Text(
                        text = if (capFull) {
                            stringResource(R.string.card_rewards_cap_full)
                        } else if (bucket.bucket.unit == CapUnit.SPEND) {
                            CurrencyFormatter.formatCurrency(bucket.remaining, currency)
                        } else {
                            rewardText(bucket.remaining, snapshot.unit, currency)
                        },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (capFull) scheme.warning else scheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            } else if (snapshot.needsInputCount > 0) {
                NeedsInputBadge(snapshot.needsInputCount)
            }
        }
        if (bucket != null) {
            BudgetProgressTrack(
                progress = bucket.fraction,
                color = if (capFull) scheme.warning else scheme.success,
            )
        }
        headlineGoal(snapshot.goals)?.let { goal ->
            Spacer(Modifier.size(Spacing.xs))
            GoalBlock(goal, currency, rewards.card.annualFee)
        }
    }
}

/** The soft inset panel the tile's rewards figures sit in. */
@Composable
private fun RewardsInset(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = Dimensions.Alpha.decorativeWatermark),
    ) {
        Column(
            modifier = Modifier.padding(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) { content() }
    }
}

@Composable
private fun NeedsInputBadge(count: Int) {
    val scheme = MaterialTheme.colorScheme
    Surface(shape = CircleShape, color = scheme.warning.copy(alpha = Dimensions.Alpha.tonalIconContainer)) {
        Text(
            text = stringResource(R.string.card_tile_needs_input, count),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = scheme.warning,
            modifier = Modifier.padding(horizontal = Spacing.sm, vertical = Spacing.xxs),
        )
    }
}

/** The fee waiver if the card has one, else the nearest unfinished goal. */
internal fun headlineGoal(goals: List<GoalProgress>): GoalProgress? =
    goals.firstOrNull { it.goal.kind == SpendGoalKind.FEE_WAIVER && !it.expired }
        ?: goals.filter { !it.expired && !it.achieved }.minByOrNull { it.remaining }
        ?: goals.firstOrNull { !it.expired }

/** Caption-style goal name, "spent / target", a track and the pace still needed. */
@Composable
private fun GoalBlock(goal: GoalProgress, currency: String, annualFee: java.math.BigDecimal? = null) {
    val scheme = MaterialTheme.colorScheme
    // In the card's own colour when the theme's primary is grey (a white track).
    val color = if (goal.achieved) scheme.success else chromaticOr(scheme.primary, scheme.credit)
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            BudgetCardCaption(goalName(goal), modifier = Modifier.weight(1f))
            Text(
                text = CurrencyFormatter.formatCurrency(goal.spent, currency),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
                maxLines = 1,
            )
            Text(
                text = " / " + CurrencyFormatter.formatCurrency(goal.goal.target, currency),
                style = MaterialTheme.typography.labelLarge,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        BudgetProgressTrack(progress = goal.fraction, color = color)
        val fee = annualFee?.takeIf { goal.goal.kind == SpendGoalKind.FEE_WAIVER && it.signum() > 0 }
        Text(
            text = goalNote(goal, currency) + (
                fee?.let { " · " + stringResource(R.string.annual_fee_waives, CurrencyFormatter.formatCurrency(it, currency)) } ?: ""
                ),
            style = MaterialTheme.typography.labelSmall,
            color = if (goal.achieved) scheme.success else scheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** A goal's display name: its own benefit text, else the kind. */
@Composable
internal fun goalName(goal: GoalProgress): String =
    goal.goal.benefit?.takeIf { it.isNotBlank() && goal.goal.kind != SpendGoalKind.FEE_WAIVER }
        ?: stringResource(
            when (goal.goal.kind) {
                SpendGoalKind.FEE_WAIVER -> R.string.card_tile_fee_waiver
                SpendGoalKind.MILESTONE -> R.string.card_tile_milestone
                SpendGoalKind.TARGET -> R.string.card_tile_target
            }
        )

/** Reached, set-the-anniversary, or the pace still needed. */
@Composable
internal fun goalNote(goal: GoalProgress, currency: String): String = when {
    goal.achieved -> stringResource(R.string.card_tile_goal_reached)
    goal.needsAnniversary && goal.goal.kind == SpendGoalKind.FEE_WAIVER ->
        stringResource(R.string.card_tile_goal_set_anniversary)
    // Under a month left, a per-month pace reads wrong: say what's still needed.
    goal.daysLeft <= 31 -> stringResource(
        R.string.card_tile_goal_pace_short,
        goal.daysLeft.toInt(),
        CurrencyFormatter.formatCurrency(goal.remaining, currency),
    )
    else -> stringResource(
        R.string.card_tile_goal_pace,
        goal.daysLeft.toInt(),
        CurrencyFormatter.formatCurrency(goal.requiredMonthlyPace, currency),
    )
}
