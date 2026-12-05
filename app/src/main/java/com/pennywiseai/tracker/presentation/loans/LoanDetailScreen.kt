package com.pennywiseai.tracker.presentation.loans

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.entity.LoanDirection
import com.pennywiseai.tracker.data.database.entity.LoanEntity
import com.pennywiseai.tracker.data.database.entity.LoanStatus
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionType
import com.pennywiseai.tracker.domain.loan.LoanMath
import com.pennywiseai.tracker.domain.loan.LoanOverflow
import com.pennywiseai.tracker.presentation.accounts.AccountMenuItem
import com.pennywiseai.tracker.presentation.people.LiftedHeaderAvatarSize
import com.pennywiseai.tracker.presentation.people.PeopleExtendedFab
import com.pennywiseai.tracker.presentation.people.PeopleTonalActionButton
import com.pennywiseai.tracker.ui.components.AmountText
import com.pennywiseai.tracker.ui.components.FormSheetButtons
import com.pennywiseai.tracker.ui.components.IdentityAvatar
import com.pennywiseai.tracker.ui.components.LoanOverflowDialog
import com.pennywiseai.tracker.ui.components.PennyWiseDropdownMenu
import com.pennywiseai.tracker.ui.components.PennyWiseFormSheet
import com.pennywiseai.tracker.ui.components.PennyWiseScaffold
import com.pennywiseai.tracker.ui.components.RoundedField
import com.pennywiseai.tracker.ui.components.SubtitleTag
import com.pennywiseai.tracker.ui.components.cards.BudgetProgressTrack
import com.pennywiseai.tracker.ui.components.cards.GlassCard
import com.pennywiseai.tracker.ui.components.cards.IconTile
import com.pennywiseai.tracker.ui.components.cards.ListItemCardV2
import com.pennywiseai.tracker.ui.components.cards.ListItemPosition
import com.pennywiseai.tracker.ui.components.cards.SectionHeaderV2
import com.pennywiseai.tracker.ui.components.cards.toShape
import com.pennywiseai.tracker.ui.components.orSupporting
import com.pennywiseai.tracker.ui.components.pennyWiseWideButtonColors
import com.pennywiseai.tracker.ui.components.rememberAmountEntry
import com.pennywiseai.tracker.ui.components.rememberFabStackVisible
import com.pennywiseai.tracker.ui.effects.overScrollVertical
import com.pennywiseai.tracker.ui.effects.rememberOverscrollFlingBehavior
import com.pennywiseai.tracker.ui.icons.iconax.DocumentText2
import com.pennywiseai.tracker.ui.icons.iconax.Edit2
import com.pennywiseai.tracker.ui.icons.iconax.ExportArrow01
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.ImportArrow01
import com.pennywiseai.tracker.ui.icons.iconax.ReceiptItem
import com.pennywiseai.tracker.ui.icons.iconax.RefreshArrow01
import com.pennywiseai.tracker.ui.icons.iconax.Trash
import com.pennywiseai.tracker.ui.text.withCommittedText
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.PennyWiseText
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.ui.theme.expense
import com.pennywiseai.tracker.ui.theme.income
import com.pennywiseai.tracker.utils.AppDates
import com.pennywiseai.tracker.utils.CurrencyFormatter
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LoanDetailScreen(
    onNavigateBack: () -> Unit = {},
    onNavigateToTransactionDetail: (Long) -> Unit = {},
    viewModel: LoanDetailViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val hazeState = remember { HazeState() }
    val lazyListState = rememberLazyListState()
    // The record-payment button carries its label only while the list is at the top.
    val fabExpanded by remember { derivedStateOf { lazyListState.firstVisibleItemIndex == 0 } }
    val fabVisible by rememberFabStackVisible(lazyListState, overRows = false)

    LaunchedEffect(uiState.isDeleted) {
        if (uiState.isDeleted) onNavigateBack()
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    LaunchedEffect(uiState.repaymentFailed) {
        if (uiState.repaymentFailed) {
            viewModel.repaymentFailureShown()
            snackbarHostState.showSnackbar(context.getString(R.string.loan_detail_record_payment_failed))
        }
    }

    val loan = uiState.loan

    PennyWiseScaffold(
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        title = loan?.personName ?: stringResource(R.string.loan_detail_title_fallback),
        onNavigateBack = onNavigateBack,
        backContentDescription = stringResource(R.string.accounts_back),
        actions = {
            if (loan != null) {
                LoanOverflowMenu(
                    loan = loan,
                    onSetExpectedReturn = { viewModel.showEditAmountDialog() },
                    onSettle = { viewModel.showSettleDialog() },
                    onReopen = { viewModel.reopenLoan() },
                    onDelete = { viewModel.showDeleteDialog() },
                )
            }
        },
        hazeState = hazeState,
        floatingActionButton = {
            // Shown only at the end of the list, where its bottom padding leaves room,
            // so it never rests on a row's amount or control.
            AnimatedVisibility(
                visible = loan?.status == LoanStatus.ACTIVE && fabVisible,
                enter = fadeIn() + scaleIn(),
                exit = fadeOut() + scaleOut(),
            ) {
                PeopleExtendedFab(
                    label = stringResource(R.string.loan_detail_record_payment),
                    onClick = { viewModel.showRecordPayment() },
                    expanded = fabExpanded,
                )
            }
        }
    ) { paddingValues ->
        if (uiState.isLoading || loan == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(paddingValues),
                contentAlignment = Alignment.Center
            ) {
                LoadingIndicator()
            }
            return@PennyWiseScaffold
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
                bottom = paddingValues.calculateBottomPadding() + Dimensions.Component.fabScrollClearance
            ),
            // History rows sit 2dp apart as one connected list; the hero and the
            // section header carry their own spacing.
            verticalArrangement = Arrangement.spacedBy(Spacing.Layout.groupedListGap),
            flingBehavior = rememberOverscrollFlingBehavior { lazyListState }
        ) {
            item(key = "hero") {
                LoanHeroCard(
                    loan = loan,
                    personColor = uiState.personColor,
                    onSettle = { viewModel.showSettleDialog() },
                    onReopen = { viewModel.reopenLoan() },
                    modifier = Modifier.padding(bottom = Dimensions.Padding.content),
                )
            }

            // Transaction history
            item(key = "history-header") {
                SectionHeaderV2(
                    title = stringResource(R.string.loan_detail_history),
                    modifier = Modifier.padding(bottom = Spacing.Layout.headerToContent),
                )
            }

            if (uiState.linkedTransactions.isEmpty()) {
                item(key = "history-empty") { LoanHistoryEmpty() }
            } else {
                itemsIndexed(uiState.linkedTransactions, key = { _, txn -> txn.id }) { index, txn ->
                    // Principal flows the loan's way (LENT→money out, BORROWED→money in).
                    val isOriginal = LoanMath.isPrincipal(loan.direction, txn.transactionType)
                    LoanTransactionItem(
                        transaction = txn,
                        isOriginal = isOriginal,
                        position = ListItemPosition.from(index, uiState.linkedTransactions.size),
                        onClick = { onNavigateToTransactionDetail(txn.id) }
                    )
                }
            }
        }
    }

    if (uiState.showSettleDialog) {
        SettleLoanDialog(
            onConfirm = { viewModel.settleLoan() },
            onDismiss = { viewModel.hideSettleDialog() },
        )
    }

    if (uiState.showEditAmountDialog && loan != null) {
        var editAmount by remember { mutableStateOf(loan.originalAmount.toPlainString()) }
        PennyWiseFormSheet(
            onDismissRequest = { viewModel.hideEditAmountDialog() },
            title = stringResource(R.string.loan_detail_expected_return_title),
            actions = {
                FormSheetButtons(
                    dismissText = stringResource(R.string.accounts_action_cancel),
                    confirmText = stringResource(R.string.accounts_action_save),
                    onConfirm = withCommittedText {
                        editAmount.toBigDecimalOrNull()?.let { viewModel.updateLoanAmount(it) }
                    },
                    confirmEnabled = editAmount.toBigDecimalOrNull()?.let { it > java.math.BigDecimal.ZERO } == true
                )
            }
        ) {
            // The sheet already pads for the keyboard, so the dialog host (no IME padding) fits here.
            val entry = rememberAmountEntry(
                editAmount,
                { value ->
                    if (value.isEmpty() || value.matches(Regex("^\\d*\\.?\\d*$"))) {
                        editAmount = value
                    }
                },
                loan.currency
            )
            val sum = entry.sumHint
            TextField(
                state = entry.state,
                inputTransformation = entry.inputTransformation,
                label = { Text(stringResource(R.string.loan_detail_expected_return_label)) },
                prefix = { Text(CurrencyFormatter.getCurrencySymbol(loan.currency)) },
                isError = sum?.isError == true,
                supportingText = sum.orSupporting(),
                lineLimits = TextFieldLineLimits.SingleLine,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth().then(entry.modifier),
                shape = RoundedField.shape,
                // The sheet itself is surfaceContainerLow; a higher fill keeps the field visible.
                colors = RoundedField.colors(MaterialTheme.colorScheme.surfaceContainerHighest)
            )
        }
    }

    if (uiState.showDeleteDialog) {
        DeleteLoanDialog(
            onConfirm = { viewModel.deleteLoan() },
            onDismiss = { viewModel.hideDeleteDialog() },
        )
    }

    // Record Payment bottom sheet
    if (uiState.showRecordPaymentSheet && loan != null) {
        RecordPaymentBottomSheet(
            personName = loan.personName,
            remainingAmount = loan.remainingAmount,
            currency = loan.currency,
            recentUnlinkedTransactions = uiState.recentUnlinkedTransactions,
            onDismiss = { viewModel.hideRecordPayment() },
            onLinkTransaction = { viewModel.linkTransactionAsRepayment(it) },
            onManualPayment = { viewModel.recordManualRepayment(it) }
        )
    }

    uiState.overflowPrompt?.let { prompt ->
        LoanOverflowDialog(
            personName = prompt.personName,
            youPaid = prompt.youPaid,
            extra = prompt.extra,
            currency = prompt.currency,
            onCountAsOwn = { viewModel.resolveOverflow(LoanOverflow.COUNT_AS_OWN) },
            onFlipDebt = { viewModel.resolveOverflow(LoanOverflow.FLIP_DEBT) },
            onDismiss = { viewModel.dismissOverflow() }
        )
    }
}

