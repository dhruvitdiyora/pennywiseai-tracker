package com.pennywiseai.tracker.presentation.accounts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.SelectableDropdownMenuItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.entity.AccountBalanceEntity
import com.pennywiseai.tracker.domain.model.AccountType
import com.pennywiseai.tracker.domain.model.getAccountType
import com.pennywiseai.tracker.presentation.analytics.icon
import com.pennywiseai.tracker.presentation.people.TonalTextField
import com.pennywiseai.tracker.ui.components.PennyWiseBottomSheet
import com.pennywiseai.tracker.ui.components.PennyWiseDropdownMenu
import com.pennywiseai.tracker.ui.components.cards.GroupedRow
import com.pennywiseai.tracker.ui.components.cards.ListItemPosition
import com.pennywiseai.tracker.ui.components.displayName
import com.pennywiseai.tracker.ui.components.maskedAccountDigits
import com.pennywiseai.tracker.ui.components.pennyWiseSwitchColors
import com.pennywiseai.tracker.ui.components.pennyWiseWideButtonColors
import com.pennywiseai.tracker.ui.icons.iconax.Card
import com.pennywiseai.tracker.ui.icons.iconax.Folder2
import com.pennywiseai.tracker.ui.icons.iconax.Gallery
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.Padlock
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.utils.CurrencyFormatter
import java.math.BigDecimal

/** A balance, outstanding or limit field accepts digits and one decimal point. */
private val AmountInputPattern = Regex("^\\d*\\.?\\d*$")

