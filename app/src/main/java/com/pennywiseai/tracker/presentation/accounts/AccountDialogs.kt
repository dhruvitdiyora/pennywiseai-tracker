package com.pennywiseai.tracker.presentation.accounts

import androidx.compose.runtime.saveable.rememberSaveable
import com.pennywiseai.tracker.ui.components.tonalTextFieldColors
import androidx.compose.material3.TextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import com.pennywiseai.tracker.ui.text.withCommittedText
import com.pennywiseai.tracker.ui.components.FormSheetButtons
import com.pennywiseai.tracker.ui.components.PennyWiseFormSheet
import com.pennywiseai.tracker.ui.components.orSupporting
import com.pennywiseai.tracker.ui.components.rememberAmountEntry
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.entity.AccountBalanceEntity
import com.pennywiseai.tracker.data.database.entity.CardEntity
import com.pennywiseai.tracker.data.database.entity.CardType
import com.pennywiseai.tracker.presentation.people.TonalTextField
import com.pennywiseai.tracker.ui.components.BrandIcon
import com.pennywiseai.tracker.ui.components.PennyWiseConfirmDialog
import com.pennywiseai.tracker.ui.components.cards.glassBorder
import com.pennywiseai.tracker.ui.components.maskedAccountDigits
import com.pennywiseai.tracker.ui.components.pennyWiseSegmentedButtonColors
import com.pennywiseai.tracker.ui.components.shownName
import com.pennywiseai.tracker.ui.icons.iconax.CalendarEdit
import com.pennywiseai.tracker.ui.icons.iconax.Card
import com.pennywiseai.tracker.ui.icons.iconax.Edit2
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.NotificationBing
import com.pennywiseai.tracker.ui.icons.iconax.Trash
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.PennyWiseText
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.ui.theme.tabular
import com.pennywiseai.tracker.utils.CurrencyFormatter
import java.math.BigDecimal

/*
 * The small entry forms of Manage Accounts, on the app's form sheet (upstream
 * #1592): title on top, tonal fields, and Cashiro's split Cancel / Save footer
 * pinned under them. A third action (Clear) sits as a text button under the fields.
 */

/** Earliest and latest day of the month a statement date can fall on. */
private const val STATEMENT_DAY_MIN = 1
private const val STATEMENT_DAY_MAX = 28

@Composable
internal fun StatementDayPickerDialog(
    currentDay: Int?,
    onDismiss: () -> Unit,
    onConfirm: (Int?) -> Unit
) {
    var selectedDay by remember { mutableIntStateOf(currentDay ?: STATEMENT_DAY_MIN) }

    // Upstream's form sheet on our chrome (#1592): a form with fields is a sheet, not a dialog.
    PennyWiseFormSheet(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.manage_accounts_statement_dialog_title),
        actions = {
            FormSheetButtons(
                dismissText = stringResource(R.string.accounts_action_cancel),
                confirmText = stringResource(R.string.accounts_action_save),
                // Read the fields at the tap: a Save in the same frame as an edit gets the edit.
                onConfirm = withCommittedText { onConfirm(selectedDay) },
            )
        },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            Text(
                text = stringResource(R.string.manage_accounts_statement_dialog_description),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.lg)
            ) {
                FilledTonalIconButton(
                    onClick = { if (selectedDay > STATEMENT_DAY_MIN) selectedDay-- }
                ) {
                    Icon(
                        Icons.Rounded.Remove,
                        contentDescription = stringResource(R.string.manage_accounts_decrease)
                    )
                }
                Text(
                    text = "$selectedDay",
                    style = MaterialTheme.typography.headlineMedium.tabular()
                )
                FilledTonalIconButton(
                    onClick = { if (selectedDay < STATEMENT_DAY_MAX) selectedDay++ }
                ) {
                    Icon(
                        Icons.Rounded.Add,
                        contentDescription = stringResource(R.string.manage_accounts_increase)
                    )
                }
            }
            if (currentDay != null) {
                ClearTextButton(onClick = { onConfirm(null) })
            }
        }
    }
}

/** The quiet third action of an entry dialog: removes the saved value. */
@Composable
private fun ClearTextButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    TextButton(
        onClick = onClick,
        modifier = modifier,
        shapes = ButtonDefaults.shapes(),
        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
    ) {
        Text(stringResource(R.string.manage_accounts_action_clear))
    }
}

