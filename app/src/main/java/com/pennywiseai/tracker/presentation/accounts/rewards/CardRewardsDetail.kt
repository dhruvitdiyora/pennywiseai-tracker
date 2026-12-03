package com.pennywiseai.tracker.presentation.accounts.rewards

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Api
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.repository.CardRewards
import com.pennywiseai.tracker.data.repository.RewardAnswer
import com.pennywiseai.tracker.domain.rewards.BucketState
import com.pennywiseai.tracker.domain.rewards.CapUnit
import com.pennywiseai.tracker.domain.rewards.GoalProgress
import com.pennywiseai.tracker.domain.rewards.RewardChannel
import com.pennywiseai.tracker.domain.rewards.RewardConfidence
import com.pennywiseai.tracker.domain.rewards.RewardQuestionKind
import com.pennywiseai.tracker.domain.rewards.RewardSnapshot
import com.pennywiseai.tracker.domain.rewards.RewardUnit
import com.pennywiseai.tracker.domain.rewards.TxnReward
import com.pennywiseai.tracker.presentation.accounts.glassRowColor
import com.pennywiseai.tracker.ui.components.BrandIcon
import com.pennywiseai.tracker.ui.components.PennyWiseBottomSheet
import com.pennywiseai.tracker.ui.components.cards.BudgetCardCaption
import com.pennywiseai.tracker.ui.components.cards.BudgetProgressTrack
import com.pennywiseai.tracker.ui.components.cards.GlassCard
import com.pennywiseai.tracker.ui.components.cards.GroupedColumn
import com.pennywiseai.tracker.ui.components.cards.GroupedList
import com.pennywiseai.tracker.ui.components.cards.GroupedRow
import com.pennywiseai.tracker.ui.components.cards.IconTile
import com.pennywiseai.tracker.ui.components.cards.ListItemPosition
import com.pennywiseai.tracker.ui.components.cards.RowLabels
import com.pennywiseai.tracker.ui.components.cards.SectionHeaderV2
import com.pennywiseai.tracker.ui.components.cards.budgetColorWash
import com.pennywiseai.tracker.ui.components.chromaticOr
import com.pennywiseai.tracker.ui.icons.iconax.Card
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.MedalStar
import com.pennywiseai.tracker.ui.icons.iconax.Setting2
import com.pennywiseai.tracker.ui.icons.iconax.StatusUp
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.PennyWiseText
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.ui.theme.credit
import com.pennywiseai.tracker.ui.theme.success
import com.pennywiseai.tracker.ui.theme.warning
import com.pennywiseai.tracker.utils.CurrencyFormatter
import java.time.temporal.ChronoUnit

