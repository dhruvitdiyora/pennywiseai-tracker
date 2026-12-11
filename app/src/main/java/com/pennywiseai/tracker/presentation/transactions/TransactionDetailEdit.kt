package com.pennywiseai.tracker.presentation.transactions

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TimePicker
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.entity.BudgetImpactType
import com.pennywiseai.tracker.data.database.entity.ProfileEntity
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionType
import com.pennywiseai.tracker.presentation.add.AddAmountHero
import com.pennywiseai.tracker.presentation.add.AddChoiceChip
import com.pennywiseai.tracker.presentation.add.AddDateCard
import com.pennywiseai.tracker.presentation.add.AddPillSwitcher
import com.pennywiseai.tracker.presentation.add.AddSectionLabel
import com.pennywiseai.tracker.presentation.add.AddTimeCard
import com.pennywiseai.tracker.presentation.add.AmountCalculatorSheet
import com.pennywiseai.tracker.presentation.add.ReceiptPickerSection
import com.pennywiseai.tracker.ui.components.BrandIcon
import com.pennywiseai.tracker.ui.components.CategoryChip
import com.pennywiseai.tracker.ui.components.CategoryEditDialog
import com.pennywiseai.tracker.ui.components.ConnectedButtonPair
import com.pennywiseai.tracker.ui.components.PennyWiseAlertDialog
import com.pennywiseai.tracker.ui.components.PreferenceSwitch
import com.pennywiseai.tracker.ui.components.QuickCategoryPickerSheet
import com.pennywiseai.tracker.ui.components.SplitEditor
import com.pennywiseai.tracker.ui.components.SplitItem
import com.pennywiseai.tracker.ui.components.TagInputField
import com.pennywiseai.tracker.ui.components.cards.GroupedList
import com.pennywiseai.tracker.ui.components.cards.GroupedRow
import com.pennywiseai.tracker.ui.components.cards.ListItemPosition
import com.pennywiseai.tracker.ui.components.cards.toShape
import com.pennywiseai.tracker.ui.components.forPicker
import com.pennywiseai.tracker.ui.components.rememberAmountEntry
import com.pennywiseai.tracker.ui.components.tonalTextFieldColors
import com.pennywiseai.tracker.ui.icons.categoryLabel
import com.pennywiseai.tracker.ui.icons.iconax.Card
import com.pennywiseai.tracker.ui.icons.iconax.Category2
import com.pennywiseai.tracker.ui.icons.iconax.DocumentText2
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.Split
import com.pennywiseai.tracker.ui.icons.iconax.Tag
import com.pennywiseai.tracker.ui.icons.iconax.Wallet3
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.utils.AppDates
import java.math.BigDecimal
import java.time.LocalDateTime

