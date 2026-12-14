package com.pennywiseai.tracker.presentation.accounts

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.entity.AccountBalanceEntity
import com.pennywiseai.tracker.data.repository.CardRewardsRepository
import com.pennywiseai.tracker.presentation.accounts.rewards.AnnualFeeDialogHost
import com.pennywiseai.tracker.presentation.accounts.rewards.CardRewardsViewModel
import com.pennywiseai.tracker.ui.components.PennyWiseConfirmDialog
import com.pennywiseai.tracker.utils.CurrencyFormatter
import kotlinx.coroutines.launch
import java.math.BigDecimal

/** What the account page's menu can open over the page. */
private enum class AccountPageDialog { EDIT, BALANCE, DELETE, ALIAS, LOW_BALANCE, STATEMENT_DAY, ANNUAL_FEE }

/**
 * The account page's "…" menu: the actions the account's card has on Manage accounts
 * ([BankAccountMenuItems], [CreditCardMenuItems]), with the sheets and dialogs they open.
 *
 * Renaming the bank or deleting the account takes this page's account away: [onRenamed]
 * and [onDeleted] run once that is saved, not before, as leaving the page ends [viewModel]'s work.
 */
@Composable
internal fun AccountPageMenu(
    account: AccountBalanceEntity,
    snackbarHostState: SnackbarHostState,
    onViewHistory: () -> Unit,
    onPickRewardsCard: () -> Unit,
    onRenamed: (bankName: String) -> Unit,
    onDeleted: () -> Unit,
    rewardsViewModel: CardRewardsViewModel,
    viewModel: ManageAccountsViewModel,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val pendingReassign by viewModel.pendingProfileReassign.collectAsStateWithLifecycle()
    val rewardsByAccount by rewardsViewModel.rewardsByAccount.collectAsStateWithLifecycle()
    var dialog by remember { mutableStateOf<AccountPageDialog?>(null) }
    val closeDialog = { dialog = null }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val undoLabel = stringResource(R.string.manage_accounts_undo)
    val bankName = account.bankName
    val last4 = account.accountLast4
    val isIgnored = remember(uiState.hiddenAccounts, bankName, last4) { viewModel.isAccountHidden(bankName, last4) }
    val announceWithUndo: (Int, () -> Unit) -> Unit = { message, undo ->
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                message = context.getString(message, account.displayLabel),
                actionLabel = undoLabel,
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) undo()
        }
    }

    // Set while a save that moves or removes this account is running.
    var afterSave by remember { mutableStateOf<(() -> Unit)?>(null) }
    val runAfterSave by rememberUpdatedState(afterSave)
    LaunchedEffect(uiState.successMessage) {
        if (uiState.successMessage != null) {
            runAfterSave?.invoke()
            afterSave = null
        }
    }
    val errorText = uiState.errorMessage?.asString()
    LaunchedEffect(uiState.errorMessage) {
        if (errorText != null) {
            afterSave = null
            snackbarHostState.showSnackbar(errorText)
        }
    }

    AccountMoreMenu(modifier = modifier) { closeMenu ->
        val onToggleTracking = {
            viewModel.toggleAccountVisibility(bankName, last4)
            if (!isIgnored) {
                announceWithUndo(R.string.manage_accounts_ignored_snackbar) {
                    if (viewModel.isAccountHidden(bankName, last4)) viewModel.toggleAccountVisibility(bankName, last4)
                }
            }
        }
        val options = AccountMenuOptions(
            onToggleNetWorth = { viewModel.setIncludeInNetWorth(bankName, last4, !account.includeInNetWorth) },
            onHide = {
                viewModel.setAccountHidden(bankName, last4, true)
                announceWithUndo(R.string.account_options_hidden_snackbar) {
                    viewModel.setAccountHidden(bankName, last4, false)
                }
            },
            onArchive = {
                viewModel.setAccountArchived(bankName, last4, true)
                announceWithUndo(R.string.account_options_archived_snackbar) {
                    viewModel.setAccountArchived(bankName, last4, false)
                }
            },
            // Card bills has its own button beside this menu.
            onAnnualFee = if (account.isCreditCard) ({ dialog = AccountPageDialog.ANNUAL_FEE }) else null,
            onRestore = {
                if (account.isHidden) viewModel.setAccountHidden(bankName, last4, false)
                if (account.isArchived) viewModel.setAccountArchived(bankName, last4, false)
            },
        )
        val onEdit = { dialog = AccountPageDialog.EDIT }
        // A manual account's balance is part of Edit, as on its card.
        val onUpdateBalance = if (account.sourceType == "MANUAL") null else ({ dialog = AccountPageDialog.BALANCE })
        val onDelete = { dialog = AccountPageDialog.DELETE }
        if (account.isCreditCard) {
            CreditCardMenuItems(
                card = account,
                isIgnored = isIgnored,
                closeMenu = closeMenu,
                onEdit = onEdit,
                onViewHistory = onViewHistory,
                onToggleVisibility = onToggleTracking,
                options = options,
                onPickRewardsCard = onPickRewardsCard,
                onStatementDay = { dialog = AccountPageDialog.STATEMENT_DAY },
                onDelete = onDelete,
                onUpdateBalance = onUpdateBalance,
            )
        } else {
            BankAccountMenuItems(
                account = account,
                isIgnored = isIgnored,
                closeMenu = closeMenu,
                onEdit = onEdit,
                onViewHistory = onViewHistory,
                onToggleVisibility = onToggleTracking,
                options = options,
                onSetProfile = { viewModel.setAccountProfile(bankName, last4, it) },
                onRename = { dialog = AccountPageDialog.ALIAS },
                onLowBalanceAlert = { dialog = AccountPageDialog.LOW_BALANCE },
                onDelete = onDelete,
                onUpdateBalance = onUpdateBalance,
            )
        }
    }

    val currencyCode = CurrencyFormatter.resolveAccountCurrency(account.sourceType, account.currency, bankName)
    when (dialog) {
        null -> Unit
        AccountPageDialog.EDIT -> {
            // The account as it was opened: a balance landing from a message meanwhile mustn't reset the form.
            val target = remember { account }
            var editedOptions by remember { mutableStateOf<AccountOptionsEdit?>(null) }
            EditAccountSheet(
                account = target,
                onDismiss = closeDialog,
                onConfirm = { newBankName, newBalance, newCreditLimit, newCurrency, newType ->
                    snackbarHostState.currentSnackbarData?.dismiss()
                    if (newBankName != target.bankName) afterSave = { onRenamed(newBankName) }
                    viewModel.editAccount(
                        oldBankName = target.bankName,
                        accountLast4 = target.accountLast4,
                        newBankName = newBankName,
                        newBalance = newBalance,
                        newCreditLimit = newCreditLimit,
                        newType = newType,
                        newCurrency = newCurrency,
                        options = editedOptions,
                    )
                    closeDialog()
                },
                groupNames = accountGroupNames(uiState.accounts),
                onOptionsChange = { editedOptions = it },
                rewardsCardName = rewardsByAccount[CardRewardsRepository.key(bankName, last4)]
                    ?.let { it.catalogCard?.name ?: stringResource(R.string.card_picker_field_custom) },
                onPickRewardsCard = onPickRewardsCard,
            )
        }
        AccountPageDialog.BALANCE -> if (account.isCreditCard) {
            UpdateCreditCardDialog(
                bankName = bankName,
                accountLast4 = last4,
                currentOutstanding = account.balance,
                currentLimit = account.creditLimit ?: BigDecimal.ZERO,
                currencyCode = currencyCode,
                onDismiss = closeDialog,
                onConfirm = { newBalance, newLimit ->
                    viewModel.updateCreditCard(bankName, last4, newBalance, newLimit)
                    closeDialog()
                },
            )
        } else {
            UpdateBalanceDialog(
                bankName = bankName,
                accountLast4 = last4,
                currentBalance = account.balance,
                currencyCode = currencyCode,
                onDismiss = closeDialog,
                onConfirm = { newBalance ->
                    viewModel.updateAccountBalance(bankName, last4, newBalance)
                    closeDialog()
                },
            )
        }
        AccountPageDialog.DELETE -> DeleteAccountConfirmDialog(
            bankName = bankName,
            accountLast4 = last4,
            onDismiss = closeDialog,
            onConfirm = {
                afterSave = onDeleted
                viewModel.deleteAccount(bankName, last4)
                closeDialog()
            },
        )
        AccountPageDialog.ALIAS -> AccountAliasDialog(
            currentAlias = account.alias,
            accountLabel = AccountBalanceEntity.accountLabel(bankName, last4),
            onDismiss = closeDialog,
            onConfirm = { alias ->
                viewModel.setAccountAlias(bankName, last4, alias)
                closeDialog()
            },
        )
        AccountPageDialog.LOW_BALANCE -> LowBalanceThresholdDialog(
            currentThreshold = account.lowBalanceThreshold,
            accountLabel = AccountBalanceEntity.accountLabel(bankName, last4),
            currency = currencyCode,
            currentBalance = account.balance,
            onDismiss = closeDialog,
            onConfirm = { threshold ->
                viewModel.setLowBalanceThreshold(bankName, last4, threshold)
                closeDialog()
            },
        )
        AccountPageDialog.STATEMENT_DAY -> StatementDayPickerDialog(
            currentDay = account.statementDay,
            onDismiss = closeDialog,
            onConfirm = { day ->
                viewModel.setStatementDay(bankName, last4, day)
                closeDialog()
            },
        )
        AccountPageDialog.ANNUAL_FEE -> AnnualFeeDialogHost(
            bankName = bankName,
            accountLast4 = last4,
            currency = account.currency,
            viewModel = rewardsViewModel,
            onDismiss = closeDialog,
        )
    }

    // Offer to move existing transactions that carry another profile, as on Manage accounts (#420).
    pendingReassign?.let { pending ->
        PennyWiseConfirmDialog(
            title = stringResource(R.string.manage_accounts_reassign_title),
            message = pluralStringResource(
                R.plurals.manage_accounts_reassign_message,
                pending.transactionCount,
                pending.transactionCount,
            ),
            confirmLabel = stringResource(R.string.manage_accounts_reassign_move),
            onConfirm = { viewModel.applyPendingProfileReassign() },
            dismissLabel = stringResource(R.string.manage_accounts_reassign_keep),
            onDismiss = { viewModel.dismissPendingProfileReassign() },
        )
    }
}