/*
 * The rewards section of a credit card's detail screen, built from the same
 * Cashiro pieces as the budget cards and grouped lists: a tinted glass hero
 * with what this cycle earned and how much cap is left, then grouped lists for
 * the caps, the spend goals and every spend in the cycle with its tier. Spends
 * the engine could not place carry their question and one-tap answers;
 * answering saves a reward hint so the next spend at that merchant is placed
 * on its own. Every figure is in the card's one currency.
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
    if (rewards == null || !rewards.hasProgram) {
        SetUpPrompt(rewards = rewards, onOpenSettings = onOpenSettings, modifier = modifier)
        return
    }

    val snapshot = rewards.snapshot
    val currency = snapshot.currency
    val cardId = rewards.card.id
    var answering by remember { mutableStateOf<Pair<TransactionEntity, TxnReward>?>(null) }
    // The whole cycle, whatever date range the screen's own list shows.
    val cycleSpends = rewards.cycleSpends
    val goals = snapshot.goals.filter { !it.expired }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(),
    ) {
        SectionHeaderV2(
            title = stringResource(R.string.card_rewards_section_title),
            topSpacing = Spacing.none,
            action = { SettingsPill(onClick = onOpenSettings) },
            modifier = Modifier.padding(start = Spacing.sm, bottom = Spacing.sm),
        )
        RewardsHero(
            snapshot = snapshot,
            cardName = rewards.catalogCard?.name ?: stringResource(R.string.card_picker_field_custom),
        )

        if (snapshot.buckets.isNotEmpty()) {
            SubHeader(stringResource(R.string.card_rewards_caps_title))
            GroupedList {
                snapshot.buckets.forEachIndexed { i, state ->
                    CapRow(state, snapshot.unit, currency, ListItemPosition.from(i, snapshot.buckets.size))
                }
            }
        }

        if (goals.isNotEmpty()) {
            SubHeader(stringResource(R.string.card_rewards_goals_title))
            GroupedList {
                goals.forEachIndexed { i, goal ->
                    GoalRow(goal, currency, ListItemPosition.from(i, goals.size))
                }
            }
        }

        if (cycleSpends.isNotEmpty()) {
            SubHeader(stringResource(R.string.card_rewards_transactions_title))
            GroupedList {
                cycleSpends.forEachIndexed { i, txn ->
                    val reward = snapshot.perTxn.getValue(txn.id)
                    SpendRewardRow(
                        transaction = txn,
                        reward = reward,
                        unit = snapshot.unit,
                        currency = currency,
                        position = ListItemPosition.from(i, cycleSpends.size),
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
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.md, vertical = Spacing.md),
            )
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

/** No program yet: a tinted glass card inviting the user to pick their card. */
@Composable
private fun SetUpPrompt(rewards: CardRewards?, onOpenSettings: () -> Unit, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val accent = scheme.primary
    // Goals the user kept after stopping tracking still count spend.
    val goals = rewards?.snapshot?.goals.orEmpty().filter { !it.expired }
    Column(modifier = modifier.fillMaxWidth()) {
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            rimColor = accent.copy(alpha = 0.1f),
            contentPadding = Dimensions.Padding.none,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .budgetColorWash(accent)
                    .padding(horizontal = Spacing.md + Spacing.xs, vertical = Spacing.md),
                verticalArrangement = Arrangement.spacedBy(Spacing.smd),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    IconTile(icon = Iconax.Card, containerColor = scheme.surfaceContainerHighest, contentColor = scheme.onSurfaceVariant)
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                        Text(
                            text = stringResource(R.string.card_rewards_setup_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = scheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.card_rewards_setup_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
                FilledTonalButton(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.card_rewards_setup_action))
                }
            }
        }
        if (goals.isNotEmpty() && rewards != null) {
            SubHeader(stringResource(R.string.card_rewards_goals_only_title))
            GroupedList {
                goals.forEachIndexed { i, goal -> GoalRow(goal, rewards.currency, ListItemPosition.from(i, goals.size)) }
            }
        }
    }
}

/** A small tonal pill with the settings glyph, for the section header's action slot. */
@Composable
private fun SettingsPill(onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = Dimensions.Alpha.divider),
        // A see-through fill has no matching content colour, so it must be named.
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = Spacing.smd, vertical = Spacing.xs + Spacing.xxs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Iconax.Setting2, contentDescription = null, modifier = Modifier.size(Dimensions.Icon.small))
            Spacer(Modifier.width(Spacing.xs))
            Text(
                text = stringResource(R.string.card_rewards_settings_action),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun SubHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(start = Spacing.sm, top = Spacing.lg, bottom = Spacing.sm),
    )
}