/*
 * The edit-mode form of the Transaction Detail screen. Same fields and the same
 * ViewModel calls as before; only the look changed, to match the Add screen
 * (itself a Cashiro-style form): a big amount hero, choice chips for the type,
 * tonal date / time tiles, and borderless tonal fields grouped into connected
 * blocks whose outer corners are round and whose seams are nearly square.
 */

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun TxnDetailEditForm(
    transaction: TransactionEntity,
    applyToAllFromMerchant: Boolean,
    updateExistingTransactions: Boolean,
    existingTransactionCount: Int,
    accountProfileId: Long?,
    viewModel: TransactionDetailViewModel,
    splits: List<SplitItem>,
    showSplitEditor: Boolean,
    modifier: Modifier = Modifier,
) {
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val isTransfer = transaction.transactionType == TransactionType.TRANSFER
    val isIncome = transaction.transactionType == TransactionType.INCOME

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.smd)
    ) {
        // ── Amount hero ──
        TxnEditAmount(transaction = transaction, viewModel = viewModel)

        // ── Type ──
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            AddSectionLabel(text = stringResource(R.string.add_txn_type_label))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                TransactionType.entries.forEach { type ->
                    AddChoiceChip(
                        selected = transaction.transactionType == type,
                        onClick = { viewModel.updateTransactionType(type) },
                        label = stringResource(transactionTypeLabel(type))
                    )
                }
            }
        }

        // ── Date + time ──
        TxnEditDateTime(
            dateTime = transaction.dateTime,
            onDateTimeChange = { viewModel.updateDateTime(it) }
        )

        // ── Account(s) + category (connected) ──
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(Spacing.Layout.groupedListGap)
        ) {
            if (isTransfer) {
                TxnEditAccountField(
                    accountNumber = transaction.fromAccount,
                    onAccountNumberChange = { viewModel.updateFromAccount(it) },
                    onAccountSelected = { bank, suffix -> viewModel.updateFromAccount(suffix, bank) },
                    bankName = transaction.fromBankName,
                    excludeBankName = transaction.toBankName,
                    viewModel = viewModel,
                    position = ListItemPosition.Top,
                    label = stringResource(R.string.txn_detail_field_from_account),
                    placeholder = stringResource(R.string.txn_detail_field_from_account_placeholder),
                    excludeAccount = transaction.toAccount
                )
                TxnEditAccountField(
                    accountNumber = transaction.toAccount,
                    onAccountNumberChange = { viewModel.updateToAccount(it) },
                    onAccountSelected = { bank, suffix -> viewModel.updateToAccount(suffix, bank) },
                    bankName = transaction.toBankName,
                    excludeBankName = transaction.fromBankName,
                    viewModel = viewModel,
                    position = if (showSplitEditor) ListItemPosition.Bottom else ListItemPosition.Middle,
                    label = stringResource(R.string.txn_detail_field_to_account),
                    placeholder = stringResource(R.string.txn_detail_field_to_account_placeholder),
                    excludeAccount = transaction.fromAccount
                )
            } else {
                TxnEditAccountField(
                    accountNumber = transaction.accountNumber,
                    onAccountNumberChange = { viewModel.updateAccountNumber(it) },
                    onAccountSelected = { bank, suffix -> viewModel.selectAccount(suffix, bank) },
                    // Without the bank, two accounts sharing a number (HDFC ••1155
                    // and a wallet ••1155) were indistinguishable (#876).
                    bankName = transaction.bankName,
                    viewModel = viewModel,
                    position = if (showSplitEditor) ListItemPosition.Single else ListItemPosition.Top,
                    label = stringResource(R.string.txn_detail_field_account),
                    placeholder = stringResource(R.string.txn_detail_field_account_placeholder)
                )
            }

            if (!showSplitEditor) {
                TxnEditCategoryField(
                    selectedCategory = transaction.category,
                    onCategorySelected = { viewModel.updateCategory(it) },
                    isIncomeTransaction = isIncome,
                    viewModel = viewModel,
                    position = ListItemPosition.Bottom
                )
            }
        }

        // ── Split into categories ──
        if (!showSplitEditor && transaction.transactionType in TransactionDetailViewModel.SPLITTABLE_TYPES) {
            FilledTonalButton(
                onClick = { viewModel.enableSplitMode() },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = Dimensions.Component.minTouchTarget),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    contentColor = MaterialTheme.colorScheme.onSurface
                )
            ) {
                Icon(
                    imageVector = Iconax.Split,
                    contentDescription = null,
                    modifier = Modifier.size(Dimensions.Icon.small)
                )
                Spacer(modifier = Modifier.width(Spacing.xs))
                Text(stringResource(R.string.txn_detail_split_into_categories))
            }
        }

        if (showSplitEditor) {
            SplitEditor(
                totalAmount = transaction.amount,
                currency = transaction.currency,
                splits = splits,
                availableCategories = categories.map { it.name },
                onSplitsChanged = { viewModel.updateSplits(it) },
                onRemoveSplits = { viewModel.removeSplits() },
                // SplitEditor insets itself by a gutter, which on top of this
                // screen's own gutter left it narrower than every other block.
                modifier = Modifier.cancelHorizontalInset(Spacing.md)
            )
        }

        // ── Merchant + alias + notes (connected) ──
        TxnEditMerchantFields(transaction = transaction, viewModel = viewModel)

        // ── Tags (create or select existing) ──
        val editTags by viewModel.editableTags.collectAsStateWithLifecycle()
        val allTagNames by viewModel.allTagNames.collectAsStateWithLifecycle()
        TagInputField(
            selectedTags = editTags,
            allTags = allTagNames,
            onAddTag = { viewModel.addTag(it) },
            onRemoveTag = { viewModel.removeTag(it) }
        )
        // #752: mirrors the category checkbox below — saved as a Smart Rule.
        // The rule/mapping keys on the merchant as saved before this edit, so name that one.
        val originalMerchant = viewModel.transaction.collectAsStateWithLifecycle().value?.merchantName
            ?: transaction.merchantName
        if (editTags.isNotEmpty()) {
            val applyTagsToAll by viewModel.applyTagsToAllFromMerchant.collectAsStateWithLifecycle()
            GroupedList {
                TxnEditCheckRow(
                    checked = applyTagsToAll,
                    onToggle = { viewModel.toggleApplyTagsToAllFromMerchant() },
                    text = stringResource(R.string.txn_detail_apply_tags_to_merchant, originalMerchant),
                    position = ListItemPosition.Single
                )
            }
        }

        // ── Apply to merchant / existing ──
        if (!showSplitEditor) {
            GroupedList {
                val hasExisting = existingTransactionCount > 0
                TxnEditCheckRow(
                    checked = applyToAllFromMerchant,
                    onToggle = { viewModel.toggleApplyToAllFromMerchant() },
                    text = stringResource(R.string.txn_detail_apply_category_to_merchant, originalMerchant),
                    position = if (hasExisting) ListItemPosition.Top else ListItemPosition.Single
                )
                if (hasExisting) {
                    TxnEditCheckRow(
                        checked = updateExistingTransactions,
                        onToggle = { viewModel.toggleUpdateExistingTransactions() },
                        text = pluralStringResource(
                            R.plurals.txn_detail_update_existing,
                            existingTransactionCount,
                            existingTransactionCount
                        ),
                        position = ListItemPosition.Bottom
                    )
                }
            }

            // A linked payment (#1745) already comes off its purchase: no budget impact of its own.
            val hasMoneyBack by viewModel.hasMoneyBack.collectAsStateWithLifecycle()
            if (isIncome && !hasMoneyBack) {
                TxnEditBudgetImpact(viewModel = viewModel)
            }
        }

        // ── Classification ──
        val accountDefault = accountProfileId ?: ProfileEntity.PERSONAL_ID
        val effectiveProfileId = transaction.profileId ?: accountDefault
        val isEffectivelyBusiness = effectiveProfileId == ProfileEntity.BUSINESS_ID
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            AddSectionLabel(text = stringResource(R.string.txn_detail_label_classification))
            AddPillSwitcher(
                options = listOf(
                    stringResource(R.string.txn_detail_personal),
                    stringResource(R.string.txn_detail_business)
                ),
                selectedIndex = if (isEffectivelyBusiness) 1 else 0,
                onIndexChange = { index ->
                    val newId = if (index == 0) {
                        if (accountDefault == ProfileEntity.PERSONAL_ID) null else ProfileEntity.PERSONAL_ID
                    } else {
                        if (accountDefault == ProfileEntity.BUSINESS_ID) null else ProfileEntity.BUSINESS_ID
                    }
                    viewModel.updateProfileId(newId)
                }
            )
        }

        // ── Recurring ──
        GroupedList {
            PreferenceSwitch(
                title = stringResource(R.string.txn_detail_recurring_checkbox),
                subtitle = stringResource(R.string.txn_detail_ui_recurring_subtitle),
                checked = transaction.isRecurring,
                onCheckedChange = { viewModel.updateRecurringStatus(it) },
                position = ListItemPosition.Single
            )
        }

        // ── Receipt attachment ──
        val existingReceiptUri by viewModel.receiptUri.collectAsStateWithLifecycle()
        val pendingReceiptUri by viewModel.pendingReceiptUri.collectAsStateWithLifecycle()
        val receiptRemoved by viewModel.receiptRemoved.collectAsStateWithLifecycle()
        val displayReceiptUri = pendingReceiptUri ?: if (receiptRemoved) null else existingReceiptUri
        ReceiptPickerSection(
            receiptUri = displayReceiptUri,
            onReceiptSelected = { uri -> viewModel.updatePendingReceiptUri(uri) },
            onReceiptRemoved = { viewModel.removeReceipt() },
            onCreateCameraUri = { viewModel.createCameraUri() },
            receiptError = viewModel.receiptError.collectAsStateWithLifecycle().value?.asString(),
            checking = viewModel.checkingReceipt.collectAsStateWithLifecycle().value,
            onCancelCheck = viewModel::cancelReceiptCheck,
            tonal = true
        )

        // ── Bank (read-only) ──
        transaction.bankName?.let { bank ->
            Row(
                modifier = Modifier.padding(horizontal = Spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                Icon(
                    imageVector = Iconax.Wallet3,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(Dimensions.Icon.small)
                )
                Text(
                    text = stringResource(R.string.txn_detail_bank_read_only, bank),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // ── Original SMS (never editable) ──
        if (!transaction.smsBody.isNullOrBlank()) {
            TxnDetailSmsSection(smsBody = transaction.smsBody)
        }

        // Room for the sticky Save button.
        Spacer(modifier = Modifier.height(Dimensions.Component.bottomBarHeight))
    }
}

/**
 * Cancels a horizontal inset the child applies to itself (SplitEditor insets
 * itself by one gutter): the child is measured [inset] wider on each side and
 * shifted back, so its card ends up exactly as wide as its siblings.
 */
private fun Modifier.cancelHorizontalInset(inset: Dp): Modifier = layout { measurable, constraints ->
    val insetPx = inset.roundToPx()
    val widened = if (constraints.hasBoundedWidth) {
        constraints.copy(
            minWidth = constraints.minWidth + 2 * insetPx,
            maxWidth = constraints.maxWidth + 2 * insetPx
        )
    } else {
        constraints
    }
    val placeable = measurable.measure(widened)
    val width = if (constraints.hasBoundedWidth) {
        (placeable.width - 2 * insetPx).coerceAtLeast(0)
    } else {
        placeable.width
    }
    layout(width, placeable.height) {
        placeable.placeRelative(if (constraints.hasBoundedWidth) -insetPx else 0, 0)
    }
}

// ── Amount ────────────────────────────────────────────────────────────────

@Composable
private fun TxnEditAmount(
    transaction: TransactionEntity,
    viewModel: TransactionDetailViewModel,
) {
    val primaryCurrency by viewModel.primaryCurrency.collectAsStateWithLifecycle()
    // A refused Save: the field already shows its error, so it is scrolled into view each time.
    val refusals by viewModel.amountRefusals.collectAsStateWithLifecycle()
    val amountInView = remember { BringIntoViewRequester() }
    LaunchedEffect(refusals) { if (refusals > 0) amountInView.bringIntoView() }
    val accounts by viewModel.availableAccounts.collectAsStateWithLifecycle()
    val rowCurrency = transaction.currency.ifEmpty { primaryCurrency }
    // #1626: a manual account's balance counts only rows in its own currency, so say so.
    val accountCurrency = accounts.matchFor(transaction.accountNumber, transaction.bankName)
        ?.manualCurrency?.takeIf { it != rowCurrency }
    Column(modifier = Modifier.bringIntoViewRequester(amountInView)) {
        TxnEditAmountField(
            transactionId = transaction.id,
            initialAmount = transaction.amount,
            currency = rowCurrency,
            onAmountTextChange = { viewModel.updateAmount(it) },
            onCurrencyChange = { viewModel.updateCurrency(it) }
        )
        if (accountCurrency != null) {
            Text(
                text = stringResource(R.string.txn_detail_currency_not_in_balance, rowCurrency, accountCurrency),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.xs)
            )
        }
    }
}

/**
 * The amount hero of the edit form. It owns the raw text the user types, the way
 * the Add screen does, instead of rendering the entity's amount back: a figure
 * derived from the entity loses what is mid-typing ("12.0" would come back as
 * "12", dropping the dot so the next digit reads 120) and cannot be cleared.
 *
 * The text is seeded once per transaction from [initialAmount]; later values of
 * it are ignored because the amount only ever changes through this field and the
 * calculator, both of which write the text first. Every edit is forwarded as text
 * through [onAmountTextChange]; empty or non-positive text is flagged inline with
 * the hero's error style.
 */
@Composable
internal fun TxnEditAmountField(
    transactionId: Long,
    initialAmount: BigDecimal,
    currency: String,
    onAmountTextChange: (String) -> Unit,
    onCurrencyChange: (String) -> Unit,
) {
    var showCalculator by remember { mutableStateOf(false) }
    var amountText by rememberSaveable(transactionId) {
        mutableStateOf(amountFieldText(initialAmount))
    }
    val errorRes = amountFieldError(amountText)
    // Takes a sum too ("120+35"): amountText is what it comes to so far, so the checks hold.
    val entry = rememberAmountEntry(
        amountText,
        { value ->
            amountText = value
            onAmountTextChange(value)
        },
        currency
    )

    AddAmountHero(
        entry = entry,
        currency = currency,
        onCurrencyChange = onCurrencyChange,
        onOpenCalculator = { showCalculator = true },
        error = errorRes?.let { stringResource(it) }
    )

    if (showCalculator) {
        AmountCalculatorSheet(
            initialAmount = amountText,
            onDismiss = { showCalculator = false },
            onApply = { applied ->
                amountText = applied
                onAmountTextChange(applied)
                showCalculator = false
            },
            currencyCode = currency
        )
    }
}

/** The text an amount field starts with: plain digits, no exponent, no trailing zeros. */
internal fun amountFieldText(amount: BigDecimal): String =
    if (amount.signum() == 0) "0" else amount.stripTrailingZeros().toPlainString()

/**
 * Keeps digits and at most one decimal point, like the Add screen's amount entry.
 * Input that would add a second point is rejected by returning [previous].
 */
internal fun sanitizeAmountInput(raw: String, previous: String): String {
    val filtered = raw.filter { it.isDigit() || it == '.' }
    return if (filtered.count { it == '.' } <= 1) filtered else previous
}

/** The inline error for the amount text, or null when it is a positive number. */
@StringRes
internal fun amountFieldError(text: String): Int? {
    val parsed = text.toBigDecimalOrNull()
    return when {
        text.isBlank() -> R.string.add_error_amount_required
        parsed == null || parsed.signum() <= 0 -> R.string.txn_detail_error_amount_positive_number
        else -> null
    }
}

// ── Date + time ───────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TxnEditDateTime(
    dateTime: LocalDateTime,
    onDateTimeChange: (LocalDateTime) -> Unit,
) {
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        AddDateCard(
            dateLabel = dateTime.format(AppDates.dateFormatter()),
            onClickLabel = stringResource(R.string.add_pick_date),
            onClick = { showDatePicker = true },
            modifier = Modifier.weight(1f)
        )
        AddTimeCard(
            dateTime = dateTime,
            onClick = { showTimePicker = true },
            modifier = Modifier.weight(1f)
        )
    }

    // Date Picker Dialog
    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = dateTime.toLocalDate().toEpochDay() * 24 * 60 * 60 * 1000
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let { millis ->
                        // The picker reports UTC midnight of the chosen day.
                        val newDate = java.time.Instant.ofEpochMilli(millis)
                            .atZone(java.time.ZoneOffset.UTC)
                            .toLocalDate()
                        onDateTimeChange(
                            dateTime.withYear(newDate.year)
                                .withMonth(newDate.monthValue)
                                .withDayOfMonth(newDate.dayOfMonth)
                        )
                    }
                    showDatePicker = false
                }) {
                    Text(stringResource(R.string.txn_detail_action_ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(stringResource(R.string.txn_detail_action_cancel))
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    // Time Picker Dialog
    if (showTimePicker) {
        val timePickerState = rememberTimePickerState(
            initialHour = dateTime.hour,
            initialMinute = dateTime.minute
        )
        PennyWiseAlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text(stringResource(R.string.txn_detail_select_time)) },
            text = { TimePicker(state = timePickerState) },
            confirmButton = {
                ConnectedButtonPair(
                    dismissLabel = stringResource(R.string.txn_detail_action_cancel),
                    onDismiss = { showTimePicker = false },
                    confirmLabel = stringResource(R.string.txn_detail_action_ok),
                    onConfirm = {
                        onDateTimeChange(
                            dateTime.withHour(timePickerState.hour)
                                .withMinute(timePickerState.minute)
                        )
                        showTimePicker = false
                    }
                )
            }
        )
    }
}

