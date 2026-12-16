package com.pennywiseai.tracker.presentation.transactions

import com.pennywiseai.tracker.data.contacts.LocalMerchantDisplay
import com.pennywiseai.tracker.ui.icons.iconax.ReceiptItem
import com.pennywiseai.tracker.ui.icons.iconax.Category2
import com.pennywiseai.tracker.ui.icons.iconax.Shop
import com.pennywiseai.tracker.ui.icons.iconax.History
import com.pennywiseai.tracker.ui.icons.categoryLabel
import com.pennywiseai.tracker.ui.components.cards.isUnsortedCategory
import com.pennywiseai.tracker.data.database.entity.ProfileEntity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.vector.ImageVector
import android.animation.ValueAnimator
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.*
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.entity.BudgetImpactType
import com.pennywiseai.tracker.data.database.entity.LoanDirection
import com.pennywiseai.tracker.data.database.entity.LoanEntity
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionType
import com.pennywiseai.tracker.data.database.entity.canMarkReimbursable
import com.pennywiseai.tracker.data.database.entity.formatAmount
import com.pennywiseai.tracker.domain.loan.LoanOverflow
import com.pennywiseai.tracker.presentation.add.AddSaveBar
import com.pennywiseai.tracker.presentation.goals.AddToGoalSheet
import com.pennywiseai.tracker.presentation.goals.TowardGoalsSection
import com.pennywiseai.tracker.presentation.goals.TransactionGoalsViewModel
import com.pennywiseai.tracker.presentation.people.PeopleTonalActionButton
import com.pennywiseai.tracker.presentation.split.SplitBillSheet
import com.pennywiseai.tracker.presentation.split.SplitBillViewModel
import com.pennywiseai.tracker.presentation.split.SplitSection
import com.pennywiseai.tracker.presentation.split.canSplit
import com.pennywiseai.tracker.ui.components.ConnectedButtonPair
import com.pennywiseai.tracker.ui.UiText
import com.pennywiseai.tracker.ui.components.CustomTitleTopAppBar
import com.pennywiseai.tracker.ui.components.LoanOverflowDialog
import com.pennywiseai.tracker.ui.components.PennyWiseAlertDialog
import com.pennywiseai.tracker.ui.components.PennyWiseConfirmDialog
import com.pennywiseai.tracker.ui.components.PennyWiseDropdownMenu
import com.pennywiseai.tracker.ui.components.QuickCategoryPickerSheet
import com.pennywiseai.tracker.ui.components.SETTLED_HOLD_MILLIS
import com.pennywiseai.tracker.ui.components.SplitItem
import com.pennywiseai.tracker.ui.components.TonalNavigationButton
import com.pennywiseai.tracker.ui.effects.overScrollVertical
import com.pennywiseai.tracker.ui.effects.rememberOverscrollFlingBehavior
import com.pennywiseai.tracker.ui.icons.iconax.Copy
import com.pennywiseai.tracker.ui.icons.iconax.Edit2
import com.pennywiseai.tracker.ui.icons.iconax.Folder2
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.Split
import com.pennywiseai.tracker.ui.icons.iconax.Transfer
import com.pennywiseai.tracker.ui.icons.iconax.Trash
import com.pennywiseai.tracker.ui.icons.iconax.WalletMoney
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.utils.AppDates
import com.pennywiseai.tracker.utils.CurrencyFormatter
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.math.BigDecimal

