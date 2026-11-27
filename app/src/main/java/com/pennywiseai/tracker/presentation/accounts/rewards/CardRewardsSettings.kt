package com.pennywiseai.tracker.presentation.accounts.rewards

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import com.pennywiseai.tracker.R
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.Color
import com.pennywiseai.tracker.ui.components.ConnectedChoiceRow
import com.pennywiseai.tracker.ui.components.cards.GroupedList
import com.pennywiseai.tracker.ui.components.cards.GroupedRow
import com.pennywiseai.tracker.ui.components.cards.IconTile
import com.pennywiseai.tracker.ui.components.cards.ListItemPosition
import com.pennywiseai.tracker.ui.components.cards.RowLabels
import com.pennywiseai.tracker.ui.icons.iconax.Calendar
import com.pennywiseai.tracker.ui.icons.iconax.Card
import com.pennywiseai.tracker.ui.icons.iconax.MedalStar
import com.pennywiseai.tracker.data.database.entity.CardSpendGoalEntity
import com.pennywiseai.tracker.data.database.entity.RewardHintEntity
import com.pennywiseai.tracker.data.repository.CardRewards
import com.pennywiseai.tracker.data.repository.CardRewardsRepository
import com.pennywiseai.tracker.domain.rewards.RewardChannel
import com.pennywiseai.tracker.domain.rewards.RewardPeriod
import com.pennywiseai.tracker.domain.rewards.SpendGoalKind
import com.pennywiseai.tracker.presentation.accounts.StatementDayPickerDialog
import com.pennywiseai.tracker.presentation.accounts.glassSheetContainerColor
import com.pennywiseai.tracker.presentation.people.TonalTextField
import com.pennywiseai.tracker.ui.components.BrandIcon
import com.pennywiseai.tracker.ui.icons.iconax.CalendarEdit
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.utils.CurrencyFormatter
import java.math.BigDecimal
import com.pennywiseai.tracker.domain.rewards.FeeWaiverGoals

/*
 * Everything a user can change about a card's rewards after picking it: the
 * card itself, the statement date and anniversary that decide the windows,
 * when monthly caps reset, the spend goals and what was learned per merchant.
 */

/** Which credit card account the rewards sheets are open for. */
internal data class RewardsSheetTarget(
    val bankName: String,
    val accountLast4: String,
    val currency: String,
    /** Open straight on the card picker even when the card is already set up. */
    val startWithPicker: Boolean = false,
)

/**
 * The one entry point both accounts screens use: the settings sheet for a
 * card that is set up (or has goals), else the card picker. "Change card"
 * moves from settings to the picker and back.
 */
