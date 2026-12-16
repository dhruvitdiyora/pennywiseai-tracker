package com.pennywiseai.tracker.presentation.transactions

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Deselect
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionGroupEntity
import com.pennywiseai.tracker.data.database.entity.TransactionType
import com.pennywiseai.tracker.domain.model.TransactionTypeFilter
import com.pennywiseai.tracker.presentation.common.ExportTransactionsDialog
import com.pennywiseai.tracker.presentation.common.TimePeriod
import com.pennywiseai.tracker.presentation.common.chipLabel
import com.pennywiseai.tracker.presentation.common.label
import com.pennywiseai.tracker.ui.components.*
import com.pennywiseai.tracker.ui.components.CustomTitleTopAppBar
import com.pennywiseai.tracker.ui.components.HideNavBar
import com.pennywiseai.tracker.ui.components.NoticeCard
import com.pennywiseai.tracker.ui.components.NoticeTone
import com.pennywiseai.tracker.ui.components.PennyWiseDropdownMenu
import com.pennywiseai.tracker.ui.components.SelectionAction
import com.pennywiseai.tracker.ui.components.SelectionActionBar
import com.pennywiseai.tracker.ui.components.cards.GroupedList
import com.pennywiseai.tracker.ui.components.cards.GroupedRow
import com.pennywiseai.tracker.ui.components.cards.IconTile
import com.pennywiseai.tracker.ui.components.cards.ListItemPosition
import com.pennywiseai.tracker.ui.components.cards.RowLabels
import com.pennywiseai.tracker.ui.components.cards.toShape
import com.pennywiseai.tracker.ui.components.pennyWiseFabContainerColor
import com.pennywiseai.tracker.ui.components.pennyWiseFabContentColor
import com.pennywiseai.tracker.ui.components.rememberFabStackVisible
import com.pennywiseai.tracker.ui.components.scrimAtTop
import com.pennywiseai.tracker.ui.components.scrimBelow
import com.pennywiseai.tracker.ui.components.skeleton.TransactionItemSkeleton
import com.pennywiseai.tracker.ui.components.stickyHeaderOverlapFraction
import com.pennywiseai.tracker.ui.components.topEdgeCutFraction
import com.pennywiseai.tracker.ui.effects.edgeFades
import com.pennywiseai.tracker.ui.effects.overScrollVertical
import com.pennywiseai.tracker.ui.effects.rememberOverscrollFlingBehavior
import com.pennywiseai.tracker.ui.icons.categoryLabel
import com.pennywiseai.tracker.ui.icons.iconax.Calendar
import com.pennywiseai.tracker.ui.icons.iconax.Category2
import com.pennywiseai.tracker.ui.icons.iconax.CloseCircle
import com.pennywiseai.tracker.ui.icons.iconax.Edit2
import com.pennywiseai.tracker.ui.icons.iconax.ExportArrow02
import com.pennywiseai.tracker.ui.icons.iconax.Filter
import com.pennywiseai.tracker.ui.icons.iconax.Folder2
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.Profile2User
import com.pennywiseai.tracker.ui.icons.iconax.Information
import com.pennywiseai.tracker.ui.icons.iconax.Receipt1
import com.pennywiseai.tracker.ui.icons.iconax.Search
import com.pennywiseai.tracker.ui.icons.iconax.Tag
import com.pennywiseai.tracker.ui.icons.iconax.User
import com.pennywiseai.tracker.ui.icons.iconax.Wallet3
import com.pennywiseai.tracker.ui.icons.iconax.WalletMoney
import com.pennywiseai.tracker.ui.icons.iconax.Transfer
import com.pennywiseai.tracker.ui.icons.iconax.Trash
import com.pennywiseai.tracker.ui.icons.iconax.History
import com.pennywiseai.tracker.ui.theme.*
import com.pennywiseai.tracker.utils.DateRangeUtils
import com.pennywiseai.tracker.utils.Money
import com.pennywiseai.tracker.presentation.common.shortLabel
import com.pennywiseai.tracker.presentation.common.filterIcon
import com.pennywiseai.tracker.ui.components.displayName
import com.pennywiseai.tracker.ui.components.ActiveFiltersRow
import com.pennywiseai.tracker.ui.components.ActiveFilter
import com.pennywiseai.tracker.presentation.common.rememberToday
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun TransactionsScreen(
    modifier: Modifier = Modifier,
    initialCategory: String? = null,
    initialMerchant: String? = null,
    initialPeriod: String? = null,
    initialCurrency: String? = null,
    // Custom date range carried by an analytics drill-down (period == CUSTOM)
    initialCustomStartEpochDay: Long? = null,
    initialCustomEndEpochDay: Long? = null,
    currencyOnly: Boolean = false,
    unifiedCurrencyPinned: Boolean = false,
    // Only initialProfileId's rows (null for all), leaving the selected profile as it is
    profilePinned: Boolean = false,
    initialProfileId: Long? = null,
    // Keeps initialCategory on even where it has no rows
    categoryPinned: Boolean = false,
    // The profile of the row a "More from"/"More in" link came from (see keepRowProfile)
    rowProfileId: Long? = null,
    // A budget's other lines, left out of initialCategory's list where they're its sub-categories (#1425)
    excludedCategories: List<String> = emptyList(),
    // Account key / tag carried by an analytics group drill-down (#422)
    initialAccount: String? = null,
    initialTag: String? = null,
    initialAlsoTag: String? = null,
    focusSearch: Boolean = false,
    // New parameters for budget navigation
    initialStartDateEpochDay: Long? = null,
    initialEndDateEpochDay: Long? = null,
    initialCategories: String? = null, // Comma-separated category names
    initialTransactionType: String? = null,
    viewModel: TransactionsViewModel = hiltViewModel(),
    onNavigateBack: () -> Unit = {},
    // False for a plain bottom-nav tab tap (no back arrow, like the other tab
    // roots); true when reached as a filtered drill-down so the user can return. (#635)
    showBackButton: Boolean = true,
    // True when the app's bottom nav is overlaid on this screen (tab context), so
    // the list + FAB reserve matching clearance regardless of the back arrow. (#635)
    reserveBottomBarSpace: Boolean = false,
    onTransactionClick: (Long) -> Unit = {},
    onAddTransactionClick: () -> Unit = {},
    onNavigateToSettings: () -> Unit = {},
    /** The "…" menu's Trash: deleted transactions, to restore. */
    onOpenTrash: () -> Unit = {},
    /** The "…" menu's Change history: the website's log of changes, with Undo. */
    onOpenChangeHistory: () -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsState()
    // A split row's category is its parts: it doesn't need one of its own (#1544).
    val splitCounts by viewModel.splitCounts.collectAsStateWithLifecycle()
    val mostUsedCategories by viewModel.mostUsedCategories.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val selectedPeriod by viewModel.selectedPeriod.collectAsState()
    val categoryFilter by viewModel.categoryFilter.collectAsState()
    val categoriesFilter by viewModel.categoriesFilter.collectAsState()
    val categoriesFromBudget by viewModel.categoriesFromBudget.collectAsStateWithLifecycle()
    val transactionTypeFilter by viewModel.transactionTypeFilter.collectAsState()
    val deletedTransaction by viewModel.deletedTransaction.collectAsState()
    val categoriesMap by viewModel.categories.collectAsState()
    val filteredTotals by viewModel.filteredTotals.collectAsState()
    val availableCurrencies by viewModel.availableCurrencies.collectAsState()
    val selectedCurrency by viewModel.selectedCurrency.collectAsState()
    val sortOption by viewModel.sortOption.collectAsState()
    val availableCategories by viewModel.availableCategories.collectAsState()
    val customDateRange by viewModel.customDateRange.collectAsState()
    val budgetCycleStartDay by viewModel.budgetCycleStartDay.collectAsStateWithLifecycle()
    val isUnifiedMode by viewModel.isUnifiedMode.collectAsState()
    val convertedAmounts by viewModel.convertedAmounts.collectAsState()
    val selectedProfileId by viewModel.selectedProfileId.collectAsState()
    val profiles by viewModel.profiles.collectAsState()
    val profileAccountKeys by viewModel.profileAccountKeys.collectAsState()
    val accountAliases by viewModel.accountAliases.collectAsState()
    val accountFilter by viewModel.accountFilter.collectAsState()
    val accountOptions by viewModel.accountOptions.collectAsState()
    val tagFilter by viewModel.tagFilter.collectAsState()
    val alsoTagFilter by viewModel.alsoTagFilter.collectAsState()
    val availableTags by viewModel.availableTags.collectAsState()
    val amountFilter by viewModel.amountFilter.collectAsState()
    val availableOriginalCurrencies by viewModel.availableOriginalCurrencies.collectAsState()

    // Bulk-edit selection (#369)
    val selectedIds by viewModel.selectedIds.collectAsState()
    val selectionTotals by viewModel.selectionTotals.collectAsState()
    val bulkSnack by viewModel.bulkSnack.collectAsState()
    val selectionMode = selectedIds.isNotEmpty()
    var showBulkCategorySheet by remember { mutableStateOf(false) }
    var showBulkGroupSheet by remember { mutableStateOf(false) }
    var showBulkSplitSheet by remember { mutableStateOf(false) }
    var showBatchEditSheet by remember { mutableStateOf(false) }
    val allTagNames by viewModel.allTagNames.collectAsState()
    val groups by viewModel.groups.collectAsState()

    // Self-transfer suggestions (#385): map of txn-id → partner-id.
    val transferPartnerOf by viewModel.suggestedTransferPartnerOf.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var showExportDialog by remember { mutableStateOf(false) }
    // Holds the id of the transaction whose category is being quick-edited via
    // swipe. Stored as Long? (not TransactionEntity?) so it survives rotation
    // without making the entity Parcelable; we look up the live row from the
    // current list when rendering the sheet.
    var pendingCategoryEditId by rememberSaveable { mutableStateOf<Long?>(null) }
    var showSortMenu by remember { mutableStateOf(false) } // Menu doesn't need saving
    var showFiltersSheet by rememberSaveable { mutableStateOf(false) }
    var showCustomRangePicker by rememberSaveable { mutableStateOf(false) }

    // Focus management for search field
    val searchFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val density = LocalDensity.current
    val view = LocalView.current

    val primaryVisibleCurrency = availableCurrencies.firstOrNull() ?: selectedCurrency
    val hasCurrencyFilter = !isUnifiedMode &&
        availableCurrencies.size > 1 &&
        !selectedCurrency.equals(primaryVisibleCurrency, ignoreCase = true)

    // Check if any filter is active (for showing "Clear all" button)
    val hasAnyActiveFilter = searchQuery.isNotEmpty() ||
        selectedPeriod != TimePeriod.THIS_MONTH ||
        categoryFilter != null ||
        categoriesFilter != null ||
        transactionTypeFilter != TransactionTypeFilter.ALL ||
        selectedProfileId != null ||
        accountFilter != null ||
        tagFilter != null ||
        alsoTagFilter != null ||
        amountFilter.isActive ||
        hasCurrencyFilter ||
        customDateRange != null

    val committedFilterDraft = remember(
        selectedPeriod,
        customDateRange,
        categoryFilter,
        categoriesFilter,
        categoriesFromBudget,
        transactionTypeFilter,
        selectedProfileId,
        accountFilter,
        tagFilter,
        amountFilter,
    ) {
        TransactionFilterDraft(
            period = selectedPeriod,
            customDateRange = customDateRange,
            category = categoryFilter,
            navigationCategories = categoriesFilter,
            categoriesFromBudget = categoriesFromBudget,
            transactionType = transactionTypeFilter,
            profileId = selectedProfileId,
            accountKey = accountFilter,
            tag = tagFilter,
            minimumText = amountFilter.range.minimum?.toPlainString().orEmpty(),
            maximumText = amountFilter.range.maximum?.toPlainString().orEmpty(),
            originalCurrencies = amountFilter.originalCurrencies,
        )
    }

    // Everything narrowing or reordering the list except the search text (its own
    // field) and a preset period (its own inline chips): each a removable chip under the
    // header (upstream #1592). A custom range gets one too: its inline chip is the period
    // row's last, often out of view after a drill-down (an Analytics bar's month).
    val customRangeKind = stringResource(R.string.filter_period_custom_range)
    val activeFilters = buildList {
        customRangeFilter(customDateRange, customRangeKind, viewModel::clearCustomDateRange)?.let(::add)
        if (transactionTypeFilter != TransactionTypeFilter.ALL) {
            add(
                ActiveFilter("type", transactionTypeFilter.shortLabel(), transactionTypeFilter.filterIcon()) {
                    viewModel.setTransactionTypeFilter(TransactionTypeFilter.ALL)
                }
            )
        }
        categoryFilterLabel(categoryFilter, categoriesFilter, availableCategories)?.let { label ->
            add(
                ActiveFilter(
                    key = "category",
                    label = label,
                    icon = Iconax.Category2,
                    category = categoryFilter ?: categoriesFilter?.singleOrNull()
                ) {
                    viewModel.clearCategoryFilter()
                    viewModel.clearCategoriesFilter()
                }
            )
        }
        if (selectedProfileId != null) {
            val name = profiles.firstOrNull { it.id == selectedProfileId }?.displayName()
                ?: stringResource(R.string.txn_list_filter_profile)
            add(
                ActiveFilter(
                    key = "profile",
                    label = name,
                    icon = Iconax.User,
                    kind = stringResource(R.string.txn_list_filter_profile),
                    onRemove = viewModel::clearProfileFilter
                )
            )
        }
        if (accountFilter != null) {
            val label = accountOptions.firstOrNull { it.key == accountFilter }?.label
                ?: stringResource(R.string.txn_list_filter_account)
            add(
                ActiveFilter(
                    key = "account",
                    label = label,
                    icon = Iconax.Wallet3,
                    kind = stringResource(R.string.txn_list_filter_account)
                ) { viewModel.setAccountFilter(null) }
            )
        }
        val tagKind = stringResource(R.string.txn_list_filter_tag)
        tagFilter?.let { tag ->
            add(ActiveFilter("tag", tag, Iconax.Tag, kind = tagKind) { viewModel.removeTagFilter() })
        }
        alsoTagFilter?.let { tag ->
            add(ActiveFilter("alsoTag", tag, Iconax.Tag, kind = tagKind) { viewModel.removeAlsoTagFilter() })
        }
        if (amountFilter.isActive) {
            val label = stringResource(R.string.transactions_filter_amount_section)
            add(ActiveFilter("amount", label, Iconax.WalletMoney, onRemove = viewModel::clearAmountFilter))
        }
        if (hasCurrencyFilter) {
            add(
                ActiveFilter("currency", selectedCurrency, Iconax.WalletMoney) {
                    viewModel.selectCurrency(primaryVisibleCurrency)
                }
            )
        }
        if (sortOption != SortOption.DATE_NEWEST) {
            add(
                ActiveFilter(SORT_FILTER_KEY, stringResource(sortOption.labelRes), Iconax.Filter) {
                    viewModel.setSortOption(SortOption.DATE_NEWEST)
                }
            )
        }
    }

    // Remember scroll position across navigation
    val listState = rememberSaveable(saver = LazyListState.Saver) {
        LazyListState()
    }
    // A new search starts at its first result, not under the old scroll position (#1685).
    var scrolledFor by rememberSaveable { mutableStateOf(searchQuery) }
    LaunchedEffect(searchQuery) {
        if (searchQuery != scrolledFor) {
            scrolledFor = searchQuery
            listState.scrollToItem(0)
        }
    }
    val collapseThresholdPx = with(density) { 48.dp.roundToPx() }
    val collapseTransactionHeader by remember(collapseThresholdPx) {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 ||
                listState.firstVisibleItemScrollOffset > collapseThresholdPx
        }
    }

    // Cache expensive operations
    val customRangeLabel = remember(customDateRange) {
        DateRangeUtils.formatDateRange(customDateRange)
    }
    // True when the period differs from the default; it is the one dimension of
    // the draft that has inline chips rather than living only in the sheet.
    val periodFilterActive = selectedPeriod != TimePeriod.THIS_MONTH || customDateRange != null

    // Apply initial filters only once when screen is first created
    LaunchedEffect(Unit) {
        // Before the filters: each one re-filters the list, and the pin isn't a flow that would.
        if (categoryPinned) initialCategory?.let(viewModel::pinCategory)
        viewModel.applyInitialFilters(
            initialCategory,
            initialMerchant,
            initialPeriod,
            initialCurrency,
            initialCustomStartEpochDay,
            initialCustomEndEpochDay,
            initialAccount,
            initialTag,
            initialTransactionType,
            initialAlsoTag
        )
        if (currencyOnly || unifiedCurrencyPinned) {
            initialCurrency?.let { viewModel.pinCurrency(it, unified = unifiedCurrencyPinned) }
        }
        if (profilePinned) viewModel.pinProfile(initialProfileId)
        rowProfileId?.let(viewModel::keepRowProfile)
        initialCategory?.let { viewModel.leaveOutOf(it, excludedCategories) }
    }

    // Track if we've already processed these specific nav params
    var processedNavParams by rememberSaveable { mutableStateOf(false) }

    // Apply navigation filters only ONCE when actually navigating (not when returning from detail)
    LaunchedEffect(initialCategory, initialMerchant, initialPeriod, initialCurrency, initialCustomStartEpochDay, initialCustomEndEpochDay, initialAccount, initialTag, initialAlsoTag, initialTransactionType) {
        if (!processedNavParams && (initialCategory != null || initialMerchant != null || initialPeriod != null || initialCurrency != null || initialAccount != null || initialTag != null)) {
            viewModel.applyNavigationFilters(
                initialCategory,
                initialMerchant,
                initialPeriod,
                initialCurrency,
                initialCustomStartEpochDay,
                initialCustomEndEpochDay,
                initialAccount,
                initialTag,
                initialTransactionType,
                initialAlsoTag
            )
            // Setting the category above dropped it.
            initialCategory?.let { viewModel.leaveOutOf(it, excludedCategories) }
            processedNavParams = true
        }
    }

    // Apply budget filters when navigating from budget screen
    LaunchedEffect(initialStartDateEpochDay, initialEndDateEpochDay, initialCategories, initialTransactionType) {
        if (initialStartDateEpochDay != null && initialEndDateEpochDay != null) {
            viewModel.applyBudgetFilters(
                startDateEpochDay = initialStartDateEpochDay,
                endDateEpochDay = initialEndDateEpochDay,
                currency = initialCurrency,
                categories = initialCategories,
                transactionType = initialTransactionType
            )
        }
    }

    // Handle delete undo snackbar
    val deletedMessage = stringResource(R.string.txn_moved_to_trash)
    val undoLabel = stringResource(R.string.txn_list_undo)
    LaunchedEffect(deletedTransaction) {
        deletedTransaction?.let { transaction ->
            // Clear the state immediately to prevent re-triggering
            viewModel.clearDeletedTransaction()

            scope.launch {
                val result = snackbarHostState.showSnackbar(
                    message = deletedMessage,
                    actionLabel = undoLabel,
                    duration = SnackbarDuration.Short
                )
                if (result == SnackbarResult.ActionPerformed) {
                    // Pass the transaction directly since state is already cleared
                    viewModel.undoDeleteTransaction(transaction)
                }
            }
        }
    }

    // Focus search field if requested
    // Once per visit: a rotation or theme change restarts this effect, and must not reopen the keyboard (#1685).
    var searchFocusRequested by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(focusSearch) {
        if (focusSearch && !searchFocusRequested) {
            searchFocusRequested = true
            searchFocusRequester.requestFocus()
            keyboardController?.show()
        }
    }

    // Clear snackbar when navigating away
    DisposableEffect(Unit) {
        onDispose {
            snackbarHostState.currentSnackbarData?.dismiss()
        }
    }

    // One pinned behaviour for both slots of CustomTitleTopAppBar: it then
    // renders only the compact, centre-aligned bar (round back button, title
    // in the middle) instead of a large collapsing header.
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    // Large left title that collapses on scroll, like every other screen
    // (Cashiro-style); bulk-select keeps the compact contextual bar.
    val scrollBehaviorLarge = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val hazeState = remember { HazeState() }

    // When the app bottom nav is overlaid on this screen (#635), it sits over an
    // 80.dp strip the Scaffold inset here doesn't know about, so the list + FAB
    // stack need matching bottom clearance (whether or not a back arrow shows).
    // While selecting, the nav bar steps aside for the selection bar, which the Scaffold knows.
    val bottomBarClearance = if (reserveBottomBarSpace && !selectionMode) Dimensions.Component.bottomBarHeight else 0.dp
    if (selectionMode) HideNavBar()

    // As a tab under the floating nav bar, Add docks beside the bar and Export
    // moves to the top bar instead of a FAB stack.
    val navDock = if (reserveBottomBarSpace) LocalNavDock.current else null
    if (navDock != null) {
        DockNavAction(
            NavDockAction(
                icon = Icons.Rounded.Add,
                contentDescription = stringResource(R.string.txn_list_add_transaction),
                onClick = onAddTransactionClick
            )
        )
    }

    // The floating Export + Add stack hides while scrolling down (see
    // rememberFabStackVisible). The list reserves room for it at its end.
    val showFabStack by rememberFabStackVisible(listState)
    val fabStackClearance = if (selectionMode) 0.dp else Dimensions.Component.fabStackScrollClearance

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(
                (if (selectionMode) scrollBehavior else scrollBehaviorLarge).nestedScrollConnection
            ),
        // The bottom bar is drawn over this screen; keep messages and their Undo above it.
        snackbarHost = { SnackbarHost(snackbarHostState, Modifier.padding(bottom = bottomBarClearance)) },
        topBar = {
            if (selectionMode) {
                // Contextual top bar for bulk-edit (#369), Cashiro-style: back on the
                // left, select all (or none) on the right. What to do with the picked rows
                // is in the bar at the bottom.
                CustomTitleTopAppBar(
                    scrollBehaviorSmall = scrollBehavior,
                    scrollBehaviorLarge = scrollBehavior,
                    title = stringResource(R.string.txn_list_selected_count, selectedIds.size),
                    hasBackButton = true,
                    navigationContent = {
                        TonalNavigationButton(
                            onClick = { viewModel.clearSelection() },
                            contentDescription = stringResource(R.string.txn_list_exit_selection),
                        )
                    },
                    actionContent = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                            modifier = Modifier.padding(end = Dimensions.Padding.content)
                        ) {
                            val allPicked = uiState.transactions.all { it.id in selectedIds }
                            IconButton(
                                onClick = { if (allPicked) viewModel.clearSelection() else viewModel.selectAllVisible() },
                                colors = IconButtonDefaults.iconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                    contentColor = MaterialTheme.colorScheme.onBackground,
                                ),
                            ) {
                                Icon(
                                    if (allPicked) Icons.Rounded.Deselect else Icons.Rounded.SelectAll,
                                    contentDescription = stringResource(
                                        if (allPicked) R.string.txn_list_unselect_all else R.string.txn_list_select_all
                                    ),
                                    modifier = Modifier.size(Dimensions.Icon.inline)
                                )
                            }
                        }
                    },
                    hazeState = hazeState
                )
            } else {
                CustomTitleTopAppBar(
                    scrollBehaviorSmall = scrollBehavior,
                    scrollBehaviorLarge = scrollBehaviorLarge,
                    title = stringResource(R.string.txn_list_title),
                    hasBackButton = showBackButton,
                    // The search field sits fixed under the bar; the list below it
                    // carries its own scrim instead (#301).
                    contentScrim = false,
                    navigationContent = {
                        TonalNavigationButton(
                            onClick = onNavigateBack,
                            contentDescription = stringResource(R.string.txn_list_back),
                        )
                    },
                    actionContent = {
                        if (navDock != null && uiState.transactions.isNotEmpty()) {
                            IconButton(onClick = { showExportDialog = true }, shapes = IconButtonDefaults.shapes()) {
                                Icon(
                                    imageVector = Iconax.ExportArrow02,
                                    contentDescription = stringResource(R.string.txn_list_export_csv)
                                )
                            }
                        }
                    },
                    hazeState = hazeState
                )
            }
        },
        bottomBar = {
            SelectionActionBar(
                visible = selectionMode,
                hazeState = hazeState,
                actions = listOf(
                    SelectionAction(Iconax.Category2, stringResource(R.string.txn_detail_label_category)) { showBulkCategorySheet = true },
                    SelectionAction(Iconax.Folder2, stringResource(R.string.group_detail_title_fallback)) { showBulkGroupSheet = true },
                    SelectionAction(Iconax.Profile2User, stringResource(R.string.add_split_title)) { showBulkSplitSheet = true },
                    SelectionAction(Iconax.Trash, stringResource(R.string.txn_detail_action_delete), destructive = true) { viewModel.bulkDelete() },
                ),
            ) { close ->
                // Multi-field batch edit: category, date, time, note, tags.
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.batch_edit_menu)) },
                    leadingIcon = { Icon(Iconax.Edit2, contentDescription = null) },
                    onClick = { close(); showBatchEditSheet = true },
                )
                // Link exactly two selected rows as a transfer (#614).
                val twoPicked = selectedIds.size == 2
                DropdownMenuItem(
                    enabled = twoPicked,
                    text = {
                        Column {
                            Text(stringResource(R.string.txn_list_mark_as_transfer))
                            if (!twoPicked) {
                                Text(stringResource(R.string.txn_list_transfer_pick_two), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    },
                    leadingIcon = { Icon(Iconax.Transfer, contentDescription = null) },
                    onClick = { close(); viewModel.bulkMarkAsTransfer() },
                )
            }
        },
        floatingActionButton = {
            if (!selectionMode) {
                AnimatedVisibility(
                    visible = showFabStack,
                    enter = fadeIn() + scaleIn(),
                    exit = fadeOut() + scaleOut(),
                ) {
                    Column(
                        modifier = Modifier.padding(bottom = bottomBarClearance),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                    ) {
                        // Export FAB (only show if transactions exist): a small tonal
                        // button stacked above the primary add action.
                        if (uiState.transactions.isNotEmpty()) {
                            SmallFloatingActionButton(
                                onClick = { showExportDialog = true },
                                // A secondary action: neutral, so the primary Add stays the one accent.
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurface
                            ) {
                                Icon(
                                    imageVector = Iconax.ExportArrow02,
                                    contentDescription = stringResource(R.string.txn_list_export_csv),
                                    modifier = Modifier.size(Dimensions.Icon.medium)
                                )
                            }
                        }

                        // Add Transaction FAB
                        FloatingActionButton(
                            onClick = onAddTransactionClick,
                            containerColor = pennyWiseFabContainerColor,
                            contentColor = pennyWiseFabContentColor
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = stringResource(R.string.txn_list_add_transaction)
                            )
                        }
                    }
                }
            }
        }
    ) { paddingValues ->
        val today = rememberToday()
        val daySections = remember(uiState.transactions, sortOption) { daySections(uiState.transactions, sortOption) }
        val dayDisplayCurrency = if (isUnifiedMode) selectedCurrency else null
        val daySplitShares = uiState.splitShares
        val subtotalsByDay = remember(daySections, daySplitShares, convertedAmounts, dayDisplayCurrency) {
            daySections.mapNotNull { section ->
                // A lone row already says its amount; the subtotals only help on busier days.
                val day = section.date ?: return@mapNotNull null
                if (section.rows.size < 2) return@mapNotNull null
                day to daySubtotals(section.rows, daySplitShares, convertedAmounts, dayDisplayCurrency)
            }.toMap()
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(hazeState)
                .padding(top = paddingValues.calculateTopPadding())
        ) {
            // Folded away while selecting, so there are more rows to pick from; the filters stay.
            AnimatedVisibility(
                visible = !selectionMode,
                enter = fadeIn() + expandVertically(expandFrom = Alignment.Top),
                exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Top),
            ) {
                UnifiedTransactionFilterHeader(
                    searchQuery = searchQuery,
                    selectedPeriod = selectedPeriod,
                    customDateRangeSelected = customDateRange != null,
                    customRangeLabel = customRangeLabel,
                    budgetCycleStartDay = budgetCycleStartDay,
                    // The period has its own inline chips, so "More Filters" counts
                    // everything else the unified sheet can narrow by, the drill-down's
                    // second tag included.
                    moreFilterCount = committedFilterDraft.activeFilterCount -
                        (if (periodFilterActive) 1 else 0) +
                        (if (alsoTagFilter != null) 1 else 0),
                    hasAnyActiveFilter = hasAnyActiveFilter,
                    showSortMenu = showSortMenu,
                    collapsed = collapseTransactionHeader,
                    sortOption = sortOption,
                    onSearchQueryChange = viewModel::updateSearchQuery,
                    onSortClick = { showSortMenu = true },
                    onSortDismiss = { showSortMenu = false },
                    onOpenTrash = {
                        showSortMenu = false
                        onOpenTrash()
                    },
                    onOpenChangeHistory = {
                        showSortMenu = false
                        onOpenChangeHistory()
                    },
                    onSortSelected = { option ->
                        viewModel.setSortOption(option)
                        showSortMenu = false
                    },
                    onPeriodSelected = { period ->
                        if (period == TimePeriod.CUSTOM) {
                            // Keep the current period until the user confirms dates.
                            showCustomRangePicker = true
                        } else {
                            viewModel.selectPeriod(period)
                            // Drop a leftover custom range so it no longer counts as an
                            // active filter once a preset period is chosen again.
                            if (customDateRange != null) viewModel.clearCustomDateRange()
                        }
                    },
                    onFiltersClick = { showFiltersSheet = true },
                    onResetFilters = viewModel::resetFilters,
                    focusRequester = searchFocusRequester,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = Spacing.sm)
                )
            }

            // What's in force, under the header and so always in view: each removable
            // on its own, or all at once.
            AnimatedVisibility(
                visible = activeFilters.isNotEmpty() && !selectionMode,
                enter = fadeIn() + expandVertically(expandFrom = Alignment.Top),
                exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Top),
            ) {
                ActiveFiltersRow(
                    filters = activeFilters,
                    onClearAll = viewModel::resetFilters,
                    modifier = Modifier.padding(top = Spacing.sm)
                )
            }

            // Transaction List
            when {
                uiState.isLoading -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = Dimensions.Padding.content,
                            end = Dimensions.Padding.content,
                            top = Spacing.md,
                            bottom = paddingValues.calculateBottomPadding() + bottomBarClearance
                        ),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        item {
                            TransactionTotalsCard(
                                income = filteredTotals.income,
                                expenses = filteredTotals.expenses,
                                netBalance = filteredTotals.netBalance,
                                currency = selectedCurrency,
                                availableCurrencies = availableCurrencies,
                                onCurrencySelected = { viewModel.selectCurrency(it) },
                                isUnifiedMode = isUnifiedMode,
                                isLoading = true,
                                modifier = Modifier.padding(bottom = Spacing.sm)
                            )
                        }
                        items(TRANSACTIONS_SKELETON_ROWS) { row ->
                            TransactionItemSkeleton(
                                position = ListItemPosition.from(row, TRANSACTIONS_SKELETON_ROWS)
                            )
                        }
                    }
                }
                uiState.transactions.isEmpty() -> {
                    EmptyTransactionsState(
                        searchQuery = searchQuery,
                        selectedPeriod = selectedPeriod,
                        onAddClick = onAddTransactionClick,
                        // Something besides the period hides the rows: offer to undo it here.
                        onClearFilters = if (searchQuery.isNotEmpty() || activeFilters.any { it.key != SORT_FILTER_KEY }) {
                            viewModel::resetFilters
                        } else {
                            null
                        }
                    )
                }
                else -> {
                    TransactionListColumn(
                        listState = listState,
                        bottomPadding = paddingValues.calculateBottomPadding() + bottomBarClearance +
                            fabStackClearance
                    ) {
                        stickyHeader {
                            Surface(
                                // Match the Scaffold's `background` so AMOLED-style
                                // themes (true-black bg + tinted surface) don't paint
                                // a visible slab behind the sticky totals card.
                                color = MaterialTheme.colorScheme.background,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                // In selection mode the sticky card shows the totals of
                                // just the selected rows (#634); otherwise the filtered-list
                                // totals. The fourth tile is picked by [extraTotalFor].
                                val cardTotals = if (selectionMode) selectionTotals else filteredTotals
                                TransactionTotalsCard(
                                    income = cardTotals.income,
                                    expenses = cardTotals.expenses,
                                    netBalance = cardTotals.netBalance,
                                    extra = extraTotalFor(cardTotals, transactionTypeFilter, selectionMode),
                                    currency = selectedCurrency,
                                    availableCurrencies = availableCurrencies,
                                    onCurrencySelected = { viewModel.selectCurrency(it) },
                                    isUnifiedMode = isUnifiedMode,
                                    isLoading = uiState.isLoading,
                                    modifier = Modifier.padding(bottom = Spacing.sm)
                                )
                            }
                        }

                        // Show info banner when viewing budget transactions
                        if (categoriesFromBudget) {
                            item {
                                NoticeCard(
                                    icon = Iconax.Information,
                                    title = stringResource(R.string.txn_list_budget_split_notice),
                                    tone = NoticeTone.Neutral,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = Spacing.sm)
                                )
                            }
                        }

                        // One section per day while sorted by date (upstream #1489), else
                        // one section with no heading.
                        daySections.forEach { section ->
                            val transactions = section.rows
                            val day = section.date
                            run {
                                if (day != null) {
                                    val subtotals = subtotalsByDay[day]
                                    transactionDateHeader(
                                        key = "day_$day",
                                        title = { dayTitle(day, today) },
                                        net = subtotals?.net,
                                        listState = listState,
                                        selection = if (selectionMode) pickedState(transactions, selectedIds) else null,
                                        onToggle = { viewModel.toggleSelection(transactions.map { it.id }) },
                                    )
                                    // A plain item, not part of the sticky header, so a tall
                                    // breakdown scrolls away instead of covering the day's rows.
                                    val inOut = subtotals?.inOut.orEmpty()
                                    if (inOut.isNotEmpty()) {
                                        item(key = "dayInOut_$day", contentType = "dayInOut") {
                                            ActivityDayInOut(inOut = inOut)
                                        }
                                    }
                                }
                                // Under a day heading the row's chip shows the time instead of
                                // repeating the date; sorted by amount or merchant it keeps the date.
                                val showRowDate = day == null

                                // Transactions in this group
                                itemsIndexed(
                                    items = transactions,
                                    key = { _, transaction -> transaction.id }
                                ) { index, transaction ->
                                    val isSelected = transaction.id in selectedIds
                                    // Selected highlight via the Card's container colour — the prior
                                    // Modifier.background on a wrapping Box was painted *under* the
                                    // Card and was completely covered by the Card's own surface, so
                                    // selection had no visible effect.
                                    // Cashiro's selected row: a neutral raised-grey fill (never a
                                    // tonal primary, which can sink the light row text).
                                    val rowContainerColor = if (isSelected)
                                        MaterialTheme.colorScheme.surfaceContainerHighest
                                    else null

                                    // Long-press now lives on TransactionItem's own
                                    // gesture surface (Material combinedClickable),
                                    // which cooperates with the parent SwipeToDismissBox
                                    // — fixes bulk-edit not firing in nested gesture
                                    // contexts.
                                    val longPressToggle = {
                                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                        viewModel.toggleSelection(transaction.id)
                                    }
                                    if (selectionMode) {
                                        com.pennywiseai.tracker.ui.components.cards.TransactionItem(
                                            transaction = transaction,
                                            listItemPosition = ListItemPosition.from(index, transactions.size),
                                            convertedAmount = convertedAmounts[transaction.id],
                                            splitShare = uiState.splitShares?.shareOf(transaction),
                                            splitCount = splitCounts[transaction.id] ?: 0,
                                            displayCurrency = if (isUnifiedMode) selectedCurrency else null,
                                            profileAccountKeys = profileAccountKeys,
                                            accountAliases = accountAliases,
                                            viewedAccountKey = accountFilter,
                                            onClick = { viewModel.toggleSelection(transaction.id) },
                                            onLongClick = longPressToggle,
                                            showDate = showRowDate,
                                            containerColor = rowContainerColor,
                                            isSelectionMode = true,
                                            isSelected = isSelected
                                        )
                                    } else {
                                        Column {
                                            SwipeToEditCategory(
                                                transaction = transaction,
                                                onRequestEdit = { pendingCategoryEditId = it.id },
                                                position = ListItemPosition.from(index, transactions.size)
                                            ) {
                                                com.pennywiseai.tracker.ui.components.cards.TransactionItem(
                                                    transaction = transaction,
                                                    listItemPosition = ListItemPosition.from(index, transactions.size),
                                                    convertedAmount = convertedAmounts[transaction.id],
                                                    splitShare = uiState.splitShares?.shareOf(transaction),
                                                    splitCount = splitCounts[transaction.id] ?: 0,
                                                    displayCurrency = if (isUnifiedMode) selectedCurrency else null,
                                                    profileAccountKeys = profileAccountKeys,
                                                    accountAliases = accountAliases,
                                                    viewedAccountKey = accountFilter,
                                                    onClick = { onTransactionClick(transaction.id) },
                                                    onLongClick = longPressToggle,
                                                    showDate = showRowDate
                                                )
                                            }
                                            // Self-transfer suggestion (#385): show the affordance on
                                            // the EXPENSE row only so each pair surfaces once.
                                            val partnerId = transferPartnerOf[transaction.id]
                                            if (partnerId != null &&
                                                transaction.transactionType == TransactionType.EXPENSE
                                            ) {
                                                AssistChip(
                                                    onClick = { viewModel.markPairAsTransfer(transaction.id, partnerId) },
                                                    // A tonal pill under the glass row, not an outlined chip.
                                                    colors = AssistChipDefaults.assistChipColors(
                                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                        labelColor = MaterialTheme.colorScheme.onSurface,
                                                        leadingIconContentColor = MaterialTheme.colorScheme.primary,
                                                    ),
                                                    border = null,
                                                    shape = MaterialTheme.shapes.large,
                                                    label = { Text(stringResource(R.string.txn_list_mark_as_transfer)) },
                                                    leadingIcon = {
                                                        Icon(
                                                            imageVector = Iconax.Transfer,
                                                            contentDescription = null,
                                                            modifier = Modifier.size(Dimensions.Icon.small)
                                                        )
                                                    },
                                                    modifier = Modifier.padding(start = Spacing.sm, top = Spacing.xs)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Export Dialog
    if (showExportDialog) {
        ExportTransactionsDialog(
            transactions = uiState.transactions,
            onDismiss = { showExportDialog = false }
        )
    }

    // Custom range picked from the inline "Custom Range" chip. Confirming sets
    // both the dates and the CUSTOM period in one ViewModel call.
    if (showCustomRangePicker) {
        CustomDateRangePickerDialog(
            onDismiss = { showCustomRangePicker = false },
            onConfirm = { start, end ->
                viewModel.setCustomDateRange(start, end)
                showCustomRangePicker = false
            },
            initialStartDate = customDateRange?.first,
            initialEndDate = customDateRange?.second,
        )
    }

    if (showFiltersSheet) {
        // The slider's ceiling: the largest single amount shown, in the figure
        // the amount filter compares (converted in unified mode, else rows in
        // the selected currency only). A bound, never a total across currencies.
        val amountSliderMax = remember(uiState.transactions, convertedAmounts, isUnifiedMode, selectedCurrency) {
            uiState.transactions.mapNotNull { txn ->
                when {
                    isUnifiedMode -> convertedAmounts[txn.id]
                        ?: txn.amount.takeIf { txn.currency.equals(selectedCurrency, ignoreCase = true) }
                    txn.currency.equals(selectedCurrency, ignoreCase = true) -> txn.amount
                    else -> null
                }?.abs()
            }.maxOrNull()
        }
        TransactionFiltersSheet(
            amountSliderMax = amountSliderMax,
            budgetCycleStartDay = budgetCycleStartDay,
            initialDraft = committedFilterDraft,
            availableCategories = availableCategories,
            profiles = profiles,
            accountOptions = accountOptions,
            availableTags = availableTags,
            availableOriginalCurrencies = availableOriginalCurrencies,
            unifiedMode = isUnifiedMode,
            displayCurrency = selectedCurrency,
            onApply = { draft ->
                val result = viewModel.applyFilterDraft(draft)
                if (result.isValid) {
                    showFiltersSheet = false
                }
                result
            },
            onDismiss = { showFiltersSheet = false },
        )
    }

    pendingCategoryEditId?.let { id ->
        val transaction = uiState.transactions.firstOrNull { it.id == id }
        if (transaction == null) {
            // Row vanished (e.g. deleted via another path while sheet was open).
            // Drop the pending edit so we don't keep an orphan sheet alive.
            LaunchedEffect(id) { pendingCategoryEditId = null }
        } else {
            QuickCategoryPickerSheet(
                transaction = transaction,
                categories = categoriesMap.values.toList(),
                onCategorySelected = { name ->
                    viewModel.updateCategory(transaction, name)
                    pendingCategoryEditId = null
                },
                onDismiss = { pendingCategoryEditId = null },
                mostUsed = mostUsedCategories
            )
        }
    }

    // Bulk category picker (#369). If every selected row already shares a
    // category, mark it; otherwise pass a "(multiple)" sentinel so nothing is
    // pre-checked.
    if (showBulkCategorySheet && selectedIds.isNotEmpty()) {
        val selectedTxns = uiState.transactions.filter { it.id in selectedIds }
        val commonCategory = selectedTxns.map { it.category }.distinct().singleOrNull()
        QuickCategoryPickerSheet(
            currentCategory = commonCategory ?: "(multiple)",
            categories = categoriesMap.values.toList(),
            onCategorySelected = { name ->
                viewModel.bulkUpdateCategory(name)
                showBulkCategorySheet = false
            },
            onDismiss = { showBulkCategorySheet = false },
            mostUsed = mostUsedCategories
        )
    }

    // Multi-field batch edit. The draft lives in the sheet; only Apply writes,
    // and the ViewModel runs it as one transaction with Undo.
    if (showBatchEditSheet && selectedIds.isNotEmpty()) {
        BatchEditTransactionsSheet(
            selectedCount = selectedIds.size,
            categories = categoriesMap.values.toList(),
            allTags = allTagNames,
            onApply = { request ->
                viewModel.batchEdit(request)
                showBatchEditSheet = false
            },
            onDismiss = { showBatchEditSheet = false },
        )
    }

    // Bulk add-to-group picker (#506): add every selected row to an existing
    // group or a brand-new one in a single action.
    if (showBulkGroupSheet && selectedIds.isNotEmpty()) {
        BulkGroupPickerSheet(
            selectedCount = selectedIds.size,
            groups = groups,
            onGroupSelected = { group ->
                viewModel.bulkAddToGroup(group.id, group.name)
                showBulkGroupSheet = false
            },
            onCreateGroup = { name ->
                viewModel.bulkCreateGroupAndAdd(name)
                showBulkGroupSheet = false
            },
            onDismiss = { showBulkGroupSheet = false }
        )
    }

    if (showBulkSplitSheet && selectedIds.isNotEmpty()) {
        com.pennywiseai.tracker.presentation.split.BulkSplitSheet(
            ids = selectedIds,
            onDismiss = { showBulkSplitSheet = false },
            onDone = { done, skipped, undo ->
                showBulkSplitSheet = false
                viewModel.bulkSplitDone(done, skipped, undo)
            },
        )
    }

    // Bulk action snackbar with Undo (#369).
    val bulkSnackText = bulkSnack?.message?.asString()
    LaunchedEffect(bulkSnack) {
        bulkSnack?.let { snack ->
            val result = snackbarHostState.showSnackbar(
                message = bulkSnackText.orEmpty(),
                actionLabel = snack.undo?.let { undoLabel },
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) snack.undo?.invoke()
            viewModel.consumeBulkSnack()
        }
    }

    // Hardware back exits selection mode instead of leaving the screen.
    BackHandler(enabled = selectionMode) {
        viewModel.clearSelection()
    }
}

/**
 * Bulk "Add to group" picker (#506). Lists existing groups (tap to add all
 * selected transactions) and a "Create new group" affordance. Unlike the
 * single-transaction [GroupBottomSheet], there is no "current group" — the
 * selection can span rows in different groups, so adding simply moves them all
 * to the chosen group.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BulkGroupPickerSheet(
    selectedCount: Int,
    groups: List<TransactionGroupEntity>,
    onGroupSelected: (TransactionGroupEntity) -> Unit,
    onCreateGroup: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var showCreateField by remember { mutableStateOf(false) }
    var newGroupName by remember { mutableStateOf("") }

    TxnGlassSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .padding(horizontal = Dimensions.Padding.content)
                .padding(bottom = Dimensions.Padding.content)
        ) {
            Text(
                text = stringResource(R.string.txn_list_bulk_group_title, selectedCount),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(bottom = Spacing.md)
            )

            if (groups.isNotEmpty()) {
                // Cap the list height and let it scroll so a long group list
                // doesn't push "Create new group" off the bottom of the sheet.
                GroupedList(
                    modifier = Modifier
                        .heightIn(max = BulkGroupListMaxHeight)
                        .verticalScroll(rememberScrollState())
                ) {
                    groups.forEachIndexed { index, group ->
                        GroupedRow(
                            position = ListItemPosition.from(index, groups.size),
                            onClick = { onGroupSelected(group) }
                        ) {
                            IconTile(
                                icon = Iconax.Folder2,
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                size = Dimensions.Icon.list,
                                glyphSize = Dimensions.Icon.inline
                            )
                            RowLabels(title = group.name)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(Spacing.sm))
            }

            if (showCreateField) {
                OutlinedTextField(
                    value = newGroupName,
                    onValueChange = { newGroupName = it },
                    label = { Text(stringResource(R.string.txn_list_group_name)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (newGroupName.isNotBlank()) {
                                onCreateGroup(newGroupName.trim())
                            }
                        }
                    ),
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                if (newGroupName.isNotBlank()) {
                                    onCreateGroup(newGroupName.trim())
                                }
                            },
                            enabled = newGroupName.isNotBlank(),
                            shapes = IconButtonDefaults.shapes()
                        ) {
                            Icon(Icons.Rounded.Check, contentDescription = stringResource(R.string.txn_list_group_create))
                        }
                    }
                )
            } else {
                TextButton(
                    onClick = { showCreateField = true },
                    modifier = Modifier.fillMaxWidth(),
                    shapes = ButtonDefaults.shapes()
                ) {
                    Icon(
                        Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(Dimensions.Icon.small)
                    )
                    Spacer(modifier = Modifier.width(Spacing.xs))
                    Text(stringResource(R.string.txn_list_group_create_new))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeToEditCategory(
    transaction: TransactionEntity,
    onRequestEdit: (TransactionEntity) -> Unit,
    position: ListItemPosition = ListItemPosition.Single,
    content: @Composable () -> Unit
) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    // Not rememberSaveable: a restored row must start at rest, or onDismiss re-fires.
    val threshold = SwipeToDismissBoxDefaults.positionalThreshold
    val dismissState = remember { SwipeToDismissBoxState(SwipeToDismissBoxValue.Settled, threshold) }
    // M3 re-runs onDismiss whenever the lambda changes while dismissed, so keep it stable.
    val currentTransaction by rememberUpdatedState(transaction)
    val currentOnRequestEdit by rememberUpdatedState(onRequestEdit)
    val onDismiss = remember {
        { _: SwipeToDismissBoxValue ->
            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
            currentOnRequestEdit(currentTransaction)
            scope.launch { dismissState.reset() }
            Unit
        }
    }
    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        enableDismissFromEndToStart = true,
        // The swipe is purely a gesture trigger: fire the edit, then animate back to rest.
        onDismiss = onDismiss,
        backgroundContent = {
            val color by animateColorAsState(
                when (dismissState.targetValue) {
                    SwipeToDismissBoxValue.EndToStart ->
                        MaterialTheme.colorScheme.primaryContainer
                    else -> Color.Transparent
                },
                label = "swipe_edit_background"
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    // The row's own corners, so no square edge shows while swiping.
                    .clip(position.toShape())
                    .background(color)
                    .padding(horizontal = Dimensions.Padding.content),
                contentAlignment = Alignment.CenterEnd
            ) {
                // Only while swiping: the glass row above is slightly
                // translucent, so a resting hint would ghost through it.
                if (dismissState.dismissDirection == SwipeToDismissBoxValue.EndToStart) Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Iconax.Category2,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Spacer(Modifier.width(Spacing.sm))
                    Text(
                        text = stringResource(R.string.txn_list_change_category),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        },
        content = { content() }
    )
}

/**
 * The Transactions list: rows cut by the fixed search field above dissolve into the
 * page rather than being sliced at its edge (#301). Shared with the visual test so the
 * proof renders the same list.
 */
@Composable
internal fun TransactionListColumn(
    listState: LazyListState,
    bottomPadding: Dp,
    modifier: Modifier = Modifier,
    content: LazyListScope.() -> Unit
) {
    val pageBackground = MaterialTheme.colorScheme.background
    val scrimEasePx = with(LocalDensity.current) { Spacing.md.toPx() }
    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .scrimAtTop(pageBackground) { listState.topEdgeCutFraction(scrimEasePx) }
            .overScrollVertical(),
        contentPadding = PaddingValues(
            start = Dimensions.Padding.content,
            end = Dimensions.Padding.content,
            top = Spacing.md,
            bottom = bottomPadding
        ),
        verticalArrangement = Arrangement.spacedBy(Spacing.Layout.groupedListGap),
        flingBehavior = rememberOverscrollFlingBehavior { listState },
        content = content
    )
}

/**
 * A sticky date header ("Yesterday", "This week"). While it is pinned over the rows
 * of its group it sits on a solid page-colour band, drawn above the rows, and the
 * rows passing under its bottom edge fade into the page the same way they do under
 * the search field (#401).
 */
internal fun LazyListScope.transactionDateHeader(
    key: String,
    title: @Composable () -> String,
    net: List<Money>?,
    listState: LazyListState,
    /** While picking rows, how much of the day is picked; null shows the plain heading. */
    selection: ToggleableState? = null,
    onToggle: () -> Unit = {},
) {
    stickyHeader(key = key, contentType = "dayHeader") {
        val pageBg = MaterialTheme.colorScheme.background
        val easePx = with(LocalDensity.current) { Spacing.md.toPx() }
        ActivityDayHeader(
            title = title(),
            net = net,
            selection = selection,
            onToggle = onToggle,
            modifier = Modifier
                // Rows are laid out after the header; without this they draw over it.
                .zIndex(1f)
                .scrimBelow(pageBg) { listState.stickyHeaderOverlapFraction(key, easePx) }
        )
    }
}

/**
 * The Transactions header: search field with its "…" menu, the scrolling
 * period chips, and the "More Filters" row that opens the unified filter
 * sheet. The chips and the row fold away as the list scrolls; the search
 * field stays put.
 */
@Composable
private fun UnifiedTransactionFilterHeader(
    searchQuery: String,
    selectedPeriod: TimePeriod,
    customDateRangeSelected: Boolean,
    customRangeLabel: String?,
    budgetCycleStartDay: Int,
    moreFilterCount: Int,
    hasAnyActiveFilter: Boolean,
    showSortMenu: Boolean,
    collapsed: Boolean,
    sortOption: SortOption,
    onSearchQueryChange: (String) -> Unit,
    onSortClick: () -> Unit,
    onSortDismiss: () -> Unit,
    onOpenTrash: () -> Unit,
    onOpenChangeHistory: () -> Unit,
    onSortSelected: (SortOption) -> Unit,
    onPeriodSelected: (TimePeriod) -> Unit,
    onFiltersClick: () -> Unit,
    onResetFilters: () -> Unit,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        TransactionSearchBar(
            query = searchQuery,
            onQueryChange = onSearchQueryChange,
            categoryFilter = null,
            focusRequester = focusRequester,
            trailingContent = {
                Box {
                    IconButton(onClick = onSortClick) {
                        Icon(
                            imageVector = Icons.Rounded.MoreHoriz,
                            contentDescription = stringResource(R.string.txn_list_more_options),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    PennyWiseDropdownMenu(
                        expanded = showSortMenu,
                        onDismissRequest = onSortDismiss,
                    ) {
                        SortOption.entries.forEach { option ->
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        RadioButton(
                                            selected = sortOption == option,
                                            onClick = null,
                                            modifier = Modifier.size(Dimensions.Icon.medium),
                                        )
                                        Text(stringResource(option.labelRes))
                                    }
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Iconax.Filter,
                                        contentDescription = null,
                                        modifier = Modifier.size(Dimensions.Icon.small),
                                    )
                                },
                                onClick = { onSortSelected(option) },
                            )
                        }
                        if (hasAnyActiveFilter) {
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = {
                                    Text(stringResource(R.string.txn_list_clear_filters))
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                },
                                onClick = {
                                    onResetFilters()
                                    onSortDismiss()
                                },
                            )
                        }
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.trash_title)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Iconax.Trash,
                                    contentDescription = null,
                                    modifier = Modifier.size(Dimensions.Icon.small),
                                )
                            },
                            onClick = onOpenTrash,
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.history_title)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Iconax.History,
                                    contentDescription = null,
                                    modifier = Modifier.size(Dimensions.Icon.small),
                                )
                            },
                            onClick = onOpenChangeHistory,
                        )
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Dimensions.Padding.content),
        )

        AnimatedVisibility(
            visible = !collapsed,
            enter = fadeIn() + expandVertically(expandFrom = Alignment.Top),
            exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Top),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                val periodRow = rememberLazyListState()
                LazyRow(
                    state = periodRow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = Spacing.sm)
                        .edgeFades(Spacing.xl, start = periodRow.canScrollBackward, end = periodRow.canScrollForward),
                    // The row bleeds to the screen edge so chips scroll under
                    // the gutter, but the first one lines up with the content.
                    contentPadding = PaddingValues(horizontal = Dimensions.Padding.content),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    items(TimePeriod.entries.toList(), key = { it.name }) { period ->
                        PeriodFilterChip(
                            // CUSTOM only reads as selected once dates exist.
                            selected = if (period == TimePeriod.CUSTOM) {
                                selectedPeriod == period && customDateRangeSelected
                            } else {
                                selectedPeriod == period
                            },
                            // Budget-cycle-aware: a cycle that does not start on
                            // the 1st shows its resolved dates, not "This Month".
                            label = period.chipLabel(
                                budgetCycleStartDay,
                                customRangeLabel,
                                period.label,
                            ),
                            onClick = { onPeriodSelected(period) },
                        )
                    }
                }
                TransactionMoreFiltersRow(
                    activeCount = moreFilterCount,
                    onClick = onFiltersClick,
                    modifier = Modifier.padding(horizontal = Dimensions.Padding.content),
                )
            }
        }
    }
}

