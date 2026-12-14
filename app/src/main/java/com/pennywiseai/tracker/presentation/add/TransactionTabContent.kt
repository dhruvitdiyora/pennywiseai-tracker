package com.pennywiseai.tracker.presentation.add

import android.content.ActivityNotFoundException
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.entity.BudgetImpactType
import com.pennywiseai.tracker.data.database.entity.TransactionType
import com.pennywiseai.tracker.data.receipt.ReceiptManager
import com.pennywiseai.tracker.presentation.accounts.icon
import com.pennywiseai.tracker.presentation.common.ReceiptPreview
import com.pennywiseai.tracker.presentation.transactions.transactionTypeLabel
import com.pennywiseai.tracker.ui.UiText
import com.pennywiseai.tracker.ui.components.AmountCalculatorSheet
import com.pennywiseai.tracker.ui.components.CategoryEditDialog
import com.pennywiseai.tracker.ui.components.CategoryIcon
import com.pennywiseai.tracker.ui.components.ConnectedButtonPair
import com.pennywiseai.tracker.ui.components.PennyWiseAlertDialog
import com.pennywiseai.tracker.ui.components.PennyWiseDropdownMenu
import com.pennywiseai.tracker.ui.components.QuickCategoryPickerSheet
import com.pennywiseai.tracker.ui.components.SelectedCategoryIcon
import com.pennywiseai.tracker.ui.components.TagInputField
import com.pennywiseai.tracker.ui.components.cards.ListItemPosition
import com.pennywiseai.tracker.ui.components.cards.toShape
import com.pennywiseai.tracker.ui.components.rememberAmountEntry
import com.pennywiseai.tracker.ui.effects.edgeFades
import com.pennywiseai.tracker.ui.effects.overScrollVertical
import com.pennywiseai.tracker.ui.effects.rememberOverscrollFlingBehavior
import com.pennywiseai.tracker.ui.icons.categoryLabel
import com.pennywiseai.tracker.ui.icons.iconax.Camera
import com.pennywiseai.tracker.ui.icons.iconax.DocumentText2
import com.pennywiseai.tracker.ui.icons.iconax.Gallery
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.Shop
import com.pennywiseai.tracker.ui.icons.iconax.Tag
import com.pennywiseai.tracker.ui.icons.iconax.Transfer
import com.pennywiseai.tracker.ui.text.withCommittedText
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.PennyWiseText
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.utils.AppDates