/**
 * Edits an account's name, currency and balance (and a credit card's limit) in
 * a bottom sheet with a live preview of the account card above the fields. The
 * account number is shown but locked: it is the account's identity.
 *
 * The inputs keep the text-entry rules this dialog always had: digits and one
 * decimal point, parsed to exact `BigDecimal`s on save.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EditAccountSheet(
    account: AccountBalanceEntity,
    onDismiss: () -> Unit,
    onConfirm: (bankName: String, balance: BigDecimal, creditLimit: BigDecimal?, currency: String, type: AccountType) -> Unit,
    /** The linked rewards card's name, or null when none is set. Credit cards only. */
    rewardsCardName: String? = null,
    /** Opens the card picker; the row is hidden when null. */
    onPickRewardsCard: (() -> Unit)? = null,
    /** Groups already in use, for the group picker. */
    groupNames: List<String> = emptyList(),
    /**
     * Receives the account options (net worth, group, icon, note) just before
     * [onConfirm]; when null the options block is not shown.
     */
    onOptionsChange: ((AccountOptionsEdit) -> Unit)? = null,
) {
    // Editable for every account, SMS-created ones included (#792).
    var selectedType by remember { mutableStateOf(account.getAccountType()) }
    var showTypeMenu by remember { mutableStateOf(false) }
    val isCreditForm = selectedType == AccountType.CREDIT
    var bankNameText by remember { mutableStateOf(account.bankName) }
    var balanceText by remember { mutableStateOf(account.balance.toString()) }
    var creditLimitText by remember { mutableStateOf(account.creditLimit?.toString() ?: "") }
    // Pre-fill with the *resolved* currency (what the account actually displays), not
    // the raw stored value — an SMS-tracked non-INR account stores the INR default but
    // shows the parser currency. Seeding from the raw value would let an unrelated edit
    // silently lock the account to INR.
    var currencyText by remember {
        mutableStateOf(
            CurrencyFormatter.resolveAccountCurrency(
                sourceType = account.sourceType,
                storedCurrency = account.currency,
                bankName = account.bankName
            )
        )
    }
    var showCurrencySheet by remember { mutableStateOf(false) }
    var includeInNetWorth by remember { mutableStateOf(account.includeInNetWorth) }
    var groupText by remember { mutableStateOf(account.accountGroup) }
    var iconValue by remember { mutableStateOf(account.accountIcon) }
    var noteText by remember { mutableStateOf(account.accountNote.orEmpty()) }
    var showGroupSheet by remember { mutableStateOf(false) }
    var showIconSheet by remember { mutableStateOf(false) }

    val isValid = bankNameText.isNotBlank() &&
        balanceText.isNotBlank() &&
        balanceText.toDoubleOrNull() != null &&
        // The limit is optional, as it is when adding a card (#1707).
        (!isCreditForm || creditLimitText.isBlank() || creditLimitText.toDoubleOrNull() != null)

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scheme = MaterialTheme.colorScheme
    val symbol = CurrencyFormatter.getCurrencySymbol(currencyText)
    val outstanding = balanceText.toBigDecimalOrNull() ?: BigDecimal.ZERO
    val limit = creditLimitText.toBigDecimalOrNull() ?: BigDecimal.ZERO
    // Bank name, account number, currency, balance and (credit cards) limit read
    // as one connected block of fields.
    // Plus the account type row (#792).
    val fieldCount = if (isCreditForm) 6 else 5

    PennyWiseBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .imePadding()
                .padding(
                    start = Dimensions.Padding.dialog,
                    end = Dimensions.Padding.dialog,
                    bottom = Spacing.lg,
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
            ) {
                Text(
                    text = stringResource(R.string.manage_accounts_edit_account_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = selectedType.displayName(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }

            // Live preview: the card updates as the name, currency and amounts change.
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                AccountPreviewCard(
                    bankName = bankNameText,
                    accountLast4 = account.accountLast4,
                    balance = outstanding,
                    currencyCode = currencyText,
                    accountType = selectedType,
                    creditLimit = if (isCreditForm) limit else null,
                    icon = iconValue,
                )
                Text(
                    text = stringResource(R.string.account_editor_preview_caption),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(Spacing.Layout.groupedListGap)) {
                // Bank Name (Editable)
                TonalTextField(
                    value = bankNameText,
                    onValueChange = { bankNameText = it },
                    label = stringResource(R.string.manage_accounts_bank_name_label),
                    position = ListItemPosition.from(0, fieldCount),
                )

                // Account Number (Read-only)
                AccountPickerField(
                    label = stringResource(R.string.manage_accounts_account_number_label),
                    // The stored code as it is: real digits masked, a placeholder or name shown plain.
                    value = maskedAccountDigits(account.accountLast4)
                        ?: account.accountLast4.takeUnless { it == AccountBalanceEntity.WALLET_ACCOUNT_MARKER }.orEmpty(),
                    position = ListItemPosition.from(1, fieldCount),
                    leadingIcon = Iconax.Padlock,
                    leadingIconDescription = stringResource(R.string.manage_accounts_read_only),
                )

                // Currency (editable — lets an existing account switch currency)
                AccountPickerField(
                    label = stringResource(R.string.add_account_currency_label),
                    value = currencyDisplay(currencyText),
                    position = ListItemPosition.from(2, fieldCount),
                    trailingIcon = Icons.Rounded.KeyboardArrowDown,
                    onClick = { showCurrencySheet = true },
                )

                // Account type (#792). Changing it only changes how the balance is
                // counted from now on; past transactions are not rewritten.
                Box {
                    AccountPickerField(
                        label = stringResource(R.string.add_account_type_label),
                        value = selectedType.displayName(),
                        position = ListItemPosition.from(3, fieldCount),
                        trailingIcon = Icons.Rounded.KeyboardArrowDown,
                        onClick = { showTypeMenu = true },
                    )
                    PennyWiseDropdownMenu(
                        expanded = showTypeMenu,
                        onDismissRequest = { showTypeMenu = false },
                    ) {
                        val types = AccountType.entries
                        types.forEachIndexed { index, type ->
                            SelectableDropdownMenuItem(
                                selected = type == selectedType,
                                text = { Text(type.displayName()) },
                                leadingIcon = { Icon(type.icon, contentDescription = null) },
                                selectedLeadingIcon = { Icon(Icons.Rounded.Check, contentDescription = null) },
                                shapes = MenuDefaults.itemShape(index, types.size),
                                colors = MenuDefaults.selectableItemColors(containerColor = Color.Transparent),
                                onClick = {
                                    selectedType = type
                                    showTypeMenu = false
                                },
                            )
                        }
                    }
                }

                if (isCreditForm) {
                    // Outstanding Balance (Credit Card)
                    TonalTextField(
                        value = balanceText,
                        onValueChange = { text ->
                            if (text.matches(AmountInputPattern)) balanceText = text
                        },
                        label = stringResource(R.string.manage_accounts_outstanding_balance),
                        placeholder = stringResource(R.string.manage_accounts_amount_placeholder),
                        supportingText = stringResource(R.string.manage_accounts_outstanding_balance_hint),
                        prefix = { Text(symbol) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        position = ListItemPosition.from(4, fieldCount),
                    )

                    // Credit Limit
                    TonalTextField(
                        value = creditLimitText,
                        onValueChange = { text ->
                            if (text.matches(AmountInputPattern)) creditLimitText = text
                        },
                        label = stringResource(R.string.manage_accounts_credit_limit),
                        placeholder = stringResource(R.string.manage_accounts_credit_limit_placeholder),
                        supportingText = stringResource(R.string.add_account_credit_limit_hint),
                        prefix = { Text(symbol) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        position = ListItemPosition.from(5, fieldCount),
                    )
                } else {
                    // Account Balance (Regular Account)
                    TonalTextField(
                        value = balanceText,
                        onValueChange = { text ->
                            if (text.matches(AmountInputPattern)) balanceText = text
                        },
                        label = if (selectedType == AccountType.LOAN) {
                            stringResource(R.string.manage_accounts_outstanding_balance)
                        } else {
                            stringResource(R.string.manage_accounts_account_balance_label)
                        },
                        placeholder = stringResource(R.string.manage_accounts_amount_placeholder),
                        supportingText = if (selectedType == AccountType.LOAN) {
                            stringResource(R.string.manage_accounts_loan_outstanding_hint)
                        } else null,
                        prefix = { Text(symbol) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        position = ListItemPosition.from(4, fieldCount),
                    )
                }
            }

            if (isCreditForm && onPickRewardsCard != null) {
                AccountPickerField(
                    label = stringResource(R.string.card_picker_field_label),
                    value = rewardsCardName ?: stringResource(R.string.card_picker_field_none),
                    leadingIcon = Iconax.Card,
                    trailingIcon = Icons.Rounded.KeyboardArrowDown,
                    onClick = onPickRewardsCard,
                )
            }

            if (onOptionsChange != null) {
                AccountOptionsFields(
                    includeInNetWorth = includeInNetWorth,
                    onIncludeInNetWorthChange = { includeInNetWorth = it },
                    group = groupText,
                    onPickGroup = { showGroupSheet = true },
                    iconLabel = iconLabel(iconValue),
                    onPickIcon = { showIconSheet = true },
                    note = noteText,
                    onNoteChange = { noteText = it.take(MAX_NOTE_LENGTH) },
                )
            }

            if (selectedType != account.getAccountType()) {
                Text(
                    text = stringResource(R.string.manage_accounts_type_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            // Show available credit preview
            if (isCreditForm && limit > BigDecimal.ZERO) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = scheme.secondaryContainer,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(Spacing.smd),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.manage_accounts_available_credit_label),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSecondaryContainer,
                        )
                        Text(
                            text = CurrencyFormatter.formatCurrency(limit - outstanding, currencyText),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = scheme.onSecondaryContainer,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                FilledTonalButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = Dimensions.Component.fab),
                ) {
                    Text(stringResource(R.string.accounts_action_cancel))
                }
                Button(
                    colors = pennyWiseWideButtonColors(),
                    onClick = {
                        val balance = balanceText.toBigDecimalOrNull() ?: BigDecimal.ZERO
                        val creditLimit = if (isCreditForm) {
                            creditLimitText.toBigDecimalOrNull()
                        } else null
                        onOptionsChange?.invoke(
                            AccountOptionsEdit(
                                includeInNetWorth = includeInNetWorth,
                                group = groupText,
                                icon = iconValue,
                                note = noteText,
                            )
                        )
                        onConfirm(bankNameText, balance, creditLimit, currencyText, selectedType)
                    },
                    enabled = isValid,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = Dimensions.Component.fab),
                ) {
                    Text(stringResource(R.string.accounts_action_save))
                }
            }
        }
    }

    if (showCurrencySheet) {
        AccountCurrencySheet(
            selected = currencyText,
            onSelect = { code ->
                currencyText = code
                showCurrencySheet = false
            },
            onDismiss = { showCurrencySheet = false },
        )
    }
    if (showGroupSheet) {
        AccountGroupSheet(
            groups = groupNames,
            selected = groupText,
            onSelect = { name ->
                groupText = name
                showGroupSheet = false
            },
            onDismiss = { showGroupSheet = false },
        )
    }
    if (showIconSheet) {
        AccountIconSheet(
            bankName = bankNameText,
            selected = iconValue,
            onSelect = { value ->
                iconValue = value
                showIconSheet = false
            },
            onDismiss = { showIconSheet = false },
        )
    }
}

private const val MAX_NOTE_LENGTH = 200

/** The picker row's text for a stored icon: the brand's name, "Symbol", or the bank's logo. */
@Composable
private fun iconLabel(icon: String?): String = when (val parsed = AccountIcons.parse(icon)) {
    is AccountIcon.Brand -> parsed.name
    is AccountIcon.Glyph -> stringResource(R.string.account_options_icon_symbol)
    null -> stringResource(R.string.account_options_icon_default)
}

/**
 * The editor's account options: count in net worth, group, icon and note, as
 * one connected block of fields.
 */
@Composable
private fun AccountOptionsFields(
    includeInNetWorth: Boolean,
    onIncludeInNetWorthChange: (Boolean) -> Unit,
    group: String?,
    onPickGroup: () -> Unit,
    iconLabel: String,
    onPickIcon: () -> Unit,
    note: String,
    onNoteChange: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.Layout.groupedListGap)) {
        GroupedRow(
            position = ListItemPosition.from(0, 4),
            onClick = { onIncludeInNetWorthChange(!includeInNetWorth) },
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.account_options_include_net_worth),
                    style = MaterialTheme.typography.bodyLarge,
                )
                Text(
                    text = stringResource(R.string.account_options_include_net_worth_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = includeInNetWorth, onCheckedChange = onIncludeInNetWorthChange, colors = pennyWiseSwitchColors())
        }
        AccountPickerField(
            label = stringResource(R.string.account_options_group_label),
            value = group?.trim()?.takeIf { it.isNotEmpty() } ?: stringResource(R.string.account_options_group_none),
            position = ListItemPosition.from(1, 4),
            leadingIcon = Iconax.Folder2,
            trailingIcon = Icons.Rounded.KeyboardArrowDown,
            onClick = onPickGroup,
        )
        AccountPickerField(
            label = stringResource(R.string.account_options_icon_label),
            value = iconLabel,
            position = ListItemPosition.from(2, 4),
            leadingIcon = Iconax.Gallery,
            trailingIcon = Icons.Rounded.KeyboardArrowDown,
            onClick = onPickIcon,
        )
        TonalTextField(
            value = note,
            onValueChange = onNoteChange,
            label = stringResource(R.string.account_options_note_label),
            placeholder = stringResource(R.string.account_options_note_placeholder),
            singleLine = false,
            maxLines = 3,
            position = ListItemPosition.from(3, 4),
        )
    }
}