internal fun buildReceiptShareIntent(receiptUri: Uri, subject: String): Intent =
    Intent(Intent.ACTION_SEND).apply {
        type = "image/jpeg"
        putExtra(Intent.EXTRA_STREAM, receiptUri)
        putExtra(Intent.EXTRA_SUBJECT, subject)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionDetailScreen(
    transactionId: Long,
    onNavigateBack: () -> Unit,
    onNavigateToLoanDetail: (Long) -> Unit = {},
    onDuplicateTransaction: (Long) -> Unit = {},
    onNavigateToGoal: (Long) -> Unit = {},
    onCreateGoal: () -> Unit = {},
    onNavigateToTransaction: (Long) -> Unit = {},
    onNavigateToReimbursements: () -> Unit = {},
    /** This transaction's History: its entries in the website's change history. */
    onOpenHistory: (Long) -> Unit = {},
    /** The list of this raw merchant's or this category's transactions (the other one null), in [currency], from [profileId]. */
    onOpenRelated: (merchant: String?, category: String?, currency: String, profileId: Long) -> Unit = { _, _, _, _ -> },
    viewModel: TransactionDetailViewModel = hiltViewModel(),
    goalsViewModel: TransactionGoalsViewModel = hiltViewModel(),
    splitViewModel: SplitBillViewModel = hiltViewModel(),
    reimbursementViewModel: TransactionReimbursementViewModel = hiltViewModel()
) {
    val transaction by viewModel.transaction.collectAsStateWithLifecycle()
    val hasMoneyBack by viewModel.hasMoneyBack.collectAsStateWithLifecycle()
    val isEditMode by viewModel.isEditMode.collectAsStateWithLifecycle()
    val editableTransaction by viewModel.editableTransaction.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
    val checkingReceipt by viewModel.checkingReceipt.collectAsStateWithLifecycle()
    val saveSuccess by viewModel.saveSuccess.collectAsStateWithLifecycle()
    val errorMessage by viewModel.errorMessage.collectAsStateWithLifecycle()
    val applyToAllFromMerchant by viewModel.applyToAllFromMerchant.collectAsStateWithLifecycle()
    val updateExistingTransactions by viewModel.updateExistingTransactions.collectAsStateWithLifecycle()
    val existingTransactionCount by viewModel.existingTransactionCount.collectAsStateWithLifecycle()
    val showDeleteDialog by viewModel.showDeleteDialog.collectAsStateWithLifecycle()
    val isDeleting by viewModel.isDeleting.collectAsStateWithLifecycle()
    val deleteSuccess by viewModel.deleteSuccess.collectAsStateWithLifecycle()
    val accountPrimaryCurrency by viewModel.primaryCurrency.collectAsStateWithLifecycle()
    val convertedAmount by viewModel.convertedAmount.collectAsStateWithLifecycle()

    // Split state
    val splits by viewModel.splits.collectAsStateWithLifecycle()
    val showSplitEditor by viewModel.showSplitEditor.collectAsStateWithLifecycle()
    val hasSplits by viewModel.hasSplits.collectAsStateWithLifecycle()

    // Loan state
    val loan by viewModel.loan.collectAsStateWithLifecycle()
    val showMarkAsLoanSheet by viewModel.showMarkAsLoanSheet.collectAsStateWithLifecycle()
    val loanOverflowPrompt by viewModel.loanOverflowPrompt.collectAsStateWithLifecycle()
    val unlinkReversal by viewModel.unlinkReversal.collectAsStateWithLifecycle()
    var showUnmarkLoanConfirm by remember { mutableStateOf(false) }
    val recentPersonNames by viewModel.recentPersonNames.collectAsStateWithLifecycle()

    // Account profile state
    val accountProfileId by viewModel.accountProfileId.collectAsStateWithLifecycle()

    // Receipt state
    val receiptUri by viewModel.receiptUri.collectAsStateWithLifecycle()
    val showFullScreenReceipt by viewModel.showFullScreenReceipt.collectAsStateWithLifecycle()

    // Group state
    val currentGroup by viewModel.currentGroup.collectAsStateWithLifecycle()
    val availableGroups by viewModel.availableGroups.collectAsStateWithLifecycle()
    val showGroupSheet by viewModel.showGroupSheet.collectAsStateWithLifecycle()

    // Goals (#914)
    val linkedGoals by goalsViewModel.linked.collectAsStateWithLifecycle()
    val goals by goalsViewModel.goals.collectAsStateWithLifecycle()
    val addToGoal by goalsViewModel.sheet.collectAsStateWithLifecycle()
    var showAddToGoal by rememberSaveable { mutableStateOf(false) }
    var showWhatWasThis by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(transaction) { goalsViewModel.setTransaction(transaction) }
    // Split a bill (#346): reload after a save so lent_shares_total is fresh.
    LaunchedEffect(transaction) { splitViewModel.setTransaction(transaction) }
    // Reimbursable (#1389): same reload after a change.
    LaunchedEffect(transaction) { reimbursementViewModel.setTransaction(transaction) }
    LaunchedEffect(Unit) { reimbursementViewModel.changed.collect { viewModel.loadTransaction(transactionId) } }
    var showPaidBackBy by rememberSaveable { mutableStateOf(false) }
    // "More from" names the merchant as the header does (alias first); the list searches the raw name.
    val merchantDisplay = LocalMerchantDisplay.current
    val merchantAlias by viewModel.currentMerchantAlias.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { splitViewModel.changed.collect { viewModel.loadTransaction(transactionId) } }
    // Null until known: the actions a bill somebody else paid can't take stay hidden, not flashed.
    val paidByOther by splitViewModel.paidByOther.collectAsStateWithLifecycle()
    fun closeAddToGoal() { showAddToGoal = false; goalsViewModel.closeSheet() }
    // Bumped by each confirmed user action that settles the receipt: Save, Add to goal.
    var settleRequests by remember { mutableIntStateOf(0) }
    LaunchedEffect(addToGoal.done) { if (addToGoal.done) { closeAddToGoal(); settleRequests++ } }
    // Loads what's left of the transaction whenever the sheet is open without it:
    // on open, and after process recreation restores an open sheet (its typed
    // fields are rememberSaveable and survive; the ViewModel's state doesn't).
    LaunchedEffect(showAddToGoal, transaction?.id) {
        if (showAddToGoal && transaction != null && goalsViewModel.sheet.value.left == null) goalsViewModel.openSheet()
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    // Show success snackbar
    val updatedMessage = stringResource(R.string.txn_detail_updated)
    // "Receipt settled": only the user's own Save gets the check + haptic.
    var settled by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(saveSuccess) {
        if (saveSuccess) {
            // Consume the save first: rotating mid-snackbar must not replay the check.
            viewModel.clearSaveSuccess()
            scope.launch { snackbarHostState.showSnackbar(updatedMessage) }
            settleRequests++
        }
    }
    LaunchedEffect(settleRequests) {
        if (settleRequests > 0) {
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            // With "Remove animations" the check is choreography too: haptic only.
            if (!ValueAnimator.areAnimatorsEnabled()) return@LaunchedEffect
            settled = true
            try { delay(SETTLED_HOLD_MILLIS) } finally { settled = false }
        }
    }

    // A one-off confirmation from the view model ("Got it, I'll remember").
    val noticeText = viewModel.notice.collectAsStateWithLifecycle().value?.asString()
    LaunchedEffect(noticeText) {
        noticeText?.let {
            // Launched apart: clearing the notice restarts this effect.
            scope.launch { snackbarHostState.showSnackbar(it) }
            viewModel.clearNotice()
        }
    }
    // The receipt's category chip sets the category in place (upstream #1370).
    var showCategoryPicker by rememberSaveable { mutableStateOf(false) }

    // Show error snackbar
    val errorText = errorMessage?.asString()
    LaunchedEffect(errorText) {
        errorText?.let {
            scope.launch {
                snackbarHostState.showSnackbar(it)
            }
        }
    }

    // Reload on every resume so external changes — e.g. the linked loan being
    // deleted from the Loan screen — are reflected when returning here (#444).
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.loadTransaction(transactionId)
    }

    val context = LocalContext.current

    // Handle delete success
    LaunchedEffect(deleteSuccess) {
        if (deleteSuccess) {
            // Closed by a save on a row deleted meanwhile: the reason outlives the screen (#1629).
            if (errorMessage == UiText.Res(R.string.txn_detail_error_gone)) {
                Toast.makeText(context, R.string.txn_detail_error_gone, Toast.LENGTH_LONG).show()
            } else {
                // The page closes with the delete, so the word on where it went outlives it too.
                Toast.makeText(context, R.string.txn_moved_to_trash, Toast.LENGTH_LONG).show()
            }
            onNavigateBack()
        }
    }

    val scrollBehaviorSmall = TopAppBarDefaults.pinnedScrollBehavior()
    val scrollBehaviorLarge = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val hazeState = remember { HazeState() }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehaviorLarge.nestedScrollConnection),
        containerColor = Color.Transparent,
        snackbarHost = {
            // In edit mode the sticky Save button sits at the bottom edge; lift
            // the snackbar above it so an error never hides the button.
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(
                    bottom = if (isEditMode) Dimensions.Component.bottomBarHeight else Spacing.none
                )
            )
        },
        // Transaction actions (delete / group / duplicate / report) live in the
        // top-bar overflow menu, not floating buttons — a stack of FABs overlapped
        // the receipt content (#451 follow-up).
        topBar = {
            CustomTitleTopAppBar(
                scrollBehaviorSmall = scrollBehaviorSmall,
                scrollBehaviorLarge = scrollBehaviorLarge,
                title = stringResource(
                    if (isEditMode) R.string.txn_detail_title_edit else R.string.txn_detail_title
                ),
                hasBackButton = true,
                navigationContent = {
                    if (isEditMode) {
                        TonalNavigationButton(
                            onClick = { viewModel.cancelEdit() },
                            contentDescription = stringResource(R.string.txn_detail_action_cancel),
                            icon = Icons.Rounded.Close
                        )
                    } else {
                        TonalNavigationButton(
                            onClick = onNavigateBack,
                            contentDescription = stringResource(R.string.txn_detail_back)
                        )
                    }
                },
                actionContent = {
                    if (!isEditMode && transaction != null) {
                        PeopleTonalActionButton(
                            onClick = { viewModel.enterEditMode() },
                            icon = Iconax.Edit2,
                            contentDescription = stringResource(R.string.txn_detail_action_edit),
                            endPadding = Spacing.sm
                        )
                        TransactionOverflowMenu(
                            onAddToGroup = { viewModel.showGroupSheet() },
                            onAddToGoal = { showAddToGoal = true },
                            // Split a bill (#346): only an expense that isn't a loan.
                            splitLabel = transaction?.takeIf { canSplit(it) && paidByOther == false }?.let {
                                if (it.lentSharesTotal != null) R.string.split_menu_edit else R.string.split_menu_split
                            },
                            onSplit = { splitViewModel.openSheet() },
                            onMarkReimbursable = transaction?.takeIf { canMarkReimbursable(it) && paidByOther == false }?.let {
                                { reimbursementViewModel.markPending() }
                            },
                            // One model per bill: say what's in the way instead of leaving the action out.
                            splitBlocked = transaction?.let { com.pennywiseai.tracker.presentation.split.splitBlock(it, paidByOther == true) },
                            reimburseBlocked = transaction?.let { com.pennywiseai.tracker.presentation.split.reimburseBlock(it, paidByOther == true) },
                            related = { dismiss ->
                                transaction?.let { txn ->
                                    val merchant = txn.merchantName.takeIf { it.isNotBlank() }
                                    // A split row's categories are its parts, and Unsorted is several names.
                                    val category = txn.category.takeIf { hasSplits == false && !isUnsortedCategory(it) }
                                    // The profile the lists filter this row by (explicit, else its account's, else Personal).
                                    val profileId = txn.profileId ?: accountProfileId ?: ProfileEntity.PERSONAL_ID
                                    merchant?.let {
                                        RelatedMenuItem(
                                            text = stringResource(R.string.txn_detail_menu_more_from, merchantAlias ?: merchantDisplay(it) ?: it),
                                            icon = Iconax.Shop,
                                            onClick = {
                                                dismiss()
                                                onOpenRelated(it, null, txn.currency, profileId)
                                            }
                                        )
                                    }
                                    category?.let {
                                        RelatedMenuItem(
                                            text = stringResource(R.string.txn_detail_menu_more_in, categoryLabel(it)),
                                            icon = Iconax.Category2,
                                            onClick = {
                                                dismiss()
                                                onOpenRelated(null, it, txn.currency, profileId)
                                            }
                                        )
                                    }
                                    if (merchant != null || category != null) HorizontalDivider()
                                }
                            },
                            onDuplicate = { transaction?.let { onDuplicateTransaction(it.id) } },
                            onHistory = { transaction?.let { onOpenHistory(it.id) } },
                            onDelete = { viewModel.showDeleteDialog() }
                        )
                    }
                },
                hazeState = hazeState
            )
        }
    ) { paddingValues ->
        Box(modifier = Modifier.fillMaxSize()) {
            val displayTransaction = if (isEditMode) editableTransaction else transaction
            displayTransaction?.let { txn ->
                TransactionDetailContent(
                    transaction = txn,
                    isEditMode = isEditMode,
                    settled = settled,
                    applyToAllFromMerchant = applyToAllFromMerchant,
                    updateExistingTransactions = updateExistingTransactions,
                    existingTransactionCount = existingTransactionCount,
                    viewModel = viewModel,
                    accountPrimaryCurrency = accountPrimaryCurrency,
                    convertedAmount = convertedAmount,
                    splits = splits,
                    showSplitEditor = showSplitEditor,
                    hasSplits = hasSplits == true,
                    loan = loan,
                    canMarkAsLoan = paidByOther == false,
                    onNavigateToLoanDetail = onNavigateToLoanDetail,
                    onUnmarkLoanClick = {
                        viewModel.loadUnlinkReversal()
                        showUnmarkLoanConfirm = true
                    },
                    accountProfileId = accountProfileId,
                    hazeState = hazeState,
                    paddingValues = paddingValues,
                    towardGoals = {
                        TowardGoalsSection(linkedGoals, onOpenGoal = onNavigateToGoal, onRemove = goalsViewModel::remove)
                    },
                    whatWasThis = {
                        if (transaction?.let { whatWasThisOptions(it, loan != null, hasMoneyBack, paidByOther) }?.isNotEmpty() == true) {
                            WhatWasThisRow(onClick = { showWhatWasThis = true })
                        }
                    },
                    // A split row's categories live in the editor's split section.
                    // Unknown yet (still loading): no action rather than a guess.
                    onCategoryClick = when (hasSplits) {
                        true -> ({ viewModel.enterEditMode() })
                        false -> ({ showCategoryPicker = true })
                        null -> null
                    },
                    splitWith = {
                        transaction?.let {
                            SplitSection(splitViewModel, it, onOpenLoan = onNavigateToLoanDetail)
                            ReimbursementSection(
                                viewModel = reimbursementViewModel,
                                transaction = it,
                                onOpenTransaction = onNavigateToTransaction,
                                onOpenAll = onNavigateToReimbursements,
                                onPickPayment = { showPaidBackBy = true }
                            )
                            com.pennywiseai.tracker.presentation.split.BorrowedBillSection(splitViewModel, it, onOpenLoan = onNavigateToLoanDetail)
                            if (it.transactionType == com.pennywiseai.tracker.data.database.entity.TransactionType.INCOME && it.loanId == null) {
                                com.pennywiseai.tracker.presentation.split.PaybackSuggestions(
                                    transactionId = it.id,
                                    onConfirmed = { viewModel.loadTransaction(transactionId) },
                                )
                            }
                        }
                    }
                )
            }

            // Sticky Save, as on the Add screen.
            if (isEditMode) {
                AddSaveBar(
                    enabled = !isSaving,
                    isLoading = isSaving,
                    onClick = { viewModel.saveChanges() }
                )
            }
        }
    }

    transaction?.let { SplitBillSheet(splitViewModel, it) }

    if (showPaidBackBy) {
        transaction?.let { PaidBackBySheet(reimbursementViewModel, it, onDismiss = { showPaidBackBy = false }) }
    }

    if (showCategoryPicker) {
        val categories by viewModel.categories.collectAsStateWithLifecycle()
        val mostUsed by viewModel.mostUsedCategories.collectAsStateWithLifecycle()
        transaction?.let { txn ->
            QuickCategoryPickerSheet(
                transaction = txn,
                categories = categories,
                onCategorySelected = { name ->
                    showCategoryPicker = false
                    viewModel.quickUpdateCategory(name)
                },
                onDismiss = { showCategoryPicker = false },
                mostUsed = mostUsed,
                onWhatWasThis = {
                    showCategoryPicker = false
                    showWhatWasThis = true
                }.takeIf { whatWasThisOptions(txn, loan != null, hasMoneyBack, paidByOther).isNotEmpty() }
            )
        }
    }

    if (showWhatWasThis) {
        transaction?.let { txn ->
            WhatWasThisSheet(
                options = whatWasThisOptions(txn, loan != null, hasMoneyBack, paidByOther),
                onDismiss = { showWhatWasThis = false },
                onPick = { option ->
                    showWhatWasThis = false
                    when (option) {
                        WhatWasThis.LOAN -> viewModel.showMarkAsLoanSheet()
                        WhatWasThis.SPLIT -> splitViewModel.openSheet()
                        // Open the editor with the type set, so the existing save path
                        // handles accounts and balances; the user reviews and saves.
                        WhatWasThis.SAVING -> {
                            viewModel.enterEditMode()
                            viewModel.updateTransactionType(TransactionType.INVESTMENT)
                        }
                        // Same as picking Refund under Budget impact; the user picks the category.
                        WhatWasThis.REFUND -> {
                            viewModel.enterEditMode()
                            viewModel.updateBudgetImpactType(BudgetImpactType.DEDUCT_SPENT)
                        }
                        // Pairs the other leg if it arrived, else opens the editor.
                        WhatWasThis.OWN_TRANSFER -> viewModel.answerOwnTransfer()
                    }
                }
            )
        }
    }

    if (showAddToGoal) {
        transaction?.let { txn ->
            AddToGoalSheet(
                transaction = txn,
                goals = goals,
                state = addToGoal,
                onDismiss = ::closeAddToGoal,
                onSave = goalsViewModel::add,
                onCreateGoal = { closeAddToGoal(); onCreateGoal() },
                onEdited = goalsViewModel::clearError,
            )
        }
    }

    // Delete Confirmation Dialog
    if (showDeleteDialog) {
        PennyWiseConfirmDialog(
            title = stringResource(R.string.txn_detail_delete_title),
            message = stringResource(R.string.txn_detail_delete_to_trash),
            icon = Iconax.Trash,
            confirmLabel = stringResource(R.string.txn_detail_action_delete),
            onConfirm = { viewModel.deleteTransaction() },
            dismissLabel = stringResource(R.string.txn_detail_action_cancel),
            onDismiss = { viewModel.hideDeleteDialog() },
            destructive = true,
            confirmEnabled = !isDeleting
        )
    }

    // "Between my accounts" found the other leg: confirm it before both rows change.
    val proposedPartner by viewModel.proposedTransferPartner.collectAsStateWithLifecycle()
    proposedPartner?.let { partner ->
        PennyWiseAlertDialog(
            onDismissRequest = { viewModel.dismissTransferPartner() },
            title = { Text(stringResource(R.string.own_transfer_partner_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.own_transfer_partner_message,
                        partner.formatAmount(),
                        partner.merchantName,
                        partner.dateTime.format(com.pennywiseai.tracker.utils.AppDates.dateTimeFormatter())
                    )
                )
            },
            icon = { Icon(Iconax.Transfer, contentDescription = null) },
            confirmButton = {
                ConnectedButtonPair(
                    dismissLabel = stringResource(R.string.own_transfer_partner_decline),
                    onDismiss = { viewModel.declineTransferPartner() },
                    confirmLabel = stringResource(R.string.own_transfer_partner_confirm),
                    onConfirm = { viewModel.confirmTransferPartner() }
                )
            }
        )
    }

    // Group Bottom Sheet
    if (showGroupSheet) {
        TxnDetailGroupSheet(
            currentGroup = currentGroup,
            availableGroups = availableGroups,
            onDismiss = { viewModel.hideGroupSheet() },
            onAddToGroup = { groupId -> viewModel.addToGroup(groupId) },
            onRemoveFromGroup = { viewModel.removeFromGroup() },
            onCreateGroup = { name, note -> viewModel.createGroupAndAdd(name, note) }
        )
    }

    // Mark as Loan Bottom Sheet
    if (showMarkAsLoanSheet) {
        val txType = transaction?.transactionType
        val inferredDirection = if (txType == TransactionType.INCOME) LoanDirection.BORROWED else LoanDirection.LENT
        TxnDetailMarkAsLoanSheet(
            transactionAmount = transaction?.amount ?: BigDecimal.ZERO,
            transactionCurrency = transaction?.currency ?: "INR",
            direction = inferredDirection,
            recentPersonNames = recentPersonNames,
            onDismiss = { viewModel.hideMarkAsLoanSheet() },
            onConfirm = { personName, note, loanAmount ->
                viewModel.createLoanFromTransaction(personName, inferredDirection, note, loanAmount)
            }
        )
    }

    // A repayment beyond what's owed: ask what the extra is
    loanOverflowPrompt?.let { prompt ->
        LoanOverflowDialog(
            personName = prompt.personName,
            youPaid = prompt.youPaid,
            extra = prompt.extra,
            currency = prompt.currency,
            onCountAsOwn = { viewModel.resolveLoanOverflow(LoanOverflow.COUNT_AS_OWN) },
            onFlipDebt = { viewModel.resolveLoanOverflow(LoanOverflow.FLIP_DEBT) },
            onDismiss = { viewModel.dismissLoanOverflow() }
        )
    }

    // Unmark-as-loan confirmation (#444)
    if (showUnmarkLoanConfirm) {
        // Unmarking the bill that turned a loan around can turn it back (keep).
        val reversal = unlinkReversal
        val reversalLoan = loan
        val keepText = if (reversal != null && reversalLoan != null) {
            val amount = CurrencyFormatter.formatCurrency(reversal, reversalLoan.currency)
            // The loan turns the other way: a lent loan becomes money you owe.
            if (reversalLoan.direction == LoanDirection.LENT) {
                stringResource(R.string.txn_detail_unmark_loan_keep_you_owe, reversalLoan.personName, amount)
            } else {
                stringResource(R.string.txn_detail_unmark_loan_keep_owes_you, reversalLoan.personName, amount)
            }
        } else {
            null
        }
        PennyWiseAlertDialog(
            onDismissRequest = { showUnmarkLoanConfirm = false },
            icon = { Icon(Iconax.Transfer, contentDescription = null) },
            title = { Text(stringResource(R.string.txn_detail_unmark_loan_title)) },
            text = {
                Text(
                    if (keepText != null) {
                        stringResource(R.string.txn_detail_unmark_loan_reversal_message)
                    } else {
                        stringResource(R.string.txn_detail_unmark_loan_message)
                    }
                )
            },
            confirmButton = {
                Column(horizontalAlignment = Alignment.End) {
                    if (keepText != null) {
                        TextButton(onClick = {
                            showUnmarkLoanConfirm = false
                            viewModel.unlinkLoan(keepReversal = true)
                        }, shapes = ButtonDefaults.shapes()) { Text(keepText) }
                    }
                    // Red: with no other linked transactions, the loan is deleted too.
                    TextButton(
                        onClick = {
                            showUnmarkLoanConfirm = false
                            viewModel.unlinkLoan()
                        },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        shapes = ButtonDefaults.shapes()
                    ) {
                        Text(
                            stringResource(
                                if (keepText != null) R.string.txn_detail_unmark_loan_only else R.string.txn_detail_unmark_loan_confirm
                            )
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showUnmarkLoanConfirm = false }) {
                    Text(stringResource(R.string.txn_detail_action_cancel))
                }
            }
        )
    }

    // Full-screen Receipt Dialog
    if (showFullScreenReceipt && receiptUri != null) {
        Dialog(
            onDismissRequest = { viewModel.hideFullScreenReceipt() },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim)
            ) {
                AsyncImage(
                    model = receiptUri,
                    contentDescription = stringResource(R.string.txn_detail_receipt_full_screen),
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(Spacing.md),
                    contentScale = ContentScale.Fit
                )
                FilledIconButton(
                    onClick = { viewModel.hideFullScreenReceipt() },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(Spacing.md)
                        .statusBarsPadding(),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.scrim.copy(alpha = Dimensions.Alpha.medium),
                        contentColor = Color.White
                    ),
                    shapes = IconButtonDefaults.shapes()
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.txn_detail_close))
                }
            }
        }
    }
}