/** Which account picker the shared account sheet is currently assigning to. */
private enum class AccountPickerTarget { FROM, TO }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionTabContent(
    viewModel: AddViewModel,
    onSave: () -> Unit
) {
    val uiState by viewModel.transactionUiState.collectAsStateWithLifecycle()
    val categories by viewModel.transactionCategories.collectAsStateWithLifecycle()
    val mostUsedCategories by viewModel.mostUsedCategories.collectAsStateWithLifecycle()
    // Non-null while the create dialog is open: its pre-filled name (#1058).
    var addCategoryName by remember { mutableStateOf<String?>(null) }
    val accounts by viewModel.accounts.collectAsStateWithLifecycle()
    val splitViewModel: com.pennywiseai.tracker.presentation.split.SplitBillViewModel = androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel()
    val splitTotal = remember(uiState.amount) { uiState.amount.toBigDecimalOrNull()?.takeIf { it.signum() > 0 } }
    // An expense or a card purchase (#1754): one split flow for both.
    val canSplitNew = com.pennywiseai.tracker.domain.loan.SplitRules.isBill(uiState.transactionType)
    val addSplit = com.pennywiseai.tracker.presentation.split.rememberAddSplit(splitViewModel, splitTotal, uiState.currency)
    val splitBlocks = com.pennywiseai.tracker.presentation.split.addSplitBlocks(splitViewModel, splitTotal, uiState.currency)

    var showDatePicker by remember { mutableStateOf(false) }
    // Closing the picker would hand focus back to a text field and pop its keyboard up again.
    val focusManager = LocalFocusManager.current
    var showTimePicker by remember { mutableStateOf(false) }
    var showAmountCalculator by remember { mutableStateOf(false) }
    // The amount field takes a sum too ("120+35"); the form's amount is what it comes to so far.
    val amountEntry = rememberAmountEntry(uiState.amount, viewModel::updateTransactionAmount, uiState.currency)
    var showCategoryPicker by remember { mutableStateOf(false) }
    // Which account picker is open (null = closed). For a TRANSFER this routes the
    // chosen account to either the FROM or TO card; for other types only FROM is used.
    var accountPickerTarget by remember { mutableStateOf<AccountPickerTarget?>(null) }

    val isTransfer = uiState.transactionType == TransactionType.TRANSFER
    val topShape = ListItemPosition.Top.toShape()
    val bottomShape = ListItemPosition.Bottom.toShape()
    val fullShape = ListItemPosition.Single.toShape()
    val scrollState = rememberScrollState()

    // imePadding on the whole Box lifts the Save bar above the keyboard too.
    Box(modifier = Modifier.fillMaxSize().imePadding()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .addSaveBarImeClearance()
                .overScrollVertical()
                .verticalScroll(
                    state = scrollState,
                    flingBehavior = rememberOverscrollFlingBehavior { scrollState }
                )
                .padding(horizontal = Dimensions.Padding.content, vertical = Dimensions.Padding.content),
            verticalArrangement = Arrangement.spacedBy(Spacing.smd)
        ) {
            // ── Amount hero ──
            AddAmountHero(
                entry = amountEntry,
                currency = uiState.currency,
                onCurrencyChange = viewModel::updateTransactionCurrency,
                onOpenCalculator = { showAmountCalculator = true },
                error = uiState.amountError?.asString()
            )

            // ── Type ──
            // Type follows the amount so the transaction's meaning is set
            // before the form asks for merchant/account-specific details.
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                AddSectionLabel(text = stringResource(R.string.add_txn_type_label))
                AddTransactionTypeRow(
                    selected = uiState.transactionType,
                    onSelect = viewModel::updateTransactionType,
                )
            }

            // ── Date + Time row ──
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                AddDateCard(
                    dateLabel = uiState.date.format(AppDates.dateFormatter()),
                    onClickLabel = stringResource(R.string.add_pick_date),
                    onClick = { focusManager.clearFocus(); showDatePicker = true },
                    modifier = Modifier.weight(1f)
                )
                AddTimeCard(
                    dateTime = uiState.date,
                    onClick = { showTimePicker = true },
                    modifier = Modifier.weight(1f)
                )
            }

            // ── Account(s) + Category (connected cards) ──
            if (isTransfer) {
                // Two account pickers: From (money out) and To (money in), with a
                // swap badge sitting on the seam between them.
                Box(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(Spacing.Layout.groupedListGap)
                    ) {
                        AddAccountSelectorCard(
                            account = uiState.selectedAccount,
                            placeholder = stringResource(R.string.add_txn_from_account),
                            shape = topShape,
                            onClick = { accountPickerTarget = AccountPickerTarget.FROM },
                            onClear = { viewModel.updateSelectedAccount(null) }
                        )
                        AddAccountSelectorCard(
                            account = uiState.toAccount,
                            placeholder = stringResource(R.string.add_txn_to_account),
                            shape = bottomShape,
                            onClick = { accountPickerTarget = AccountPickerTarget.TO },
                            onClear = { viewModel.updateToAccount(null) }
                        )
                    }
                    AddTransferBadge(modifier = Modifier.align(Alignment.Center))
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(Spacing.Layout.groupedListGap)
                ) {
                    AddAccountSelectorCard(
                        account = uiState.selectedAccount,
                        placeholder = stringResource(R.string.add_txn_select_account),
                        shape = topShape,
                        onClick = { accountPickerTarget = AccountPickerTarget.FROM },
                        onClear = { viewModel.updateSelectedAccount(null) }
                    )

                    AddCategorySelector(
                        category = uiState.category,
                        error = uiState.categoryError?.asString(),
                        onClick = { showCategoryPicker = true },
                        minHeight = Dimensions.Component.listItemMinHeightTwoLine
                    )
                }
            }

            // ── Merchant + Notes (connected cards) ──
            // Merchant is meaningless for a TRANSFER (it moves money between own
            // accounts), so hide it and start the group at Notes.
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(Spacing.Layout.groupedListGap)
            ) {
                if (!isTransfer) {
                    TextField(
                        value = uiState.merchant,
                        onValueChange = viewModel::updateTransactionMerchant,
                        label = { Text(stringResource(R.string.add_field_merchant)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .addGlassField(topShape, isError = uiState.merchantError != null),
                        shape = topShape,
                        leadingIcon = { Icon(Iconax.Shop, contentDescription = null) },
                        isError = uiState.merchantError != null,
                        colors = addGlassFieldColors()
                    )
                    val merchantSuggestions by viewModel.merchantSuggestions.collectAsStateWithLifecycle()
                    MerchantSuggestionRow(merchantSuggestions, onPick = viewModel::pickMerchantSuggestion)
                }

                val notesShape = if (isTransfer) topShape else ListItemPosition.Middle.toShape()
                TextField(
                    value = uiState.notes,
                    onValueChange = viewModel::updateTransactionNotes,
                    label = { Text(stringResource(R.string.add_field_notes)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .addGlassField(notesShape),
                    shape = notesShape,
                    leadingIcon = { Icon(Iconax.DocumentText2, contentDescription = null) },
                    colors = addGlassFieldColors()
                )
                TextField(
                    value = uiState.reference,
                    onValueChange = viewModel::updateTransactionReference,
                    label = { Text(stringResource(R.string.add_field_reference)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .addGlassField(bottomShape),
                    shape = bottomShape,
                    leadingIcon = { Icon(Iconax.Tag, contentDescription = null) },
                    colors = addGlassFieldColors()
                )
                uiState.merchantError?.takeIf { !isTransfer }?.let { error ->
                    AddFieldError(error.asString())
                }
            }

            // ── Split ──
            if (canSplitNew) {
                com.pennywiseai.tracker.presentation.split.AddSplitRow(splitViewModel, splitTotal, uiState.currency, uiState.transactionType)
            }

            // ── Receipt ──
            // Cashiro order: attachments follow the merchant / notes pair.
            ReceiptPickerSection(
                receiptUri = uiState.receiptUri,
                onReceiptSelected = { uri -> viewModel.updateReceiptUri(uri) },
                onReceiptRemoved = { viewModel.updateReceiptUri(null) },
                onCreateCameraUri = { viewModel.createCameraUri() },
                tonal = true,
                receiptError = uiState.receiptError?.asString(),
                checking = uiState.checkingReceipt,
                onCancelCheck = viewModel::cancelReceiptCheck
            )

            // ── Tags (create or select existing) ──
            val allTagNames by viewModel.allTagNames.collectAsStateWithLifecycle()
            TagInputField(
                selectedTags = uiState.tags,
                allTags = allTagNames,
                onAddTag = viewModel::addTransactionTag,
                onRemoveTag = viewModel::removeTransactionTag,
                fieldModifier = Modifier.addGlassField(fullShape),
                fieldColors = addGlassFieldColors()
            )

            // ── Budget Impact (INCOME only) ──
            if (uiState.transactionType == TransactionType.INCOME) {
                val activeBudgetCategories by viewModel.activeBudgetCategories.collectAsStateWithLifecycle()
                val refundCategories by viewModel.refundCategories.collectAsStateWithLifecycle()
                AddBudgetImpactSection(
                    budgetImpactType = uiState.budgetImpactType,
                    budgetCategory = uiState.budgetCategory,
                    activeBudgetCategories = if (uiState.budgetImpactType == BudgetImpactType.DEDUCT_SPENT) refundCategories else activeBudgetCategories,
                    onImpactTypeChange = viewModel::updateBudgetImpactType,
                    onCategoryChange = viewModel::updateBudgetCategory
                )
            }

            uiState.error?.let { errorMessage ->
                AddErrorBanner(message = errorMessage.asString())
            }

            // Keeps the last field clear of the pinned Save bar.
            AddSaveBarClearance()
        }

        // ── Sticky Save Button ──
        AddSaveBar(
            // "120+" counts as 120 for the form, but saving it would drop the rest of the sum.
            enabled = uiState.isValid && !uiState.isLoading && !uiState.checkingReceipt && !amountEntry.isUnfinished &&
                !(canSplitNew && splitBlocks),
            isLoading = uiState.isLoading,
            // Read the field now: an operator typed in the same frame as the tap isn't drawn yet.
            onClick = withCommittedText {
                if (!amountEntry.isUnfinished) viewModel.saveTransaction(split = addSplit.takeIf { canSplitNew }, onSuccess = onSave)
            }
        )
    }

    accountPickerTarget?.let { target ->
        val selectedAccount = when (target) {
            AccountPickerTarget.TO -> uiState.toAccount
            AccountPickerTarget.FROM -> uiState.selectedAccount
        }
        AddAccountPickerSheet(
            // A transfer's To lists only where the money can land as it is: the From
            // account's currency (never summed across currencies), not the From account itself.
            accounts = if (isTransfer && target == AccountPickerTarget.TO) {
                accounts.filter { it.currency == uiState.currency && it.id != uiState.selectedAccount?.id }
            } else {
                accounts
            },
            selectedAccount = selectedAccount,
            allowManualEntry = !isTransfer,
            title = stringResource(
                if (isTransfer && target == AccountPickerTarget.TO) {
                    R.string.account_selection_title_to
                } else if (isTransfer) {
                    R.string.account_selection_title_from
                } else {
                    R.string.account_selection_title
                }
            ),
            onAccountSelected = { account ->
                if (target == AccountPickerTarget.TO) {
                    viewModel.updateToAccount(account)
                } else {
                    viewModel.updateSelectedAccount(account)
                }
                accountPickerTarget = null
            },
            onDismissRequest = { accountPickerTarget = null }
        )
    }

    if (showCategoryPicker) {
        QuickCategoryPickerSheet(
            currentCategory = uiState.category,
            categories = categories,
            title = stringResource(R.string.category_picker_select_title),
            searchPlaceholder = stringResource(R.string.category_picker_search_placeholder),
            onCategorySelected = { category ->
                viewModel.updateTransactionCategory(category)
                showCategoryPicker = false
            },
            onDismiss = { showCategoryPicker = false },
            mostUsed = mostUsedCategories,
            onAddCategory = {
                showCategoryPicker = false
                addCategoryName = it
            }
        )
    }

    addCategoryName?.let { initialName ->
        // Why the last Add didn't land: the dialog stays open with it, under the name.
        var addCategoryError by remember { mutableStateOf<UiText?>(null) }
        CategoryEditDialog(
            initialName = initialName,
            defaultIsIncome = uiState.transactionType == TransactionType.INCOME,
            lockType = true,
            parentOptions = categories,
            onDismiss = { addCategoryName = null },
            onSave = { name, color, _, icon, parentId ->
                // Close only once the category is created and selected, so the
                // dialog blocks Save / type changes until it lands. A name already taken
                // keeps it open with what was typed.
                addCategoryError = null
                viewModel.createAndSelectCategory(name, color, icon, parentId) { error ->
                    if (error == null) addCategoryName = null else addCategoryError = error
                }
            },
            saveError = addCategoryError?.asString()
        )
    }

    if (showAmountCalculator) {
        AmountCalculatorSheet(
            initialAmount = uiState.amount,
            onDismiss = { showAmountCalculator = false },
            onApply = { amount ->
                viewModel.updateTransactionAmount(amount)
                showAmountCalculator = false
            },
            currencyCode = uiState.currency
        )
    }

    // Date Picker Dialog
    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = uiState.date
                .toLocalDate()
                .atStartOfDay()
                .toInstant(java.time.ZoneOffset.UTC)
                .toEpochMilli()
        )

        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            viewModel.updateTransactionDate(millis)
                        }
                        showDatePicker = false
                    },
                    shapes = ButtonDefaults.shapes()
                ) { Text(stringResource(R.string.add_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(stringResource(R.string.add_cancel))
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    // Time Picker Dialog
    if (showTimePicker) {
        val timePickerState = rememberTimePickerState(
            initialHour = uiState.date.hour,
            initialMinute = uiState.date.minute
        )

        PennyWiseAlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text(stringResource(R.string.add_select_time)) },
            text = { TimePicker(state = timePickerState) },
            confirmButton = {
                ConnectedButtonPair(
                    dismissLabel = stringResource(R.string.add_cancel),
                    onDismiss = { showTimePicker = false },
                    confirmLabel = stringResource(R.string.add_ok),
                    onConfirm = {
                        viewModel.updateTransactionTime(timePickerState.hour, timePickerState.minute)
                        showTimePicker = false
                    }
                )
            }
        )
    }
}

