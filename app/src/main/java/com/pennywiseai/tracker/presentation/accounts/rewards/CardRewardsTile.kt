package com.pennywiseai.tracker.presentation.accounts.rewards

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.repository.CardRewards
import com.pennywiseai.tracker.domain.rewards.CapUnit
import com.pennywiseai.tracker.domain.rewards.GoalProgress
import com.pennywiseai.tracker.domain.rewards.RewardPeriods
import com.pennywiseai.tracker.domain.rewards.SpendGoalKind
import com.pennywiseai.tracker.ui.icons.iconax.Card
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.ui.theme.success
import com.pennywiseai.tracker.ui.theme.warning
import com.pennywiseai.tracker.utils.CurrencyFormatter
import java.time.LocalDate

/*
 * The rewards half of a credit card tile: statement and due dates, what the
 * current cycle has earned against its cap, and the fee-waiver (or next)
 * spend goal with the monthly pace it needs. All figures are in the card's
 * own currency; nothing here sums across currencies.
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
            strokeWidth = 4.dp,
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

/** "Statement 5 Dec · Due about 23 Dec", or a prompt to set the statement day. */
@Composable
internal fun StatementDatesLine(statementDay: Int?, onSetStatementDay: () -> Unit, today: LocalDate = LocalDate.now()) {
    val scheme = MaterialTheme.colorScheme
    if (statementDay == null) {
        TextButton(onClick = onSetStatementDay) {
            Text(stringResource(R.string.card_tile_set_statement), style = MaterialTheme.typography.labelLarge)
        }
        return
    }
    val close = RewardPeriods.statementCycle(today, statementDay).end
    val due = close.plusDays(ESTIMATED_DUE_DAYS)
    Text(
        text = stringResource(R.string.card_tile_statement, shortDate(close)) +
            " · " + stringResource(R.string.card_tile_due, shortDate(due)),
        style = MaterialTheme.typography.bodySmall,
        color = scheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/**
 * Earned this cycle against the cap, the needs-input count and the headline
 * spend goal. Shows a "Track rewards" prompt when the card has no program.
 */
@Composable
internal fun CardRewardsTileSection(
    rewards: CardRewards?,
    onSetUp: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    if (rewards == null || !rewards.hasProgram) {
        Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            // Goals kept without a reward program still show their progress.
            rewards?.snapshot?.goals?.let(::headlineGoal)?.let { goal -> GoalLine(goal, rewards.currency) }
            TextButton(onClick = onSetUp) {
                Icon(Iconax.Card, contentDescription = null, modifier = Modifier.size(Dimensions.Icon.small))
                Text(
                    text = stringResource(R.string.card_tile_setup_cta),
                    modifier = Modifier.padding(start = Spacing.xs),
                )
            }
        }
        return
    }
    val snapshot = rewards.snapshot
    val currency = snapshot.currency
    val earned = rewardText(snapshot.earnedInCycle, snapshot.unit, currency)
    val bucket = snapshot.headlineBucket
    val earnedLine = when {
        bucket == null -> stringResource(R.string.card_tile_earned, earned)
        bucket.remaining.signum() == 0 -> stringResource(R.string.card_tile_cap_reached, earned)
        else -> {
            val left = if (bucket.bucket.unit == CapUnit.SPEND) {
                CurrencyFormatter.formatCurrency(bucket.remaining, currency)
            } else {
                rewardText(bucket.remaining, snapshot.unit, currency)
            }
            stringResource(R.string.card_tile_earned_cap, earned, left)
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Text(
                text = earnedLine,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = scheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (snapshot.needsInputCount > 0) {
                Surface(shape = CircleShape, color = scheme.warning.copy(alpha = 0.16f)) {
                    Text(
                        text = stringResource(R.string.card_tile_needs_input, snapshot.needsInputCount),
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.warning,
                        modifier = Modifier.padding(horizontal = Spacing.sm, vertical = Spacing.xxs),
                    )
                }
            }
        }
        if (bucket != null && bucket.limit.signum() > 0) {
            LinearProgressIndicator(
                progress = { bucket.fraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(Dimensions.Component.progressBarHeight / 2)
                    .clip(CircleShape),
                color = if (bucket.remaining.signum() == 0) scheme.warning else scheme.primary,
                trackColor = scheme.surfaceContainerHighest,
            )
        }
        headlineGoal(snapshot.goals)?.let { goal -> GoalLine(goal, currency) }
    }
}

/** The fee waiver if the card has one, else the nearest unfinished goal. */
internal fun headlineGoal(goals: List<GoalProgress>): GoalProgress? =
    goals.firstOrNull { it.goal.kind == SpendGoalKind.FEE_WAIVER && !it.expired }
        ?: goals.filter { !it.expired && !it.achieved }.minByOrNull { it.remaining }
        ?: goals.firstOrNull { !it.expired }

/** One spend goal: name, "spent of target", a bar and the pace still needed. */
@Composable
internal fun GoalLine(goal: GoalProgress, currency: String, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val name = goal.goal.benefit?.takeIf { it.isNotBlank() && goal.goal.kind != SpendGoalKind.FEE_WAIVER }
        ?: stringResource(
            when (goal.goal.kind) {
                SpendGoalKind.FEE_WAIVER -> R.string.card_tile_fee_waiver
                SpendGoalKind.MILESTONE -> R.string.card_tile_milestone
                SpendGoalKind.TARGET -> R.string.card_tile_target
            }
        )
    val color = if (goal.achieved) scheme.success else scheme.tertiary
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Text(
                text = name,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = stringResource(
                    R.string.card_tile_goal_progress,
                    CurrencyFormatter.formatCurrency(goal.spent, currency),
                    CurrencyFormatter.formatCurrency(goal.goal.target, currency),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        LinearProgressIndicator(
            progress = { goal.fraction },
            modifier = Modifier
                .fillMaxWidth()
                .height(Dimensions.Component.progressBarHeight / 2)
                .clip(CircleShape),
            color = color,
            trackColor = scheme.surfaceContainerHighest,
        )
        val note = when {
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
        Text(
            text = note,
            style = MaterialTheme.typography.labelSmall,
            color = if (goal.achieved) scheme.success else scheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
