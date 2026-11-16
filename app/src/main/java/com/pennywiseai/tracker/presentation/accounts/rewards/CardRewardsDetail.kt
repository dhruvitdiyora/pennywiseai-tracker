package com.pennywiseai.tracker.presentation.accounts.rewards

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.repository.CardRewards
import com.pennywiseai.tracker.data.repository.RewardAnswer
import com.pennywiseai.tracker.domain.rewards.BucketState
import com.pennywiseai.tracker.domain.rewards.CapUnit
import com.pennywiseai.tracker.domain.rewards.RewardChannel
import com.pennywiseai.tracker.domain.rewards.RewardConfidence
import com.pennywiseai.tracker.domain.rewards.RewardQuestionKind
import com.pennywiseai.tracker.domain.rewards.RewardUnit
import com.pennywiseai.tracker.domain.rewards.TxnReward
import com.pennywiseai.tracker.presentation.accounts.glassSheetContainerColor
import com.pennywiseai.tracker.ui.components.cards.GlassCard
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.ui.theme.success
import com.pennywiseai.tracker.ui.theme.warning
import com.pennywiseai.tracker.utils.CurrencyFormatter

/*
 * The rewards section of a credit card's detail screen: what this cycle
 * earned per tier, how much of each cap is used and when it resets, the spend
 * goals, and every spend in the cycle with the tier it landed in. Spends the
 * engine could not place carry their question and one-tap answers; answering
 * saves a reward hint so the next spend at that merchant is placed on its own.
 */