@Composable
internal fun AddCategorySelector(
    category: String,
    error: String?,
    onClick: () -> Unit,
    position: ListItemPosition = ListItemPosition.Bottom,
    modifier: Modifier = Modifier,
    minHeight: Dp = Dimensions.Component.listItemMinHeight
) {
    val shape = position.toShape()
    Column(modifier = modifier.fillMaxWidth()) {
        Card(
            onClick = onClick,
            modifier = Modifier
                .fillMaxWidth()
                .addGlassField(shape, isError = error != null),
            shape = shape,
            colors = CardDefaults.cardColors(containerColor = Color.Transparent)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = minHeight)
                    // Lines the icon and text up with the text fields below it.
                    .padding(horizontal = Dimensions.Padding.cardCompact + Spacing.xs),
                horizontalArrangement = Arrangement.spacedBy(Spacing.smd),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CategoryIcon(
                    category = category,
                    size = Dimensions.Icon.medium,
                    tint = if (error == null) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onErrorContainer
                    }
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
                ) {
                    Text(
                        text = stringResource(R.string.add_category_label),
                        style = PennyWiseText.fieldLabel,
                        color = if (error == null) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onErrorContainer
                        }
                    )
                    Text(
                        text = categoryLabel(category),
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (error == null) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onErrorContainer
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = null,
                    tint = if (error == null) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onErrorContainer
                    }
                )
            }
        }
        if (error != null) {
            Text(
                text = error,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(
                    start = Dimensions.Padding.cardCompact,
                    top = Spacing.xs
                )
            )
        }
    }
}

