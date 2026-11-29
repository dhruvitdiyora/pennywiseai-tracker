package com.pennywiseai.tracker.presentation.subscriptions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.entity.LoanEventEffect
import com.pennywiseai.tracker.data.database.entity.LoanEventEntity
import com.pennywiseai.tracker.data.database.entity.LoanEventType
import com.pennywiseai.tracker.data.database.entity.SubscriptionEntity
import com.pennywiseai.tracker.domain.spending.AppliedLoanEvent
import com.pennywiseai.tracker.domain.spending.EmiInstalment
import com.pennywiseai.tracker.domain.spending.EmiPlan
import com.pennywiseai.tracker.ui.components.AmountText
import com.pennywiseai.tracker.ui.components.PennyWiseBottomSheet
import com.pennywiseai.tracker.ui.components.PennyWiseConfirmDialog
import com.pennywiseai.tracker.ui.components.SubtitleTag
import com.pennywiseai.tracker.ui.components.cards.BudgetProgressTrack
import com.pennywiseai.tracker.ui.components.cards.GlassCard
import com.pennywiseai.tracker.ui.components.cards.GroupedList
import com.pennywiseai.tracker.ui.components.cards.GroupedRow
import com.pennywiseai.tracker.ui.components.cards.ListItemPosition
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.RefreshArrow01
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.PennyWiseText
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.ui.theme.debt
import com.pennywiseai.tracker.ui.theme.success
import com.pennywiseai.tracker.utils.AppDates
import com.pennywiseai.tracker.utils.CurrencyFormatter
import java.math.BigDecimal

