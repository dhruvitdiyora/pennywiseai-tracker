package com.pennywiseai.tracker.presentation.accounts.bills

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.domain.spending.CardDueStatus
import com.pennywiseai.tracker.domain.spending.CardStatement
import com.pennywiseai.tracker.domain.spending.CardStatements
import com.pennywiseai.tracker.ui.components.AmountText
import com.pennywiseai.tracker.ui.components.CustomTitleTopAppBar
import com.pennywiseai.tracker.ui.components.PennyWiseEmptyState
import com.pennywiseai.tracker.ui.components.TonalNavigationButton
import com.pennywiseai.tracker.ui.components.cards.BudgetProgressTrack
import com.pennywiseai.tracker.ui.components.cards.GlassCard
import com.pennywiseai.tracker.ui.components.cards.GroupedRow
import com.pennywiseai.tracker.ui.components.cards.IconTile
import com.pennywiseai.tracker.ui.components.cards.ListItemPosition
import com.pennywiseai.tracker.ui.components.cards.SHORT_DATE
import com.pennywiseai.tracker.ui.components.cards.SectionHeaderV2
import com.pennywiseai.tracker.ui.components.pennyWiseWideButtonColors
import com.pennywiseai.tracker.ui.effects.overScrollVertical
import com.pennywiseai.tracker.ui.effects.rememberOverscrollFlingBehavior
import com.pennywiseai.tracker.ui.icons.iconax.Card
import com.pennywiseai.tracker.ui.icons.iconax.Danger
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.Receipt1
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.PennyWiseText
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.ui.theme.success
import com.pennywiseai.tracker.utils.CurrencyFormatter
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import java.math.RoundingMode
import java.time.LocalDate