/**
 * Receipt attachment: a thumbnail with a remove button, or Gallery / Camera
 * buttons. Also used by the transaction detail edit form. Both screens pass
 * [tonal] = true so the buttons read as part of their tonal field cards; the
 * default keeps the outlined buttons.
 */
@Composable
fun ReceiptPickerSection(
    receiptUri: android.net.Uri?,
    onReceiptSelected: (android.net.Uri) -> Unit,
    onReceiptRemoved: () -> Unit,
    onCreateCameraUri: () -> android.net.Uri,
    tonal: Boolean = false,
    receiptError: String? = null,
    checking: Boolean = false,
    onCancelCheck: () -> Unit = {}
) {
    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> uri?.let { onReceiptSelected(it) } }
    // Some phones report a photo picker that is switched off; the plain file chooser still lists photos.
    val galleryFallbackLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri -> uri?.let { onReceiptSelected(it) } }

    val pdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { onReceiptSelected(it) } }

    var cameraUri by remember { mutableStateOf<android.net.Uri?>(null) }
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success -> if (success) cameraUri?.let { onReceiptSelected(it) } }

    val context = LocalContext.current
    // A picker with no app behind it says so instead of crashing.
    val launchPicker: (() -> Unit) -> Unit = { launch ->
        try {
            launch()
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, R.string.add_receipt_no_app, Toast.LENGTH_SHORT).show()
        }
    }
    val pickPhoto = {
        try {
            galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        } catch (_: ActivityNotFoundException) {
            launchPicker { galleryFallbackLauncher.launch("image/*") }
        }
    }
    val takePhoto = {
        val uri = onCreateCameraUri()
        cameraUri = uri
        launchPicker { cameraLauncher.launch(uri) }
    }
    val pickPdf = { launchPicker { pdfLauncher.launch(arrayOf(ReceiptManager.PDF_MIME)) } }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        Text(
            text = stringResource(R.string.add_receipt),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // Above the buttons, so it's in sight where the file was picked rather than
        // under the Add screen's floating Save bar.
        if (checking) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(Dimensions.Icon.small),
                    strokeWidth = 2.dp
                )
                Text(
                    text = stringResource(R.string.add_receipt_checking),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f, fill = false)
                )
                // A provider that never answers would otherwise hold Save off for good.
                TextButton(onClick = onCancelCheck, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(R.string.add_receipt_check_cancel))
                }
            }
        }

        receiptError?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                // TalkBack reads out a rejected file, which appears without a screen change.
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            )
        }

        if (receiptUri != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(if (tonal) MaterialTheme.shapes.large else MaterialTheme.shapes.medium)
            ) {
                ReceiptPreview(
                    uri = receiptUri,
                    contentDescription = stringResource(R.string.add_receipt_image),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = Dimensions.Component.receiptPreviewHeight)
                )
                FilledIconButton(
                    onClick = onReceiptRemoved,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(Spacing.xs)
                        .size(Dimensions.Component.minTouchTarget),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    ),
                    shapes = IconButtonDefaults.shapes()
                ) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.add_receipt_remove),
                        modifier = Modifier.size(Dimensions.Icon.inline),
                        tint = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
            // Swaps in another file; the current one stays until the new one passes its check.
            var showReplaceMenu by remember { mutableStateOf(false) }
            Box {
                ReceiptSourceButton(
                    tonal = tonal,
                    onClick = { showReplaceMenu = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Iconax.Transfer, contentDescription = null, modifier = Modifier.size(Dimensions.Icon.small))
                    Spacer(modifier = Modifier.width(Spacing.xs))
                    Text(stringResource(R.string.add_receipt_replace))
                }
                PennyWiseDropdownMenu(expanded = showReplaceMenu, onDismissRequest = { showReplaceMenu = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.add_receipt_gallery)) },
                        leadingIcon = { Icon(Iconax.Gallery, contentDescription = null) },
                        onClick = {
                            showReplaceMenu = false
                            pickPhoto()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.add_receipt_camera)) },
                        leadingIcon = { Icon(Iconax.Camera, contentDescription = null) },
                        onClick = {
                            showReplaceMenu = false
                            takePhoto()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.add_receipt_pdf)) },
                        leadingIcon = { Icon(Iconax.DocumentText2, contentDescription = null) },
                        onClick = {
                            showReplaceMenu = false
                            pickPdf()
                        }
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                ReceiptSourceButton(
                    tonal = tonal,
                    onClick = {
                        galleryLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Iconax.Gallery, contentDescription = null, modifier = Modifier.size(Dimensions.Icon.small))
                    Spacer(modifier = Modifier.width(Spacing.xs))
                    Text(stringResource(R.string.add_receipt_gallery))
                }
                ReceiptSourceButton(
                    tonal = tonal,
                    onClick = {
                        val uri = onCreateCameraUri()
                        cameraUri = uri
                        cameraLauncher.launch(uri)
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Iconax.Camera, contentDescription = null, modifier = Modifier.size(Dimensions.Icon.small))
                    Spacer(modifier = Modifier.width(Spacing.xs))
                    Text(stringResource(R.string.add_receipt_camera))
                }
            }
            // Same weight as Gallery and Camera: three equal choices (#428).
            ReceiptSourceButton(
                tonal = tonal,
                onClick = pickPdf,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Iconax.DocumentText2, contentDescription = null, modifier = Modifier.size(Dimensions.Icon.small))
                Spacer(modifier = Modifier.width(Spacing.xs))
                Text(stringResource(R.string.add_receipt_pdf))
            }
        }
    }
}

