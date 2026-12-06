package com.pennywiseai.tracker.presentation.accounts

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.*
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.semantics
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.entity.AccountBalanceEntity
import com.pennywiseai.tracker.data.database.entity.CardEntity
import com.pennywiseai.tracker.data.preferences.BankAccountMergeStore
import com.pennywiseai.tracker.data.repository.CardRewards
import com.pennywiseai.tracker.data.repository.CardRewardsRepository
import com.pennywiseai.tracker.domain.model.AccountType
import com.pennywiseai.tracker.domain.model.getAccountType
import com.pennywiseai.tracker.domain.spending.CardDueStatus
import com.pennywiseai.tracker.presentation.accounts.rewards.AnnualFeeDialogHost
import com.pennywiseai.tracker.presentation.accounts.rewards.CardRewardsSheetHost
import com.pennywiseai.tracker.presentation.accounts.rewards.CardRewardsViewModel
import com.pennywiseai.tracker.presentation.accounts.rewards.RewardsSheetTarget
import com.pennywiseai.tracker.presentation.people.PeopleExtendedFab
import com.pennywiseai.tracker.domain.spending.CardBillStatus
import com.pennywiseai.tracker.domain.spending.CardTotals
import com.pennywiseai.tracker.ui.components.AmountByCurrency
import com.pennywiseai.tracker.ui.components.CustomTitleTopAppBar
import com.pennywiseai.tracker.ui.components.NoticeCard
import com.pennywiseai.tracker.ui.components.NoticeTone
import com.pennywiseai.tracker.ui.components.PennyWiseConfirmDialog
import com.pennywiseai.tracker.ui.components.PennyWiseEmptyState
import com.pennywiseai.tracker.ui.components.SupportDevelopmentDialog
import com.pennywiseai.tracker.ui.components.SupportNudgeCard
import com.pennywiseai.tracker.ui.components.TonalNavigationButton
import com.pennywiseai.tracker.ui.components.cards.GlassCard
import com.pennywiseai.tracker.ui.components.cards.GroupedList
import com.pennywiseai.tracker.ui.components.cards.GroupedRow
import com.pennywiseai.tracker.ui.components.cards.IconTile
import com.pennywiseai.tracker.ui.components.cards.ListItemPosition
import com.pennywiseai.tracker.ui.components.cards.PennyWiseCardV2
import com.pennywiseai.tracker.ui.components.cards.RowLabels
import com.pennywiseai.tracker.ui.components.cards.SectionHeaderV2
import com.pennywiseai.tracker.ui.components.cards.glassFill
import com.pennywiseai.tracker.ui.components.maskedAccountDigits
import com.pennywiseai.tracker.ui.components.rememberFabStackVisible
import com.pennywiseai.tracker.ui.effects.overScrollVertical
import com.pennywiseai.tracker.ui.effects.rememberOverscrollFlingBehavior
import com.pennywiseai.tracker.ui.icons.iconax.ArchiveBook
import com.pennywiseai.tracker.ui.icons.iconax.Card
import com.pennywiseai.tracker.ui.icons.iconax.Chart2
import com.pennywiseai.tracker.ui.icons.iconax.Danger
import com.pennywiseai.tracker.ui.icons.iconax.EyeSlash
import com.pennywiseai.tracker.ui.icons.iconax.Folder2
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.Messages
import com.pennywiseai.tracker.ui.icons.iconax.Wallet3
import com.pennywiseai.tracker.ui.theme.*
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.PennyWiseText
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.utils.CurrencyFormatter
import com.pennywiseai.tracker.utils.Money
import com.pennywiseai.tracker.utils.sumByCurrency
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.launch
import java.math.BigDecimal

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManageAccountsScreen(
    onNavigateBack: () -> Unit,
    onNavigateToAddAccount: () -> Unit,
    onNavigateToBalanceHistory: (bankName: String, accountLast4: String) -> Unit,
    onNavigateToNetWorth: () -> Unit = {},
    viewModel: ManageAccountsViewModel = hiltViewModel(),
    onNavigateToAccountDetail: ((bankName: String, accountLast4: String) -> Unit)? = null,
    rewardsViewModel: CardRewardsViewModel = hiltViewModel(),
    onNavigateToCardBills: ((bankName: String, accountLast4: String) -> Unit)? = null,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // Card rewards: every linked card's figures for the tiles, and the picker.
    val rewardsByAccount by rewardsViewModel.rewardsByAccount.collectAsState()
    var rewardsSheet by remember { mutableStateOf<RewardsSheetTarget?>(null) }
    // The picker for a card that isn't set up yet, its settings once it is.
    val openRewardsPicker: (AccountBalanceEntity) -> Unit = { account ->
        rewardsSheet = RewardsSheetTarget(account.bankName, account.accountLast4, account.currency)
    }
    // A new day can close a statement on a card's bill, with nothing else changing.
    LifecycleResumeEffect(Unit) {
        viewModel.refreshDate()
        onPauseOrDispose { }
    }
    var showUpdateDialog by remember { mutableStateOf(false) }
    var selectedAccount by remember { mutableStateOf<Pair<String, String>?>(null) }
    var selectedAccountEntity by remember { mutableStateOf<AccountBalanceEntity?>(null) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var accountToDelete by remember { mutableStateOf<Pair<String, String>?>(null) }
    var showHiddenAccounts by remember { mutableStateOf(false) }
    var showEditDialog by remember { mutableStateOf(false) }
    var accountToEdit by remember { mutableStateOf<AccountBalanceEntity?>(null) }
    // Account merge (#368) — single screen-level entry point; the sheet handles
    // source + target selection + confirmation in one self-contained flow.
    var showMergeSheet by remember { mutableStateOf(false) }
    var showSupportDialog by remember { mutableStateOf(false) }
    val pendingProfileReassign by viewModel.pendingProfileReassign.collectAsStateWithLifecycle()
    val dismissedDuplicates = remember { mutableStateListOf<String>() }
    val accountDuplicate = BankAccountMergeStore
        .duplicatePairs(uiState.accounts)
        .firstOrNull { (source, target) ->
            BankAccountMergeStore.mappingKey(source.bankName, source.currency, source.accountLast4) !in dismissedDuplicates &&
                !viewModel.isAccountHidden(source.bankName, source.accountLast4) &&
                !viewModel.isAccountHidden(target.bankName, target.accountLast4)
        }

    // Ignoring moves the account into the collapsed "Ignored Accounts" section, so
    // expand it and offer an immediate Undo — otherwise it looks like it vanished (#865).
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val undoLabel = stringResource(R.string.manage_accounts_undo)
    val ignoreAccount: (AccountBalanceEntity) -> Unit = { account ->
        viewModel.toggleAccountVisibility(account.bankName, account.accountLast4)
        showHiddenAccounts = true
        val label = AccountBalanceEntity.accountLabel(
            account.alias?.takeIf { it.isNotBlank() } ?: account.bankName,
            account.accountLast4
        )
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                message = context.getString(R.string.manage_accounts_ignored_snackbar, label),
                actionLabel = undoLabel,
                duration = SnackbarDuration.Short
            )
            // Skip if it was already un-ignored from the menu meanwhile.
            if (result == SnackbarResult.ActionPerformed &&
                viewModel.isAccountHidden(account.bankName, account.accountLast4)
            ) {
                viewModel.toggleAccountVisibility(account.bankName, account.accountLast4)
            }
        }
    }
    // Visible rows ignore with Undo; ignored rows simply stop ignoring.
    val toggleVisibility: (AccountBalanceEntity, Boolean) -> Unit = { account, isHidden ->
        if (isHidden) viewModel.toggleAccountVisibility(account.bankName, account.accountLast4)
        else ignoreAccount(account)
    }

    // Hide and Archive move the card into a collapsed section: say so, with Undo.
    var showHiddenList by rememberSaveable { mutableStateOf(false) }
    var showArchived by rememberSaveable { mutableStateOf(false) }
    val collapsedGroups = remember { mutableStateListOf<String>() }
    var annualFeeTarget by remember { mutableStateOf<AccountBalanceEntity?>(null) }
    val announceWithUndo: (String, () -> Unit) -> Unit = { message, undo ->
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                message = message,
                actionLabel = undoLabel,
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) undo()
        }
    }
    val menuOptions: (AccountBalanceEntity) -> AccountMenuOptions = { account ->
        val label = account.displayLabel
        AccountMenuOptions(
            onToggleNetWorth = {
                viewModel.setIncludeInNetWorth(account.bankName, account.accountLast4, !account.includeInNetWorth)
            },
            onHide = {
                viewModel.setAccountHidden(account.bankName, account.accountLast4, true)
                announceWithUndo(context.getString(R.string.account_options_hidden_snackbar, label)) {
                    viewModel.setAccountHidden(account.bankName, account.accountLast4, false)
                }
            },
            onArchive = {
                viewModel.setAccountArchived(account.bankName, account.accountLast4, true)
                announceWithUndo(context.getString(R.string.account_options_archived_snackbar, label)) {
                    viewModel.setAccountArchived(account.bankName, account.accountLast4, false)
                }
            },
            onOpenBills = onNavigateToCardBills
                ?.takeIf { account.isCreditCard }
                ?.let { navigate -> { navigate(account.bankName, account.accountLast4) } },
            onAnnualFee = if (account.isCreditCard) ({ annualFeeTarget = account }) else null,
        )
    }

    val scrollBehaviorSmall = TopAppBarDefaults.pinnedScrollBehavior()
    val scrollBehaviorLarge = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val hazeState = remember { HazeState() }
    val lazyListState = rememberLazyListState()
    // The add button carries its label only while the list is at the top.
    val fabExpanded by remember { derivedStateOf { lazyListState.firstVisibleItemIndex == 0 } }
    val fabVisible by rememberFabStackVisible(lazyListState, overRows = false)

    val openUpdateBalance: (AccountBalanceEntity) -> Unit = { account ->
        selectedAccount = account.bankName to account.accountLast4
        selectedAccountEntity = account
        showUpdateDialog = true
    }
    val openHistory: (AccountBalanceEntity) -> Unit = { account ->
        onNavigateToBalanceHistory(account.bankName, account.accountLast4)
    }
    // Tapping a card opens Account Detail, as in Cashiro.
    val openDetail: ((AccountBalanceEntity) -> Unit)? = onNavigateToAccountDetail?.let { navigate ->
        { account -> navigate(account.bankName, account.accountLast4) }
    }
    val askDelete: (AccountBalanceEntity) -> Unit = { account ->
        accountToDelete = account.bankName to account.accountLast4
        showDeleteConfirmDialog = true
    }
    val openEdit: (AccountBalanceEntity) -> Unit = { account ->
        accountToEdit = account
        showEditDialog = true
    }

    // Editing can rename the account, which moves its ignored key: drop any pending
    // Undo so it can't silently no-op against the old name.
    LaunchedEffect(showEditDialog) {
        if (showEditDialog) snackbarHostState.currentSnackbarData?.dismiss()
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehaviorLarge.nestedScrollConnection),
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            CustomTitleTopAppBar(
                scrollBehaviorSmall = scrollBehaviorSmall,
                scrollBehaviorLarge = scrollBehaviorLarge,
                title = stringResource(R.string.manage_accounts_title),
                hasBackButton = true,
                navigationContent = {
                    TonalNavigationButton(
                        onClick = onNavigateBack,
                        contentDescription = stringResource(R.string.accounts_back)
                    )
                },
                actionContent = {
                    // Show Merge only when there are at least 2 accounts to choose between.
                    if (uiState.accounts.size >= 2) {
                        // Words: the merge glyph alone didn't say what it does.
                        TextButton(
                            onClick = { showMergeSheet = true },
                            shapes = ButtonDefaults.shapes(),
                            modifier = Modifier.padding(end = Dimensions.Padding.content),
                        ) {
                            Text(stringResource(R.string.manage_accounts_merge_action))
                        }
                    }
                },
                hazeState = hazeState
            )
        },
        floatingActionButton = {
            // Shown only at the end of the list, where its bottom padding leaves room,
            // so it never rests on a row's amount or control.
            AnimatedVisibility(
                visible = uiState.accounts.isNotEmpty() && fabVisible,
                enter = fadeIn() + scaleIn(),
                exit = fadeOut() + scaleOut(),
            ) {
                PeopleExtendedFab(
                    label = stringResource(R.string.add_account_title),
                    onClick = onNavigateToAddAccount,
                    expanded = fabExpanded,
                )
            }
        }
    ) { paddingValues ->
        if (uiState.accounts.isEmpty()) {
            // Empty State
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(paddingValues),
                contentAlignment = Alignment.Center
            ) {
                PennyWiseEmptyState(
                    icon = Iconax.Wallet3,
                    headline = stringResource(R.string.manage_accounts_empty_title),
                    description = stringResource(R.string.manage_accounts_empty_description),
                    actionLabel = stringResource(R.string.add_account_title),
                    onAction = onNavigateToAddAccount,
                )
            }
        } else {
            // Ignored (SMS not tracked), archived and hidden accounts each get their own
            // collapsed block; grouped ones their group's section; the rest the type
            // sections. Loan accounts (#792) get their own section. Cash accounts and
            // mobile-money wallets sit in their own section, apart from the bank accounts.
            val buckets = manageAccountBuckets(uiState.accounts) {
                viewModel.isAccountHidden(it.bankName, it.accountLast4)
            }
            val (visibleLoanAccounts, nonLoanAccounts) = buckets.ungrouped.partition { it.isLoan }
            val visibleInvestmentAccounts = nonLoanAccounts.filter {
                !it.isCreditCard && it.getAccountType() == AccountType.INVESTMENT
            }
            val visiblePropertyAccounts = nonLoanAccounts.filter {
                !it.isCreditCard && it.getAccountType() == AccountType.PROPERTY
            }
            val visibleBankAccounts = nonLoanAccounts.filter {
                !it.isCreditCard && !it.isCashOrWallet() && it !in visibleInvestmentAccounts && it !in visiblePropertyAccounts
            }
            val visibleCashAccounts = nonLoanAccounts.filter { !it.isCreditCard && it.isCashOrWallet() }
            val visibleCreditCards = nonLoanAccounts.filter { it.isCreditCard }
            val hiddenLoanAccounts = buckets.ignored.filter { it.isLoan }
            val hiddenRegularAccounts = buckets.ignored.filter { !it.isLoan && !it.isCreditCard }
            val hiddenCreditCards = buckets.ignored.filter { !it.isLoan && it.isCreditCard }
            val allRegularAccounts = uiState.accounts.filter { !it.isLoan && !it.isCreditCard }

            LazyColumn(
                state = lazyListState,
                modifier = Modifier
                    .fillMaxSize()
                    .hazeSource(hazeState)
                    .background(MaterialTheme.colorScheme.background)
                    .overScrollVertical(),
                contentPadding = PaddingValues(
                    start = Dimensions.Padding.content,
                    end = Dimensions.Padding.content,
                    top = Dimensions.Padding.content + paddingValues.calculateTopPadding(),
                    bottom = paddingValues.calculateBottomPadding() + Dimensions.Component.fabScrollClearance
                ),
                // Items carry their own bottom gap, so a section header can sit
                // closer to its cards than to the section above it.
                flingBehavior = rememberOverscrollFlingBehavior { lazyListState }
            ) {
                // Show success message if available
                uiState.successMessage?.let { message ->
                    item(key = "success") {
                        AccountMessageBanner(
                            text = message.asString(),
                            icon = Icons.Rounded.CheckCircle,
                            tone = NoticeTone.Info,
                            modifier = Modifier.padding(bottom = Spacing.md)
                        )
                    }
                }

                // F-Droid tip nudge after a merge — persists past the transient
                // success banner; tapping opens the tip jar and dismisses it.
                if (uiState.showSupportNudge) {
                    item(key = "support-nudge") {
                        SupportNudgeCard(
                            onClick = {
                                showSupportDialog = true
                                viewModel.dismissSupportNudge()
                            },
                            modifier = Modifier.padding(bottom = Spacing.md)
                        )
                    }
                }

                // Show error message if available
                uiState.errorMessage?.let { message ->
                    item(key = "error") {
                        AccountMessageBanner(
                            text = message.asString(),
                            icon = Iconax.Danger,
                            tone = NoticeTone.Error,
                            modifier = Modifier.padding(bottom = Spacing.md)
                        )
                    }
                }

                // What the counted accounts hold and what the counted cards owe, each
                // per currency (#1393): listed (grouped too) and counted in net worth.
                val counted = (buckets.ungrouped + buckets.groups.flatMap { it.second })
                    .filter { !it.isLoan && it.includeInNetWorth }
                val countedAccounts = counted.filter { !it.isCreditCard }
                val countedCards = counted.filter { it.isCreditCard }
                if (countedAccounts.isNotEmpty() || countedCards.isNotEmpty()) {
                    item(key = "summary") {
                        AccountsSummaryCards(
                            accounts = countedAccounts,
                            creditCards = countedCards,
                            modifier = Modifier.padding(bottom = Spacing.md),
                        )
                    }
                }

                item(key = "net_worth") {
                    // Its own bottom gap, like the cards below, so the first
                    // section header sits closer to its cards than to this row.
                    GroupedRow(
                        position = ListItemPosition.Single,
                        onClick = onNavigateToNetWorth,
                        modifier = Modifier.padding(bottom = Spacing.md),
                    ) {
                        IconTile(
                            icon = Iconax.Chart2,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        RowLabels(
                            title = stringResource(R.string.net_worth_title),
                            subtitle = stringResource(R.string.net_worth_summary_hint),
                        )
                        Icon(
                            Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            modifier = Modifier.size(Dimensions.Icon.inline),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // The first section needs no extra gap above its header.
                var sectionsShown = 0

                // Regular Bank Accounts Section (Visible Only)
                if (visibleBankAccounts.isNotEmpty()) {
                    manageSectionHeader("bank-header", R.string.manage_accounts_section_bank, sectionsShown++ == 0)
                    items(visibleBankAccounts, key = { "bank-${it.bankName}-${it.accountLast4}" }) { account ->
                        ManageBankAccountRow(
                            modifier = Modifier.animateItem(),
                            account = account,
                            isHidden = false,
                            linkedCards = uiState.linkedCards[account.accountLast4] ?: emptyList(),
                            viewModel = viewModel,
                            onToggleVisibility = { toggleVisibility(account, false) },
                            onUpdateBalance = { openUpdateBalance(account) },
                            onViewHistory = { openHistory(account) },
                            onOpenDetail = openDetail,
                            onDelete = { askDelete(account) },
                            onEdit = { openEdit(account) },
                            options = menuOptions(account),
                        )
                    }
                }

                // Credit Cards Section (Visible Only)
                if (visibleCreditCards.isNotEmpty()) {
                    manageSectionHeader(
                        "credit-header",
                        R.string.manage_accounts_section_credit_cards,
                        sectionsShown++ == 0,
                        needsInput = visibleCreditCards.sumOf { card ->
                            rewardsByAccount[CardRewardsRepository.key(card.bankName, card.accountLast4)]
                                ?.snapshot?.needsInputCount ?: 0
                        },
                    )
                    // Totals across cards (#1393); with one card its own row already says it all.
                    if (visibleCreditCards.size > 1) {
                        item(key = "card_totals") {
                            CardTotalsCard(
                                cards = visibleCreditCards,
                                bills = uiState.cardBills,
                                modifier = Modifier.padding(bottom = Spacing.md),
                            )
                        }
                    }
                    items(visibleCreditCards, key = { "credit-${it.bankName}-${it.accountLast4}" }) { card ->
                        ManageCreditCardRow(
                            modifier = Modifier.animateItem(),
                            card = card,
                            isHidden = false,
                            viewModel = viewModel,
                            onToggleVisibility = { toggleVisibility(card, false) },
                            onUpdateBalance = { openUpdateBalance(card) },
                            onViewHistory = { openHistory(card) },
                            onOpenDetail = openDetail,
                            onDelete = { askDelete(card) },
                            onEdit = { openEdit(card) },
                            onPickRewardsCard = { openRewardsPicker(card) },
                            rewards = rewardsByAccount[CardRewardsRepository.key(card.bankName, card.accountLast4)],
                            options = menuOptions(card),
                        )
                    }
                }

                // Cash accounts and wallets
                if (visibleCashAccounts.isNotEmpty()) {
                    manageSectionHeader("cash-header", R.string.manage_accounts_section_cash, sectionsShown++ == 0)
                    items(visibleCashAccounts, key = { "cash-${it.bankName}-${it.accountLast4}" }) { account ->
                        ManageBankAccountRow(
                            modifier = Modifier.animateItem(),
                            account = account,
                            isHidden = false,
                            linkedCards = uiState.linkedCards[account.accountLast4] ?: emptyList(),
                            viewModel = viewModel,
                            onToggleVisibility = { toggleVisibility(account, false) },
                            onUpdateBalance = { openUpdateBalance(account) },
                            onViewHistory = { openHistory(account) },
                            onOpenDetail = openDetail,
                            onDelete = { askDelete(account) },
                            onEdit = { openEdit(account) },
                            isUnanchored = (account.bankName to account.accountLast4) in uiState.unanchoredAccounts,
                            options = menuOptions(account),
                        )
                    }
                }

                // Investments and property: assets the user tracks by hand.
                listOf(
                    Triple("investment", R.string.account_options_section_investments, visibleInvestmentAccounts),
                    Triple("property", R.string.account_options_section_property, visiblePropertyAccounts),
                ).forEach { (prefix, titleRes, list) ->
                    if (list.isNotEmpty()) {
                        manageSectionHeader("$prefix-header", titleRes, sectionsShown++ == 0)
                        items(list, key = { "$prefix-${it.bankName}-${it.accountLast4}" }) { account ->
                            ManageBankAccountRow(
                                modifier = Modifier.animateItem(),
                                account = account,
                                isHidden = false,
                                linkedCards = emptyList(),
                                viewModel = viewModel,
                                onToggleVisibility = { toggleVisibility(account, false) },
                                onUpdateBalance = { openUpdateBalance(account) },
                                onViewHistory = { openHistory(account) },
                                onOpenDetail = openDetail,
                                onDelete = { askDelete(account) },
                                onEdit = { openEdit(account) },
                                options = menuOptions(account),
                            )
                        }
                    }
                }

                // Orphaned Cards Section
                if (uiState.orphanedCards.isNotEmpty()) {
                    manageSectionHeader("orphan-header", R.string.manage_accounts_section_unlinked_cards, sectionsShown++ == 0)
                    items(uiState.orphanedCards, key = { "orphan-${it.id}" }) { card ->
                        OrphanedCardItem(
                            card = card,
                            accounts = allRegularAccounts,
                            onLinkToAccount = { accountLast4 ->
                                viewModel.linkCardToAccount(card.id, accountLast4)
                            },
                            onDeleteCard = { cardId ->
                                viewModel.deleteCard(cardId)
                            },
                            onUpdateCard = { bankName, cardType, nickname ->
                                viewModel.updateCardDetails(card.id, bankName, cardType, nickname)
                            },
                            modifier = Modifier.animateItem().padding(bottom = Spacing.md)
                        )
                    }
                }

                // Loan Accounts Section (#792). Bank loans, not the Lent/Borrowed Loans screen.
                if (visibleLoanAccounts.isNotEmpty()) {
                    manageSectionHeader("loan-header", R.string.manage_accounts_section_loan_accounts, sectionsShown++ == 0)
                    items(visibleLoanAccounts, key = { "loan-${it.bankName}-${it.accountLast4}" }) { account ->
                        ManageBankAccountRow(
                            modifier = Modifier.animateItem(),
                            account = account,
                            isHidden = false,
                            linkedCards = emptyList(),
                            viewModel = viewModel,
                            onToggleVisibility = { toggleVisibility(account, false) },
                            onUpdateBalance = { openUpdateBalance(account) },
                            onViewHistory = { openHistory(account) },
                            onOpenDetail = openDetail,
                            onDelete = { askDelete(account) },
                            onEdit = { openEdit(account) },
                            options = menuOptions(account),
                        )
                    }
                }

                // The user's own groups, each a collapsible section (open by default).
                buckets.groups.forEach { (groupName, members) ->
                    val groupKey = groupName.lowercase()
                    val expanded = groupKey !in collapsedGroups
                    val groupTopGap = if (sectionsShown++ == 0) Spacing.none else Spacing.sm
                    item(key = "group-header-$groupKey") {
                        CollapsibleAccountsToggle(
                            title = stringResource(R.string.account_options_group_header, groupName, members.size),
                            icon = Iconax.Folder2,
                            expanded = expanded,
                            onClick = {
                                if (expanded) collapsedGroups.add(groupKey) else collapsedGroups.remove(groupKey)
                            },
                            modifier = Modifier
                                .animateItem()
                                .padding(top = groupTopGap, bottom = Spacing.md),
                        )
                    }
                    if (expanded) {
                        items(members, key = { "group-$groupKey-${it.bankName}-${it.accountLast4}" }) { account ->
                            if (account.isCreditCard) {
                                ManageCreditCardRow(
                                    modifier = Modifier.animateItem(),
                                    card = account,
                                    isHidden = false,
                                    viewModel = viewModel,
                                    onToggleVisibility = { toggleVisibility(account, false) },
                                    onUpdateBalance = { openUpdateBalance(account) },
                                    onViewHistory = { openHistory(account) },
                                    onOpenDetail = openDetail,
                                    onDelete = { askDelete(account) },
                                    onEdit = { openEdit(account) },
                                    onPickRewardsCard = { openRewardsPicker(account) },
                                    rewards = rewardsByAccount[CardRewardsRepository.key(account.bankName, account.accountLast4)],
                                    options = menuOptions(account),
                                )
                            } else {
                                ManageBankAccountRow(
                                    modifier = Modifier.animateItem(),
                                    account = account,
                                    isHidden = false,
                                    linkedCards = if (account.isLoan) emptyList() else uiState.linkedCards[account.accountLast4] ?: emptyList(),
                                    viewModel = viewModel,
                                    onToggleVisibility = { toggleVisibility(account, false) },
                                    onUpdateBalance = { openUpdateBalance(account) },
                                    onViewHistory = { openHistory(account) },
                                    onOpenDetail = openDetail,
                                    onDelete = { askDelete(account) },
                                    onEdit = { openEdit(account) },
                                    isUnanchored = account.isCashOrWallet() &&
                                        (account.bankName to account.accountLast4) in uiState.unanchoredAccounts,
                                    options = menuOptions(account),
                                )
                            }
                        }
                    }
                }

                // Hidden (history kept) and archived (closed) accounts: compact rows with Restore.
                listOf(
                    Triple("hidden-accounts", buckets.hidden, false),
                    Triple("archived-accounts", buckets.archived, true),
                ).forEach { (prefix, list, archived) ->
                    if (list.isNotEmpty()) {
                        val open = if (archived) showArchived else showHiddenList
                        val topGap = if (sectionsShown++ == 0) Spacing.none else Spacing.sm
                        item(key = "$prefix-toggle") {
                            CollapsibleAccountsToggle(
                                title = stringResource(
                                    if (archived) R.string.account_options_archived_header else R.string.account_options_hidden_header,
                                    list.size,
                                ),
                                icon = if (archived) Iconax.ArchiveBook else Iconax.EyeSlash,
                                expanded = open,
                                onClick = {
                                    if (archived) showArchived = !showArchived else showHiddenList = !showHiddenList
                                },
                                modifier = Modifier
                                    .animateItem()
                                    .padding(top = topGap, bottom = if (open) Spacing.sm else Spacing.md),
                            )
                        }
                        if (open) {
                            item(key = "$prefix-list") {
                                RestorableAccountsList(
                                    accounts = list,
                                    onRestore = { account ->
                                        if (archived) {
                                            viewModel.setAccountArchived(account.bankName, account.accountLast4, false)
                                        } else {
                                            viewModel.setAccountHidden(account.bankName, account.accountLast4, false)
                                        }
                                    },
                                    onOpen = openDetail,
                                    modifier = Modifier
                                        .animateItem()
                                        .padding(bottom = Spacing.md),
                                )
                            }
                        }
                    }
                }

                // Hidden Accounts Section (Collapsible)
                if (hiddenRegularAccounts.isNotEmpty() || hiddenCreditCards.isNotEmpty() || hiddenLoanAccounts.isNotEmpty()) {
                    val hiddenToggleTopGap = if (sectionsShown == 0) Spacing.none else Spacing.sm
                    item(key = "hidden-toggle") {
                        CollapsibleAccountsToggle(
                            title = stringResource(
                                R.string.manage_accounts_hidden_header,
                                hiddenRegularAccounts.size + hiddenCreditCards.size + hiddenLoanAccounts.size,
                            ),
                            icon = Iconax.Messages,
                            expanded = showHiddenAccounts,
                            onClick = { showHiddenAccounts = !showHiddenAccounts },
                            modifier = Modifier.padding(
                                top = hiddenToggleTopGap,
                                bottom = Spacing.md,
                            )
                        )
                    }

                    if (showHiddenAccounts) {
                        // Hidden Bank Accounts
                        items(hiddenRegularAccounts, key = { "hidden-bank-${it.bankName}-${it.accountLast4}" }) { account ->
                            ManageBankAccountRow(
                                modifier = Modifier.animateItem(),
                                account = account,
                                isHidden = true,
                                linkedCards = uiState.linkedCards[account.accountLast4] ?: emptyList(),
                                viewModel = viewModel,
                                onToggleVisibility = { toggleVisibility(account, true) },
                                onUpdateBalance = { openUpdateBalance(account) },
                                onViewHistory = { openHistory(account) },
                                onOpenDetail = openDetail,
                                onDelete = { askDelete(account) },
                                onEdit = { openEdit(account) },
                                isUnanchored = (account.bankName to account.accountLast4) in uiState.unanchoredAccounts,
                            )
                        }

                        items(hiddenLoanAccounts, key = { "hidden-loan-${it.bankName}-${it.accountLast4}" }) { account ->
                            ManageBankAccountRow(
                                modifier = Modifier.animateItem(),
                                account = account,
                                isHidden = true,
                                linkedCards = emptyList(),
                                viewModel = viewModel,
                                onToggleVisibility = { toggleVisibility(account, true) },
                                onUpdateBalance = { openUpdateBalance(account) },
                                onViewHistory = { openHistory(account) },
                                onOpenDetail = openDetail,
                                onDelete = { askDelete(account) },
                                onEdit = { openEdit(account) },
                            )
                        }

                        // Hidden Credit Cards
                        items(hiddenCreditCards, key = { "hidden-credit-${it.bankName}-${it.accountLast4}" }) { card ->
                            ManageCreditCardRow(
                                modifier = Modifier.animateItem(),
                                card = card,
                                isHidden = true,
                                viewModel = viewModel,
                                onToggleVisibility = { toggleVisibility(card, true) },
                                onUpdateBalance = { openUpdateBalance(card) },
                                onViewHistory = { openHistory(card) },
                                onOpenDetail = openDetail,
                                onDelete = { askDelete(card) },
                                onEdit = { openEdit(card) },
                                onPickRewardsCard = { openRewardsPicker(card) },
                                rewards = rewardsByAccount[CardRewardsRepository.key(card.bankName, card.accountLast4)],
                            )
                        }
                    }
                }
            }
        }
    }

    // Update Balance Dialog
    val updateAccount = selectedAccount
    val updateEntity = selectedAccountEntity
    if (showUpdateDialog && updateAccount != null && updateEntity != null) {
        val currencyCode = CurrencyFormatter.resolveAccountCurrency(
            updateEntity.sourceType,
            updateEntity.currency,
            updateEntity.bankName
        )
        val dismissUpdate = {
            showUpdateDialog = false
            selectedAccount = null
            selectedAccountEntity = null
        }
        if (updateEntity.isCreditCard) {
            // Credit Card Update Dialog
            UpdateCreditCardDialog(
                bankName = updateAccount.first,
                accountLast4 = updateAccount.second,
                currentOutstanding = updateEntity.balance,
                currentLimit = updateEntity.creditLimit ?: BigDecimal.ZERO,
                currencyCode = currencyCode,
                onDismiss = dismissUpdate,
                onConfirm = { newBalance, newLimit ->
                    viewModel.updateCreditCard(
                        updateAccount.first,
                        updateAccount.second,
                        newBalance,
                        newLimit
                    )
                    dismissUpdate()
                }
            )
        } else {
            // Regular Account Update Dialog
            UpdateBalanceDialog(
                bankName = updateAccount.first,
                accountLast4 = updateAccount.second,
                currentBalance = updateEntity.balance,
                currencyCode = currencyCode,
                onDismiss = dismissUpdate,
                onConfirm = { newBalance ->
                    viewModel.updateAccountBalance(
                        updateAccount.first,
                        updateAccount.second,
                        newBalance
                    )
                    dismissUpdate()
                }
            )
        }
    }

    // Delete Account Confirmation Dialog
    val deleteTarget = accountToDelete
    if (showDeleteConfirmDialog && deleteTarget != null) {
        DeleteAccountConfirmDialog(
            bankName = deleteTarget.first,
            accountLast4 = deleteTarget.second,
            onDismiss = {
                showDeleteConfirmDialog = false
                accountToDelete = null
            },
            onConfirm = {
                viewModel.deleteAccount(deleteTarget.first, deleteTarget.second)
                showDeleteConfirmDialog = false
                accountToDelete = null
            }
        )
    }

    // Edit Account Sheet
    val editTarget = accountToEdit
    if (showEditDialog && editTarget != null) {
        var editedOptions by remember(editTarget) { mutableStateOf<AccountOptionsEdit?>(null) }
        EditAccountSheet(
            account = editTarget,
            onDismiss = {
                showEditDialog = false
                accountToEdit = null
            },
            onConfirm = { newBankName, newBalance, newCreditLimit, newCurrency, newType ->
                viewModel.editAccount(
                    oldBankName = editTarget.bankName,
                    accountLast4 = editTarget.accountLast4,
                    newBankName = newBankName,
                    newBalance = newBalance,
                    newCreditLimit = newCreditLimit,
                    newType = newType,
                    newCurrency = newCurrency,
                    options = editedOptions,
                )
                showEditDialog = false
                accountToEdit = null
            },
            groupNames = accountGroupNames(uiState.accounts),
            onOptionsChange = { editedOptions = it },
            rewardsCardName = rewardsByAccount[CardRewardsRepository.key(editTarget.bankName, editTarget.accountLast4)]
                ?.let { it.catalogCard?.name ?: stringResource(R.string.card_picker_field_custom) },
            onPickRewardsCard = { openRewardsPicker(editTarget) },
        )
    }

    // Card rewards: picker or settings for one credit card.
    CardRewardsSheetHost(
        target = rewardsSheet,
        viewModel = rewardsViewModel,
        onDismiss = { rewardsSheet = null },
    )

    annualFeeTarget?.let { card ->
        AnnualFeeDialogHost(
            bankName = card.bankName,
            accountLast4 = card.accountLast4,
            currency = card.currency,
            viewModel = rewardsViewModel,
            onDismiss = { annualFeeTarget = null },
        )
    }

    // Two rows for one account (#873): offer to merge them, once per pair.
    if (!showMergeSheet && !showDeleteConfirmDialog && !showEditDialog && !showUpdateDialog &&
        !showSupportDialog && pendingProfileReassign == null && accountDuplicate != null) {
        val (source, target) = accountDuplicate
        val duplicateKey = BankAccountMergeStore.mappingKey(source.bankName, source.currency, source.accountLast4)
        DuplicateAccountDialog(
            source = source,
            target = target,
            onMerge = {
                dismissedDuplicates.add(duplicateKey)
                viewModel.repairDuplicateAccounts(source, target)
            },
            onDismiss = { dismissedDuplicates.add(duplicateKey) }
        )
    }

    // Merge accounts sheet (#368)
    if (showMergeSheet) {
        MergeAccountsSheet(
            accounts = uiState.accounts,
            countTransactionsOn = { bankName, last4 ->
                viewModel.countTransactionsOn(bankName, last4)
            },
            onConfirm = { source, target ->
                viewModel.mergeAccounts(source, target)
                showMergeSheet = false
            },
            onDismiss = { showMergeSheet = false }
        )
    }

    if (showSupportDialog) {
        SupportDevelopmentDialog(onDismiss = { showSupportDialog = false })
    }

    // Offer to move existing transactions that carry an explicit, mismatched
    // profile after the account's profile changes (#420).
    pendingProfileReassign?.let { pending ->
        PennyWiseConfirmDialog(
            title = stringResource(R.string.manage_accounts_reassign_title),
            message = pluralStringResource(R.plurals.manage_accounts_reassign_message, pending.transactionCount, pending.transactionCount),
            confirmLabel = stringResource(R.string.manage_accounts_reassign_move),
            onConfirm = { viewModel.applyPendingProfileReassign() },
            dismissLabel = stringResource(R.string.manage_accounts_reassign_keep),
            onDismiss = { viewModel.dismissPendingProfileReassign() },
        )
    }
}

/** Cash accounts and mobile-money wallets: tracked by hand, with no bank behind them. */
private fun AccountBalanceEntity.isCashOrWallet(): Boolean =
    getAccountType() == AccountType.CASH || accountLast4 == AccountBalanceEntity.WALLET_ACCOUNT_MARKER

/** One section heading; sits closer to its cards than to the section above it. */
private fun LazyListScope.manageSectionHeader(
    key: String,
    @StringRes titleRes: Int,
    isFirst: Boolean,
    needsInput: Int = 0,
) {
    item(key = key) {
        SectionHeaderV2(
            title = stringResource(titleRes),
            subtitle = if (needsInput > 0) stringResource(R.string.card_tile_needs_input, needsInput) else null,
            modifier = Modifier
                .padding(horizontal = Spacing.sm)
                .padding(bottom = Spacing.Layout.headerToContent),
            topSpacing = if (isFirst) Spacing.none else Spacing.sm,
        )
    }
}

/** A bank, cash or wallet account, wired to the screen's ViewModel actions. */
@Composable
private fun ManageBankAccountRow(
    account: AccountBalanceEntity,
    isHidden: Boolean,
    linkedCards: List<CardEntity>,
    viewModel: ManageAccountsViewModel,
    isUnanchored: Boolean = false,
    onToggleVisibility: () -> Unit,
    onUpdateBalance: () -> Unit,
    onViewHistory: () -> Unit,
    onDelete: () -> Unit,
    onEdit: () -> Unit,
    onOpenDetail: ((AccountBalanceEntity) -> Unit)? = null,
    modifier: Modifier = Modifier,
    options: AccountMenuOptions? = null,
) {
    AccountItem(
        account = account,
        linkedCards = linkedCards,
        isHidden = isHidden,
        isUnanchored = isUnanchored,
        onToggleVisibility = onToggleVisibility,
        onUpdateBalance = onUpdateBalance,
        onViewHistory = onViewHistory,
        onUnlinkCard = { cardId ->
            viewModel.unlinkCard(cardId)
        },
        onDeleteAccount = onDelete,
        onEditAccount = onEdit,
        onSetProfile = { profileId ->
            viewModel.setAccountProfile(account.bankName, account.accountLast4, profileId)
        },
        onSetAlias = { alias ->
            viewModel.setAccountAlias(account.bankName, account.accountLast4, alias)
        },
        onSetLowBalanceThreshold = { threshold ->
            viewModel.setLowBalanceThreshold(account.bankName, account.accountLast4, threshold)
        },
        options = options,
        modifier = modifier
            .padding(bottom = Spacing.md)
            .openDetailOnClick(onOpenDetail?.let { open -> { open(account) } }),
    )
}

/** A credit card, wired to the screen's ViewModel actions. */
@Composable
private fun ManageCreditCardRow(
    card: AccountBalanceEntity,
    isHidden: Boolean,
    viewModel: ManageAccountsViewModel,
    onToggleVisibility: () -> Unit,
    onUpdateBalance: () -> Unit,
    onViewHistory: () -> Unit,
    onDelete: () -> Unit,
    onEdit: () -> Unit,
    onOpenDetail: ((AccountBalanceEntity) -> Unit)? = null,
    onPickRewardsCard: () -> Unit = {},
    rewards: CardRewards? = null,
    modifier: Modifier = Modifier,
    options: AccountMenuOptions? = null,
) {
    val uiState by viewModel.uiState.collectAsState()
    CreditCardItem(
        dueStatus = uiState.cardDueStatuses[card.bankName to card.accountLast4] ?: CardDueStatus.NothingToPay,
        card = card,
        isHidden = isHidden,
        onToggleVisibility = onToggleVisibility,
        onUpdateBalance = onUpdateBalance,
        onViewHistory = onViewHistory,
        onDeleteAccount = onDelete,
        onEditAccount = onEdit,
        onSetStatementDay = { day ->
            viewModel.setStatementDay(card.bankName, card.accountLast4, day)
        },
        onPickRewardsCard = onPickRewardsCard,
        rewards = rewards,
        options = options,
        modifier = modifier
            .padding(bottom = Spacing.md)
            .openDetailOnClick(onOpenDetail?.let { open -> { open(card) } }),
    )
}

/** Makes an account card open Account Detail; a no-op when [onClick] is null. */
@Composable
private fun Modifier.openDetailOnClick(onClick: (() -> Unit)?): Modifier =
    if (onClick == null) {
        this
    } else {
        this
            .clip(MaterialTheme.shapes.extraLarge)
            .clickable(
                onClickLabel = stringResource(R.string.manage_accounts_open_detail),
                onClick = onClick,
            )
    }

/** A rounded tonal message strip for a success or error from the last action. */
@Composable
internal fun AccountMessageBanner(
    text: String,
    icon: ImageVector,
    tone: NoticeTone,
    modifier: Modifier = Modifier,
) {
    NoticeCard(
        icon = icon,
        title = text,
        tone = tone,
        modifier = modifier,
    )
}

/** A collapsible block's header row: an icon, its title (with a count) and a chevron. */
@Composable
private fun CollapsibleAccountsToggle(
    title: String,
    icon: ImageVector,
    expanded: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = glassFill(MaterialTheme.colorScheme.surfaceContainerLow, blurLive = false),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = Dimensions.Component.minTouchTarget)
                .padding(horizontal = Spacing.md, vertical = Spacing.sm),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(Spacing.smd),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = title,
                    style = PennyWiseText.sectionHeader,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Icon(
                imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = stringResource(
                    if (expanded) R.string.accounts_collapse else R.string.accounts_expand
                ),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Hidden or archived accounts as compact grouped rows: avatar, name, balance in
 * the account's own currency, and Restore. A tap opens Account Detail.
 */
@Composable
private fun RestorableAccountsList(
    accounts: List<AccountBalanceEntity>,
    onRestore: (AccountBalanceEntity) -> Unit,
    onOpen: ((AccountBalanceEntity) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    GroupedList(modifier = modifier) {
        accounts.forEachIndexed { index, account ->
            val currencyCode = CurrencyFormatter.resolveAccountCurrency(account.sourceType, account.currency, account.bankName)
            GroupedRow(
                position = ListItemPosition.from(index, accounts.size),
                onClick = onOpen?.let { open -> { open(account) } },
                containerColor = glassFill(MaterialTheme.colorScheme.surfaceContainerLow, blurLive = false),
            ) {
                AccountAvatar(account = account, size = Dimensions.Icon.avatar)
                Column(modifier = Modifier.weight(1f)) {
                    // The digits sit on the second line with the balance, so a long
                    // name can't cut them off the way "Name ••9…" did.
                    Text(
                        text = account.alias?.takeIf { it.isNotBlank() } ?: account.bankName,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = listOfNotNull(
                            maskedAccountDigits(account.accountLast4),
                            CurrencyFormatter.formatCurrency(account.balance, currencyCode),
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = { onRestore(account) }, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(R.string.account_options_restore))
                }
            }
        }
    }
}

/**
 * What the counted accounts hold and what the counted cards owe (#1393), each summed per
 * currency, never across currencies. Upstream's two tiles on our glass. Only accounts
 * that are listed and counted in net worth: hidden, archived and ignored ones stay out.
 */
@Composable
private fun AccountsSummaryCards(
    accounts: List<AccountBalanceEntity>,
    creditCards: List<AccountBalanceEntity>,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        if (accounts.isNotEmpty()) {
            AccountsSummaryCard(
                icon = Iconax.Wallet3,
                label = stringResource(R.string.manage_accounts_summary_held),
                totals = accounts.sumByCurrency(currencySelector = ::accountCurrency, amountSelector = { it.balance }),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            )
        }
        if (creditCards.isNotEmpty()) {
            AccountsSummaryCard(
                icon = Iconax.Card,
                label = stringResource(R.string.manage_accounts_summary_owed),
                totals = creditCards.sumByCurrency(currencySelector = ::accountCurrency, amountSelector = { it.balance }),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            )
        }
    }
}

/** The currency an account's totals on this screen are kept in. */
private fun accountCurrency(account: AccountBalanceEntity): String =
    CurrencyFormatter.resolveAccountCurrency(
        sourceType = account.sourceType,
        storedCurrency = account.currency,
        bankName = account.bankName
    )

/**
 * Totals across the visible credit cards: the limit they leave unused and what's
 * still to pay on their bills, each per currency. What they owe is "Owed on cards"
 * above. Cards a figure can't count (no limit set, or owing with no current bill)
 * are named under it. Nothing to total, no card.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CardTotalsCard(
    cards: List<AccountBalanceEntity>,
    bills: List<CardBillStatus>,
    modifier: Modifier = Modifier,
) {
    val keys = cards.map { it.bankName to it.accountLast4 }.toSet()
    val cardBills = bills.filter { (it.card.bankName to it.card.accountLast4) in keys }
    val withLimit = cards.count(CardTotals::hasLimit)
    val knownBills = cardBills.count { it.isKnown }
    if (withLimit == 0 && knownBills == 0) return
    val withoutLimit = cards.size - withLimit
    val withoutBill = cardBills.count { !it.isKnown && it.card.balance.signum() > 0 }

    GlassCard(modifier = modifier.fillMaxWidth()) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            if (withLimit > 0) {
                CardTotalFigure(
                    label = stringResource(R.string.manage_accounts_cards_unused_limit),
                    totals = CardTotals.unusedLimit(cards, ::accountCurrency)
                )
            }
            if (knownBills > 0) {
                CardTotalFigure(
                    label = stringResource(R.string.manage_accounts_cards_unpaid_bills),
                    totals = CardTotals.unpaidBills(cardBills, ::accountCurrency)
                )
            }
        }
        val notes = listOfNotNull(
            if (withLimit > 0 && withoutLimit > 0) {
                pluralStringResource(R.plurals.manage_accounts_cards_no_limit, withoutLimit, withoutLimit)
            } else null,
            if (knownBills > 0 && withoutBill > 0) {
                pluralStringResource(R.plurals.manage_accounts_cards_no_bill, withoutBill, withoutBill)
            } else null,
        )
        notes.forEach { note ->
            Text(
                text = note,
                style = PennyWiseText.metadata,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = Spacing.sm)
            )
        }
    }
}

@Composable
private fun CardTotalFigure(label: String, totals: Map<String, Money>) {
    Column(Modifier.semantics(mergeDescendants = true) {}) {
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        AmountByCurrency(totals = totals, style = PennyWiseText.amountRow)
    }
}

@Composable
private fun AccountsSummaryCard(
    icon: ImageVector,
    label: String,
    totals: Map<String, Money>,
    modifier: Modifier = Modifier,
) {
    GlassCard(modifier = modifier) {
        Column(
            modifier = Modifier.semantics(mergeDescendants = true) {},
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(Dimensions.Icon.medium)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            // Balances go either way: an overdrawn "-$100" must not read as $100 held,
            // nor a card paid past its bill as owing.
            AmountByCurrency(totals = totals, style = PennyWiseText.amountLarge, keepSign = true)
        }
    }
}