// ── Merchant, alias, notes ────────────────────────────────────────────────

@Composable
private fun TxnEditMerchantFields(
    transaction: TransactionEntity,
    viewModel: TransactionDetailViewModel,
) {
    val merchantAlias by viewModel.merchantAlias.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.Layout.groupedListGap)
    ) {
        TextField(
            value = transaction.merchantName,
            onValueChange = { viewModel.updateMerchantName(it) },
            label = {
                Text(stringResource(R.string.txn_detail_field_merchant), fontWeight = FontWeight.SemiBold)
            },
            leadingIcon = {
                BrandIcon(
                    merchantName = transaction.merchantName,
                    category = transaction.category,
                    size = Dimensions.Icon.medium,
                    showBackground = false
                )
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = ListItemPosition.Top.toShape(),
            isError = transaction.merchantName.isBlank(),
            colors = tonalTextFieldColors()
        )

        // Display alias (#583): shown in place of the merchant everywhere,
        // for all transactions from it. The raw merchant above is unchanged.
        TextField(
            value = merchantAlias,
            onValueChange = { viewModel.updateMerchantAlias(it) },
            label = {
                Text(stringResource(R.string.txn_detail_field_alias), fontWeight = FontWeight.SemiBold)
            },
            placeholder = { Text(stringResource(R.string.txn_detail_field_alias_placeholder)) },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Badge,
                    contentDescription = null,
                    modifier = Modifier.size(Dimensions.Icon.medium)
                )
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = ListItemPosition.Middle.toShape(),
            colors = tonalTextFieldColors()
        )

        TextField(
            value = transaction.description ?: "",
            onValueChange = { viewModel.updateDescription(it) },
            label = {
                Text(stringResource(R.string.txn_detail_field_description), fontWeight = FontWeight.SemiBold)
            },
            leadingIcon = {
                Icon(
                    imageVector = Iconax.DocumentText2,
                    contentDescription = null,
                    modifier = Modifier.size(Dimensions.Icon.medium)
                )
            },
            modifier = Modifier.fillMaxWidth(),
            shape = ListItemPosition.Middle.toShape(),
            colors = tonalTextFieldColors()
        )

        // Only the stored value is editable: the merchant-named display
        // fallback must never be saved as a reference.
        TextField(
            value = transaction.reference ?: "",
            onValueChange = { viewModel.updateReference(it) },
            label = {
                Text(stringResource(R.string.txn_detail_field_reference), fontWeight = FontWeight.SemiBold)
            },
            leadingIcon = {
                Icon(
                    imageVector = Iconax.Tag,
                    contentDescription = null,
                    modifier = Modifier.size(Dimensions.Icon.medium)
                )
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = ListItemPosition.Bottom.toShape(),
            colors = tonalTextFieldColors()
        )
    }
}