@Composable
private fun ReceiptSourceButton(
    tonal: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit
) {
    if (tonal) {
        FilledTonalButton(
            onClick = onClick,
            modifier = modifier
                .heightIn(min = Dimensions.Component.listItemMinHeight)
                .addGlassField(CircleShape),
            shape = CircleShape,
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.onSurface
            ),
            content = content
        )
    } else {
        OutlinedButton(
            onClick = onClick,
            modifier = modifier,
            content = content
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddBudgetImpactSection(
    budgetImpactType: BudgetImpactType?,
    budgetCategory: String?,
    activeBudgetCategories: List<String>,
    onImpactTypeChange: (BudgetImpactType?) -> Unit,
    onCategoryChange: (String?) -> Unit
) {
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
                onClick = { onImpactTypeChange(null) },
                label = stringResource(R.string.txn_detail_budget_impact_none)
            )
            AddChoiceChip(
                selected = budgetImpactType == BudgetImpactType.DEDUCT_SPENT,
                onClick = { onImpactTypeChange(BudgetImpactType.DEDUCT_SPENT) },
                label = stringResource(R.string.txn_detail_budget_impact_refund)
            )
            AddChoiceChip(
                selected = budgetImpactType == BudgetImpactType.ADD_TO_LIMIT,
                onClick = { onImpactTypeChange(BudgetImpactType.ADD_TO_LIMIT) },
                label = stringResource(R.string.txn_detail_budget_impact_extra)
            )
        }

        if (budgetImpactType != null) {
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
                    leadingIcon = budgetCategory?.let { { SelectedCategoryIcon(it) } },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .addGlassField(MaterialTheme.shapes.large)
                        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
                    shape = MaterialTheme.shapes.large,
                    colors = addGlassFieldColors()
                )
                ExposedDropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false }
                ) {
                    if (activeBudgetCategories.isEmpty()) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.txn_detail_budget_no_categories)) },
                            onClick = { expanded = false },
                            enabled = false
                        )
                    } else {
                        activeBudgetCategories.forEach { category ->
                            DropdownMenuItem(
                                text = { Text(categoryLabel(category)) },
                                leadingIcon = { CategoryIcon(category, size = Dimensions.Icon.inline, decorative = true) },
                                onClick = {
                                    onCategoryChange(category)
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

/** A field's error line, set below its glass card rather than inside it. */
@Composable
internal fun AddFieldError(message: String, modifier: Modifier = Modifier) {
    Text(
        text = message,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
        modifier = modifier.padding(start = Dimensions.Padding.cardCompact, top = Spacing.xs)
    )
}

/** What the receipt picker says when a picked PDF is turned away. */
fun ReceiptManager.PdfProblem.message(): UiText = UiText.Res(
    when (this) {
        ReceiptManager.PdfProblem.TOO_LARGE -> R.string.add_receipt_pdf_too_large
        ReceiptManager.PdfProblem.UNREADABLE -> R.string.add_receipt_pdf_unreadable
    }
)

/**
 * The transaction-type chips on one scrolling line: wrapped, the last two types sat
 * alone on a second row behind the chips' tall touch targets. The clipped edge fades,
 * so a chip past it (Investment) reads as "scroll for more" (#203).
 */
@Composable
internal fun AddTransactionTypeRow(
    selected: TransactionType,
    onSelect: (TransactionType) -> Unit,
    modifier: Modifier = Modifier,
) {
    val typeScroll = rememberScrollState()
    Row(
        modifier = modifier
            .fillMaxWidth()
            // Wide enough to wash out most of the cut chip, so it reads as "more", not clipped.
            .edgeFades(Spacing.xl + Spacing.md, start = typeScroll.canScrollBackward, end = typeScroll.canScrollForward)
            .horizontalScroll(typeScroll),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        TransactionType.entries.forEach { type ->
            AddChoiceChip(
                selected = selected == type,
                onClick = { onSelect(type) },
                label = stringResource(transactionTypeLabel(type))
            )
        }
    }
}