/**
 * The budget-card look for the cycle: card name as the tracked title, the
 * earned figure as the hero, cap left beside it, the headline cap's track,
 * the per-tier split as chips and the cycle window as a centred footer.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RewardsHero(snapshot: RewardSnapshot, cardName: String) {
    val scheme = MaterialTheme.colorScheme
    val currency = snapshot.currency
    val bucket = snapshot.headlineBucket
    val capFull = bucket != null && bucket.remaining.signum() == 0
    val accent = scheme.success
    val barColor = if (capFull) scheme.warning else accent

    // A plain glass card: the green wash read as off-palette; the track keeps the accent.
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        contentPadding = Dimensions.Padding.none,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.md + Spacing.xs, vertical = Spacing.md),
        ) {
            // The card's name as written, on up to two lines (#309): in tracked capitals
            // a long name ("Bank Supermoney Rupay Credit Card") was cut to an ellipsis.
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = Dimensions.Icon.large),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Api,
                    contentDescription = null,
                    modifier = Modifier.size(Dimensions.Icon.small),
                    tint = barColor,
                )
                Spacer(Modifier.width(Spacing.sm))
                Text(
                    text = cardName,
                    style = MaterialTheme.typography.titleSmall,
                    color = scheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(Spacing.sm))

            // Earned at a section-total size beside cap left. The two captions share one
            // line and the two figures share a baseline (#309): bottom-aligned columns
            // of different type sizes put "Earned" and "Cap left" at different heights.
            val showCap = bucket != null && bucket.limit.signum() > 0
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                BudgetCardCaption(stringResource(R.string.card_rewards_earned_label), modifier = Modifier.weight(1f))
                if (showCap) BudgetCardCaption(stringResource(R.string.card_rewards_cap_left_label))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                Column(modifier = Modifier.weight(1f).alignByBaseline()) {
                    Text(
                        text = if (snapshot.unit == RewardUnit.CASHBACK) {
                            rewardText(snapshot.earnedInCycle, snapshot.unit, currency)
                        } else {
                            rewardTextWithValue(snapshot.earnedInCycle, snapshot.unit, snapshot.unitValue, currency)
                        },
                        style = PennyWiseText.amountLarge,
                        color = scheme.onSurface,
                        maxLines = 2,
                    )
                }
                if (showCap && bucket != null) {
                    Column(horizontalAlignment = Alignment.End, modifier = Modifier.alignByBaseline()) {
                        Text(
                            text = if (capFull) {
                                stringResource(R.string.card_rewards_cap_full)
                            } else {
                                capAmount(bucket, bucket.remaining, snapshot.unit, currency)
                            },
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (capFull) scheme.warning else scheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }

            if (bucket != null && bucket.limit.signum() > 0) {
                Spacer(Modifier.height(Spacing.md))
                BudgetProgressTrack(progress = bucket.fraction, color = barColor)
            }

            val tiers = snapshot.tiers.filter { it.spend.signum() != 0 || it.earned.signum() != 0 }
            Spacer(Modifier.height(Spacing.md))
            if (tiers.isEmpty()) {
                Text(
                    text = stringResource(R.string.card_rewards_tiers_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                ) {
                    tiers.forEach { tier ->
                        RewardChip(
                            text = stringResource(
                                R.string.card_rewards_tier_chip,
                                tier.label,
                                CurrencyFormatter.formatCurrency(tier.spend, currency),
                                rewardText(tier.earned, snapshot.unit, currency),
                            ),
                            color = scheme.onSurface,
                        )
                    }
                }
            }

            Spacer(Modifier.height(Spacing.md))
            Text(
                text = if (snapshot.cycle.approximate) {
                    stringResource(R.string.card_rewards_cycle_approx)
                } else {
                    val days = ChronoUnit.DAYS.between(snapshot.asOf, snapshot.cycle.end).coerceAtLeast(0) + 1
                    pluralStringResource(
                        R.plurals.card_rewards_cycle_footer,
                        days.toInt(),
                        shortDate(snapshot.cycle.start),
                        shortDate(snapshot.cycle.end),
                        days.toInt(),
                    )
                },
                style = MaterialTheme.typography.labelMedium,
                color = scheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun capAmount(state: BucketState, amount: java.math.BigDecimal, unit: RewardUnit, currency: String): String =
    if (state.bucket.unit == CapUnit.SPEND) CurrencyFormatter.formatCurrency(amount, currency)
    else rewardText(amount, unit, currency)

/** One cap: tinted tile, name and reset date, "used / limit", and its track. */
@Composable
private fun CapRow(state: BucketState, unit: RewardUnit, currency: String, position: ListItemPosition) {
    val scheme = MaterialTheme.colorScheme
    val full = state.remaining.signum() == 0
    // In the card's own colour when the theme's primary is grey, as the goals below.
    val color = if (full) scheme.warning else chromaticOr(scheme.primary, scheme.credit)
    val window = state.window
    GroupedColumn(position = position, containerColor = glassRowColor()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            // A meter rising toward its limit, not a pie chart.
            IconTile(icon = Iconax.StatusUp, containerColor = color.copy(alpha = Dimensions.Alpha.tonalIconContainer), contentColor = color)
            RowLabels(
                title = state.bucket.label ?: stringResource(R.string.card_setup_custom_cap_name),
                subtitle = if (window != null) {
                    stringResource(R.string.card_rewards_cap_resets, shortDate(window.end.plusDays(1))) +
                        " · " + periodLabel(state.period)
                } else {
                    periodLabel(state.period)
                },
            )
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = capAmount(state, state.used, unit, currency),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (full) scheme.warning else scheme.onSurface,
                    maxLines = 1,
                )
                Text(
                    text = stringResource(R.string.card_rewards_of_amount, capAmount(state, state.limit, unit, currency)),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
        // Nothing used yet: "0 of …" says it; an empty grey track only added a stripe.
        if (state.used.signum() > 0) {
            BudgetProgressTrack(progress = state.fraction, color = color)
        }
    }
}