@Composable
internal fun CardRewardsSheetHost(
    target: RewardsSheetTarget?,
    viewModel: CardRewardsViewModel,
    onDismiss: () -> Unit,
) {
    if (target == null) return
    val rewardsByAccount by viewModel.rewardsByAccount.collectAsState()
    val catalog by viewModel.catalog.collectAsState()
    val rewards = rewardsByAccount[CardRewardsRepository.key(target.bankName, target.accountLast4)]
    // Decided once per opening, so the sheet doesn't jump when the data lands.
    val startOnPicker = remember(target) { target.startWithPicker || rewards == null }
    var showPicker by remember(target) { mutableStateOf(startOnPicker) }

    if (showPicker) {
        CardPickerSheet(
            catalog = catalog,
            currency = rewards?.currency ?: target.currency,
            bankNameHint = target.bankName,
            initialAnniversary = rewards?.card?.anniversaryDate,
            onConfirm = { choice ->
                viewModel.apply(target.bankName, target.accountLast4, choice)
                if (startOnPicker) onDismiss() else showPicker = false
            },
            onDismiss = { if (startOnPicker) onDismiss() else showPicker = false },
        )
        androidx.compose.runtime.LaunchedEffect(Unit) { viewModel.loadCatalog() }
    } else if (rewards != null) {
        CardRewardsSettingsSheet(
            rewards = rewards,
            bankName = target.bankName,
            accountLast4 = target.accountLast4,
            onChangeCard = {
                viewModel.loadCatalog()
                showPicker = true
            },
            viewModel = viewModel,
            onDismiss = onDismiss,
        )
    } else {
        // Tracking was stopped and nothing is left to show.
        androidx.compose.runtime.LaunchedEffect(Unit) { onDismiss() }
    }
}

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun CardRewardsSettingsSheet(
    rewards: CardRewards,
    bankName: String,
    accountLast4: String,
    onChangeCard: () -> Unit,
    viewModel: CardRewardsViewModel,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val currency = rewards.currency
    var showStatementDay by remember { mutableStateOf(false) }
    var showAnniversary by remember { mutableStateOf(false) }
    val rowColor = scheme.surfaceContainer
    var editingGoal by remember { mutableStateOf<GoalEdit?>(null) }
    var confirmStop by remember { mutableStateOf(false) }
    var editingFee by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = glassSheetContainerColor(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = Dimensions.Padding.dialog, end = Dimensions.Padding.dialog, bottom = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            // Header.
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.smd), verticalAlignment = Alignment.CenterVertically) {
                BrandIcon(merchantName = bankName, size = Dimensions.Icon.avatarLarge, showBackground = true)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.card_settings_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "$bankName · ••$accountLast4",
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Card.
            GroupedList {
                GroupedRow(position = ListItemPosition.Single, onClick = onChangeCard, containerColor = rowColor) {
                    IconTile(icon = Iconax.Card, containerColor = scheme.primary.copy(alpha = 0.14f), contentColor = scheme.primary)
                    RowLabels(
                        title = when {
                            rewards.catalogCard != null -> rewards.catalogCard.name
                            rewards.hasProgram -> stringResource(R.string.card_picker_field_custom)
                            else -> stringResource(R.string.card_settings_no_card)
                        },
                        subtitle = stringResource(R.string.card_settings_card_label),
                        titleMaxLines = 2,
                    )
                    Text(
                        text = stringResource(
                            if (rewards.hasProgram) R.string.reward_answer_change else R.string.card_settings_pick_card
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.primary,
                    )
                }
            }

            // Dates that decide the cycles and the yearly windows.
            SheetSection(
                stringResource(R.string.card_settings_dates_title),
                hint = stringResource(R.string.card_settings_statement_hint),
            ) {
                GroupedRow(position = ListItemPosition.Top, onClick = { showStatementDay = true }, containerColor = rowColor) {
                    IconTile(icon = Iconax.CalendarEdit, containerColor = scheme.primary.copy(alpha = 0.14f), contentColor = scheme.primary)
                    RowLabels(
                        title = stringResource(R.string.card_settings_statement_label),
                        subtitle = rewards.statementDay?.let { stringResource(R.string.card_settings_statement_value, it) }
                            ?: stringResource(R.string.card_settings_statement_none),
                    )
                    Chevron()
                }
                val needsAnniversary = rewards.card.anniversaryDate == null &&
                    rewards.snapshot.goals.any { it.needsAnniversary }
                GroupedRow(position = ListItemPosition.Bottom, onClick = { showAnniversary = true }, containerColor = rowColor) {
                    IconTile(icon = Iconax.Calendar, containerColor = scheme.tertiary.copy(alpha = 0.14f), contentColor = scheme.tertiary)
                    RowLabels(
                        title = stringResource(R.string.card_setup_anniversary_label),
                        subtitle = rewards.card.anniversaryDate?.let { shortDate(it) }
                            ?: stringResource(
                                if (needsAnniversary) R.string.card_settings_anniversary_needed
                                else R.string.card_setup_anniversary_none
                            ),
                        subtitleColor = if (needsAnniversary) scheme.primary else scheme.onSurfaceVariant,
                    )
                    Chevron()
                }
            }

            // When monthly caps reset.
            if (rewards.hasMonthlyCaps) {
                val current = RewardPeriod.entries.firstOrNull { it.name == rewards.card.capPeriodOverride }
                SheetSection(
                    stringResource(R.string.card_setup_cap_period_label),
                    hint = if (rewards.statementDay == null && current != RewardPeriod.CALENDAR_MONTH) {
                        stringResource(R.string.card_settings_cap_reset_needs_statement)
                    } else {
                        stringResource(R.string.card_settings_cap_reset_hint)
                    },
                    grouped = false,
                ) {
                    ConnectedChoiceRow(
                        options = listOf(null, RewardPeriod.STATEMENT_CYCLE, RewardPeriod.CALENDAR_MONTH),
                        selected = current,
                        onSelect = { viewModel.setCapPeriodOverride(bankName, accountLast4, it) },
                        label = { period ->
                            stringResource(
                                when (period) {
                                    RewardPeriod.STATEMENT_CYCLE -> R.string.card_setup_cap_period_statement
                                    RewardPeriod.CALENDAR_MONTH -> R.string.card_setup_cap_period_calendar
                                    else -> R.string.card_setup_cap_period_catalog
                                }
                            )
                        },
                    )
                }
            }

            // Annual fee and the spend that waives it.
            SheetSection(stringResource(R.string.annual_fee_title), hint = stringResource(R.string.annual_fee_hint)) {
                val waiver = FeeWaiverGoals.find(rewards.goals)
                GroupedRow(position = ListItemPosition.Single, onClick = { editingFee = true }, containerColor = rowColor) {
                    IconTile(icon = Iconax.MedalStar, containerColor = scheme.primary.copy(alpha = 0.14f), contentColor = scheme.primary)
                    RowLabels(
                        title = rewards.card.annualFee?.let { CurrencyFormatter.formatCurrency(it, currency) }
                            ?: stringResource(R.string.annual_fee_not_set),
                        subtitle = waiver?.let {
                            stringResource(R.string.annual_fee_waiver_value, CurrencyFormatter.formatCurrency(it.target, it.currency))
                        } ?: stringResource(R.string.annual_fee_no_waiver),
                    )
                    Chevron()
                }
            }

            // Spend goals, with "Add goal" as the group's last row.
            SheetSection(
                stringResource(R.string.card_setup_goals_title),
                hint = if (rewards.goals.isEmpty()) stringResource(R.string.card_settings_goals_empty) else null,
            ) {
                val count = rewards.goals.size + 1
                rewards.goals.forEachIndexed { i, goal ->
                    GroupedRow(
                        position = ListItemPosition.from(i, count),
                        onClick = { editingGoal = GoalEdit(goal) },
                        containerColor = rowColor,
                    ) {
                        IconTile(icon = Iconax.MedalStar, containerColor = scheme.tertiary.copy(alpha = 0.14f), contentColor = scheme.tertiary)
                        RowLabels(
                            title = goalDisplayName(goal),
                            subtitle = CurrencyFormatter.formatCurrency(goal.target, goal.currency) + " " +
                                periodLabel(goal.periodOrDefault()) +
                                if (goal.fromCatalog) " · " + stringResource(R.string.card_settings_goal_from_card) else "",
                        )
                        Chevron()
                    }
                }
                GroupedRow(
                    position = ListItemPosition.from(count - 1, count),
                    onClick = { editingGoal = GoalEdit(null) },
                    containerColor = rowColor,
                ) {
                    IconTile(icon = Icons.Rounded.Add, containerColor = scheme.primary.copy(alpha = 0.14f), contentColor = scheme.primary)
                    RowLabels(title = stringResource(R.string.card_settings_add_goal))
                }
            }

            // Learned merchants.
            if (rewards.hints.isNotEmpty()) {
                SheetSection(
                    stringResource(R.string.card_settings_learned_title),
                    hint = stringResource(R.string.card_settings_learned_hint),
                ) {
                    val hints = rewards.hints.sortedBy { it.merchant }
                    hints.forEachIndexed { i, hint ->
                        LearnedRow(hint, rewards, ListItemPosition.from(i, hints.size), rowColor) {
                            viewModel.forgetHint(hint)
                        }
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                if (rewards.hasProgram) {
                    TextButton(onClick = { confirmStop = true }) {
                        Text(stringResource(R.string.card_setup_remove), color = scheme.error)
                    }
                }
                Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.End) {
                    Button(onClick = onDismiss) { Text(stringResource(R.string.card_settings_done)) }
                }
            }
        }
    }

    if (editingFee) {
        AnnualFeeDialog(
            rewards = rewards,
            currency = currency,
            onSave = { fee, waiver, start ->
                viewModel.setAnnualFee(bankName, accountLast4, currency, fee, waiver, start)
                editingFee = false
            },
            onDismiss = { editingFee = false },
        )
    }

    if (showAnniversary) {
        AnniversaryPickerDialog(
            date = rewards.card.anniversaryDate,
            onChange = { viewModel.setAnniversaryDate(bankName, accountLast4, it) },
            onDismiss = { showAnniversary = false },
        )
    }

    if (showStatementDay) {
        StatementDayPickerDialog(
            currentDay = rewards.statementDay,
            onDismiss = { showStatementDay = false },
            onConfirm = { day ->
                viewModel.setStatementDay(bankName, accountLast4, day)
                showStatementDay = false
            },
        )
    }

    editingGoal?.let { edit ->
        GoalEditorDialog(
            goal = edit.goal,
            currency = currency,
            onSave = { target, period, name ->
                if (edit.goal == null) {
                    viewModel.addGoal(bankName, accountLast4, target, currency, period, name)
                } else {
                    viewModel.updateGoal(edit.goal, target, period, name)
                }
                editingGoal = null
            },
            onDelete = edit.goal?.let { goal -> { viewModel.deleteGoal(goal); editingGoal = null } },
            onDismiss = { editingGoal = null },
        )
    }

    if (confirmStop) {
        AlertDialog(
            onDismissRequest = { confirmStop = false },
            title = { Text(stringResource(R.string.card_settings_stop_confirm_title)) },
            text = { Text(stringResource(R.string.card_settings_stop_confirm_body)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.stopTracking(bankName, accountLast4)
                    confirmStop = false
                    onDismiss()
                }) { Text(stringResource(R.string.card_settings_stop_confirm_action), color = scheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmStop = false }) { Text(stringResource(R.string.accounts_action_cancel)) }
            },
        )
    }
}

