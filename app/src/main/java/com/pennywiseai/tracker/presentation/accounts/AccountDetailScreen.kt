package com.pennywiseai.tracker.presentation.accounts

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.entity.AccountBalanceEntity
import com.pennywiseai.tracker.data.ledger.TransferRows
import com.pennywiseai.tracker.data.repository.CardRewardsRepository
import com.pennywiseai.tracker.domain.model.AccountType
import com.pennywiseai.tracker.presentation.accounts.rewards.CardRewardsDetailSection
import com.pennywiseai.tracker.presentation.accounts.rewards.CardRewardsSheetHost
import com.pennywiseai.tracker.presentation.accounts.rewards.CardRewardsViewModel
import com.pennywiseai.tracker.presentation.accounts.rewards.RewardsSheetTarget
import com.pennywiseai.tracker.presentation.people.PeopleTonalActionButton
import com.pennywiseai.tracker.presentation.transactions.TransactionTotalsCard
import com.pennywiseai.tracker.ui.components.*
import com.pennywiseai.tracker.ui.components.AmountText
import com.pennywiseai.tracker.ui.components.cards.GlassCard
import com.pennywiseai.tracker.ui.components.cards.ListItemPosition
import com.pennywiseai.tracker.ui.components.cards.SectionHeaderV2
import com.pennywiseai.tracker.ui.components.cards.TransactionItem
import com.pennywiseai.tracker.ui.components.maskedAccountDigits
import com.pennywiseai.tracker.ui.components.skeleton.TransactionItemSkeleton
import com.pennywiseai.tracker.ui.effects.endFade
import com.pennywiseai.tracker.ui.effects.overScrollVertical
import com.pennywiseai.tracker.ui.effects.rememberOverscrollFlingBehavior
import com.pennywiseai.tracker.ui.icons.iconax.Chart2
import com.pennywiseai.tracker.ui.icons.iconax.DocumentText2
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.Receipt1
import com.pennywiseai.tracker.ui.theme.*
import com.pennywiseai.tracker.ui.theme.tabular
import com.pennywiseai.tracker.ui.theme.spending
import com.pennywiseai.tracker.utils.AmountPrivacy
import com.pennywiseai.tracker.utils.AppDates
import com.pennywiseai.tracker.utils.CurrencyFormatter
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountDetailScreen(
    onNavigateBack: () -> Unit,
    onTransactionClick: (Long) -> Unit,
    viewModel: AccountDetailViewModel = hiltViewModel(),
    rewardsViewModel: CardRewardsViewModel = hiltViewModel(),
    /** Behind the "…" menu: the actions Manage accounts has. */
    accountsViewModel: ManageAccountsViewModel = hiltViewModel(),
    /** Opens the card's bills (statement cycles); credit cards only. */
    onOpenCardBills: ((bankName: String, accountLast4: String) -> Unit)? = null,
    /** This account's transactions from the first day to the last, in the currency given (a chart point's). */
    onOpenTransactions: (accountKey: String, start: LocalDate, end: LocalDate, currency: String) -> Unit = { _, _, _, _ -> },
    onOpenBalanceHistory: (bankName: String, accountLast4: String) -> Unit = { _, _ -> },
    /** The account was given another bank name here, so this page's own name for it is gone. */
    onAccountRenamed: (bankName: String, accountLast4: String) -> Unit = { _, _ -> onNavigateBack() },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val splitCounts by viewModel.splitCounts.collectAsStateWithLifecycle()

    // The balance chart's state lives here, not in its card, which leaves composition when
    // scrolled away. A selected point is saved with the range and currency it was picked in,
    // so another range drops it, and it goes with the chart (collapsed, or amounts hidden).
    val selectedDateRange by viewModel.selectedDateRange.collectAsState()
    // Open by default: the trend is the reason to visit, not a detail to dig for.
    var chartExpanded by rememberSaveable { mutableStateOf(true) }
    var balanceSelection by rememberSaveable { mutableStateOf<String?>(null) }
    val chartReady = uiState.balanceChartRange == selectedDateRange
    val balanceBuckets = rememberBalanceBuckets(uiState.balanceChartData)
    val balanceScope = "${selectedDateRange.name}|${uiState.balanceChartData.firstOrNull()?.currency}"
    val selectedBalance = balanceSelection
        ?.takeIf { chartReady && chartExpanded && !AmountPrivacy.hidden }
        ?.takeIf { it.substringBeforeLast('|') == balanceScope }
        ?.let { runCatching { LocalDateTime.parse(it.substringAfterLast('|')) }.getOrNull() }
        .let(balanceBuckets::indexOfKey)
    val clearBalanceSelection = AmountPrivacy.hidden || !chartExpanded || (chartReady && selectedBalance == null)
    LaunchedEffect(clearBalanceSelection) {
        if (clearBalanceSelection) balanceSelection = null
    }
    ClearSelectionOnBack(selected = selectedBalance != null) { balanceSelection = null }

    // A new day can close a statement or make a bill overdue, with nothing else changing.
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        viewModel.refreshDate()
        onPauseOrDispose { }
    }
    // Card rewards for this account when it is a credit card.
    val rewardsByAccount by rewardsViewModel.rewardsByAccount.collectAsState()
    val cardRewards = rewardsByAccount[CardRewardsRepository.key(uiState.bankName, uiState.accountLast4)]
    var rewardsSheet by remember { mutableStateOf<RewardsSheetTarget?>(null) }
    val isCardAccount = uiState.currentBalance?.let {
        !it.isLoan && (
            it.isCreditCard ||
                it.creditLimit != null ||
                it.accountType.equals(AccountType.CREDIT.name, ignoreCase = true)
            )
    } == true

    val scrollBehaviorSmall = TopAppBarDefaults.pinnedScrollBehavior()
    val scrollBehaviorLarge = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val hazeState = remember { HazeState() }
    val snackbarHostState = remember { SnackbarHostState() }
    // Kept once the account is gone (deleted, renamed), so its menu is still there to leave the page.
    var lastAccount by remember { mutableStateOf<AccountBalanceEntity?>(null) }
    LaunchedEffect(uiState.currentBalance) { uiState.currentBalance?.let { lastAccount = it } }
    val openRewards = {
        rewardsSheet = RewardsSheetTarget(
            uiState.bankName,
            uiState.accountLast4,
            uiState.currentBalance?.currency ?: uiState.primaryCurrency,
        )
    }

    // The user's own name for the account wins; the masked number lives on the
    // balance card, so the title does not need to repeat it.
    val accountAlias = uiState.currentBalance?.alias?.trim()?.takeIf { it.isNotEmpty() }
    val screenTitle = accountAlias ?: uiState.bankName

    val gutter = Dimensions.Padding.content
    // Sections sit `Spacing.md` apart while transaction rows keep the tiny
    // grouped-list gap, so the list's own spacing is the small one and every
    // non-row item adds the difference below itself.
    val sectionGap = Spacing.md - Spacing.Layout.groupedListGap

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehaviorLarge.nestedScrollConnection),
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            CustomTitleTopAppBar(
                scrollBehaviorSmall = scrollBehaviorSmall,
                scrollBehaviorLarge = scrollBehaviorLarge,
                title = screenTitle,
                hasBackButton = true,
                navigationContent = {
                    TonalNavigationButton(
                        onClick = onNavigateBack,
                        contentDescription = stringResource(R.string.accounts_back),
                    )
                },
                actionContent = {
                    Row {
                        if (isCardAccount && onOpenCardBills != null) {
                            PeopleTonalActionButton(
                                onClick = { onOpenCardBills(uiState.bankName, uiState.accountLast4) },
                                icon = Iconax.Receipt1,
                                contentDescription = stringResource(R.string.card_bills_title),
                                endPadding = Spacing.xs,
                            )
                        }
                        // What Manage accounts offers for this account, without going back to find it.
                        (uiState.currentBalance ?: lastAccount)?.let { account ->
                            AccountPageMenu(
                                account = account,
                                snackbarHostState = snackbarHostState,
                                onViewHistory = { onOpenBalanceHistory(account.bankName, account.accountLast4) },
                                onPickRewardsCard = openRewards,
                                onRenamed = { newName -> onAccountRenamed(newName, account.accountLast4) },
                                onDeleted = onNavigateBack,
                                rewardsViewModel = rewardsViewModel,
                                viewModel = accountsViewModel,
                                modifier = Modifier.padding(end = Dimensions.Padding.content),
                            )
                        }
                    }
                },
                hazeState = hazeState
            )
        }
    ) { paddingValues ->
        val lazyListState = rememberLazyListState()
        LazyColumn(
            state = lazyListState,
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(hazeState)
                .background(MaterialTheme.colorScheme.background)
                .overScrollVertical(),
            // Horizontal inset is applied per item so the period chips can
            // scroll all the way to the screen edge.
            contentPadding = PaddingValues(
                top = Dimensions.Padding.content + paddingValues.calculateTopPadding(),
                bottom = paddingValues.calculateBottomPadding() + Spacing.Layout.scrollBottomPadding
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.Layout.groupedListGap),
            flingBehavior = rememberOverscrollFlingBehavior { lazyListState }
        ) {
            // Balance card: balance, bank name + masked number
            item {
                AccountBalanceCard(
                    balance = uiState.currentBalance?.balance ?: BigDecimal.ZERO,
                    creditLimit = uiState.currentBalance?.creditLimit,
                    isLoan = uiState.currentBalance?.isLoan == true,
                    bankName = uiState.bankName,
                    alias = accountAlias,
                    accountLast4 = uiState.accountLast4,
                    primaryCurrency = uiState.primaryCurrency,
                    billedOutstanding = uiState.billedOutstanding,
                    unbilledOutstanding = uiState.unbilledOutstanding,
                    billedCurrency = uiState.billedCurrency,
                    isCardAccount = isCardAccount,
                    isCashAccount = uiState.currentBalance?.accountType
                        .equals(AccountType.CASH.name, ignoreCase = true),
                    icon = uiState.currentBalance?.accountIcon,
                    modifier = Modifier
                        .padding(horizontal = gutter)
                        .padding(bottom = sectionGap)
                )
            }

            // The user's own note about the account.
            uiState.currentBalance?.accountNote?.trim()?.takeIf { it.isNotEmpty() }?.let { note ->
                item(key = "account_note") {
                    AccountNoteCard(
                        note = note,
                        modifier = Modifier
                            .padding(horizontal = gutter)
                            .padding(bottom = sectionGap)
                    )
                }
            }

            uiState.cardBill?.let { status ->
                item(key = "card_bill") {
                    CardBillCard(
                        status = status,
                        onSave = viewModel::setCardBill,
                        onClear = viewModel::clearCardBill,
                        onOpenBills = onOpenCardBills?.let { open -> { open(uiState.bankName, uiState.accountLast4) } },
                        // The bill the statement cycle works out, so an un-entered bill
                        // doesn't read as unknown beside a worked-out one.
                        workedOutBill = uiState.billedOutstanding
                            ?.takeIf { it.signum() > 0 }
                            ?.let { CurrencyFormatter.formatCurrency(it, uiState.billedCurrency ?: uiState.primaryCurrency) },
                        modifier = Modifier
                            .padding(horizontal = gutter)
                            .padding(bottom = sectionGap),
                    )
                }
            }

            // Date Range Filter
            item {
                DateRangeFilter(
                    selectedRange = selectedDateRange,
                    onRangeSelected = { range ->
                        if (range != selectedDateRange) balanceSelection = null
                        viewModel.selectDateRange(range)
                    },
                    modifier = Modifier.padding(bottom = sectionGap)
                )
            }

            // Balance Chart (Expandable) - Updates based on selected timeframe.
            // Its line and axis show the balance, so it goes while amounts are hidden.
            if (chartReady && balanceBuckets.isNotEmpty() && !AmountPrivacy.hidden) {
                item {
                    val accountKey = TransferRows.accountKey(uiState.bankName, uiState.accountLast4)
                    ExpandableBalanceChart(
                        // The balances' own currency, which the display currency isn't in unified mode.
                        primaryCurrency = uiState.balanceChartData.first().currency,
                        buckets = balanceBuckets,
                        selectedTimeframe = stringResource(selectedDateRange.labelRes),
                        expanded = chartExpanded,
                        onToggleExpanded = {
                            chartExpanded = !chartExpanded
                            if (!chartExpanded) balanceSelection = null
                        },
                        selectedIndex = selectedBalance,
                        onSelect = { index ->
                            balanceSelection = index?.let { "$balanceScope|${balanceBuckets[it].from}" }
                        },
                        onOpenTransactions = { bucket ->
                            onOpenTransactions(
                                accountKey,
                                bucket.from.toLocalDate(),
                                bucket.to.toLocalDate(),
                                bucket.point.currency
                            )
                        },
                        modifier = Modifier
                            .padding(horizontal = gutter)
                            .padding(bottom = sectionGap)
                    )
                }
            }

            // Summary: one currency (the account's, or the display currency in
            // unified mode); figures are "est." when they were converted.
            item {
                TransactionTotalsCard(
                    income = uiState.totalIncome,
                    expenses = uiState.totalExpenses,
                    netBalance = uiState.netBalance,
                    currency = uiState.primaryCurrency,
                    isEstimated = uiState.hasMultipleCurrencies,
                    isLoading = uiState.isLoading,
                    incomeLabel = if (isCardAccount) stringResource(R.string.txn_totals_card_credits) else null,
                    modifier = Modifier
                        .padding(horizontal = gutter)
                        .padding(bottom = sectionGap)
                )
            }

            // Card rewards: earned this cycle, caps, goals and per-spend tiers.
            if (isCardAccount) {
                item(key = "card_rewards") {
                    CardRewardsDetailSection(
                        rewards = cardRewards,
                        onOpenSettings = openRewards,
                        onAnswer = rewardsViewModel::answer,
                        onForget = rewardsViewModel::forget,
                        modifier = Modifier
                            .padding(horizontal = gutter)
                            .padding(bottom = sectionGap)
                    )
                }
            }

            // Transactions Header
            item {
                SectionHeaderV2(
                    title = stringResource(R.string.account_detail_transactions_header, uiState.transactions.size),
                    modifier = Modifier
                        .padding(horizontal = gutter + Spacing.sm)
                        .padding(bottom = Spacing.sm)
                )
            }

            // Transaction List
            if (uiState.transactions.isEmpty() && !uiState.isLoading) {
                item {
                    PennyWiseEmptyState(
                        icon = Iconax.Receipt1,
                        headline = stringResource(R.string.account_detail_empty_title),
                        description = stringResource(R.string.account_detail_empty_description),
                        modifier = Modifier.padding(horizontal = gutter)
                    )
                }
            } else {
                itemsIndexed(
                    items = uiState.transactions,
                    key = { _, transaction -> transaction.id }
                ) { index, transaction ->
                    TransactionItem(
                        transaction = transaction,
                        listItemPosition = ListItemPosition.from(index, uiState.transactions.size),
                        splitCount = splitCounts[transaction.id] ?: 0,
                        onClick = { onTransactionClick(transaction.id) },
                        // A transfer from or into this account, signed by its direction (#1598).
                        viewedAccountKey = TransferRows.accountKey(uiState.bankName, uiState.accountLast4),
                        modifier = Modifier.padding(horizontal = gutter)
                    )
                }
            }

            // Loading State
            if (uiState.isLoading) {
                item {
                    Column(
                        modifier = Modifier.padding(horizontal = gutter),
                        verticalArrangement = Arrangement.spacedBy(Spacing.md)
                    ) {
                        repeat(5) {
                            TransactionItemSkeleton()
                        }
                    }
                }
            }
        }
    }

    // Card rewards: picker or settings for this card.
    CardRewardsSheetHost(
        target = rewardsSheet,
        viewModel = rewardsViewModel,
        onDismiss = { rewardsSheet = null },
    )
}

