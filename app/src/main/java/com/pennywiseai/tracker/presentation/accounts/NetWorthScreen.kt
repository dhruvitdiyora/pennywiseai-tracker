package com.pennywiseai.tracker.presentation.accounts

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.entity.AccountBalanceEntity
import com.pennywiseai.tracker.domain.model.AccountType
import com.pennywiseai.tracker.domain.model.getAccountType
import com.pennywiseai.tracker.domain.spending.NetWorthGroup
import com.pennywiseai.tracker.domain.spending.NetWorthRange
import com.pennywiseai.tracker.domain.spending.NetWorthTotal
import com.pennywiseai.tracker.domain.spending.netWorthGroup
import com.pennywiseai.tracker.ui.components.AmountText
import com.pennywiseai.tracker.ui.components.BalanceChart
import com.pennywiseai.tracker.ui.components.BalancePoint
import com.pennywiseai.tracker.ui.components.ConnectedChoiceRow
import com.pennywiseai.tracker.ui.components.PennyWiseEmptyState
import com.pennywiseai.tracker.ui.components.PennyWiseScaffold
import com.pennywiseai.tracker.ui.components.cards.GlassCard
import com.pennywiseai.tracker.ui.components.cards.GroupedRow
import com.pennywiseai.tracker.ui.components.cards.IconTile
import com.pennywiseai.tracker.ui.components.cards.ListItemPosition
import com.pennywiseai.tracker.ui.components.cards.RowLabels
import com.pennywiseai.tracker.ui.components.cards.SectionHeaderV2
import com.pennywiseai.tracker.ui.components.maskedAccountDigits
import com.pennywiseai.tracker.ui.components.pennyWiseSwitchColors
import com.pennywiseai.tracker.ui.components.shownName
import com.pennywiseai.tracker.ui.icons.iconax.Balance
import com.pennywiseai.tracker.ui.icons.iconax.EyeSlash
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.Profile2User
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.PennyWiseText
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.ui.theme.credit
import com.pennywiseai.tracker.ui.theme.debt
import com.pennywiseai.tracker.ui.theme.expense
import com.pennywiseai.tracker.ui.theme.income
import com.pennywiseai.tracker.ui.theme.loan
import com.pennywiseai.tracker.ui.theme.tabular
import com.pennywiseai.tracker.utils.AmountPrivacy
import com.pennywiseai.tracker.utils.AppDates
import com.pennywiseai.tracker.utils.CurrencyFormatter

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
        onNavigateBack = onNavigateBack,
        backContentDescription = stringResource(R.string.net_worth_back),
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
                    icon = Iconax.Balance,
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
    // Rows of one section sit the grouped-list gap apart; every other block adds
    // the difference below itself so sections stay `Spacing.md` apart.
    val sectionGap = Spacing.md - Spacing.Layout.groupedListGap

    LazyColumn(
        contentPadding = PaddingValues(
            start = Dimensions.Padding.content,
            end = Dimensions.Padding.content,
            top = Spacing.sm,
            bottom = Spacing.Layout.scrollBottomPadding,
        ),
        verticalArrangement = Arrangement.spacedBy(Spacing.Layout.groupedListGap),
    ) {
        if (state.currencies.size > 1 && state.currency != null) {
            item(key = "currencies") {
                ConnectedChoiceRow(
                    options = state.currencies,
                    selected = state.currency,
                    onSelect = onSelectCurrency,
                    label = { it },
                    fillMaxWidth = false,
                    modifier = Modifier
                        .padding(bottom = sectionGap)
                        .horizontalScroll(rememberScrollState()),
                )
            }
        }
        state.total?.let { total ->
            item(key = "summary") { SummaryCard(total, modifier = Modifier.padding(bottom = sectionGap)) }
        }
        // Waits for the trend of the currency the page shows, so it never flashes another's.
        trend?.takeIf { it.currency == state.currency && it.currency != null }?.let { loaded ->
            item(key = "trend") {
                TrendCard(
                    loaded,
                    onSelectRange,
                    accountsOnly = state.countsLentBorrowed,
                    modifier = Modifier.padding(bottom = sectionGap),
                )
            }
        }
        sections.forEach { (section, accounts) ->
            item(key = "header_${section.name}") {
                SectionHeaderV2(title = stringResource(section.titleRes), modifier = Modifier.animateItem())
            }
            itemsIndexed(accounts, key = { _, it -> "account_${it.bankName}_${it.accountLast4}" }) { index, account ->
                AccountLine(
                    account,
                    position = ListItemPosition.from(index, accounts.size),
                    onClick = { onAccountClick(account.bankName, account.accountLast4) },
                    modifier = Modifier
                        .animateItem()
                        .padding(bottom = if (index == accounts.lastIndex) sectionGap else Spacing.none),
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
                    position = if (showNotCounted) ListItemPosition.Top else ListItemPosition.Single,
                    modifier = Modifier
                        .animateItem()
                        .padding(bottom = if (showNotCounted) Spacing.none else sectionGap),
                )
            }
            if (showNotCounted) {
                itemsIndexed(state.notCounted, key = { _, it -> "not_counted_${it.bankName}_${it.accountLast4}" }) { index, account ->
                    AccountLine(
                        account,
                        position = if (index == state.notCounted.lastIndex) ListItemPosition.Bottom else ListItemPosition.Middle,
                        onClick = { onAccountClick(account.bankName, account.accountLast4) },
                        modifier = Modifier
                            .animateItem()
                            .padding(bottom = if (index == state.notCounted.lastIndex) sectionGap else Spacing.none),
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
private fun NotCountedHeader(
    count: Int,
    expanded: Boolean,
    onClick: () -> Unit,
    position: ListItemPosition,
    modifier: Modifier = Modifier,
) {
    GroupedRow(position = position, modifier = modifier, onClick = onClick) {
        IconTile(
            icon = Iconax.EyeSlash,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            size = Dimensions.Icon.list,
            glyphSize = Dimensions.Icon.inline,
        )
        RowLabels(
            title = stringResource(R.string.net_worth_not_counted_header, count),
            subtitle = stringResource(R.string.net_worth_not_counted_hint),
        )
        Icon(
            imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
            contentDescription = stringResource(if (expanded) R.string.accounts_collapse else R.string.accounts_expand),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The page's one setting: count money lent and borrowed (Loans) in net worth. */
@Composable
private fun LentBorrowedToggle(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    GroupedRow(position = ListItemPosition.Single, onClick = { onCheckedChange(!checked) }) {
        IconTile(
            icon = Iconax.Profile2User,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            size = Dimensions.Icon.list,
            glyphSize = Dimensions.Icon.inline,
        )
        RowLabels(
            title = stringResource(R.string.net_worth_count_lent_borrowed),
            subtitle = stringResource(R.string.net_worth_count_lent_borrowed_hint),
            titleMaxLines = 2,
            subtitleMaxLines = 2,
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange, colors = pennyWiseSwitchColors())
    }
}

/** The one number, then what it's made of, and how assets weigh against what's owed. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SummaryCard(total: NetWorthTotal, modifier: Modifier = Modifier) {
    val currency = total.currency
    val scheme = MaterialTheme.colorScheme
    GlassCard(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.net_worth_title),
            style = MaterialTheme.typography.labelLarge,
            color = scheme.onSurfaceVariant,
        )
        AmountText(
            text = CurrencyFormatter.formatCurrency(total.net, currency),
            style = PennyWiseText.heroAmount,
            // Owing more than you hold is the one figure worth a colour here.
            color = if (total.net.signum() < 0 && !AmountPrivacy.hidden) scheme.expense else scheme.onSurface,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = Spacing.xs),
        )
        Text(
            text = stringResource(R.string.net_worth_summary_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
        )
        // Assets against everything owed, in one currency: a thin split bar.
        val owed = total.cards.abs() + total.loans.abs() + total.payables.abs()
        val held = total.assets.abs() + total.receivables.abs()
        val whole = held + owed
        if (whole.signum() > 0 && owed.signum() > 0) {
            // One segment per kind, in the same colours as the dots below, so
            // credit cards and loans don't merge into one red block.
            val segments = listOf(
                held to scheme.income,
                total.cards.abs() to scheme.credit,
                total.loans.abs() to scheme.loan,
                // Borrowed reads in the debt colour, as on Home, Loans and Contacts.
                total.payables.abs() to scheme.debt,
            ).filter { (amount, _) -> amount.signum() > 0 }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = Spacing.md)
                    .height(Dimensions.Component.progressBarHeight)
                    .clip(CircleShape),
                horizontalArrangement = Arrangement.spacedBy(Spacing.xxs),
            ) {
                segments.forEach { (amount, color) ->
                    val share = amount.divide(whole, 4, java.math.RoundingMode.HALF_UP).toFloat()
                    if (share > 0f) {
                        Box(
                            Modifier
                                .weight(share)
                                .fillMaxHeight()
                                .background(color)
                        )
                    }
                }
            }
        }
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = Spacing.md),
            horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Figure(stringResource(R.string.net_worth_assets), CurrencyFormatter.formatCurrency(total.assets, currency), scheme.income)
            if (total.cards.signum() != 0) {
                Figure(stringResource(R.string.net_worth_cards), CurrencyFormatter.formatCurrency(total.cards.negate(), currency), scheme.credit)
            }
            if (total.loans.signum() != 0) {
                Figure(stringResource(R.string.net_worth_loans), CurrencyFormatter.formatCurrency(total.loans.negate(), currency), scheme.loan)
            }
            if (total.receivables.signum() != 0) {
                Figure(stringResource(R.string.net_worth_lent), CurrencyFormatter.formatCurrency(total.receivables, currency), scheme.income)
            }
            if (total.payables.signum() != 0) {
                Figure(stringResource(R.string.net_worth_borrowed), CurrencyFormatter.formatCurrency(total.payables.negate(), currency), scheme.debt)
            }
        }
    }
}

/** Net worth over the chosen range, and how much it moved. */
@Composable
private fun TrendCard(
    trend: NetWorthTrendUiState,
    onSelectRange: (NetWorthRange) -> Unit,
    accountsOnly: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val currency = trend.currency ?: return
    GlassCard(modifier = modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
        Text(
            text = stringResource(R.string.net_worth_trend_title),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        // Too little history in a shorter range: try all of it before saying so.
        LaunchedEffect(trend.range, trend.hasTrend) {
            if (!trend.hasTrend && trend.range != NetWorthRange.ALL) onSelectRange(NetWorthRange.ALL)
        }
        // On its own row, so a large font never squeezes the title to nothing. Hidden
        // with no trend: a selected "1Y" over "not enough history" read as broken.
        if (trend.hasTrend) {
            ConnectedChoiceRow(
                options = NetWorthRange.entries,
                selected = trend.range,
                onSelect = onSelectRange,
                label = { stringResource(it.labelRes) },
                fillMaxWidth = false,
                textStyle = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(top = Spacing.sm),
            )
        }
        if (!trend.hasTrend) {
            Text(
                text = stringResource(R.string.net_worth_trend_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = Spacing.md),
            )
            return@GlassCard
        }
        val first = trend.points.first()
        val change = trend.points.last().net - first.net
        val changeColor = when {
            AmountPrivacy.hidden || change.signum() == 0 -> MaterialTheme.colorScheme.onSurfaceVariant
            change.signum() > 0 -> MaterialTheme.colorScheme.income
            else -> MaterialTheme.colorScheme.expense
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
            style = MaterialTheme.typography.bodyMedium.tabular(),
            color = changeColor,
            modifier = Modifier.padding(top = Spacing.sm),
        )
        BalanceChart(
            primaryCurrency = currency,
            balanceHistory = trend.points.map { BalancePoint(it.date.atStartOfDay(), it.net, currency) },
            seriesLabel = stringResource(R.string.net_worth_title),
            scaleToData = true,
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

/** An account (with its bank's logo) and what it adds to net worth, or takes off it. */
@Composable
private fun AccountLine(
    account: AccountBalanceEntity,
    position: ListItemPosition,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** False for an account left out of net worth: its figure is shown muted, unsigned. */
    counted: Boolean = true,
) {
    val signed = if (account.isLiability && counted) account.balance.negate() else account.balance
    val alias = account.alias?.trim()?.takeIf { it.isNotEmpty() }
    val subtitle = listOfNotNull(
        account.getAccountType().displayName(),
        // The bank only when the alias doesn't already say it.
        alias?.let { account.bankName }?.takeUnless { it.trim().equals(alias, ignoreCase = true) },
        maskedAccountDigits(account.accountLast4)?.takeIf { alias != null },
    ).joinToString(" · ")
    GroupedRow(position = position, modifier = modifier, onClick = onClick) {
        AccountAvatar(account = account, size = Dimensions.Icon.list)
        RowLabels(
            title = account.shownName,
            subtitle = subtitle,
            // Two lines, so a large font still shows the digits that tell two accounts apart.
            titleMaxLines = 2,
            subtitleMaxLines = 1,
        )
        Text(
            text = CurrencyFormatter.formatCurrency(signed, account.currency),
            style = PennyWiseText.amountRow,
            // What's owed reads in its own colour (the card's debt colour, the
            // loan colour as in the Loans figure and bar above, or red for an
            // overdrawn account), not the plain white of what's held.
            color = when {
                // Muted when left out, or at zero: nothing held or owed steps back.
                !counted || signed.signum() == 0 -> MaterialTheme.colorScheme.onSurfaceVariant
                account.isLoan -> MaterialTheme.colorScheme.loan
                account.isCreditCard -> MaterialTheme.colorScheme.debt
                signed.signum() < 0 -> MaterialTheme.colorScheme.expense
                else -> MaterialTheme.colorScheme.onSurface
            },
            maxLines = 1,
        )
    }
}

@Composable
private fun Figure(label: String, value: String, dot: Color) {
    Column(Modifier.semantics(mergeDescendants = true) {}) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            Box(
                Modifier
                    .size(Dimensions.Component.legendDot)
                    .clip(CircleShape)
                    .background(dot)
            )
            Text(text = label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(text = value, style = PennyWiseText.amountRow, maxLines = 1)
    }
}