/** The tonal "more" button in the top bar with the loan's actions. */
@Composable
private fun LoanOverflowMenu(
    loan: LoanEntity,
    onSetExpectedReturn: () -> Unit,
    onSettle: () -> Unit,
    onReopen: () -> Unit,
    onDelete: () -> Unit,
) {
    var showMenu by remember { mutableStateOf(false) }
    Box {
        PeopleTonalActionButton(
            onClick = { showMenu = true },
            icon = Icons.Rounded.MoreVert,
            contentDescription = stringResource(R.string.loan_detail_more),
        )
        PennyWiseDropdownMenu(
            expanded = showMenu,
            onDismissRequest = { showMenu = false },
        ) {
            if (loan.status == LoanStatus.ACTIVE) {
                AccountMenuItem(
                    text = stringResource(R.string.loan_detail_menu_set_expected_return),
                    icon = Iconax.Edit2,
                    onClick = { showMenu = false; onSetExpectedReturn() },
                )
                AccountMenuItem(
                    text = stringResource(R.string.loan_detail_settle),
                    icon = Icons.Rounded.CheckCircle,
                    onClick = { showMenu = false; onSettle() },
                )
            } else {
                AccountMenuItem(
                    text = stringResource(R.string.loan_detail_menu_reopen),
                    icon = Iconax.RefreshArrow01,
                    onClick = { showMenu = false; onReopen() },
                )
            }
            AccountMenuItem(
                text = stringResource(R.string.accounts_action_delete),
                icon = Iconax.Trash,
                onClick = { showMenu = false; onDelete() },
                destructive = true,
            )
        }
    }
}