/**
 * The account card as it will look once saved, drawn from the values typed so
 * far — the editor's live preview. It never reads or writes the database, and
 * its single amount is formatted in the account's own [currencyCode].
 */
@Composable
internal fun AccountPreviewCard(
    bankName: String,
    accountLast4: String,
    balance: BigDecimal,
    currencyCode: String,
    accountType: AccountType,
    creditLimit: BigDecimal?,
    modifier: Modifier = Modifier,
    icon: String? = null,
) {
    val isCredit = accountType == AccountType.CREDIT
    val isCash = accountType == AccountType.CASH
    val isLoan = accountType == AccountType.LOAN
    val name = bankName.trim().ifEmpty { stringResource(R.string.account_editor_preview_name) }
    val subtitle = when {
        isCash -> stringResource(R.string.account_type_cash)
        accountLast4.isBlank() -> null
        else -> maskedAccountDigits(accountLast4)
    }
    val limitToShow = creditLimit?.takeIf { isCredit && it > BigDecimal.ZERO }
    val limitFooter: @Composable ColumnScope.() -> Unit = {
        if (limitToShow != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.manage_accounts_credit_limit),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = CurrencyFormatter.formatCurrency(limitToShow, currencyCode),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }

    AccountCardShell(
        merchantName = bankName,
        // A card's or a loan's balance is what's owed, as Manage Accounts labels it (#792).
        label = stringResource(
            if (isCredit || isLoan) R.string.manage_accounts_outstanding else R.string.manage_accounts_balance
        ),
        amount = CurrencyFormatter.formatCurrency(balance, currencyCode),
        title = name,
        subtitle = subtitle,
        avatar = { AccountAvatar(bankName = bankName, isCash = isCash, isLoan = isLoan, icon = icon) },
        modifier = modifier,
        footer = if (limitToShow != null) limitFooter else null,
    )
}