/** "More Filters" row with a filter glyph and chevron; opens the unified sheet. */
@Composable
private fun TransactionMoreFiltersRow(
    activeCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val active = activeCount > 0
    // The text role of the fill under it: primary on primaryContainer is unreadable in light.
    val contentColor = if (active) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .txnGlass(
                CircleShape,
                tint = if (active) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                },
            )
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = Spacing.md, vertical = Spacing.smd),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Icon(
            imageVector = Iconax.Filter,
            contentDescription = null,
            modifier = Modifier.size(Dimensions.Icon.inline),
            tint = contentColor,
        )
        Text(
            text = if (active) {
                pluralStringResource(R.plurals.filter_row_more_active, activeCount, activeCount)
            } else {
                stringResource(R.string.filter_row_more)
            },
            style = MaterialTheme.typography.bodyLarge,
            color = contentColor,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = Icons.Rounded.ExpandMore,
            contentDescription = null,
            modifier = Modifier.size(Dimensions.Icon.medium),
            tint = if (active) contentColor else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TransactionSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    categoryFilter: String? = null,
    /** The hint while empty, when not the Transactions one (the Trash has its own). */
    placeholder: String? = null,
    focusRequester: FocusRequester? = null,
    trailingContent: @Composable (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val textColor = MaterialTheme.colorScheme.onSurface
    // A tall, fully rounded field on the quiet `surfaceContainerLow` tone, so it
    // reads as the primary control of the screen without needing a border.
    // Glass pill (GlassCard.kt recipe), like every other surface on the screen.
    Surface(
        modifier = modifier
            .height(Dimensions.Component.listItemMinHeight)
            .txnGlass(CircleShape),
        shape = CircleShape,
        color = Color.Transparent
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = Spacing.md, end = Spacing.xs),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Iconax.Search,
                contentDescription = stringResource(R.string.txn_list_search),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(Dimensions.Icon.medium)
            )
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = textColor),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .weight(1f)
                    .then(focusRequester?.let { Modifier.focusRequester(it) } ?: Modifier),
                decorationBox = { innerTextField ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) {
                            Text(
                                text = placeholder ?: if (categoryFilter != null) stringResource(R.string.txn_list_search_in_category, categoryLabel(categoryFilter))
                                else stringResource(R.string.txn_list_search_placeholder),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        innerTextField()
                    }
                }
            )
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }, shapes = IconButtonDefaults.shapes()) {
                    Icon(
                        imageVector = Iconax.CloseCircle,
                        contentDescription = stringResource(R.string.txn_list_clear_search),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            trailingContent?.invoke()
        }
    }
}