/**
 * The balance chart in our card that opens from its header, so a tap or drag on the chart
 * reads a point instead of closing the card (upstream #1617). A selected point is read out
 * under the chart, with its transactions a tap away.
 */
@Composable
private fun ExpandableBalanceChart(
    primaryCurrency: String,
    buckets: List<BalanceBucket>,
    selectedTimeframe: String,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    selectedIndex: Int?,
    onSelect: (Int?) -> Unit,
    onOpenTransactions: (BalanceBucket) -> Unit,
    modifier: Modifier = Modifier
) {
    val seeTransactions = stringResource(R.string.chart_selection_see_transactions)
    val fullDate = AppDates.dateFormatter()
    GlassCard(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        contentPadding = Dimensions.Padding.content
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = Dimensions.Component.minTouchTarget)
                .clickable(role = Role.Button, onClick = onToggleExpanded),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Iconax.Chart2,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(Dimensions.Icon.inline)
                    )
                    Text(
                        text = stringResource(R.string.account_detail_balance_trend),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = selectedTimeframe,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    // Line the subtitle up with the title, past the leading icon.
                    modifier = Modifier.padding(start = Dimensions.Icon.inline + Spacing.sm)
                )
            }

            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = if (expanded) stringResource(R.string.accounts_collapse) else stringResource(R.string.accounts_expand),
                modifier = Modifier
                    .size(Dimensions.Icon.medium)
                    .rotate(if (expanded) 180f else 0f),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(),
            exit = shrinkVertically()
        ) {
            Column {
                Spacer(modifier = Modifier.height(Spacing.md))
                BalanceScrubChart(
                    buckets = buckets,
                    primaryCurrency = primaryCurrency,
                    selectedIndex = selectedIndex,
                    // Closing: the chart is on its way out and takes no touches.
                    onSelect = if (expanded) onSelect else null,
                    // A balance's moves are small beside its size: fit the axis to them (user, 2026-12-06).
                    fitToData = true
                )
                ChartSelectionReadout(
                    readout = selectedIndex?.takeIf { expanded }?.let { index ->
                        val bucket = buckets[index]
                        val (dates, amount) = bucket.readout(PointSpan.DAY) { it.format(fullDate) }
                        ChartReadout(
                            label = dates,
                            amount = amount,
                            primaryAction = ChartReadoutAction(seeTransactions) { onOpenTransactions(bucket) }
                        )
                    },
                    onClear = { onSelect(null) },
                    modifier = Modifier.padding(top = Spacing.md)
                )
            }
        }
    }
}