/** A checkbox on a tonal row; the whole row toggles, and the box carries its own semantics. */
@Composable
private fun TxnEditCheckRow(
    checked: Boolean,
    onToggle: () -> Unit,
    text: String,
    position: ListItemPosition,
) {
    GroupedRow(
        position = position,
        onClick = onToggle,
        contentPadding = PaddingValues(horizontal = Spacing.sm, vertical = Spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        // The whole row toggles, so tapping the label ticks the box (#911).
        Checkbox(
            checked = checked,
            onCheckedChange = null,
            modifier = Modifier.minimumInteractiveComponentSize()
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
    }
}

// ── Budget impact (INCOME only) ───────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun TxnEditBudgetImpact(viewModel: TransactionDetailViewModel) {
    val budgetImpactType by viewModel.budgetImpactType.collectAsStateWithLifecycle()
    val refundCategories by viewModel.refundCategories.collectAsStateWithLifecycle()
    val budgetCategory by viewModel.budgetCategory.collectAsStateWithLifecycle()
    val activeBudgetCategories by viewModel.activeBudgetCategories.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        AddSectionLabel(text = stringResource(R.string.txn_detail_budget_impact))

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            AddChoiceChip(
                selected = budgetImpactType == null,
                onClick = { viewModel.updateBudgetImpactType(null) },
                label = stringResource(R.string.txn_detail_budget_impact_none)
            )
            AddChoiceChip(
                selected = budgetImpactType == BudgetImpactType.DEDUCT_SPENT,
                onClick = { viewModel.updateBudgetImpactType(BudgetImpactType.DEDUCT_SPENT) },
                label = stringResource(R.string.txn_detail_budget_impact_refund)
            )
            AddChoiceChip(
                selected = budgetImpactType == BudgetImpactType.ADD_TO_LIMIT,
                onClick = { viewModel.updateBudgetImpactType(BudgetImpactType.ADD_TO_LIMIT) },
                label = stringResource(R.string.txn_detail_budget_impact_extra)
            )
        }

        if (budgetImpactType != null) {
            val pickable = if (budgetImpactType == BudgetImpactType.DEDUCT_SPENT) refundCategories else activeBudgetCategories
            var expanded by remember { mutableStateOf(false) }
            ExposedDropdownMenuBox(
                expanded = expanded,
                onExpandedChange = { expanded = it }
            ) {
                TextField(
                    value = budgetCategory?.let { categoryLabel(it) } ?: stringResource(R.string.txn_detail_budget_select_category),
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(stringResource(R.string.txn_detail_budget_category)) },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
                    shape = ListItemPosition.Single.toShape(),
                    colors = tonalTextFieldColors()
                )
                ExposedDropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false }
                ) {
                    if (pickable.isEmpty()) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.txn_detail_budget_no_categories)) },
                            onClick = { expanded = false },
                            enabled = false
                        )
                    } else {
                        pickable.forEach { category ->
                            DropdownMenuItem(
                                text = { Text(categoryLabel(category)) },
                                onClick = {
                                    viewModel.updateBudgetCategory(category)
                                    expanded = false
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

// ── Category ──────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TxnEditCategoryField(
    selectedCategory: String,
    onCategorySelected: (String) -> Unit,
    isIncomeTransaction: Boolean,
    viewModel: TransactionDetailViewModel,
    position: ListItemPosition,
) {
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    var expanded by remember { mutableStateOf(false) }
    val mostUsed by viewModel.mostUsedCategories.collectAsStateWithLifecycle()
    // Non-null while the create dialog is open: its pre-filled name (#1058).
    var addDialogName by remember { mutableStateOf<String?>(null) }

    // Find the selected category entity for displaying with color
    val selectedCategoryEntity = categories.find { it.name == selectedCategory }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it }
    ) {
        TextField(
            value = categoryLabel(selectedCategory),
            onValueChange = { },
            label = {
                Text(stringResource(R.string.txn_detail_label_category), fontWeight = FontWeight.SemiBold)
            },
            leadingIcon = {
                if (selectedCategoryEntity != null) {
                    CategoryChip(
                        category = selectedCategoryEntity,
                        showText = false,
                        modifier = Modifier.padding(start = Spacing.smd)
                    )
                } else {
                    Icon(
                        imageVector = Iconax.Category2,
                        contentDescription = null,
                        modifier = Modifier.size(Dimensions.Icon.medium)
                    )
                }
            },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
            readOnly = true,
            shape = position.toShape(),
            colors = tonalTextFieldColors()
        )
    }

    // A sheet, not the dropdown menu, so its search field can get the keyboard (#1058).
    if (expanded) {
        QuickCategoryPickerSheet(
            currentCategory = selectedCategory,
            categories = categories.forPicker(isIncomeTransaction),
            onCategorySelected = {
                onCategorySelected(it)
                expanded = false
            },
            onDismiss = { expanded = false },
            mostUsed = mostUsed,
            // Create a new category without leaving the edit flow (#584).
            onAddCategory = {
                expanded = false
                addDialogName = it
            }
        )
    }

    addDialogName?.let { initialName ->
        CategoryEditDialog(
            defaultIsIncome = isIncomeTransaction,
            lockType = true,
            initialName = initialName,
            // Same parent picker as Settings → Categories (#876).
            parentOptions = categories,
            onDismiss = { addDialogName = null },
            onSave = { name, color, _, icon, parentId ->
                // Dismiss only once the category is actually created/selected, so a
                // failure (e.g. same-name type conflict) keeps the dialog open with
                // the user's input intact.
                viewModel.createAndSelectCategory(name, color, icon, parentId) { success ->
                    if (success) addDialogName = null
                }
            }
        )
    }
}

// ── Account ───────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TxnEditAccountField(
    accountNumber: String?,
    onAccountNumberChange: (String?) -> Unit,
    viewModel: TransactionDetailViewModel,
    position: ListItemPosition,
    label: String,
    placeholder: String,
    excludeAccount: String? = null,
    // A real account picked from the dropdown, as (bankName, last4): accounts are
    // keyed by both (#566 / #570), and last4 may be blank for a Cash account (#913).
    onAccountSelected: (String, String) -> Unit,
    bankName: String? = null,
    excludeBankName: String? = null,
) {
    val availableAccounts by viewModel.availableAccounts.collectAsStateWithLifecycle()
    val filteredAccounts = availableAccounts.filter {
        it.accountLast4 != excludeAccount || (excludeBankName != null && it.bankName != excludeBankName)
    }
    var expanded by remember { mutableStateOf(false) }
    var selectedAccount by remember(accountNumber, bankName, availableAccounts) {
        mutableStateOf(availableAccounts.matchFor(accountNumber, bankName)?.displayName ?: accountNumber ?: "")
    }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it }
    ) {
        TextField(
            value = selectedAccount,
            onValueChange = { newValue ->
                selectedAccount = newValue
                // If manually typing, update the account number directly
                if (!availableAccounts.any { it.displayName == newValue }) {
                    onAccountNumberChange(newValue.ifEmpty { null })
                }
            },
            label = { Text(label, fontWeight = FontWeight.SemiBold) },
            leadingIcon = {
                Icon(
                    imageVector = if (availableAccounts.any { it.displayName == selectedAccount && it.isCreditCard }) {
                        Iconax.Card
                    } else {
                        Iconax.Wallet3
                    },
                    contentDescription = null,
                    modifier = Modifier.size(Dimensions.Icon.medium)
                )
            },
            shape = position.toShape(),
            colors = tonalTextFieldColors(),
            trailingIcon = {
                Row {
                    // Clear button if there's text
                    if (selectedAccount.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                selectedAccount = ""
                                onAccountNumberChange(null)
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Clear,
                                contentDescription = stringResource(R.string.txn_detail_clear),
                                modifier = Modifier.size(Dimensions.Icon.medium)
                            )
                        }
                    }
                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryEditable),
            singleLine = true,
            placeholder = { Text(placeholder) }
        )

        if (filteredAccounts.isNotEmpty()) {
            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                filteredAccounts.forEach { account ->
                    DropdownMenuItem(
                        text = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                            ) {
                                Icon(
                                    imageVector = if (account.isCreditCard) Iconax.Card else Iconax.Wallet3,
                                    contentDescription = null,
                                    modifier = Modifier.size(Dimensions.Icon.medium),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(account.displayName)
                            }
                        },
                        onClick = {
                            selectedAccount = account.displayName
                            onAccountSelected(account.bankName, account.accountLast4)
                            expanded = false
                        },
                        contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding
                    )
                }
            }
        }
    }
}