/** The tonal "more" button in the top bar, with the actions that don't deserve their own button. */
@Composable
private fun TransactionOverflowMenu(
    onAddToGroup: () -> Unit,
    onAddToGoal: () -> Unit,
    @androidx.annotation.StringRes splitLabel: Int?,
    onSplit: () -> Unit,
    onMarkReimbursable: (() -> Unit)?,
    splitBlocked: com.pennywiseai.tracker.presentation.split.BillBlock?,
    reimburseBlocked: com.pennywiseai.tracker.presentation.split.BillBlock?,
    related: @Composable (dismiss: () -> Unit) -> Unit,
    onDuplicate: () -> Unit,
    onHistory: () -> Unit,
    onDelete: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        PeopleTonalActionButton(
            onClick = { expanded = true },
            icon = Icons.Rounded.MoreVert,
            contentDescription = stringResource(R.string.txn_detail_more_actions)
        )
        PennyWiseDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            related { expanded = false }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.txn_detail_menu_add_to_group)) },
                leadingIcon = { Icon(Iconax.Folder2, contentDescription = null) },
                onClick = {
                    expanded = false
                    onAddToGroup()
                }
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.goal_add_to_goal)) },
                leadingIcon = { Icon(Iconax.WalletMoney, contentDescription = null) },
                onClick = {
                    expanded = false
                    onAddToGoal()
                }
            )
            if (splitLabel != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(splitLabel)) },
                    leadingIcon = { Icon(Iconax.Split, contentDescription = null) },
                    onClick = {
                        expanded = false
                        onSplit()
                    }
                )
            } else if (splitBlocked != null) {
                com.pennywiseai.tracker.presentation.split.BlockedMenuItem(
                    stringResource(R.string.split_menu_split), Iconax.Split, splitBlocked.splitReason
                )
            }
            if (onMarkReimbursable != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.reimburse_menu_mark)) },
                    leadingIcon = { Icon(Iconax.ReceiptItem, contentDescription = null) },
                    onClick = {
                        expanded = false
                        onMarkReimbursable()
                    }
                )
            } else if (reimburseBlocked != null) {
                com.pennywiseai.tracker.presentation.split.BlockedMenuItem(
                    stringResource(R.string.reimburse_menu_mark), Iconax.ReceiptItem, reimburseBlocked.reimburseReason
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.txn_detail_menu_duplicate)) },
                leadingIcon = { Icon(Iconax.Copy, contentDescription = null) },
                onClick = {
                    expanded = false
                    onDuplicate()
                }
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.history_tx_title)) },
                leadingIcon = { Icon(Iconax.History, contentDescription = null) },
                onClick = {
                    expanded = false
                    onHistory()
                }
            )
            HorizontalDivider()
            DropdownMenuItem(
                text = {
                    Text(
                        stringResource(R.string.txn_detail_action_delete),
                        color = MaterialTheme.colorScheme.error
                    )
                },
                leadingIcon = {
                    Icon(
                        Iconax.Trash,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error
                    )
                },
                onClick = {
                    expanded = false
                    onDelete()
                }
            )
        }
    }
}

