package com.pennywiseai.tracker.presentation.accounts

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.entity.AccountBalanceEntity
import com.pennywiseai.tracker.domain.spending.NetWorthGroup
import com.pennywiseai.tracker.domain.spending.NetWorthRange
import com.pennywiseai.tracker.domain.spending.NetWorthTotal
import com.pennywiseai.tracker.domain.spending.netWorthGroup
import com.pennywiseai.tracker.ui.components.BalanceChart
import com.pennywiseai.tracker.ui.components.BalancePoint
import com.pennywiseai.tracker.ui.components.ConnectedChoiceRow
import com.pennywiseai.tracker.ui.components.PennyWiseEmptyState
import com.pennywiseai.tracker.ui.components.PennyWiseScaffold
import com.pennywiseai.tracker.ui.components.cards.PennyWiseCardV2
import com.pennywiseai.tracker.ui.components.cards.SectionHeaderV2
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.PennyWiseText
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.ui.theme.expense_dark
import com.pennywiseai.tracker.ui.theme.expense_light
import com.pennywiseai.tracker.ui.theme.income_dark
import com.pennywiseai.tracker.ui.theme.income_light
import com.pennywiseai.tracker.ui.theme.isAppInDarkTheme
import com.pennywiseai.tracker.utils.AmountPrivacy
import com.pennywiseai.tracker.utils.AppDates
import com.pennywiseai.tracker.utils.CurrencyFormatter
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Switch
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.pennywiseai.tracker.domain.model.AccountType
import com.pennywiseai.tracker.domain.model.getAccountType

/**
 * What you own minus what you owe, one currency at a time: credit cards and loan
 * accounts are taken off what the other accounts hold.
 */
@Composable
fun NetWorthScreen(
    onNavigateBack: () -> Unit,
    onAccountClick: (bankName: String, accountLast4: String) -> Unit,
    viewModel: NetWorthViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val trend by viewModel.trend.collectAsStateWithLifecycle()

    PennyWiseScaffold(
        title = stringResource(R.string.net_worth_title),
        navigationIcon = {
            IconButton(onClick = onNavigateBack, shapes = IconButtonDefaults.shapes()) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.net_worth_back))
            }
        },
    ) { padding ->
        val loaded = state
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            when {
                loaded == null -> LoadingIndicator(Modifier.align(Alignment.Center))
                loaded.isEmpty -> PennyWiseEmptyState(
                    icon = Icons.Default.AccountBalance,
                    headline = stringResource(R.string.net_worth_empty_headline),
                    description = stringResource(R.string.net_worth_empty_body),
                )
                else -> NetWorthContent(
                    state = loaded,
                    trend = trend,
                    onSelectCurrency = viewModel::selectCurrency,
                    onSelectRange = viewModel::selectRange,
                    onAccountClick = onAccountClick,
                    onCountLentBorrowed = viewModel::setCountLentBorrowed,
                )
            }
        }
    }
}