/** The sort order's chip: it reorders the list, so it never hides a row. */
private const val SORT_FILTER_KEY = "sort"

@Composable
internal fun EmptyTransactionsState(
    searchQuery: String,
    selectedPeriod: TimePeriod,
    onAddClick: () -> Unit = {},
    /** Set when a filter or the search leaves nothing: undoes them. */
    onClearFilters: (() -> Unit)? = null
) {
    val headline = when {
        searchQuery.isNotEmpty() -> stringResource(R.string.txn_list_empty_no_results, searchQuery)
        onClearFilters != null -> stringResource(R.string.txn_list_empty_period, selectedPeriod.label.lowercase())
        selectedPeriod != TimePeriod.ALL -> stringResource(R.string.txn_list_empty_period, selectedPeriod.label.lowercase())
        else -> stringResource(R.string.txn_list_empty_title)
    }
    val description = when {
        searchQuery.isNotEmpty() -> stringResource(R.string.txn_list_empty_search_hint)
        onClearFilters != null -> stringResource(R.string.loans_no_matches_description)
        selectedPeriod != TimePeriod.ALL -> stringResource(R.string.txn_list_empty_period_hint)
        else -> stringResource(R.string.txn_list_empty_hint)
    }
    val actionLabel = when {
        onClearFilters != null -> stringResource(R.string.txn_list_clear_filters)
        selectedPeriod == TimePeriod.ALL -> stringResource(R.string.txn_list_add_transaction)
        else -> null
    }
    val onAction = onClearFilters ?: onAddClick.takeIf { actionLabel != null }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(Dimensions.Padding.content),
        contentAlignment = Alignment.Center
    ) {
        PennyWiseEmptyState(
            icon = Iconax.Receipt1,
            headline = headline,
            description = description,
            actionLabel = actionLabel,
            onAction = onAction
        )
    }
}

