package com.pennywiseai.tracker.presentation.groups

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.repository.GroupTotals
import com.pennywiseai.tracker.data.trip.TripStatus
import com.pennywiseai.tracker.data.trip.isTrip
import com.pennywiseai.tracker.presentation.accounts.AccountMenuItem
import com.pennywiseai.tracker.presentation.people.PeopleExtendedFab
import com.pennywiseai.tracker.presentation.people.PeopleSearchField
import com.pennywiseai.tracker.presentation.people.PeopleTonalActionButton
import com.pennywiseai.tracker.data.trip.tripStatus
import com.pennywiseai.tracker.data.trip.tripSummaryOf
import com.pennywiseai.tracker.presentation.common.ExportTransactionsDialog
import com.pennywiseai.tracker.ui.components.CustomTitleTopAppBar
import com.pennywiseai.tracker.ui.components.PennyWiseBottomSheet
import com.pennywiseai.tracker.ui.components.PennyWiseConfirmDialog
import com.pennywiseai.tracker.ui.components.PennyWiseDropdownMenu
import com.pennywiseai.tracker.ui.components.PennyWiseEmptyState
import com.pennywiseai.tracker.ui.components.TonalNavigationButton
import com.pennywiseai.tracker.ui.components.cards.ListItemPosition
import com.pennywiseai.tracker.ui.components.cards.PennyWiseCardV2
import com.pennywiseai.tracker.ui.components.cards.SectionHeaderV2
import com.pennywiseai.tracker.ui.components.rememberFabStackVisible
import com.pennywiseai.tracker.ui.components.rememberTripNow
import com.pennywiseai.tracker.ui.effects.overScrollVertical
import com.pennywiseai.tracker.ui.effects.rememberOverscrollFlingBehavior
import com.pennywiseai.tracker.ui.icons.iconax.Edit2
import com.pennywiseai.tracker.ui.icons.iconax.ExportArrow01
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.Receipt1
import com.pennywiseai.tracker.ui.icons.iconax.Trash
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.PennyWiseText
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.ui.theme.income
import com.pennywiseai.tracker.ui.theme.investment
import com.pennywiseai.tracker.ui.theme.spending
import com.pennywiseai.tracker.utils.CurrencyFormatter
import com.pennywiseai.tracker.utils.Money
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TransactionGroupDetailScreen(
    onNavigateBack: () -> Unit = {},
    onNavigateToTransactionDetail: (Long) -> Unit = {},
    viewModel: TransactionGroupDetailViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val scrollBehaviorSmall = TopAppBarDefaults.pinnedScrollBehavior()
    val scrollBehaviorLarge = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val hazeState = remember { HazeState() }
    val lazyListState = rememberLazyListState()
    // The add button carries its label only while the list is at the top.
    val fabExpanded by remember { derivedStateOf { lazyListState.firstVisibleItemIndex == 0 } }
    val fabVisible by rememberFabStackVisible(lazyListState, overRows = false)
    var showExportDialog by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.isDeleted) {
        if (uiState.isDeleted) onNavigateBack()
    }

    val group = uiState.group
    val tripNow = rememberTripNow(listOfNotNull(group))
    val snackbarHostState = remember { SnackbarHostState() }

    // "Marked N as reimbursable" with Undo. Leaving the screen drops the Undo, not the marks.
    uiState.marked?.let { batch ->
        val message = pluralStringResource(R.plurals.group_mark_reimbursable_done, batch.ids.size, batch.ids.size)
        val undoLabel = stringResource(R.string.home_undo)
        LaunchedEffect(batch) {
            val result = snackbarHostState.showSnackbar(message = message, actionLabel = undoLabel, duration = SnackbarDuration.Long)
            if (result == SnackbarResult.ActionPerformed) viewModel.undoMarkAll(batch) else viewModel.clearMarked(batch)
        }
    }

    uiState.markError?.let { error ->
        val message = stringResource(
            if (error == MarkError.UNDO) R.string.group_mark_reimbursable_undo_failed else R.string.group_mark_reimbursable_failed
        )
        LaunchedEffect(error) {
            snackbarHostState.showSnackbar(message = message, duration = SnackbarDuration.Long)
            viewModel.clearMarkError()
        }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehaviorLarge.nestedScrollConnection),
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snackbarHostState) { data -> Snackbar(data, shape = MaterialTheme.shapes.large) } },
        topBar = {
            CustomTitleTopAppBar(
                scrollBehaviorSmall = scrollBehaviorSmall,
                scrollBehaviorLarge = scrollBehaviorLarge,
                title = group?.name ?: stringResource(R.string.group_detail_title_fallback),
                hasBackButton = true,
                navigationContent = {
                    TonalNavigationButton(
                        onClick = onNavigateBack,
                        contentDescription = stringResource(R.string.group_back)
                    )
                },
                actionContent = {
                    if (group != null) {
                        var showMenu by remember { mutableStateOf(false) }
                        // The menu is anchored to the button; the screen gutter sits on
                        // the box so the menu lines up with the button itself.
                        Box(modifier = Modifier.padding(end = Dimensions.Padding.content)) {
                            PeopleTonalActionButton(
                                onClick = { showMenu = true },
                                icon = Icons.Rounded.MoreVert,
                                contentDescription = stringResource(R.string.group_detail_more),
                                endPadding = Dimensions.Padding.none
                            )
                            PennyWiseDropdownMenu(
                                expanded = showMenu,
                                onDismissRequest = { showMenu = false }
                            ) {
                                AccountMenuItem(
                                    text = stringResource(R.string.group_detail_edit),
                                    icon = Iconax.Edit2,
                                    onClick = { showMenu = false; viewModel.showEditDialog() }
                                )
                                if (reimbursementMarkIds(uiState.linkedTransactions).isNotEmpty()) {
                                    AccountMenuItem(
                                        text = stringResource(R.string.group_mark_reimbursable),
                                        icon = Iconax.Receipt1,
                                        onClick = { showMenu = false; viewModel.requestMarkAll() }
                                    )
                                }
                                if (uiState.linkedTransactions.isNotEmpty()) {
                                    AccountMenuItem(
                                        text = stringResource(R.string.group_detail_export_csv),
                                        icon = Iconax.ExportArrow01,
                                        onClick = { showMenu = false; showExportDialog = true }
                                    )
                                }
                                AccountMenuItem(
                                    text = stringResource(R.string.group_delete),
                                    icon = Iconax.Trash,
                                    onClick = { showMenu = false; viewModel.showDeleteDialog() },
                                    destructive = true
                                )
                            }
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
                visible = fabVisible,
                enter = fadeIn() + scaleIn(),
                exit = fadeOut() + scaleOut(),
            ) {
                PeopleExtendedFab(
                    label = stringResource(R.string.group_detail_add_transaction),
                    onClick = { viewModel.showAddSheet() },
                    expanded = fabExpanded
                )
            }
        }
    ) { paddingValues ->
        if (uiState.isLoading || group == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(paddingValues),
                contentAlignment = Alignment.Center
            ) {
                LoadingIndicator()
            }
            return@Scaffold
        }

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
                bottom = paddingValues.calculateBottomPadding() +
                    Dimensions.Component.fabScrollClearance
            ),
            // Transaction rows sit 2dp apart as one connected list; the summary and
            // heading carry their own spacing.
            verticalArrangement = Arrangement.spacedBy(Spacing.Layout.groupedListGap),
            flingBehavior = rememberOverscrollFlingBehavior { lazyListState }
        ) {
            // Summary card: the group's name and note, then its figures, each
            // possibly listing several currencies.
            item(key = "summary") {
                GroupSummaryCard(
                    title = group.name,
                    subtitle = group.note,
                    expenseByCurrency = uiState.expenseByCurrency,
                    investedByCurrency = uiState.investedByCurrency,
                    incomeByCurrency = uiState.incomeByCurrency,
                    transactionCount = uiState.linkedTransactions.size,
                    modifier = Modifier.padding(bottom = Spacing.sm)
                )
            }

            if (group.isTrip) {
                item(key = "trip") {
                    TripRow(
                        group = group,
                        now = tripNow,
                        onStop = { viewModel.stopTrip() },
                        modifier = Modifier.padding(bottom = Spacing.sm)
                    )
                }
            }

            // A running or ended trip with spending: its totals, days, average and top categories.
            val tripStatus = group.tripStatus(tripNow)
            if (tripStatus == TripStatus.RUNNING || tripStatus == TripStatus.ENDED) {
                val figures = tripSummaryOf(group, uiState.linkedTransactions, tripNow)
                if (figures.totalByCurrency.isNotEmpty()) {
                    item(key = "trip_summary") { TripSummaryCard(figures, tripStatus) }
                }
            }

            // Each account's part of the totals above, with the same figures and colours.
            // One account would just repeat the total, so it shows from two up.
            if (uiState.accountShares.size > 1) {
                item {
                    PennyWiseCardV2(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                        ) {
                            Text(
                                stringResource(R.string.analytics_group_by_account),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.semantics { heading() }
                            )
                            // With one kind of figure, the summary card above already names it.
                            val mixedKinds = listOf<(GroupTotals) -> Map<String, Money>>({ it.expense }, { it.invested }, { it.income })
                                .count { kind -> uiState.accountShares.any { share -> kind(share.totals).values.any { it.isPositive } } } > 1
                            uiState.accountShares.forEach { share ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Text(
                                        share.label ?: stringResource(R.string.add_sub_no_account),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Column(horizontalAlignment = Alignment.End) {
                                        listOf(
                                            Triple(share.totals.expense, MaterialTheme.colorScheme.spending, R.string.group_detail_expenses),
                                            Triple(share.totals.invested, MaterialTheme.colorScheme.investment, R.string.group_detail_invested),
                                            Triple(share.totals.income, MaterialTheme.colorScheme.income, R.string.group_detail_income)
                                        ).forEach { (amounts, color, kind) ->
                                            if (amounts.values.any { it.isPositive }) {
                                                // Named, not only coloured: the kind sits beside each figure.
                                                val kindLabel = stringResource(kind)
                                                val figure = CurrencyFormatter.formatByCurrency(amounts)
                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier.clearAndSetSemantics { contentDescription = "$kindLabel $figure" }
                                                ) {
                                                    if (mixedKinds) {
                                                        Text(
                                                            kindLabel,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                    Text(
                                                        figure,
                                                        style = PennyWiseText.amountRow,
                                                        color = color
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

            if (uiState.linkedTransactions.isNotEmpty()) {
                item(key = "transactions-header") {
                    SectionHeaderV2(
                        title = stringResource(R.string.group_detail_transactions),
                        modifier = Modifier.padding(bottom = Spacing.Layout.headerToContent)
                    )
                }
                itemsIndexed(
                    uiState.linkedTransactions,
                    key = { _, txn -> txn.id }
                ) { index, txn ->
                    GroupTransactionRow(
                        transaction = txn,
                        position = ListItemPosition.from(index, uiState.linkedTransactions.size),
                        onClick = { onNavigateToTransactionDetail(txn.id) }
                    ) {
                        IconButton(onClick = { viewModel.removeTransaction(txn.id) }) {
                            Icon(
                                Icons.Rounded.RemoveCircleOutline,
                                contentDescription = stringResource(R.string.group_detail_remove_from_group),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(Dimensions.Icon.inline)
                            )
                        }
                    }
                }
            } else {
                item(key = "empty") {
                    PennyWiseEmptyState(
                        icon = Icons.Rounded.AddCircleOutline,
                        headline = stringResource(R.string.group_detail_empty_title),
                        description = stringResource(R.string.group_detail_empty_hint)
                    )
                }
            }
        }
    }

    // Add transaction sheet
    if (uiState.showAddSheet) {
        AddTransactionToGroupSheet(
            searchQuery = uiState.addSearchQuery,
            onSearchQueryChange = { viewModel.updateAddSearchQuery(it) },
            ungroupedTransactions = uiState.ungroupedTransactions,
            onAdd = { viewModel.addTransaction(it) },
            onDismiss = { viewModel.hideAddSheet() }
        )
    }

    // Edit sheet
    if (uiState.showEditDialog && group != null) {
        GroupEditorSheet(
            title = stringResource(R.string.group_detail_edit_title),
            confirmLabel = stringResource(R.string.group_save),
            initialName = group.name,
            initialNote = group.note,
            initialTrip = TripDraft.of(group),
            tripOverlap = uiState.tripOverlap,
            isSaving = uiState.isSaving,
            onTripDatesChanged = { viewModel.clearTripOverlap() },
            onDismiss = { viewModel.hideEditDialog() },
            onConfirm = { name, note, trip -> viewModel.updateGroupName(name, note, trip) }
        )
    }
    uiState.backfill?.let { offer ->
        TripBackfillSheet(offer = offer, onAdd = viewModel::addBackfill, onSkip = viewModel::skipBackfill)
    }

    // Export dialog — reuses the transactions CSV exporter.
    if (showExportDialog) {
        ExportTransactionsDialog(
            transactions = uiState.linkedTransactions,
            onDismiss = { showExportDialog = false }
        )
    }

    uiState.markAllIds?.size?.let { count ->
        PennyWiseConfirmDialog(
            title = pluralStringResource(R.plurals.group_mark_reimbursable_title, count, count),
            message = stringResource(R.string.group_mark_reimbursable_message),
            confirmLabel = stringResource(R.string.group_mark_reimbursable_confirm),
            onConfirm = { viewModel.confirmMarkAll() },
            dismissLabel = stringResource(R.string.group_cancel),
            onDismiss = { viewModel.dismissMarkAll() },
            icon = Iconax.Receipt1
        )
    }

    // Delete dialog
    if (uiState.showDeleteDialog) {
        PennyWiseConfirmDialog(
            title = stringResource(R.string.group_detail_delete_title),
            message = stringResource(R.string.group_detail_delete_message),
            confirmLabel = stringResource(R.string.group_delete),
            onConfirm = { viewModel.deleteGroup() },
            dismissLabel = stringResource(R.string.group_cancel),
            onDismiss = { viewModel.hideDeleteDialog() },
            icon = Iconax.Trash,
            destructive = true
        )
    }
}

/**
 * Bottom sheet listing ungrouped transactions to add to the group: a rounded
 * search pill over a connected list of the same tonal rows the group itself
 * uses, so what you pick looks like what you get.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddTransactionToGroupSheet(
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    ungroupedTransactions: List<TransactionEntity>,
    onAdd: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))

    PennyWiseBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.85f)
                .padding(horizontal = Dimensions.Padding.content)
                .navigationBarsPadding()
                .imePadding()
        ) {
            Text(
                text = stringResource(R.string.group_detail_picker_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(Spacing.sm))

            PeopleSearchField(
                query = searchQuery,
                onQueryChange = onSearchQueryChange,
                placeholder = stringResource(R.string.group_detail_picker_search),
                clearDescription = stringResource(R.string.people_clear_search)
            )
            Spacer(modifier = Modifier.height(Spacing.sm))

            if (ungroupedTransactions.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (searchQuery.isBlank()) {
                            stringResource(R.string.group_detail_picker_empty)
                        } else {
                            stringResource(R.string.group_detail_picker_no_results)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(Spacing.Layout.groupedListGap),
                    contentPadding = PaddingValues(bottom = Spacing.md)
                ) {
                    itemsIndexed(
                        ungroupedTransactions,
                        key = { _, txn -> txn.id }
                    ) { index, txn ->
                        GroupTransactionRow(
                            transaction = txn,
                            position = ListItemPosition.from(index, ungroupedTransactions.size),
                            onClick = { onAdd(txn.id) },
                            showYear = false
                        ) {
                            Icon(
                                Icons.Rounded.AddCircleOutline,
                                contentDescription = stringResource(R.string.group_detail_picker_add),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(Dimensions.Icon.inline)
                            )
                        }
                    }
                }
            }
        }
    }
}