/** The placeholder last4 Manage Accounts gives a cash account that has no number. */
private const val CASH_ACCOUNT_LAST4 = "CASH"

/**
 * The account's identity card: the balance, with the bank (or the user's alias) and a masked number plus the
 * logo along the bottom edge. Credit cards swap the headline for available
 * credit and keep their outstanding / billed / unbilled breakdown.
 *
 * The headline is formatted in [primaryCurrency], the account's own currency
 * (or the display currency in unified mode), so no amounts are ever summed
 * across currencies here.
 */
@Composable
private fun AccountBalanceCard(
    balance: BigDecimal,
    creditLimit: BigDecimal?,
    bankName: String,
    alias: String?,
    isLoan: Boolean = false,
    accountLast4: String,
    primaryCurrency: String,
    modifier: Modifier = Modifier,
    billedOutstanding: BigDecimal? = null,
    unbilledOutstanding: BigDecimal? = null,
    billedCurrency: String? = null,
    /** True for a credit card: the only kind of account whose number is shown card-style. */
    isCardAccount: Boolean = false,
    /** True for a cash account, whose placeholder last4 ("CASH") is not a number. */
    isCashAccount: Boolean = false,
    /** The account's chosen icon, if any ([AccountIcons]). */
    icon: String? = null,
) {
    // A limit left over from an account re-typed from credit card to loan is ignored (#792).
    val isCreditCard = creditLimit != null && !isLoan
    // A card (with or without a limit) and a loan lead with what is owed, named
    // "Outstanding" as on the Accounts card, so one figure has one name (#403).
    val isCard = (isCreditCard || isCardAccount) && !isLoan
    val headlineLabel = when {
        isCard || isLoan -> stringResource(R.string.manage_accounts_outstanding)
        else -> stringResource(R.string.account_detail_current_balance)
    }
    // creditLimit is the card's TOTAL limit; available credit is what's left of it
    // after the outstanding, as on the Accounts card.
    val availableCredit = if (isCreditCard && creditLimit != null) {
        com.pennywiseai.tracker.data.ledger.BalanceCalculator.availableCredit(creditLimit, balance)
    } else null
    val headlineAmount = balance

    val cardColor = accountBrandTint(accountBrandName(bankName), MaterialTheme.colorScheme.surfaceContainer)
    // Wallets and cash accounts have no number to show. Only a card gets the
    // four-group card mask; any other account (savings, current, manual) shows the
    // short "••1234" form used everywhere else. With an alias on top, the bank name
    // moves to the supporting line so the card still says which bank it is.
    val maskedNumber = accountLast4
        .takeIf {
            it.isNotBlank() &&
                it != AccountBalanceEntity.WALLET_ACCOUNT_MARKER &&
                !(isCashAccount && it.equals(CASH_ACCOUNT_LAST4, ignoreCase = true))
        }
        // A placeholder code ("S025") is not a number; only real digits are masked.
        ?.let(::maskedAccountDigits)
        ?.let { masked -> if (isCardAccount) "•••• •••• •••• ${masked.removePrefix("••")}" else masked }
    val supportingLine = listOfNotNull(bankName.takeIf { alias != null }, maskedNumber)
        .joinToString(" · ")
        .ifBlank { null }

    GlassCard(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        tint = cardColor,
        // Full-bleed layers: the bottom strip reaches the edge.
        contentPadding = Dimensions.Padding.none
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            // No logo backdrop behind the figures (127): the header's logo says
            // which bank.

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                Text(
                    text = headlineLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = Spacing.md, end = Spacing.md, top = Spacing.md)
                )
                AmountText(
                    text = CurrencyFormatter.formatCurrency(headlineAmount, primaryCurrency),
                    style = PennyWiseText.heroAmount,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.md)
                )

                // Credit cards: what is left of the limit, and how much of the
                // outstanding is billed.
                if (availableCredit != null) {
                    Column(
                        modifier = Modifier.padding(horizontal = Spacing.md),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        Text(
                            text = stringResource(
                                R.string.account_detail_available_credit_value,
                                CurrencyFormatter.formatCurrency(availableCredit, primaryCurrency)
                            ),
                            style = MaterialTheme.typography.bodyMedium.tabular(),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (balance > BigDecimal.ZERO && billedOutstanding != null && unbilledOutstanding != null) {
                            // Label over figure at a readable size, and a line saying where
                            // the split comes from: it's worked out from tracked rows, so it
                            // needn't add up to the bank's outstanding figure.
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(Spacing.lg)
                            ) {
                                BilledFigure(
                                    label = stringResource(R.string.account_detail_billed),
                                    amount = CurrencyFormatter.formatCurrency(billedOutstanding, billedCurrency ?: primaryCurrency),
                                    modifier = Modifier.weight(1f),
                                )
                                BilledFigure(
                                    label = stringResource(R.string.account_detail_unbilled),
                                    amount = CurrencyFormatter.formatCurrency(unbilledOutstanding, billedCurrency ?: primaryCurrency),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Text(
                                text = stringResource(R.string.account_detail_billed_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                // Identity strip on the card's own fill: a strip colour drew a seam
                // across the card.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(Spacing.md)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // The page title already names the account, so the strip leads
                        // with the number (and the bank under an alias) instead of
                        // repeating it; the name shows only when there is nothing else.
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = supportingLine ?: (alias ?: bankName),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(Spacing.sm))
                        // Same avatar as the account's card in Manage Accounts.
                        AccountAvatar(
                            bankName = bankName,
                            isCash = false,
                            isLoan = isLoan,
                            size = Dimensions.Icon.avatarLarge,
                            icon = icon,
                        )
                    }
                }
            }
        }
    }
}

