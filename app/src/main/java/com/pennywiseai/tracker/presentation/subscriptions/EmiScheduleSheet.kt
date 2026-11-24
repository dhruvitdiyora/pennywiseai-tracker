package com.pennywiseai.tracker.presentation.subscriptions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.draw.clip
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
import com.pennywiseai.tracker.ui.components.BrandIcon
import com.pennywiseai.tracker.ui.components.cards.GlassCard
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.PennyWiseText
import com.pennywiseai.tracker.ui.theme.Spacing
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

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        // The schedule fills the screen: keep its top clear of the status bar.
        contentWindowInsets = { WindowInsets.systemBars },
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = Dimensions.Padding.content, vertical = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            item {
                Column {
                    EyebrowChip(text = stringResource(R.string.emi_sheet_eyebrow), isAccent = false)
                    Spacer(Modifier.height(Spacing.md))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BrandIcon(
                            merchantName = subscription.merchantName,
                            size = Dimensions.Icon.avatarLarge,
                            showBackground = true,
                        )
                        Spacer(Modifier.width(Spacing.md))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = subscription.merchantName,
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
                    Text(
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
                    LinearProgressIndicator(
                        progress = { if (plan.totalPayments == 0) 0f else plan.paymentsMade / plan.totalPayments.toFloat() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(Dimensions.Component.progressBarHeight)
                            .clip(CircleShape),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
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
                    )
                    Spacer(Modifier.height(Spacing.md))
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(Dimensions.CornerRadius.large),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                            SummaryLine(stringResource(R.string.emi_sheet_interest_paid), money(plan.interestPaid))
                            SummaryLine(stringResource(R.string.emi_sheet_interest_left), money(plan.interestLeft))
                            SummaryLine(stringResource(R.string.emi_sheet_total_interest), money(plan.totalInterest))
                            SummaryLine(stringResource(R.string.emi_sheet_amount_left), money(plan.amountLeft))
                            if (plan.events.isNotEmpty()) {
                                if (!plan.isForeclosed) {
                                    plan.currentEmi?.let { SummaryLine(stringResource(R.string.emi_sheet_current_emi), money(it)) }
                                }
                                SummaryLine(
                                    stringResource(R.string.emi_sheet_rate_now),
                                    stringResource(R.string.emi_rate_value, plan.ratePercent.stripTrailingZeros().toPlainString()),
                                )
                                if (plan.interestSaved.signum() != 0) {
                                    SummaryLine(
                                        stringResource(
                                            if (plan.interestSaved.signum() > 0) R.string.emi_sheet_interest_saved else R.string.emi_sheet_interest_added,
                                        ),
                                        money(plan.interestSaved.abs()),
                                    )
                                }
                            }
                            plan.payoffDate?.let { payoff ->
                                SummaryLine(
                                    stringResource(R.string.emi_sheet_payoff),
                                    payoff.format(AppDates.dateFormatter()),
                                )
                            }
                        }
                    }
                    if (onAction != null && !plan.isForeclosed) {
                        Spacer(Modifier.height(Spacing.md))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            listOf(
                                LoanEventAction.PREPAY to R.string.emi_action_prepay,
                                LoanEventAction.RATE_CHANGE to R.string.emi_action_rate_change,
                                LoanEventAction.FORECLOSE to R.string.emi_action_foreclose,
                                LoanEventAction.REBASE to R.string.emi_action_rebase,
                                LoanEventAction.WHAT_IF to R.string.emi_action_what_if,
                            ).forEach { (action, label) ->
                                FilterChip(
                                    selected = false,
                                    shapes = FilterChipDefaults.shapes(),
                                    onClick = { onAction(action) },
                                    label = { Text(stringResource(label)) },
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
                        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                            plan.events.asReversed().forEach { applied ->
                                HistoryRow(applied, ::money, onUndo = onUndo?.let { { undoTarget = applied.event } })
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
                }
            }
            items(plan.instalments, key = { it.number }) { instalment ->
                InstalmentRow(instalment, ::money)
            }
        }
    }

    undoTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { undoTarget = null },
            title = { Text(stringResource(R.string.emi_undo_title)) },
            text = { Text(stringResource(R.string.emi_undo_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onUndo?.invoke(target)
                        undoTarget = null
                    },
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(stringResource(R.string.emi_undo_confirm), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { undoTarget = null }, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(R.string.subscriptions_action_cancel))
                }
            },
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
private fun HistoryRow(applied: AppliedLoanEvent, money: (BigDecimal) -> String, onUndo: (() -> Unit)?) {
    val event = applied.event
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(Dimensions.CornerRadius.card),
        contentPadding = Dimensions.Padding.cardCompact,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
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
                TextButton(onClick = onUndo, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(R.string.emi_history_undo))
                }
            }
        }
    }
}

@Composable
private fun SummaryLine(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(text = value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun InstalmentRow(instalment: EmiInstalment, money: (BigDecimal) -> String) {
    val dim = MaterialTheme.colorScheme.onSurfaceVariant
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(Dimensions.CornerRadius.card),
        contentPadding = Dimensions.Padding.cardCompact,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = listOfNotNull(
                        stringResource(R.string.emi_sheet_instalment_number, instalment.number),
                        instalment.dueDate?.format(AppDates.dateFormatter()),
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = stringResource(
                        R.string.emi_sheet_instalment_split,
                        money(instalment.principal),
                        money(instalment.interest),
                        money(instalment.outstandingAfter),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = dim,
                )
                if (instalment.isForeclosure) {
                    Text(
                        text = stringResource(R.string.emi_row_foreclosure),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                instalment.events.filterNot { it.event.type == LoanEventType.FORECLOSURE }.forEach { applied ->
                    Text(
                        text = stringResource(R.string.emi_row_changed, loanEventSummary(applied.event, money)),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Spacer(Modifier.width(Spacing.sm))
            Text(
                text = money(instalment.payment),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (instalment.isPaid) dim else MaterialTheme.colorScheme.onSurface,
            )
            if (instalment.isPaid) {
                Spacer(Modifier.width(Spacing.xs))
                Icon(
                    imageVector = Icons.Outlined.CheckCircle,
                    contentDescription = stringResource(R.string.emi_sheet_paid),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(Dimensions.Icon.small),
                )
            }
        }
    }
}