/** Most of the bulk "Add to group" list shown before it scrolls, so Create stays in view. */
private val BulkGroupListMaxHeight = Dimensions.Component.listItemMinHeight * 4

/** Placeholder rows while the list loads, about a screenful. */
private const val TRANSACTIONS_SKELETON_ROWS = 8

/** "All except X, Y", one name, or "N categories" for the category chip (#786); null when unfiltered. */
@Composable
private fun categoryFilterLabel(
    single: String?,
    selected: List<String>?,
    available: List<String>
): String? {
    if (single != null) return categoryLabel(single)
    if (selected == null) return null
    val excluded = available - selected.toSet()
    return when {
        selected.size == 1 -> categoryLabel(selected.first())
        excluded.size in 1..2 && selected.size >= 2 ->
            stringResource(R.string.txn_list_categories_all_except, excluded.map { categoryLabel(it) }.joinToString(", "))
        else -> pluralStringResource(R.plurals.txn_list_categories_count, selected.size, selected.size)
    }
}

/** [range] as a removable chip, its dates as the period row shows them; null without one. */
internal fun customRangeFilter(
    range: Pair<java.time.LocalDate, java.time.LocalDate>?,
    kind: String,
    onRemove: () -> Unit,
): ActiveFilter? = DateRangeUtils.formatDateRange(range)?.let { label ->
    ActiveFilter(key = "range", label = label, icon = Iconax.Calendar, kind = kind, onRemove = onRemove)
}