/**
 * The loan at a glance, drawn as Cashiro's person header — straight on the
 * page, no card: the lifted avatar, the direction tag, how much is still open
 * and of what, the repayment track, then the action row (Settle beside a
 * status chip, or Reopen once settled) and the note.
 */
@Composable
private fun LoanHeroCard(
    loan: LoanEntity,
    personColor: String?,
    onSettle: () -> Unit,
    onReopen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val directionColor = loanDirectionColor(loan.direction)
    val settled = loan.status == LoanStatus.SETTLED
    val progress = loanRepaidFraction(loan)
    val statusColor = if (settled) scheme.onSurfaceVariant else directionColor
    val actionShape = RoundedCornerShape(Dimensions.CornerRadius.card)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.smd),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        IdentityAvatar(name = loan.personName, size = LiftedHeaderAvatarSize, colorHex = personColor)
        SubtitleTag(
            text = stringResource(
                if (loan.direction == LoanDirection.LENT) {
                    R.string.loans_direction_lent
                } else {
                    R.string.loans_direction_borrowed
                },
            ),
            color = directionColor,
            modifier = Modifier.padding(top = Spacing.xs),
        )

        AmountText(
            text = CurrencyFormatter.formatCurrency(loan.remainingAmount, loan.currency),
            style = PennyWiseText.heroAmount,
            color = if (settled) scheme.onSurfaceVariant else directionColor,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = if (settled) {
                stringResource(R.string.loans_status_settled)
            } else {
                stringResource(
                    R.string.loan_detail_remaining_of,
                    CurrencyFormatter.formatCurrency(loan.originalAmount, loan.currency),
                )
            },
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurface.copy(alpha = Dimensions.Alpha.subtitle),
        )

        if (!settled) {
            // Repaid so far, in the loan's own direction colour: a borrowed
            // loan is a debt, never a green "good" bar.
            BudgetProgressTrack(
                progress = progress,
                color = directionColor,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = Spacing.xs),
            )
        }

        // Cashiro's action row: the primary action beside a washed status chip.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = Spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(Spacing.smd),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (settled) {
                FilledTonalButton(
                    onClick = onReopen,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = Dimensions.Component.minTouchTarget),
                    shape = actionShape,
                ) {
                    Text(
                        text = stringResource(R.string.loan_detail_menu_reopen),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }
            } else {
                Button(
                    colors = pennyWiseWideButtonColors(),
                    onClick = onSettle,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = Dimensions.Component.minTouchTarget),
                    shape = actionShape,
                ) {
                    Text(
                        text = stringResource(R.string.loan_detail_settle),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            // Status as plain coloured text: a filled pill beside the button read
            // as a second button.
            Text(
                text = if (settled) {
                    stringResource(R.string.loans_status_settled)
                } else {
                    stringResource(R.string.loan_detail_percent_repaid, (progress * 100).toInt())
                },
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = statusColor,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = Spacing.sm),
            )
        }

        // The note captured in "mark as loan" had no home until now
        // (#754) — it is the only place the user says what the loan
        // was for, so it sits with the amount rather than below the
        // transaction history. Cashiro shows a person's notes the same way.
        loan.note?.takeIf { it.isNotBlank() }?.let { note ->
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = Spacing.xs),
                shape = actionShape,
                color = scheme.surfaceContainerLow,
            ) {
                // A note glyph says what this box is; bare grey text read as a stray field.
                Row(
                    modifier = Modifier.padding(Spacing.smd),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        imageVector = Iconax.DocumentText2,
                        contentDescription = stringResource(R.string.account_options_note_label),
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(Dimensions.Icon.small),
                    )
                    Text(
                        text = CurrencyFormatter.maskAmountsIn(note),
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurface,
                    )
                }
            }
        }
    }
}