/** Null [goal] means a new goal. */
private class GoalEdit(val goal: CardSpendGoalEntity?)

/** Periods a user goal can count spend over, in the order offered. */
private val GOAL_PERIODS = listOf(
    RewardPeriod.CARD_YEAR,
    RewardPeriod.CALENDAR_YEAR,
    RewardPeriod.CALENDAR_QUARTER,
    RewardPeriod.CALENDAR_MONTH,
    RewardPeriod.STATEMENT_CYCLE,
)

@Composable
private fun goalPeriodLabel(period: RewardPeriod): String = stringResource(
    when (period) {
        RewardPeriod.CALENDAR_YEAR -> R.string.goal_editor_period_year
        RewardPeriod.CALENDAR_QUARTER, RewardPeriod.CARD_QUARTER -> R.string.goal_editor_period_quarter
        RewardPeriod.CALENDAR_MONTH -> R.string.goal_editor_period_month
        RewardPeriod.STATEMENT_CYCLE -> R.string.goal_editor_period_statement
        else -> R.string.goal_editor_period_card_year
    }
)

/** Turns typed text like "1,50,000" or "2000.50" into an amount; null when it isn't one. */
internal fun parseGoalAmount(text: String): BigDecimal? =
    text.replace(",", "").replace(" ", "").trim().toBigDecimalOrNull()?.takeIf { it.signum() > 0 }

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun GoalEditorDialog(
    goal: CardSpendGoalEntity?,
    currency: String,
    onSave: (target: BigDecimal, period: RewardPeriod, name: String?) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val fromCatalog = goal?.fromCatalog == true
    var name by rememberSaveable { mutableStateOf(goal?.benefit.orEmpty()) }
    var amount by rememberSaveable { mutableStateOf(goal?.target?.stripTrailingZeros()?.toPlainString().orEmpty()) }
    var period by rememberSaveable { mutableStateOf(goal?.periodOrDefault() ?: RewardPeriod.CARD_YEAR) }
    var triedSave by remember { mutableStateOf(false) }
    val parsed = parseGoalAmount(amount)
    // A catalog goal's own period stays offered even when it isn't one of the usual five.
    val periods = (GOAL_PERIODS + listOfNotNull(goal?.periodOrDefault())).distinct()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(if (goal == null) R.string.goal_editor_add_title else R.string.goal_editor_edit_title))
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).imePadding(),
                verticalArrangement = Arrangement.spacedBy(Spacing.smd),
            ) {
                if (fromCatalog) {
                    Text(
                        text = goalDisplayName(goal!!),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Hint(stringResource(R.string.goal_editor_catalog_note))
                } else {
                    TonalTextField(
                        value = name,
                        onValueChange = { name = it.take(60) },
                        label = stringResource(R.string.goal_editor_name_label),
                        placeholder = stringResource(R.string.goal_editor_name_hint),
                    )
                }
                TonalTextField(
                    value = amount,
                    onValueChange = { amount = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(15) },
                    label = stringResource(R.string.goal_editor_target_label) + " ($currency)",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = triedSave && parsed == null,
                    supportingText = if (triedSave && parsed == null) stringResource(R.string.goal_editor_target_error)
                    else parsed?.let { CurrencyFormatter.formatCurrency(it, currency) },
                )
                Text(
                    text = stringResource(R.string.goal_editor_period_label),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    periods.forEach { option ->
                        FilterChip(
                            selected = period == option,
                            onClick = { period = option },
                            label = { Text(goalPeriodLabel(option)) },
                        )
                    }
                }
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text(stringResource(R.string.goal_editor_delete), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                triedSave = true
                parsed?.let { onSave(it, period, name) }
            }) { Text(stringResource(R.string.goal_editor_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.accounts_action_cancel)) }
        },
    )
}