@Composable
private fun NetWorthContent(
    state: NetWorthUiState,
    trend: NetWorthTrendUiState?,
    onSelectCurrency: (String) -> Unit,
    onSelectRange: (NetWorthRange) -> Unit,
    onAccountClick: (String, String) -> Unit,
    onCountLentBorrowed: (Boolean) -> Unit,
) {
    // Assets split by what they are; cards and loans are what's owed.
    val sections = NetWorthSection.entries.mapNotNull { section ->
        state.accounts.filter { it.netWorthSection == section }.takeIf { it.isNotEmpty() }?.let { section to it }
    }
    var showNotCounted by rememberSaveable { mutableStateOf(false) }

    LazyColumn(
        contentPadding = PaddingValues(
            start = Dimensions.Padding.content,
            end = Dimensions.Padding.content,
            bottom = Spacing.Layout.scrollBottomPadding,
        ),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        if (state.currencies.size > 1 && state.currency != null) {
            item(key = "currencies") {
                ConnectedChoiceRow(
                    options = state.currencies,
                    selected = state.currency,
                    onSelect = onSelectCurrency,
                    label = { it },
                    fillMaxWidth = false,
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                )
            }
        }
        state.total?.let { total ->
            item(key = "summary") { SummaryCard(total) }
        }
        // Waits for the trend of the currency the page shows, so it never flashes another's.
        trend?.takeIf { it.currency == state.currency && it.currency != null }?.let { loaded ->
            item(key = "trend") { TrendCard(loaded, onSelectRange, accountsOnly = state.countsLentBorrowed) }
        }
        sections.forEach { (section, accounts) ->
            item(key = "header_${section.name}") {
                SectionHeaderV2(title = stringResource(section.titleRes), modifier = Modifier.animateItem())
            }
            items(accounts, key = { "account_${it.bankName}_${it.accountLast4}" }) { account ->
                AccountLine(
                    account,
                    onClick = { onAccountClick(account.bankName, account.accountLast4) },
                    modifier = Modifier.animateItem(),
                )
            }
        }
        // Accounts the user left out: still shown, in no figure above.
        if (state.notCounted.isNotEmpty()) {
            item(key = "not_counted_header") {
                NotCountedHeader(
                    count = state.notCounted.size,
                    expanded = showNotCounted,
                    onClick = { showNotCounted = !showNotCounted },
                    modifier = Modifier.animateItem(),
                )
            }
            if (showNotCounted) {
                items(state.notCounted, key = { "not_counted_${it.bankName}_${it.accountLast4}" }) { account ->
                    AccountLine(
                        account,
                        onClick = { onAccountClick(account.bankName, account.accountLast4) },
                        modifier = Modifier.animateItem(),
                        counted = false,
                    )
                }
            }
        }
        item(key = "lent_borrowed") {
            LentBorrowedToggle(checked = state.countsLentBorrowed, onCheckedChange = onCountLentBorrowed)
        }
    }
}

/** Where an account sits on this page: assets by kind, then what's owed. */
private enum class NetWorthSection(val titleRes: Int) {
    CASH_BANK(R.string.net_worth_section_cash_bank),
    INVESTMENTS(R.string.net_worth_section_investments),
    PROPERTY(R.string.net_worth_section_property),
    CARDS(R.string.manage_accounts_section_credit_cards),
    LOANS(R.string.manage_accounts_section_loan_accounts),
}

private val AccountBalanceEntity.netWorthSection: NetWorthSection
    get() = when (netWorthGroup) {
        NetWorthGroup.CARDS -> NetWorthSection.CARDS
        NetWorthGroup.LOANS -> NetWorthSection.LOANS
        NetWorthGroup.ASSETS -> when (getAccountType()) {
            AccountType.INVESTMENT -> NetWorthSection.INVESTMENTS
            AccountType.PROPERTY -> NetWorthSection.PROPERTY
            else -> NetWorthSection.CASH_BANK
        }
    }