/**
 * A credit card's bills by statement cycle: the current bill with Pay, the
 * spend not billed yet, and past bills with what was paid toward each. Every
 * amount is in the card's own currency. Pay only opens a prefilled transfer;
 * nothing moves until the user saves it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CardBillsScreen(
    onNavigateBack: () -> Unit,
    onPay: (CardBillPayment) -> Unit,
    viewModel: CardBillsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        viewModel.refreshDate()
        onPauseOrDispose { }
    }
    val scrollBehaviorSmall = TopAppBarDefaults.pinnedScrollBehavior()
    val scrollBehaviorLarge = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val hazeState = remember { HazeState() }
    val card = uiState.card
    val statements = uiState.statements
    val gutter = Dimensions.Padding.content

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehaviorLarge.nestedScrollConnection),
        containerColor = Color.Transparent,
        topBar = {
            CustomTitleTopAppBar(
                scrollBehaviorSmall = scrollBehaviorSmall,
                scrollBehaviorLarge = scrollBehaviorLarge,
                title = stringResource(R.string.card_bills_title),
                subtitle = card?.displayLabel,
                hasBackButton = true,
                navigationContent = {
                    TonalNavigationButton(
                        onClick = onNavigateBack,
                        contentDescription = stringResource(R.string.accounts_back),
                    )
                },
                hazeState = hazeState,
            )
        },
    ) { paddingValues ->
        val listState = rememberLazyListState()
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(hazeState)
                .background(MaterialTheme.colorScheme.background)
                .overScrollVertical(),
            contentPadding = PaddingValues(
                start = gutter,
                end = gutter,
                top = Dimensions.Padding.content + paddingValues.calculateTopPadding(),
                bottom = paddingValues.calculateBottomPadding() + Spacing.Layout.scrollBottomPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.Layout.groupedListGap),
            flingBehavior = rememberOverscrollFlingBehavior { listState },
        ) {
            if (statements == null) {
                if (!uiState.isLoading) {
                    item(key = "empty") {
                        PennyWiseEmptyState(
                            icon = Iconax.Receipt1,
                            headline = stringResource(R.string.card_bills_empty_title),
                            description = stringResource(R.string.card_bills_empty_description),
                        )
                    }
                }
                return@LazyColumn
            }

            statements.current?.let { bill ->
                item(key = "current") {
                    CurrentBillCard(
                        statements = statements,
                        bill = bill,
                        today = uiState.today,
                        onPay = viewModel.paymentFor(uiState)
                            ?.takeIf { it.amount.signum() > 0 }
                            ?.let { pay -> { onPay(pay) } },
                        modifier = Modifier.padding(bottom = Spacing.md),
                    )
                }
            }

            item(key = "unbilled") {
                GlassCard(
                    modifier = Modifier.fillMaxWidth().padding(bottom = Spacing.md),
                    shape = MaterialTheme.shapes.large,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                    ) {
                        IconTile(
                            icon = Iconax.Card,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            size = Dimensions.Icon.list,
                            glyphSize = Dimensions.Icon.inline,
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                            Text(
                                text = stringResource(R.string.card_bills_unbilled),
                                style = PennyWiseText.rowTitle,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(R.string.card_bills_unbilled_since, statements.unbilledFrom.format(SHORT_DATE)),
                                style = PennyWiseText.rowSubtitle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            text = CurrencyFormatter.formatCurrency(statements.unbilled, statements.currency),
                            style = PennyWiseText.amountRow,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    if (!statements.hasStatementDay) {
                        Text(
                            text = stringResource(R.string.card_bills_no_statement_day),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = Spacing.sm),
                        )
                    }
                }
            }

            // Past cycles where the card wasn't used are left out (#423): a column
            // of "Nothing billed" rows only hides the bills that mattered.
            val pastBills = statements.past.filterNot { it.isEmpty }
            if (pastBills.isNotEmpty()) {
                item(key = "past-header") {
                    SectionHeaderV2(
                        title = stringResource(R.string.card_bills_past),
                        topSpacing = Spacing.none,
                        modifier = Modifier.padding(horizontal = Spacing.sm).padding(bottom = Spacing.sm),
                    )
                }
                itemsIndexed(pastBills, key = { _, bill -> "past-${bill.statementDate}" }) { index, bill ->
                    PastBillRow(bill, uiState.today, ListItemPosition.from(index, pastBills.size))
                }
            }
        }
    }
}

@Composable
internal fun CurrentBillCard(
    statements: CardStatements,
    bill: CardStatement,
    today: LocalDate,
    onPay: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val overdue = statements.dueStatus(today) == CardDueStatus.Overdue
    val carriedOverdue = statements.hasCarriedOverdue(today)
    GlassCard(modifier = modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text(
                text = stringResource(R.string.card_bills_current),
                style = PennyWiseText.overline,
                color = scheme.onSurfaceVariant,
            )
            AmountText(
                text = CurrencyFormatter.formatCurrency(statements.billed, bill.currency),
                style = PennyWiseText.heroAmount,
                color = if (overdue) scheme.error else scheme.onSurface,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = statusLine(statements, bill, today),
                style = MaterialTheme.typography.bodyMedium,
                color = if (bill.isOverdue(today)) scheme.error else scheme.onSurfaceVariant,
            )
            // An unpaid earlier bill is due with this one: say where the amount comes from (#505).
            if (statements.carried.signum() > 0) {
                Text(
                    text = stringResource(
                        if (carriedOverdue) R.string.card_bills_carried_overdue else R.string.card_bills_carried,
                        CurrencyFormatter.formatCurrency(statements.carried, bill.currency),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (carriedOverdue) scheme.error else scheme.onSurfaceVariant,
                )
            }
            if (bill.amount.signum() > 0) {
                BudgetProgressTrack(
                    progress = paidShare(bill),
                    color = when {
                        bill.isPaid -> scheme.success
                        overdue -> scheme.error
                        else -> scheme.primary
                    },
                    modifier = Modifier.padding(top = Spacing.sm),
                )
                Text(
                    text = stringResource(
                        R.string.card_bills_paid_of,
                        CurrencyFormatter.formatCurrency(bill.settled, bill.currency),
                        CurrencyFormatter.formatCurrency(bill.amount, bill.currency),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
            if (!bill.isEntered) {
                Text(
                    text = stringResource(R.string.card_bills_estimated),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
            if (onPay != null) {
                Button(
                    colors = pennyWiseWideButtonColors(),
                    onClick = onPay,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = Spacing.sm)
                        .heightIn(min = Dimensions.Component.minTouchTarget),
                ) {
                    Text(stringResource(R.string.card_bills_pay))
                }
                Text(
                    text = stringResource(R.string.card_bills_pay_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun PastBillRow(bill: CardStatement, today: LocalDate, position: ListItemPosition) {
    val scheme = MaterialTheme.colorScheme
    val overdue = bill.isOverdue(today)
    GroupedRow(position = position) {
        IconTile(
            icon = if (overdue) Iconax.Danger else Iconax.Receipt1,
            containerColor = when {
                overdue -> scheme.errorContainer
                bill.isPaid -> scheme.success.copy(alpha = Dimensions.Alpha.tonalIconContainer)
                else -> scheme.surfaceContainerHighest
            },
            contentColor = when {
                overdue -> scheme.error
                bill.isPaid -> scheme.success
                else -> scheme.onSurfaceVariant
            },
            size = Dimensions.Icon.list,
            glyphSize = Dimensions.Icon.inline,
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
            Text(
                text = stringResource(
                    R.string.card_bills_period,
                    bill.periodStart.format(SHORT_DATE),
                    bill.statementDate.format(SHORT_DATE),
                ),
                style = PennyWiseText.rowTitle,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = when {
                    bill.amount.signum() == 0 -> stringResource(R.string.card_bills_nothing_billed)
                    bill.isPaid -> stringResource(R.string.card_bills_paid_in_full)
                    // Just what is left: "Paid X · Y left" wrapped an orphan word
                    // beside the bill amount, which already says the total.
                    else -> stringResource(
                        R.string.card_bills_left,
                        CurrencyFormatter.formatCurrency(bill.remaining, bill.currency),
                    )
                },
                style = PennyWiseText.rowSubtitle,
                color = if (overdue) scheme.error else scheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = CurrencyFormatter.formatCurrency(bill.amount, bill.currency),
            style = PennyWiseText.amountRow,
            color = scheme.onSurface,
        )
    }
}

@Composable
private fun statusLine(statements: CardStatements, bill: CardStatement, today: LocalDate): String {
    val closed = bill.statementDate.format(SHORT_DATE)
    val due = bill.dueDate
    return when {
        // This bill's own due date: an earlier one's falls before this one closed (#602).
        due != null && bill.isOverdue(today) -> stringResource(R.string.card_bills_status_overdue, closed, due.format(SHORT_DATE))
        // Nothing on this one, but an earlier bill is still to pay.
        bill.isPaid && statements.carried.signum() > 0 -> stringResource(R.string.card_bills_status_closed, closed)
        // A zero bill was never paid; saying "paid" reads as if money went out (#423).
        bill.amount.signum() == 0 -> stringResource(R.string.card_bills_status_nothing, closed)
        bill.isPaid -> stringResource(R.string.card_bills_status_paid, closed)
        due == null -> stringResource(R.string.card_bills_status_closed, closed)
        else -> stringResource(R.string.card_bills_status_due, closed, due.format(SHORT_DATE))
    }
}

private fun paidShare(bill: CardStatement): Float =
    if (bill.amount.signum() <= 0) 1f
    else bill.settled.divide(bill.amount, 4, RoundingMode.HALF_UP).toFloat()