@Composable
internal fun LowBalanceThresholdDialog(
    currentThreshold: BigDecimal?,
    accountLabel: String,
    currency: String,
    currentBalance: BigDecimal,
    onDismiss: () -> Unit,
    onConfirm: (BigDecimal?) -> Unit
) {
    var text by rememberSaveable { mutableStateOf(currentThreshold?.toPlainString().orEmpty()) }
    val parsed = text.trim().toBigDecimalOrNull()
    // Sums typed into the threshold, with the operator row above the keyboard.
    val entry = rememberAmountEntry(text, { text = it }, currency)
    val sum = entry.sumHint

    // Upstream's form sheet on our chrome (#1592): a form with fields is a sheet, not a dialog.
    PennyWiseFormSheet(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.manage_accounts_low_balance_alert),
        actions = {
            FormSheetButtons(
                dismissText = stringResource(R.string.accounts_action_cancel),
                confirmText = stringResource(R.string.accounts_action_save),
                // Read the fields at the tap: a Save in the same frame as an edit gets the edit.
                onConfirm = withCommittedText { onConfirm(parsed) },
                confirmEnabled = parsed != null && parsed >= BigDecimal.ZERO && !entry.isUnfinished && sum?.isError != true,
            )
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Text(
                text = accountLabel,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = stringResource(
                    R.string.manage_accounts_low_balance_alert_description,
                    CurrencyFormatter.formatCurrency(currentBalance, currency)
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            TextField(
                state = entry.state,
                inputTransformation = entry.inputTransformation,
                label = { Text(stringResource(R.string.manage_accounts_threshold_label, currency), fontWeight = FontWeight.SemiBold) },
                lineLimits = TextFieldLineLimits.SingleLine,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                isError = sum?.isError == true,
                supportingText = sum.orSupporting(),
                shape = MaterialTheme.shapes.large,
                colors = tonalTextFieldColors(),
                modifier = Modifier.fillMaxWidth().then(entry.modifier),
            )
            if (currentThreshold != null) {
                ClearTextButton(onClick = { onConfirm(null) }, modifier = Modifier.align(Alignment.End))
            }
        }
    }
}

@Composable
internal fun AccountAliasDialog(
    currentAlias: String?,
    accountLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String?) -> Unit
) {
    var aliasText by remember { mutableStateOf(currentAlias.orEmpty()) }

    // Upstream's form sheet on our chrome (#1592): a form with fields is a sheet, not a dialog.
    PennyWiseFormSheet(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.manage_accounts_rename_title),
        actions = {
            FormSheetButtons(
                dismissText = stringResource(R.string.accounts_action_cancel),
                confirmText = stringResource(R.string.accounts_action_save),
                // Read the fields at the tap: a Save in the same frame as an edit gets the edit.
                onConfirm = withCommittedText { onConfirm(aliasText.trim().ifBlank { null }) },
            )
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Text(
                text = accountLabel,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            TonalTextField(
                value = aliasText,
                onValueChange = { aliasText = it },
                label = stringResource(R.string.manage_accounts_alias_label),
                placeholder = stringResource(R.string.manage_accounts_alias_placeholder)
            )
            Text(
                text = stringResource(R.string.manage_accounts_alias_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EditCardDialog(
    card: CardEntity,
    onDismiss: () -> Unit,
    onConfirm: (
        bankName: String,
        cardType: CardType,
        nickname: String?
    ) -> Unit
) {
    var bankName by remember { mutableStateOf(card.bankName) }
    var cardType by remember { mutableStateOf(card.cardType) }
    var nickname by remember { mutableStateOf(card.nickname.orEmpty()) }

    // Upstream's form sheet on our chrome (#1592): a form with fields is a sheet, not a dialog.
    PennyWiseFormSheet(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.manage_accounts_edit_card_title),
        actions = {
            FormSheetButtons(
                dismissText = stringResource(R.string.accounts_action_cancel),
                confirmText = stringResource(R.string.accounts_action_save),
                // Read the fields at the tap: a Save in the same frame as an edit gets the edit.
                onConfirm = withCommittedText { onConfirm(bankName, cardType, nickname.ifBlank { null }) },
                confirmEnabled = bankName.isNotBlank(),
            )
        },
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            Text(
                text = maskedAccountDigits(card.cardLast4) ?: card.cardLast4,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            TonalTextField(
                value = bankName,
                onValueChange = { bankName = it },
                label = stringResource(R.string.manage_accounts_bank_label)
            )
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text(
                    text = stringResource(R.string.manage_accounts_card_type_label),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    val options = listOf(
                        CardType.DEBIT to stringResource(R.string.manage_accounts_card_type_debit),
                        CardType.CREDIT to stringResource(R.string.manage_accounts_card_type_credit)
                    )
                    options.forEachIndexed { index, (type, label) ->
                        SegmentedButton(
                            selected = cardType == type,
                            onClick = { cardType = type },
                            shape = SegmentedButtonDefaults.itemShape(index, options.size),
                            colors = pennyWiseSegmentedButtonColors()
                        ) { Text(label) }
                    }
                }
            }
            TonalTextField(
                value = nickname,
                onValueChange = { nickname = it },
                label = stringResource(R.string.manage_accounts_nickname_label)
            )
        }
    }
}

@Composable
internal fun LinkCardDialog(
    card: CardEntity,
    accounts: List<AccountBalanceEntity>,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var selectedAccount by remember { mutableStateOf<String?>(null) }
    val scheme = MaterialTheme.colorScheme

    // Upstream's form sheet on our chrome (#1592): a form with fields is a sheet, not a dialog.
    PennyWiseFormSheet(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.manage_accounts_link_card_title),
        actions = {
            FormSheetButtons(
                dismissText = stringResource(R.string.accounts_action_cancel),
                confirmText = stringResource(R.string.manage_accounts_action_link),
                // Read the fields at the tap: a Save in the same frame as an edit gets the edit.
                onConfirm = withCommittedText { selectedAccount?.let(onConfirm) },
                confirmEnabled = selectedAccount != null,
            )
        },
    ) {
        Text(
            text = stringResource(
                R.string.manage_accounts_card_identity,
                card.bankName,
                card.cardLast4
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            if (accounts.isEmpty()) {
                Text(
                    text = stringResource(R.string.manage_accounts_link_no_accounts, card.bankName),
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant
                )
            } else {
                Text(
                    text = stringResource(R.string.manage_accounts_link_select_account),
                    style = MaterialTheme.typography.bodyMedium
                )
                accounts.forEach { account ->
                    val isSelected = selectedAccount == account.accountLast4
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = if (isSelected) scheme.primaryContainer else scheme.surfaceContainerLow,
                        shape = MaterialTheme.shapes.large,
                        border = if (isSelected) glassBorder(scheme.primary) else null,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .selectable(
                                    selected = isSelected,
                                    role = Role.RadioButton,
                                    onClick = { selectedAccount = account.accountLast4 }
                                )
                                .padding(Spacing.smd),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.smd),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AccountAvatar(account = account, size = Dimensions.Icon.list)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = account.shownName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = if (isSelected) scheme.onPrimaryContainer else scheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                maskedAccountDigits(account.accountLast4)?.takeIf { !account.alias.isNullOrBlank() }?.let { digits ->
                                    Text(
                                        text = digits,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isSelected) scheme.onPrimaryContainer else scheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = CurrencyFormatter.formatCurrency(account.balance, account.currency),
                                    style = PennyWiseText.amountSmall,
                                    color = if (isSelected) scheme.onPrimaryContainer else scheme.onSurfaceVariant
                                )
                            }
                            if (isSelected) {
                                Icon(
                                    Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = scheme.onPrimaryContainer,
                                    modifier = Modifier.size(Dimensions.Icon.medium)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun DeleteAccountConfirmDialog(
    bankName: String,
    accountLast4: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme

    PennyWiseConfirmDialog(
        title = stringResource(R.string.manage_accounts_delete_title),
        icon = Iconax.Trash,
        confirmLabel = stringResource(R.string.accounts_action_delete),
        onConfirm = onConfirm,
        dismissLabel = stringResource(R.string.accounts_action_cancel),
        onDismiss = onDismiss,
        destructive = true,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            Text(
                text = stringResource(R.string.manage_accounts_delete_message),
                style = MaterialTheme.typography.bodyMedium
            )
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = scheme.surfaceContainerLow
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(Spacing.smd),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.smd),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BrandIcon(
                        merchantName = bankName,
                        size = Dimensions.Icon.list,
                        showBackground = true
                    )
                    Column {
                        Text(
                            text = bankName,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        // A placeholder code ("S025") is not an account number.
                        if (maskedAccountDigits(accountLast4) != null) {
                            Text(
                                text = stringResource(R.string.manage_accounts_account_ending_in, accountLast4.takeLast(4)),
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            Text(
                text = stringResource(R.string.manage_accounts_delete_warning),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.error
            )
        }
    }
}