@Composable
internal fun goalDisplayName(goal: CardSpendGoalEntity): String {
    val kind = SpendGoalKind.entries.firstOrNull { it.name == goal.kind } ?: SpendGoalKind.MILESTONE
    return goal.benefit?.takeIf { it.isNotBlank() && kind != SpendGoalKind.FEE_WAIVER }
        ?: stringResource(
            when (kind) {
                SpendGoalKind.FEE_WAIVER -> R.string.card_tile_fee_waiver
                SpendGoalKind.MILESTONE -> R.string.card_tile_milestone
                SpendGoalKind.TARGET -> R.string.card_tile_target
            }
        )
}

private fun CardSpendGoalEntity.periodOrDefault(): RewardPeriod =
    RewardPeriod.entries.firstOrNull { it.name == period } ?: RewardPeriod.CARD_YEAR

@Composable
private fun LearnedRow(
    hint: RewardHintEntity,
    rewards: CardRewards,
    position: ListItemPosition,
    rowColor: Color,
    onForget: () -> Unit,
) {
    val what = when {
        hint.excluded == true -> stringResource(R.string.card_settings_learned_excluded)
        hint.tierId != null -> rewards.program?.tiers?.firstOrNull { it.id == hint.tierId }?.label ?: hint.tierId
        hint.channel == RewardChannel.ONLINE.name -> stringResource(R.string.reward_answer_online)
        hint.channel == RewardChannel.OFFLINE.name || hint.channel == RewardChannel.CONTACTLESS.name ->
            stringResource(R.string.reward_answer_offline)
        hint.channel == RewardChannel.UPI.name -> stringResource(R.string.reward_answer_upi)
        else -> ""
    }
    val merchant = hint.merchant.replaceFirstChar { it.uppercase() }
    GroupedRow(position = position, containerColor = rowColor) {
        BrandIcon(merchantName = merchant, size = Dimensions.Icon.avatarLarge)
        RowLabels(title = merchant, subtitle = what.ifEmpty { null })
        TextButton(onClick = onForget) { Text(stringResource(R.string.card_settings_forget)) }
    }
}

/** A titled group of rows (or one control) with an optional hint underneath, as in Settings. */
@Composable
private fun SheetSection(
    title: String,
    hint: String? = null,
    grouped: Boolean = true,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(start = Spacing.sm),
        )
        if (grouped) GroupedList { content() } else content()
        if (hint != null) Hint(hint)
    }
}

@Composable
private fun Chevron() {
    Icon(
        Icons.AutoMirrored.Rounded.KeyboardArrowRight,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun Hint(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = Spacing.sm),
    )
}
