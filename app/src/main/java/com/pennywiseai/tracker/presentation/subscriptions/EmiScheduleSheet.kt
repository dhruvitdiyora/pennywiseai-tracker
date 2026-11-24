package com.pennywiseai.tracker.presentation.subscriptions

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.entity.SubscriptionEntity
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
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EmiScheduleSheet(
    subscription: SubscriptionEntity,
    plan: EmiPlan,
    onDismiss: () -> Unit,
) {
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
                                    R.string.emi_sheet_terms,
                                    money(plan.principal),
                                    plan.ratePercent.stripTrailingZeros().toPlainString(),
                                    money(subscription.amount),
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
                            plan.payoffDate?.let { payoff ->
                                SummaryLine(
                                    stringResource(R.string.emi_sheet_payoff),
                                    payoff.format(AppDates.dateFormatter()),
                                )
                            }
                        }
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