/** A "More from"/"More in" link: one line, since a merchant's name can be long. */
@Composable
private fun RelatedMenuItem(text: String, icon: ImageVector, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { Icon(icon, contentDescription = null) },
        onClick = onClick
    )
}

@Composable
private fun TransactionDetailContent(
    transaction: TransactionEntity,
    isEditMode: Boolean,
    settled: Boolean,
    applyToAllFromMerchant: Boolean,
    updateExistingTransactions: Boolean,
    existingTransactionCount: Int,
    viewModel: TransactionDetailViewModel,
    accountPrimaryCurrency: String,
    convertedAmount: BigDecimal?,
    splits: List<SplitItem>,
    showSplitEditor: Boolean,
    hasSplits: Boolean,
    loan: LoanEntity?,
    canMarkAsLoan: Boolean,
    onNavigateToLoanDetail: (Long) -> Unit,
    onUnmarkLoanClick: () -> Unit,
    accountProfileId: Long?,
    hazeState: HazeState,
    paddingValues: PaddingValues,
    towardGoals: @Composable () -> Unit = {},
    splitWith: @Composable () -> Unit = {},
    whatWasThis: @Composable () -> Unit = {},
    onCategoryClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    // Bring the avatar back into view so the user actually sees the check.
    val scrollSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    LaunchedEffect(settled) {
        if (settled) scrollState.animateScrollTo(0, scrollSpec)
    }

    // Content scrolls beneath the large top bar (hence the haze source), so the
    // bar's height is added as top padding inside the scroll area.
    Column(
        modifier = modifier
            .fillMaxSize()
            .hazeSource(hazeState)
            .background(MaterialTheme.colorScheme.background)
            .overScrollVertical()
            .imePadding()
            .verticalScroll(
                state = scrollState,
                flingBehavior = rememberOverscrollFlingBehavior { scrollState }
            )
            .padding(horizontal = Dimensions.Padding.content)
            .padding(
                top = Dimensions.Padding.content + paddingValues.calculateTopPadding(),
                bottom = paddingValues.calculateBottomPadding() + Spacing.Layout.scrollBottomPadding
            )
    ) {
        if (isEditMode) {
            TxnDetailEditForm(
                transaction = transaction,
                applyToAllFromMerchant = applyToAllFromMerchant,
                updateExistingTransactions = updateExistingTransactions,
                existingTransactionCount = existingTransactionCount,
                accountProfileId = accountProfileId,
                viewModel = viewModel,
                splits = splits,
                showSplitEditor = showSplitEditor
            )
        } else {
            TxnDetailReadOnlyBody(
                transaction = transaction,
                settled = settled,
                primaryCurrency = accountPrimaryCurrency,
                convertedAmount = convertedAmount,
                viewModel = viewModel,
                splits = splits,
                hasSplits = hasSplits,
                loan = loan,
                canMarkAsLoan = canMarkAsLoan,
                onNavigateToLoanDetail = onNavigateToLoanDetail,
                onUnmarkLoanClick = onUnmarkLoanClick,
                accountProfileId = accountProfileId,
                towardGoals = towardGoals,
                splitWith = splitWith,
                whatWasThis = whatWasThis,
                onCategoryClick = onCategoryClick
            )
        }
    }
}