/** One spend goal: medal tile, name and pace, "spent / target", and its track. */
@Composable
internal fun GoalRow(goal: GoalProgress, currency: String, position: ListItemPosition) {
    val scheme = MaterialTheme.colorScheme
    // In the card's own colour when the theme's primary is grey (a white track).
    val color = if (goal.achieved) scheme.success else chromaticOr(scheme.primary, scheme.credit)
    GroupedColumn(position = position, containerColor = glassRowColor()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            IconTile(icon = Iconax.MedalStar, containerColor = color.copy(alpha = Dimensions.Alpha.tonalIconContainer), contentColor = color)
            RowLabels(
                title = goalName(goal),
                subtitle = goalNote(goal, currency),
                subtitleColor = if (goal.achieved) scheme.success else scheme.onSurfaceVariant,
            )
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = CurrencyFormatter.formatCurrency(goal.spent, currency),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                    maxLines = 1,
                )
                Text(
                    text = stringResource(
                        R.string.card_rewards_of_amount,
                        CurrencyFormatter.formatCurrency(goal.goal.target, currency),
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
        BudgetProgressTrack(progress = goal.fraction, color = color)
    }
}

/** One spend: brand icon, merchant and tier, amount and what it earned; unsure spends ask inline. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SpendRewardRow(
    transaction: TransactionEntity,
    reward: TxnReward,
    unit: RewardUnit,
    currency: String,
    position: ListItemPosition,
    onAnswer: (RewardAnswer) -> Unit,
    onForget: () -> Unit,
    onChange: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val tierText = when {
        reward.gross.signum() < 0 -> stringResource(R.string.reward_chip_refund)
        reward.excluded -> stringResource(R.string.reward_chip_excluded)
        reward.tierLabel == null -> stringResource(R.string.reward_chip_no_tier)
        else -> reward.tierLabel
    }
    val (badge, badgeColor) = when (reward.confidence) {
        RewardConfidence.LEARNED -> stringResource(R.string.reward_chip_learned) to scheme.success
        RewardConfidence.LIKELY -> stringResource(R.string.reward_chip_likely) to scheme.primary
        RewardConfidence.NEEDS_INPUT -> stringResource(R.string.reward_chip_needs_input) to scheme.warning
        else -> null to scheme.onSurfaceVariant
    }
    val needsInput = reward.confidence == RewardConfidence.NEEDS_INPUT
    val row: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            BrandIcon(merchantName = transaction.merchantName, category = transaction.category, size = Dimensions.Icon.avatarLarge)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                Text(
                    text = transaction.merchantName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    RewardChip(text = tierText, color = scheme.onSurfaceVariant)
                    if (reward.cappedBy != null) RewardChip(stringResource(R.string.reward_chip_capped), scheme.warning)
                    if (badge != null) RewardChip(badge, badgeColor)
                }
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                Text(
                    text = CurrencyFormatter.formatCurrency(transaction.amount, transaction.currency),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                    maxLines = 1,
                )
                if (reward.earned.signum() != 0) {
                    Text(
                        text = "+" + rewardText(reward.earned, unit, currency),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.success,
                        maxLines = 1,
                    )
                }
            }
        }
    }
    if (!needsInput && reward.confidence != RewardConfidence.LEARNED) {
        GroupedRow(position = position, onClick = onChange, containerColor = glassRowColor()) { row() }
        return
    }
    GroupedColumn(position = position, containerColor = glassRowColor()) {
        row()
        if (needsInput) QuestionAnswers(reward, onAnswer, onChange)
        if (reward.confidence == RewardConfidence.LEARNED) {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                TextButton(onClick = onChange) { Text(stringResource(R.string.reward_answer_change)) }
                TextButton(onClick = onForget) { Text(stringResource(R.string.reward_answer_undo)) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuestionAnswers(reward: TxnReward, onAnswer: (RewardAnswer) -> Unit, onChange: () -> Unit) {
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
    Text(
        text = prompt,
        style = MaterialTheme.typography.bodyMedium,
        color = scheme.onSurface,
        modifier = Modifier.padding(start = Dimensions.Icon.avatarLarge + Spacing.md),
    )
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
    FlowRow(
        modifier = Modifier.padding(start = Dimensions.Icon.avatarLarge + Spacing.md),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        answers.forEach { (label, answer) ->
            FilledTonalButton(onClick = { onAnswer(answer) }) { Text(label) }
        }
        TextButton(onClick = onChange) { Text(stringResource(R.string.reward_answer_other)) }
    }
}

@Composable
private fun RewardChip(text: String, color: Color) {
    Surface(shape = CircleShape, color = color.copy(alpha = Dimensions.Alpha.ghost)) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = Spacing.sm + Spacing.xxs, vertical = Spacing.xxs + Spacing.xxs),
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
    PennyWiseBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Dimensions.Padding.content)
                .padding(bottom = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                BrandIcon(merchantName = transaction.merchantName, category = transaction.category, size = Dimensions.Icon.avatarLarge)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.reward_answer_sheet_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.reward_answer_sheet_subtitle, transaction.merchantName),
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
            val tiers = rewards.program?.tiers.orEmpty()
            val options = tiers.map { tier ->
                Triple(tier.label.ifBlank { tier.id }, !reward.excluded && reward.tierId == tier.id, RewardAnswer(tierId = tier.id, excluded = false))
            } + Triple(stringResource(R.string.reward_answer_excluded), reward.excluded, RewardAnswer(excluded = true))
            GroupedList {
                options.forEachIndexed { i, (label, selected, answer) ->
                    GroupedRow(
                        position = ListItemPosition.from(i, options.size),
                        onClick = { onAnswer(answer) },
                        containerColor = if (selected) scheme.primaryContainer else scheme.surfaceContainer,
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) scheme.onPrimaryContainer else scheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        if (selected) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = scheme.onPrimaryContainer)
                        }
                    }
                }
            }
            if (reward.confidence == RewardConfidence.LEARNED) {
                TextButton(onClick = onForget) { Text(stringResource(R.string.reward_answer_forget)) }
            }
        }
    }
}