/** The rewards section for one credit card; a set-up prompt when it has no program. */
@Composable
internal fun CardRewardsDetailSection(
    rewards: CardRewards?,
    /** Opens the card picker when the card isn't set up, its settings when it is. */
    onOpenSettings: () -> Unit,
    onAnswer: (cardId: Long, transaction: TransactionEntity, answer: RewardAnswer) -> Unit,
    onForget: (cardId: Long, transaction: TransactionEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    if (rewards == null || !rewards.hasProgram) {
        GlassCard(modifier = modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge) {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text(
                    text = stringResource(R.string.card_rewards_setup_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.card_rewards_setup_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                )
                FilledTonalButton(onClick = onOpenSettings) {
                    Text(stringResource(R.string.card_rewards_setup_action))
                }
                // Goals the user kept after stopping tracking still count spend.
                val goals = rewards?.snapshot?.goals.orEmpty().filter { !it.expired }
                if (goals.isNotEmpty()) {
                    SubSection(stringResource(R.string.card_rewards_goals_only_title)) {
                        goals.forEach { GoalLine(it, rewards!!.currency) }
                    }
                    TextButton(onClick = onOpenSettings) { Text(stringResource(R.string.card_rewards_settings_action)) }
                }
            }
        }
        return
    }

    val snapshot = rewards.snapshot
    val currency = snapshot.currency
    val cardId = rewards.card.id
    var answering by remember { mutableStateOf<Pair<TransactionEntity, TxnReward>?>(null) }
    // The whole cycle, whatever date range the screen's own list shows.
    val cycleSpends = rewards.cycleSpends

    GlassCard(modifier = modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge) {
        Column(
            modifier = Modifier.animateContentSize(),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            // Header: title, linked card, and the way to change it.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                    Text(
                        text = stringResource(R.string.card_rewards_section_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onSurface,
                    )
                    Text(
                        text = rewards.catalogCard?.name ?: stringResource(R.string.card_picker_field_custom),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                TextButton(onClick = onOpenSettings) { Text(stringResource(R.string.card_rewards_settings_action)) }
            }

            // Earned this cycle.
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                Text(
                    text = stringResource(R.string.card_rewards_earned_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant,
                )
                Text(
                    text = if (snapshot.unit == RewardUnit.CASHBACK) {
                        rewardText(snapshot.earnedInCycle, snapshot.unit, currency)
                    } else {
                        rewardTextWithValue(snapshot.earnedInCycle, snapshot.unit, snapshot.unitValue, currency)
                    },
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                )
                Text(
                    text = if (snapshot.cycle.approximate) {
                        stringResource(R.string.card_rewards_cycle_approx)
                    } else {
                        stringResource(
                            R.string.card_rewards_cycle,
                            shortDate(snapshot.cycle.start),
                            shortDate(snapshot.cycle.end),
                        )
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }

            // By tier.
            SubSection(stringResource(R.string.card_rewards_tiers_title)) {
                val tiers = snapshot.tiers.filter { it.spend.signum() != 0 || it.earned.signum() != 0 }
                if (tiers.isEmpty()) {
                    Text(
                        text = stringResource(R.string.card_rewards_tiers_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                tiers.forEach { tier ->
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        Text(
                            text = tier.label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = stringResource(
                                R.string.card_rewards_tier_row,
                                CurrencyFormatter.formatCurrency(tier.spend, currency),
                                rewardText(tier.earned, snapshot.unit, currency),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Caps.
            if (snapshot.buckets.isNotEmpty()) {
                SubSection(stringResource(R.string.card_rewards_caps_title)) {
                    snapshot.buckets.forEach { CapRow(it, snapshot.unit, currency) }
                }
            }

            // Spend goals.
            val goals = snapshot.goals.filter { !it.expired }
            if (goals.isNotEmpty()) {
                SubSection(stringResource(R.string.card_rewards_goals_title)) {
                    goals.forEach { GoalLine(it, currency) }
                }
            }

            // This cycle's spends with their tier.
            if (cycleSpends.isNotEmpty()) {
                SubSection(stringResource(R.string.card_rewards_transactions_title)) {
                    cycleSpends.forEachIndexed { index, txn ->
                        val reward = snapshot.perTxn.getValue(txn.id)
                        if (index > 0) HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.4f))
                        SpendRewardRow(
                            transaction = txn,
                            reward = reward,
                            unit = snapshot.unit,
                            currency = currency,
                            onAnswer = { answer -> onAnswer(cardId, txn, answer) },
                            onForget = { onForget(cardId, txn) },
                            onChange = { answering = txn to reward },
                        )
                    }
                }
            }

            rewards.catalogCard?.verifiedOn?.let { verified ->
                Text(
                    text = stringResource(R.string.card_setup_terms_note, verified),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
    }

    answering?.let { (txn, reward) ->
        RewardAnswerSheet(
            rewards = rewards,
            transaction = txn,
            reward = reward,
            onAnswer = { answer ->
                onAnswer(cardId, txn, answer)
                answering = null
            },
            onForget = {
                onForget(cardId, txn)
                answering = null
            },
            onDismiss = { answering = null },
        )
    }
}

@Composable
private fun SubSection(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        content()
    }
}

@Composable
private fun CapRow(state: BucketState, unit: RewardUnit, currency: String) {
    val scheme = MaterialTheme.colorScheme
    val isSpendCap = state.bucket.unit == CapUnit.SPEND
    val used = if (isSpendCap) CurrencyFormatter.formatCurrency(state.used, currency) else rewardText(state.used, unit, currency)
    val limit = if (isSpendCap) CurrencyFormatter.formatCurrency(state.limit, currency) else rewardText(state.limit, unit, currency)
    val full = state.remaining.signum() == 0
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Text(
                text = state.bucket.label ?: stringResource(R.string.card_setup_custom_cap_name),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = stringResource(R.string.card_rewards_cap_used, used, limit),
                style = MaterialTheme.typography.bodySmall,
                color = if (full) scheme.warning else scheme.onSurfaceVariant,
            )
        }
        LinearProgressIndicator(
            progress = { state.fraction },
            modifier = Modifier
                .fillMaxWidth()
                .height(Dimensions.Component.progressBarHeight / 2),
            color = if (full) scheme.warning else scheme.primary,
            trackColor = scheme.surfaceContainerHighest,
        )
        val window = state.window
        Text(
            text = if (window != null) {
                stringResource(R.string.card_rewards_cap_resets, shortDate(window.end.plusDays(1))) +
                    " · " + periodLabel(state.period)
            } else {
                periodLabel(state.period)
            },
            style = MaterialTheme.typography.labelSmall,
            color = scheme.onSurfaceVariant,
        )
    }
}

/** One spend: merchant, amount, its tier chip and, when unsure, the question with one-tap answers. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun SpendRewardRow(
    transaction: TransactionEntity,
    reward: TxnReward,
    unit: RewardUnit,
    currency: String,
    onAnswer: (RewardAnswer) -> Unit,
    onForget: () -> Unit,
    onChange: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier.padding(vertical = Spacing.xs),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Text(
                text = transaction.merchantName,
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = CurrencyFormatter.formatCurrency(transaction.amount, transaction.currency),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurface,
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            val tierText = when {
                reward.gross.signum() < 0 -> stringResource(R.string.reward_chip_refund)
                reward.excluded -> stringResource(R.string.reward_chip_excluded)
                reward.tierLabel == null -> stringResource(R.string.reward_chip_no_tier)
                else -> reward.tierLabel
            }
            val earned = if (reward.earned.signum() != 0) " · " + rewardText(reward.earned, unit, currency) else ""
            RewardChip(text = tierText + earned, color = scheme.primary, onClick = onChange)
            if (reward.cappedBy != null) RewardChip(stringResource(R.string.reward_chip_capped), scheme.warning)
            when (reward.confidence) {
                RewardConfidence.LEARNED -> {
                    RewardChip(stringResource(R.string.reward_chip_learned), scheme.success)
                    TextButton(onClick = onForget) { Text(stringResource(R.string.reward_answer_undo)) }
                }
                RewardConfidence.LIKELY -> RewardChip(stringResource(R.string.reward_chip_likely), scheme.tertiary)
                RewardConfidence.NEEDS_INPUT -> RewardChip(stringResource(R.string.reward_chip_needs_input), scheme.warning)
                else -> Unit
            }
        }
        if (reward.confidence == RewardConfidence.NEEDS_INPUT) {
            QuestionAnswers(reward, onAnswer)
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun QuestionAnswers(reward: TxnReward, onAnswer: (RewardAnswer) -> Unit) {
    val question = reward.question ?: return
    val scheme = MaterialTheme.colorScheme
    val prompt = when (question.kind) {
        RewardQuestionKind.UPI_APP -> stringResource(
            R.string.reward_question_upi_app,
            question.upiApp?.replaceFirstChar { it.uppercase() } ?: "UPI",
        )
        RewardQuestionKind.CHANNEL -> stringResource(R.string.reward_question_channel)
        RewardQuestionKind.CURRENCY -> stringResource(R.string.reward_question_currency)
    }
    Text(text = prompt, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
    val answers: List<Pair<String, RewardAnswer>> = when (question.kind) {
        RewardQuestionKind.UPI_APP -> {
            val yesTier = question.candidateTierIds.firstOrNull()
            val noTier = question.candidateTierIds.drop(1).lastOrNull()
            listOf(
                stringResource(R.string.reward_answer_yes) to
                    RewardAnswer(tierId = yesTier, channel = RewardChannel.UPI),
                stringResource(R.string.reward_answer_no) to
                    if (noTier != null) RewardAnswer(tierId = noTier) else RewardAnswer(excluded = true),
            )
        }
        RewardQuestionKind.CHANNEL -> listOf(
            stringResource(R.string.reward_answer_online) to RewardAnswer(channel = RewardChannel.ONLINE),
            stringResource(R.string.reward_answer_offline) to RewardAnswer(channel = RewardChannel.OFFLINE),
            stringResource(R.string.reward_answer_upi) to RewardAnswer(channel = RewardChannel.UPI),
        )
        RewardQuestionKind.CURRENCY -> emptyList()
    }
    if (answers.isEmpty()) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        answers.forEach { (label, answer) ->
            OutlinedButton(onClick = { onAnswer(answer) }) { Text(label) }
        }
    }
}

@Composable
private fun RewardChip(text: String, color: Color, onClick: (() -> Unit)? = null) {
    Surface(
        shape = CircleShape,
        color = color.copy(alpha = 0.14f),
        modifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = Spacing.smd, vertical = Spacing.xs),
        )
    }
}

/** Pick the tier for one spend by hand; the choice is remembered for the merchant. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RewardAnswerSheet(
    rewards: CardRewards,
    transaction: TransactionEntity,
    reward: TxnReward,
    onAnswer: (RewardAnswer) -> Unit,
    onForget: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = glassSheetContainerColor(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Dimensions.Padding.content)
                .padding(bottom = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Text(
                text = stringResource(R.string.reward_answer_sheet_title),
                style = MaterialTheme.typography.titleLarge,
                color = scheme.onSurface,
            )
            Text(
                text = stringResource(R.string.reward_answer_sheet_subtitle, transaction.merchantName),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.reward_answer_tier_section),
                style = MaterialTheme.typography.labelLarge,
                color = scheme.primary,
                modifier = Modifier.padding(top = Spacing.sm),
            )
            rewards.program?.tiers.orEmpty().forEach { tier ->
                AnswerOption(
                    text = tier.label.ifBlank { tier.id },
                    selected = !reward.excluded && reward.tierId == tier.id,
                    onClick = { onAnswer(RewardAnswer(tierId = tier.id, excluded = false)) },
                )
            }
            AnswerOption(
                text = stringResource(R.string.reward_answer_excluded),
                selected = reward.excluded,
                onClick = { onAnswer(RewardAnswer(excluded = true)) },
            )
            if (reward.confidence == RewardConfidence.LEARNED) {
                TextButton(onClick = onForget) { Text(stringResource(R.string.reward_answer_forget)) }
            }
        }
    }
}

@Composable
private fun AnswerOption(text: String, selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = if (selected) scheme.primaryContainer else scheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = if (selected) scheme.onPrimaryContainer else scheme.onSurface,
            modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.smd),
        )
    }
}