@androidx.annotation.StringRes
internal fun transactionTypeLabel(type: TransactionType): Int = when (type) {
    TransactionType.INCOME -> R.string.txn_type_income
    TransactionType.EXPENSE -> R.string.txn_type_expense
    TransactionType.CREDIT -> R.string.txn_type_credit
    TransactionType.TRANSFER -> R.string.txn_type_transfer
    TransactionType.INVESTMENT -> R.string.txn_type_investment
}

/**
 * The account an edit field's [accountNumber] (and [bankName]) refers to (#876).
 * Same bank and number first; failing that, the one account with that number.
 * The number must match whole — a short or empty last-4 used to suffix-match
 * every account, so picking HDFC ••1155 could show some other account.
 */
internal fun List<TransactionDetailViewModel.AccountInfo>.matchFor(
    accountNumber: String?,
    bankName: String?
): TransactionDetailViewModel.AccountInfo? {
    // A blank number names an account only together with its bank: a Cash
    // account added without a number is ("Cash", "") (#913).
    if (accountNumber.isNullOrBlank()) {
        return if (accountNumber != null && bankName != null) find { it.accountLast4 == accountNumber && it.bankName == bankName } else null
    }
    val sameNumber = filter {
        it.accountLast4 == accountNumber ||
            (it.accountLast4.length >= 4 && accountNumber.endsWith(it.accountLast4))
    }
    return bankName?.let { bank -> sameNumber.find { it.bankName == bank } } ?: sameNumber.singleOrNull()
}
