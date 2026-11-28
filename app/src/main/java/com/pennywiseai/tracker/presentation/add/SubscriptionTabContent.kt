package com.pennywiseai.tracker.presentation.add

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Percent
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.entity.SubscriptionDirection
import com.pennywiseai.tracker.presentation.subscriptions.CustomBillingCycleEditor
import com.pennywiseai.tracker.presentation.subscriptions.subscriptionBillingCycleLabel
import com.pennywiseai.tracker.ui.components.QuickCategoryPickerSheet
import com.pennywiseai.tracker.ui.components.cards.GlassCard
import com.pennywiseai.tracker.ui.components.cards.ListItemPosition
import com.pennywiseai.tracker.ui.components.cards.toShape
import com.pennywiseai.tracker.ui.components.forPicker
import com.pennywiseai.tracker.ui.effects.overScrollVertical
import com.pennywiseai.tracker.ui.effects.rememberOverscrollFlingBehavior
import com.pennywiseai.tracker.ui.icons.iconax.DocumentText2
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.Information
import com.pennywiseai.tracker.ui.icons.iconax.Status
import com.pennywiseai.tracker.ui.icons.iconax.VideoPlay
import com.pennywiseai.tracker.ui.icons.iconax.VideoTime
import com.pennywiseai.tracker.ui.icons.iconax.Wallet3
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.utils.AppDates
import com.pennywiseai.tracker.utils.CurrencyFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubscriptionTabContent(
    viewModel: AddViewModel,
    onSave: () -> Unit
) {
    val uiState by viewModel.subscriptionUiState.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val accounts by viewModel.accounts.collectAsStateWithLifecycle()

    var showDatePicker by remember { mutableStateOf(false) }
    var showCategoryPicker by remember { mutableStateOf(false) }
    var showBillingCycleMenu by remember { mutableStateOf(false) }
    var showAccountSheet by remember { mutableStateOf(false) }
    var showAmountCalculator by remember { mutableStateOf(false) }
    // Closing the picker would hand focus back to a text field and pop its keyboard up again.
    val focusManager = LocalFocusManager.current

    val topShape = ListItemPosition.Top.toShape()
    val middleShape = ListItemPosition.Middle.toShape()
    val bottomShape = ListItemPosition.Bottom.toShape()
    val fullShape = ListItemPosition.Single.toShape()
    val scrollState = rememberScrollState()

    val billingCycles = listOf(
        "Monthly" to R.string.subscription_cycle_monthly,
        "Quarterly" to R.string.subscription_cycle_quarterly,
        "Semi-Annual" to R.string.subscription_cycle_semi_annual,
        "Annual" to R.string.subscription_cycle_annual,
        "Weekly" to R.string.subscription_cycle_weekly,
        "Custom" to R.string.subscription_cycle_custom,
    )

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
            // Error banner
            uiState.error?.let { errorMessage ->
                AddErrorBanner(message = errorMessage.asString())
            }

            // ── Amount hero ──
            AddAmountHero(
                amount = uiState.amount,
                currency = uiState.currency,
                onAmountChange = viewModel::updateSubscriptionAmount,
                onCurrencyChange = viewModel::updateSubscriptionCurrency,
                onOpenCalculator = { showAmountCalculator = true },
                error = uiState.amountError?.asString()
            )

            // Income / Expense direction toggle (#371). Income subscriptions
            // get phantom-created on schedule (for accounts that don't send
            // SMS — wallets, allowances). Expense subscriptions match
            // incoming bank-debit SMS like today.
            SubscriptionDirectionSection(
                direction = uiState.direction,
                onDirectionChange = viewModel::updateSubscriptionDirection
            )

            // Billing cycle + Next payment date row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                // Billing cycle
                ExposedDropdownMenuBox(
                    expanded = showBillingCycleMenu,
                    onExpandedChange = { showBillingCycleMenu = it },
                    modifier = Modifier.weight(1f)
                ) {
                    TextField(
                        value = subscriptionBillingCycleLabel(uiState.billingCycle),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(stringResource(R.string.add_sub_billing_cycle), fontWeight = FontWeight.SemiBold) },
                        leadingIcon = { Icon(Iconax.VideoTime, contentDescription = null) },
                        trailingIcon = { Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .addGlassField(fullShape)
                            .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
                        singleLine = true,
                        shape = fullShape,
                        colors = addGlassFieldColors()
                    )

                    ExposedDropdownMenu(
                        expanded = showBillingCycleMenu,
                        onDismissRequest = { showBillingCycleMenu = false }
                    ) {
                        billingCycles.forEach { (cycle, labelResource) ->
                            DropdownMenuItem(
                                text = { Text(stringResource(labelResource)) },
                                onClick = {
                                    viewModel.updateSubscriptionBillingCycle(cycle)
                                    showBillingCycleMenu = false
                                }
                            )
                        }
                    }
                }

                // Next payment date
                AddDateCard(
                    dateLabel = uiState.nextPaymentDate.format(AppDates.dateFormatter()),
                    onClickLabel = stringResource(R.string.subscriptions_edit_next_date),
                    onClick = { focusManager.clearFocus(); showDatePicker = true },
                    modifier = Modifier.weight(1f)
                )
            }

            if (uiState.isCustomCycle) {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    contentPadding = Dimensions.Padding.cardCompact
                ) {
                    CustomBillingCycleEditor(
                        countInput = uiState.customCycleCountInput,
                        unit = uiState.customCycleUnit,
                        onCountChanged = viewModel::updateSubscriptionCustomCycleCountInput,
                        onUnitChanged = viewModel::updateSubscriptionCustomCycleUnit,
                    )
                }
            }

            // Ends after N payments (#1061): an EMI or instalment plan stops on its last one.
            if (uiState.direction != com.pennywiseai.tracker.data.database.entity.SubscriptionDirection.INCOME) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(Spacing.Layout.groupedListGap)
                ) {
                    val endsShape = if (uiState.totalPayments.isNotEmpty()) topShape else fullShape
                    TextField(
                        value = uiState.totalPayments,
                        onValueChange = viewModel::updateSubscriptionTotalPayments,
                        label = { Text(stringResource(R.string.add_sub_ends_after), fontWeight = FontWeight.SemiBold) },
                        supportingText = { Text(stringResource(R.string.add_sub_ends_after_hint)) },
                        leadingIcon = { Icon(Iconax.Status, contentDescription = null) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .addGlassField(endsShape),
                        shape = endsShape,
                        colors = addGlassFieldColors()
                    )
                    // A plan added after it started: "3 of 12 paid", not "0 of 12".
                    if (uiState.totalPayments.isNotEmpty()) {
                        TextField(
                            value = uiState.paymentsMade,
                            onValueChange = viewModel::updateSubscriptionPaymentsMade,
                            label = { Text(stringResource(R.string.add_sub_already_paid), fontWeight = FontWeight.SemiBold) },
                            isError = uiState.paymentsMadeError,
                            supportingText = if (uiState.paymentsMadeError) {
                                { Text(stringResource(R.string.add_sub_already_paid_error)) }
                            } else null,
                            leadingIcon = { Icon(Icons.Rounded.CheckCircle, contentDescription = null) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .addGlassField(middleShape, isError = uiState.paymentsMadeError),
                            shape = middleShape,
                            colors = addGlassFieldColors()
                        )
                        // Optional loan terms: with both, the plan gets an EMI schedule.
                        TextField(
                            value = uiState.loanPrincipal,
                            onValueChange = viewModel::updateSubscriptionLoanPrincipal,
                            label = { Text(stringResource(R.string.add_sub_loan_amount), fontWeight = FontWeight.SemiBold) },
                            leadingIcon = { Icon(Iconax.Wallet3, contentDescription = null) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .addGlassField(middleShape),
                            shape = middleShape,
                            colors = addGlassFieldColors()
                        )
                        TextField(
                            value = uiState.interestRate,
                            onValueChange = viewModel::updateSubscriptionInterestRate,
                            label = { Text(stringResource(R.string.add_sub_interest_rate), fontWeight = FontWeight.SemiBold) },
                            isError = uiState.interestRateError,
                            supportingText = {
                                Text(
                                    stringResource(
                                        if (uiState.interestRateError) R.string.add_sub_interest_rate_error
                                        else R.string.add_sub_loan_terms_hint
                                    )
                                )
                            },
                            leadingIcon = { Icon(Icons.Rounded.Percent, contentDescription = null) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .addGlassField(bottomShape, isError = uiState.interestRateError),
                            shape = bottomShape,
                            colors = addGlassFieldColors()
                        )
                        // Offer, never overwrite: the amount only changes on a tap.
                        val suggested = uiState.suggestedEmi
                        if (suggested != null && uiState.amount.toBigDecimalOrNull()?.compareTo(suggested) != 0) {
                            EmiSuggestionChip(
                                label = stringResource(
                                    R.string.add_sub_use_emi,
                                    CurrencyFormatter.formatCurrency(suggested, uiState.currency)
                                ),
                                onClick = viewModel::applySuggestedEmi
                            )
                        }
                    }
                }
            }

            // ── Funding account (optional) ──
            // When set, marking this subscription paid (or an auto-created
            // scheduled income) moves the chosen account's balance. Leaving it
            // unset keeps the subscription unlinked, exactly like before. (#570)
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(Spacing.Layout.groupedListGap)
            ) {
                AddAccountSelectorCard(
                    account = uiState.selectedAccount,
                    placeholder = stringResource(R.string.add_sub_paid_from),
                    shape = topShape,
                    onClick = { showAccountSheet = true },
                    onClear = { viewModel.updateSubscriptionAccount(null) }
                )

                AddCategorySelector(
                    category = uiState.category,
                    error = uiState.categoryError?.asString(),
                    position = ListItemPosition.Bottom,
                    onClick = { showCategoryPicker = true },
                    minHeight = Dimensions.Component.listItemMinHeightTwoLine
                )
            }

            // Service name + notes remain a separate connected group after the
            // funding context has been chosen.
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(Spacing.Layout.groupedListGap)
            ) {
                TextField(
                    value = uiState.serviceName,
                    onValueChange = viewModel::updateSubscriptionService,
                    label = {
                        Text(
                            stringResource(R.string.add_sub_service_name),
                            fontWeight = FontWeight.SemiBold
                        )
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .addGlassField(topShape, isError = uiState.serviceError != null),
                    shape = topShape,
                    leadingIcon = { Icon(Iconax.VideoPlay, contentDescription = null) },
                    isError = uiState.serviceError != null,
                    colors = addGlassFieldColors()
                )

                TextField(
                    value = uiState.notes,
                    onValueChange = viewModel::updateSubscriptionNotes,
                    label = {
                        Text(
                            stringResource(R.string.add_field_notes),
                            fontWeight = FontWeight.SemiBold
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .addGlassField(bottomShape),
                    shape = bottomShape,
                    leadingIcon = { Icon(Iconax.DocumentText2, contentDescription = null) },
                    colors = addGlassFieldColors()
                )
                uiState.serviceError?.let { error -> AddFieldError(error.asString()) }
            }

            // Keeps the last field clear of the pinned Save bar.
            AddSaveBarClearance()
        }

        // Sticky Save Button
        AddSaveBar(
            enabled = uiState.isValid && !uiState.isLoading,
            isLoading = uiState.isLoading,
            onClick = { viewModel.saveSubscription(onSuccess = onSave) }
        )
    }

    if (showAccountSheet) {
        AddAccountPickerSheet(
            accounts = accounts,
            selectedAccount = uiState.selectedAccount,
            allowManualEntry = true,
            onAccountSelected = { account ->
                viewModel.updateSubscriptionAccount(account)
                showAccountSheet = false
            },
            onDismissRequest = { showAccountSheet = false }
        )
    }

    if (showCategoryPicker) {
        QuickCategoryPickerSheet(
            currentCategory = uiState.category,
            // Income subscriptions pick income categories, like the transaction tab (#854);
            // hidden categories are left out (#736).
            categories = categories.forPicker(
                uiState.direction == com.pennywiseai.tracker.data.database.entity.SubscriptionDirection.INCOME
            ),
            title = stringResource(R.string.category_picker_select_title),
            searchPlaceholder = stringResource(R.string.category_picker_search_placeholder),
            onCategorySelected = { category ->
                viewModel.updateSubscriptionCategory(category)
                showCategoryPicker = false
            },
            onDismiss = { showCategoryPicker = false }
        )
    }

    if (showAmountCalculator) {
        AmountCalculatorSheet(
            initialAmount = uiState.amount,
            onDismiss = { showAmountCalculator = false },
            onApply = { amount ->
                viewModel.updateSubscriptionAmount(amount)
                showAmountCalculator = false
            },
            currencyCode = uiState.currency
        )
    }

    // Date Picker Dialog
    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = uiState.nextPaymentDate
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
                            viewModel.updateSubscriptionNextPaymentDate(millis)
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
}

/**
 * Expense / Income choice (as chips, matching the transaction-type row) plus the
 * explanation of what the chosen direction does.
 */
@Composable
internal fun SubscriptionDirectionSection(
    direction: SubscriptionDirection,
    onDirectionChange: (SubscriptionDirection) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isIncome = direction == SubscriptionDirection.INCOME
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        AddSectionLabel(text = stringResource(R.string.add_sub_direction_label))

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            AddChoiceChip(
                selected = !isIncome,
                onClick = { onDirectionChange(SubscriptionDirection.EXPENSE) },
                label = stringResource(R.string.add_sub_direction_expense)
            )
            AddChoiceChip(
                selected = isIncome,
                onClick = { onDirectionChange(SubscriptionDirection.INCOME) },
                label = stringResource(R.string.add_sub_direction_income)
            )
        }

        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            tint = MaterialTheme.colorScheme.primaryContainer,
            contentPadding = Dimensions.Padding.cardCompact
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    Iconax.Information,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(Dimensions.Icon.medium)
                )
                Text(
                    text = stringResource(
                        if (isIncome) R.string.add_sub_info_income
                        else R.string.add_subscription_expense_info
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }
}

/** "Use EMI ₹x": fills the instalment from the loan amount and rate, on tap. */
@Composable
private fun EmiSuggestionChip(label: String, onClick: () -> Unit) {
    AssistChip(
        onClick = onClick,
        label = { Text(label) },
        modifier = Modifier.addGlassField(CircleShape),
        leadingIcon = {
            Icon(
                Icons.Rounded.Calculate,
                contentDescription = null,
                modifier = Modifier.size(AssistChipDefaults.IconSize)
            )
        },
        shape = CircleShape,
        colors = addChipColors(),
        border = null
    )
}