/**
 * A fixed-term plan's EMI details: what's still owed, the interest paid and left,
 * the payoff date and every instalment, paid ones ticked. All figures are in the
 * plan's own currency.
 *
 * With [onAction] the sheet offers loan events (prepay, rate change, foreclose,
 * match a statement, what-if); with [onUndo] its history of changes can be undone.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EmiScheduleSheet(
    subscription: SubscriptionEntity,
    plan: EmiPlan,
    onDismiss: () -> Unit,
    onAction: ((LoanEventAction) -> Unit)? = null,
    onUndo: ((LoanEventEntity) -> Unit)? = null,
) {
    var undoTarget by remember { mutableStateOf<LoanEventEntity?>(null) }
    val sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))
    val currency = plan.currency
    fun money(amount: BigDecimal) = CurrencyFormatter.formatCurrency(amount, currency)

    PennyWiseBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        // The schedule fills the screen: keep its top clear of the status bar.
        contentWindowInsets = { WindowInsets.systemBars },
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = Dimensions.Padding.content, vertical = Spacing.md),
            // The instalments below the header read as one connected list.
            verticalArrangement = Arrangement.spacedBy(Spacing.Layout.groupedListGap),
        ) {
            item {
                Column {
                    EyebrowChip(text = stringResource(R.string.emi_sheet_eyebrow), isAccent = false)
                    Spacer(Modifier.height(Spacing.md))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SubscriptionAvatar(
                            merchantName = subscription.merchantName,
                            category = subscription.category,
                            size = Dimensions.Icon.avatarLarge,
                        )
                        Spacer(Modifier.width(Spacing.md))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                // Without the emoji prefix, as the Subscriptions row shows it (213).
                                text = subscription.merchantName.withoutLeadingSymbols(),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = stringResource(
                                    // The loan as taken out. Rate changes and prepayments
                                    // show in "EMI now" and "Rate now" below, so the header
                                    // never pairs the original amount with a later rate.
                                    R.string.emi_sheet_terms,
                                    money(plan.principal),
                                    (subscription.interestRate ?: plan.ratePercent).stripTrailingZeros().toPlainString(),
                                    money(subscription.emiBaseAmount ?: subscription.amount),
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(Modifier.height(Spacing.lg))
                    AmountText(
                        text = money(plan.outstandingPrincipal),
                        style = PennyWiseText.amountHeadline,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = stringResource(R.string.emi_sheet_outstanding),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(Spacing.md))
                    BudgetProgressTrack(
                        progress = if (plan.totalPayments == 0) 0f else plan.paymentsMade / plan.totalPayments.toFloat(),
                        // An EMI is a debt being paid down: the debt colour, not a green bar.
                        color = MaterialTheme.colorScheme.debt,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(Spacing.xs))
                    Text(
                        text = pluralStringResource(
                            R.plurals.emi_sheet_paid_of,
                            plan.totalPayments,
                            plan.paymentsMade,
                            plan.totalPayments,
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        // Centred under the centred headline, not hanging at the left.
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(Spacing.md))
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                            EmiSummaryLine(stringResource(R.string.emi_sheet_interest_paid), money(plan.interestPaid))
                            EmiSummaryLine(stringResource(R.string.emi_sheet_interest_left), money(plan.interestLeft))
                            EmiSummaryLine(stringResource(R.string.emi_sheet_total_interest), money(plan.totalInterest))
                            EmiSummaryLine(stringResource(R.string.emi_sheet_amount_left), money(plan.amountLeft))
                            if (plan.events.isNotEmpty()) {
                                if (!plan.isForeclosed) {
                                    plan.currentEmi?.let { EmiSummaryLine(stringResource(R.string.emi_sheet_current_emi), money(it)) }
                                }
                                EmiSummaryLine(
                                    stringResource(R.string.emi_sheet_rate_now),
                                    stringResource(R.string.emi_rate_value, plan.ratePercent.stripTrailingZeros().toPlainString()),
                                )
                                if (plan.interestSaved.signum() != 0) {
                                    EmiSummaryLine(
                                        stringResource(
                                            if (plan.interestSaved.signum() > 0) R.string.emi_sheet_interest_saved else R.string.emi_sheet_interest_added,
                                        ),
                                        money(plan.interestSaved.abs()),
                                    )
                                }
                            }
                            plan.payoffDate?.let { payoff ->
                                EmiSummaryLine(
                                    stringResource(R.string.emi_sheet_payoff),
                                    payoff.format(AppDates.dateFormatter()),
                                )
                            }
                        }
                    }
                    if (onAction != null && !plan.isForeclosed) {
                        Spacer(Modifier.height(Spacing.md))
                        // The two money moves are full buttons, the rest smaller pills, all
                        // in one tonal style: filled, outlined and tonal side by side read
                        // as three kinds of action. None is a toggle, so no filter chips.
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                        ) {
                            FilledTonalButton(
                                onClick = { onAction(LoanEventAction.PREPAY) },
                                modifier = Modifier.weight(1f),
                                shapes = ButtonDefaults.shapes(),
                            ) {
                                Text(stringResource(R.string.emi_action_prepay), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            FilledTonalButton(
                                onClick = { onAction(LoanEventAction.FORECLOSE) },
                                modifier = Modifier.weight(1f),
                                shapes = ButtonDefaults.shapes(),
                            ) {
                                Text(stringResource(R.string.emi_action_foreclose), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        Spacer(Modifier.height(Spacing.xs))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            listOf(
                                LoanEventAction.RATE_CHANGE to R.string.emi_action_rate_change,
                                LoanEventAction.REBASE to R.string.emi_action_rebase,
                                LoanEventAction.WHAT_IF to R.string.emi_action_what_if,
                            ).forEach { (action, label) ->
                                AssistChip(
                                    onClick = { onAction(action) },
                                    label = { Text(stringResource(label)) },
                                    shape = CircleShape,
                                    colors = AssistChipDefaults.assistChipColors(
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        labelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    ),
                                    border = null,
                                )
                            }
                        }
                    }
                    if (plan.events.isNotEmpty()) {
                        Spacer(Modifier.height(Spacing.lg))
                        Text(
                            text = stringResource(R.string.emi_sheet_history),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(Spacing.sm))
                        GroupedList {
                            val history = plan.events.asReversed()
                            history.forEachIndexed { index, applied ->
                                HistoryRow(
                                    applied = applied,
                                    money = ::money,
                                    position = ListItemPosition.from(index, history.size),
                                    onUndo = onUndo?.let { { undoTarget = applied.event } },
                                )
                            }
                        }
                    }
                    if (plan.truncated) {
                        Spacer(Modifier.height(Spacing.sm))
                        Text(
                            text = stringResource(R.string.emi_sheet_truncated),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(Spacing.lg))
                    Text(
                        text = stringResource(R.string.emi_sheet_schedule),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(Spacing.sm))
                }
            }
            itemsIndexed(plan.instalments, key = { _, it -> it.number }) { index, instalment ->
                InstalmentRow(instalment, ::money, ListItemPosition.from(index, plan.instalments.size))
            }
        }
    }

    undoTarget?.let { target ->
        PennyWiseConfirmDialog(
            title = stringResource(R.string.emi_undo_title),
            message = stringResource(R.string.emi_undo_body),
            confirmLabel = stringResource(R.string.emi_undo_confirm),
            onConfirm = {
                onUndo?.invoke(target)
                undoTarget = null
            },
            dismissLabel = stringResource(R.string.subscriptions_action_cancel),
            onDismiss = { undoTarget = null },
            icon = Iconax.RefreshArrow01,
            destructive = true,
        )
    }
}

/** One line of a loan event, e.g. "Prepaid ₹20,000 · shorter tenure". */
@Composable
private fun loanEventSummary(event: LoanEventEntity, money: (BigDecimal) -> String): String {
    val effect = when (event.effect) {
        LoanEventEffect.REDUCE_EMI -> stringResource(R.string.emi_effect_reduce_emi)
        LoanEventEffect.REDUCE_TENURE, null -> stringResource(R.string.emi_effect_reduce_tenure)
        LoanEventEffect.KEEP_EMI_EXTEND_TENURE -> stringResource(R.string.emi_effect_keep_emi)
        LoanEventEffect.RAISE_EMI -> stringResource(R.string.emi_effect_raise_emi)
        LoanEventEffect.BOTH -> stringResource(R.string.emi_effect_both, event.newEmi?.let(money).orEmpty())
    }
    return when (event.type) {
        LoanEventType.PREPAYMENT -> stringResource(R.string.emi_history_prepayment, money(event.amount ?: BigDecimal.ZERO), effect)
        LoanEventType.RATE_CHANGE -> stringResource(
            R.string.emi_history_rate,
            event.newRate?.stripTrailingZeros()?.toPlainString().orEmpty(),
            if (event.effect == null) stringResource(R.string.emi_effect_keep_emi) else effect,
        )
        LoanEventType.FORECLOSURE -> stringResource(R.string.emi_history_foreclosure, money(event.amount ?: BigDecimal.ZERO))
        LoanEventType.STATEMENT_REBASE -> stringResource(R.string.emi_history_rebase, money(event.amount ?: BigDecimal.ZERO))
    }
}