/** One of a card's Billed / Unbilled figures: a small label over the amount. */
@Composable
private fun BilledFigure(label: String, amount: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = amount,
            style = PennyWiseText.amountMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
    }
}

@Composable
private fun DateRangeFilter(
    selectedRange: DateRange,
    onRangeSelected: (DateRange) -> Unit,
    modifier: Modifier = Modifier
) {
    val state = rememberLazyListState()
    LazyRow(
        state = state,
        // The last period chip runs past the edge: fade it so the row reads as scrollable.
        modifier = modifier
            .fillMaxWidth()
            .endFade(Spacing.xl, enabled = state.canScrollForward),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        contentPadding = PaddingValues(horizontal = Dimensions.Padding.content)
    ) {
        items(DateRange.entries.toList(), key = { it.name }) { range ->
            PeriodFilterChip(
                selected = selectedRange == range,
                label = stringResource(range.labelRes),
                onClick = { onRangeSelected(range) }
            )
        }
    }
}

/** The account's note, as the user wrote it, under the balance card. */
@Composable
private fun AccountNoteCard(note: String, modifier: Modifier = Modifier) {
    GlassCard(modifier = modifier.fillMaxWidth()) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(Spacing.smd),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                imageVector = Iconax.DocumentText2,
                contentDescription = stringResource(R.string.account_options_note_label),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(Dimensions.Icon.inline),
            )
            Text(
                text = note,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