/** The "Not counted (n)" row that shows or hides the accounts left out of net worth. */
@Composable
private fun NotCountedHeader(count: Int, expanded: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    PennyWiseCardV2(modifier = modifier.fillMaxWidth(), onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.net_worth_not_counted_header, count),
                    style = PennyWiseText.rowTitle,
                )
                Text(
                    text = stringResource(R.string.net_worth_not_counted_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = stringResource(if (expanded) R.string.accounts_collapse else R.string.accounts_expand),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The page's one setting: count money lent and borrowed (Loans) in net worth. */
@Composable
private fun LentBorrowedToggle(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    PennyWiseCardV2(modifier = Modifier.fillMaxWidth(), onClick = { onCheckedChange(!checked) }) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = stringResource(R.string.net_worth_count_lent_borrowed), style = PennyWiseText.rowTitle)
                Text(
                    text = stringResource(R.string.net_worth_count_lent_borrowed_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}

/** The one number, then what it's made of. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SummaryCard(total: NetWorthTotal) {
    val currency = total.currency
    PennyWiseCardV2(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.net_worth_title),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = CurrencyFormatter.formatCurrency(total.net, currency),
            style = PennyWiseText.amountLarge,
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(
                minFontSize = PennyWiseText.autoSizeFloor,
                maxFontSize = PennyWiseText.amountLarge.fontSize,
            ),
            modifier = Modifier.padding(top = Spacing.xs),
        )
        Text(
            text = stringResource(R.string.net_worth_summary_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(top = Spacing.md),
            horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Figure(stringResource(R.string.net_worth_assets), CurrencyFormatter.formatCurrency(total.assets, currency))
            if (total.cards.signum() != 0) {
                Figure(stringResource(R.string.net_worth_cards), CurrencyFormatter.formatCurrency(total.cards.negate(), currency))
            }
            if (total.loans.signum() != 0) {
                Figure(stringResource(R.string.net_worth_loans), CurrencyFormatter.formatCurrency(total.loans.negate(), currency))
            }
            if (total.receivables.signum() != 0) {
                Figure(stringResource(R.string.net_worth_lent), CurrencyFormatter.formatCurrency(total.receivables, currency))
            }
            if (total.payables.signum() != 0) {
                Figure(stringResource(R.string.net_worth_borrowed), CurrencyFormatter.formatCurrency(total.payables.negate(), currency))
            }
        }
    }
}

/** Net worth over the chosen range, and how much it moved. */
@Composable
private fun TrendCard(trend: NetWorthTrendUiState, onSelectRange: (NetWorthRange) -> Unit, accountsOnly: Boolean = false) {
    val currency = trend.currency ?: return
    PennyWiseCardV2(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Text(
                text = stringResource(R.string.net_worth_trend_title),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            ConnectedChoiceRow(
                options = NetWorthRange.entries,
                selected = trend.range,
                onSelect = onSelectRange,
                label = { stringResource(it.labelRes) },
                fillMaxWidth = false,
                textStyle = MaterialTheme.typography.labelMedium,
            )
        }
        if (!trend.hasTrend) {
            Text(
                text = stringResource(R.string.net_worth_trend_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = Spacing.md),
            )
            return@PennyWiseCardV2
        }
        val first = trend.points.first()
        val change = trend.points.last().net - first.net
        val isDark = isAppInDarkTheme()
        val changeColor = when {
            AmountPrivacy.hidden || change.signum() == 0 -> MaterialTheme.colorScheme.onSurfaceVariant
            change.signum() > 0 -> if (isDark) income_dark else income_light
            else -> if (isDark) expense_dark else expense_light
        }
        val amount = CurrencyFormatter.formatCurrency(change.abs(), currency)
        val signed = when {
            AmountPrivacy.hidden -> amount
            change.signum() > 0 -> "+$amount"
            change.signum() < 0 -> "−$amount"
            else -> amount
        }
        Text(
            text = stringResource(
                R.string.net_worth_trend_change_since,
                signed,
                first.date.format(AppDates.pattern("MMM yyyy")),
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = changeColor,
            modifier = Modifier.padding(top = Spacing.sm),
        )
        BalanceChart(
            primaryCurrency = currency,
            balanceHistory = trend.points.map { BalancePoint(it.date.atStartOfDay(), it.net, currency) },
            seriesLabel = stringResource(R.string.net_worth_title),
        )
        if (accountsOnly) {
            // Loans to people have no history to plot: the trend is the accounts'.
            Text(
                text = stringResource(R.string.net_worth_trend_accounts_only),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = Spacing.sm),
            )
        }
    }
}

private val NetWorthRange.labelRes: Int
    get() = when (this) {
        NetWorthRange.SIX_MONTHS -> R.string.net_worth_trend_range_6m
        NetWorthRange.ONE_YEAR -> R.string.net_worth_trend_range_1y
        NetWorthRange.ALL -> R.string.net_worth_trend_range_all
    }

/** An account and what it adds to net worth, or takes off it. */
@Composable
private fun AccountLine(
    account: AccountBalanceEntity,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** False for an account left out of net worth: its figure is shown muted, unsigned. */
    counted: Boolean = true,
) {
    val signed = if (account.isLiability && counted) account.balance.negate() else account.balance
    PennyWiseCardV2(modifier = modifier.fillMaxWidth(), onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Text(
                text = account.displayLabel,
                style = PennyWiseText.rowTitle,
                // Two lines, so a large font still shows the digits that tell two accounts apart.
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = CurrencyFormatter.formatCurrency(signed, account.currency),
                style = PennyWiseText.amountRow,
                color = if (counted) Color.Unspecified else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun Figure(label: String, value: String) {
    Column(Modifier.semantics(mergeDescendants = true) {}) {
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text = value, style = PennyWiseText.amountRow, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