@Composable
private fun HistoryRow(
    applied: AppliedLoanEvent,
    money: (BigDecimal) -> String,
    position: ListItemPosition,
    onUndo: (() -> Unit)?,
) {
    val event = applied.event
    GroupedRow(position = position) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = loanEventSummary(event, money),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = listOfNotNull(event.date.format(AppDates.dateFormatter()), event.note).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            when {
                applied.ignored -> Text(
                    text = stringResource(R.string.emi_history_ignored),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                applied.negativeAmortisation -> Text(
                    text = stringResource(R.string.emi_history_negative),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
        if (onUndo != null) {
            // Tonal like the sheet's other actions, not a bare word floating in the row.
            FilledTonalButton(onClick = onUndo, shapes = ButtonDefaults.shapes()) {
                Text(stringResource(R.string.emi_history_undo))
            }
        }
    }
}

@Composable
internal fun EmiSummaryLine(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        // Every value in the list in one style, money or not (#308): the amount style
        // set the rate and the payoff date larger and wider than the figures around them.
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
    }
}

/** One instalment as a row of the schedule's single grouped list; paid rows are muted with a check. */
@Composable
private fun InstalmentRow(instalment: EmiInstalment, money: (BigDecimal) -> String, position: ListItemPosition) {
    val dim = MaterialTheme.colorScheme.onSurfaceVariant
    GroupedRow(position = position, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = listOfNotNull(
                    stringResource(R.string.emi_sheet_instalment_number, instalment.number),
                    instalment.dueDate?.format(AppDates.dateFormatter()),
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = if (instalment.isPaid) dim else MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(
                    R.string.emi_sheet_instalment_split,
                    money(instalment.principal),
                    money(instalment.interest),
                    money(instalment.outstandingAfter),
                ),
                style = PennyWiseText.amountSmall,
                color = dim,
            )
            if (instalment.isForeclosure) {
                SubtitleTag(
                    text = stringResource(R.string.emi_row_foreclosure),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = Spacing.xxs),
                )
            }
            instalment.events.filterNot { it.event.type == LoanEventType.FORECLOSURE }.forEach { applied ->
                SubtitleTag(
                    text = stringResource(R.string.emi_row_changed, loanEventSummary(applied.event, money)),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = Spacing.xxs),
                )
            }
        }
        Text(
            text = money(instalment.payment),
            style = PennyWiseText.amountRow,
            fontWeight = FontWeight.SemiBold,
            color = if (instalment.isPaid) dim else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
        if (instalment.isPaid) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = stringResource(R.string.emi_sheet_paid),
                tint = MaterialTheme.colorScheme.success,
                modifier = Modifier.size(Dimensions.Icon.small),
            )
        }
    }
}