/** Cashiro's empty-transactions card, for a loan with no history yet. */
@Composable
private fun LoanHistoryEmpty(modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    GlassCard(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            Icon(
                imageVector = Iconax.ReceiptItem,
                contentDescription = null,
                modifier = Modifier
                    .padding(bottom = Spacing.smd)
                    .size(Dimensions.Icon.avatarLarge),
                tint = scheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.loan_detail_history_empty_title),
                style = MaterialTheme.typography.bodyLarge,
                color = scheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.loan_detail_history_empty_description),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun LoanTransactionItem(
    transaction: TransactionEntity,
    isOriginal: Boolean,
    position: ListItemPosition,
    onClick: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    // Color reflects the actual money flow: red = money out, green = money in.
    // Every type but INCOME is money out, as in the loan's own math (#876).
    val moneyIn = transaction.transactionType == TransactionType.INCOME
    val color = if (moneyIn) scheme.income else scheme.expense
    val sign = if (moneyIn) "+" else "-"
    val icon = if (moneyIn) Iconax.ImportArrow01 else Iconax.ExportArrow01
    val date = transaction.dateTime.format(AppDates.dateFormatter())
    val originalLabel = stringResource(R.string.loan_detail_original_chip)
    val note = transaction.description?.takeIf { it.isNotBlank() }?.let(CurrencyFormatter::maskAmountsIn)

    ListItemCardV2(
        // Every row is with the same person (the page title): name the movement instead.
        title = stringResource(if (moneyIn) R.string.loan_detail_row_received else R.string.loan_detail_row_paid),
        // One sentence for accessibility; the tag below is its visual form.
        subtitle = listOfNotNull(date, originalLabel.takeIf { isOriginal }, note).joinToString(", "),
        // Show the portion assigned to this loan, not the full transaction
        // amount — matches how the loan total is computed (#681).
        amount = CurrencyFormatter.signed(sign, CurrencyFormatter.formatCurrency(transaction.loanContribution ?: transaction.amount, transaction.currency)),
        amountColor = color,
        leadingContent = {
            IconTile(
                icon = icon,
                containerColor = color.copy(alpha = Dimensions.Alpha.tonalIconContainer),
                contentColor = color,
                size = Dimensions.Icon.list,
                glyphSize = Dimensions.Icon.inline,
            )
        },
        shape = position.toShape(),
        onClick = onClick,
        subtitleContent = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = date,
                        style = PennyWiseText.metadata,
                        color = scheme.onSurfaceVariant,
                    )
                    if (isOriginal) {
                        SubtitleTag(text = originalLabel, color = scheme.primary)
                    }
                }
                // This transaction's own note, not the loan's (#876).
                note?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
    )
}
