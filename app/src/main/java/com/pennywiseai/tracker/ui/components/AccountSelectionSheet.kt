package com.pennywiseai.tracker.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.entity.AccountBalanceEntity
import com.pennywiseai.tracker.domain.model.AccountType
import com.pennywiseai.tracker.domain.model.getAccountType
import com.pennywiseai.tracker.ui.components.cards.IconTile
import com.pennywiseai.tracker.ui.components.cards.ListItemPosition
import com.pennywiseai.tracker.ui.components.cards.RowLabels
import com.pennywiseai.tracker.ui.components.cards.glassBorder
import com.pennywiseai.tracker.ui.components.cards.toShape
import com.pennywiseai.tracker.ui.icons.iconax.Balance
import com.pennywiseai.tracker.ui.icons.iconax.Card
import com.pennywiseai.tracker.ui.icons.iconax.CloseCircle
import com.pennywiseai.tracker.ui.icons.iconax.Home
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.StatusUp
import com.pennywiseai.tracker.ui.icons.iconax.Wallet3
import com.pennywiseai.tracker.ui.icons.iconax.WalletMinus
import com.pennywiseai.tracker.ui.icons.iconax.WalletMoney
import com.pennywiseai.tracker.ui.theme.Dimensions
import com.pennywiseai.tracker.ui.theme.PennyWiseText
import com.pennywiseai.tracker.ui.theme.Spacing
import com.pennywiseai.tracker.utils.CurrencyFormatter

/**
 * Shared account picker for manual transaction, transfer, and subscription
 * entry. This component only presents choices; callers remain responsible for
 * updating their existing ViewModel state and dismissing the sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountSelectionSheet(
    accounts: List<AccountBalanceEntity>,
    selectedAccount: AccountBalanceEntity?,
    allowManualEntry: Boolean,
    onAccountSelected: (AccountBalanceEntity?) -> Unit,
    onDismissRequest: () -> Unit,
    title: String = stringResource(R.string.account_selection_title)
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // Hidden and archived accounts are not offered; the one already picked stays.
    val offered = remember(accounts, selectedAccount) {
        accounts.filter { account ->
            account.isListed || (
                selectedAccount != null &&
                    account.bankName == selectedAccount.bankName &&
                    account.accountLast4 == selectedAccount.accountLast4
                )
        }
    }
    val groupedAccounts = remember(offered) { offered.groupBy { it.getAccountType() } }

    PennyWiseBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(
                start = Dimensions.Padding.dialog,
                end = Dimensions.Padding.dialog,
                bottom = Dimensions.Padding.dialog
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.Layout.groupedListGap)
        ) {
            item {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(bottom = Spacing.sm)
                )
            }

            if (allowManualEntry) {
                item {
                    AccountSelectionRow(
                        title = stringResource(R.string.account_selection_manual),
                        subtitle = stringResource(R.string.account_selection_manual_description),
                        position = ListItemPosition.Single,
                        isSelected = selectedAccount == null,
                        onClick = { onAccountSelected(null) },
                        leading = {
                            IconTile(
                                icon = Iconax.CloseCircle,
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                size = Dimensions.Icon.list,
                                glyphSize = Dimensions.Icon.inline,
                            )
                        },
                    )
                }
                if (offered.isNotEmpty()) {
                    item { Spacer(Modifier.height(Spacing.sm)) }
                }
            }

            if (offered.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.account_selection_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = Spacing.md)
                    )
                }
            } else {
                groupedAccounts.forEach { (accountType, accountList) ->
                    item(key = "account-type-${accountType.name}") {
                        Text(
                            text = accountType.localizedDisplayName(),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(
                                top = Spacing.sm,
                                bottom = Spacing.xs
                            )
                        )
                    }
                    itemsIndexed(
                        items = accountList,
                        key = { _, account ->
                            "${account.id}|${account.bankName}|${account.accountLast4}"
                        }
                    ) { index, account ->
                        AccountSelectionRow(
                            title = account.shownName,
                            subtitle = account.accountSubtitle(accountType),
                            position = ListItemPosition.from(index, accountList.size),
                            isSelected = account.isSameAccountAs(selectedAccount),
                            balance = CurrencyFormatter.formatCurrency(account.balance, account.currency),
                            onClick = { onAccountSelected(account) },
                            leading = { AccountLogo(account, accountType) },
                        )
                    }
                }
            }
        }
    }
}

/**
 * The account's face in the picker: its bank's logo, or a wallet glyph for cash
 * (which has no bank), on the same cookie shape as every other identity glyph.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AccountLogo(account: AccountBalanceEntity, accountType: AccountType) {
    if (accountType == AccountType.CASH || account.accountLast4 == AccountBalanceEntity.WALLET_ACCOUNT_MARKER) {
        Box(
            modifier = Modifier
                .size(Dimensions.Icon.list)
                .clip(MaterialShapes.Cookie9Sided.toShape())
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = accountType.icon(),
                contentDescription = null,
                modifier = Modifier.size(Dimensions.Icon.inline),
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    } else {
        BrandIcon(
            merchantName = account.bankName,
            size = Dimensions.Icon.list,
            showBackground = true,
        )
    }
}

/**
 * One choice: a tonal grouped row with the account's logo, its name and type,
 * and its balance. The picked one gets the 2dp `primary` selection rim and a
 * check, the way Cashiro marks its selected account card.
 */
@Composable
private fun AccountSelectionRow(
    title: String,
    subtitle: String,
    position: ListItemPosition,
    isSelected: Boolean,
    onClick: () -> Unit,
    leading: @Composable () -> Unit,
    balance: String? = null
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(
                selected = isSelected,
                role = Role.RadioButton,
                onClick = onClick
            ),
        shape = position.toShape(),
        color = scheme.surfaceContainerLow,
        border = if (isSelected) glassBorder(scheme.primary) else null,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = Dimensions.Component.minTouchTarget)
                .padding(horizontal = Spacing.md, vertical = Spacing.smd),
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            leading()
            RowLabels(title = title, subtitle = subtitle, subtitleMaxLines = 1)
            balance?.let {
                Text(
                    text = it,
                    style = PennyWiseText.amountRow,
                    color = scheme.onSurface,
                    maxLines = 1,
                )
            }
            if (isSelected) {
                Icon(
                    Icons.Rounded.Check,
                    contentDescription = stringResource(R.string.account_selection_selected),
                    tint = scheme.primary,
                    modifier = Modifier.size(Dimensions.Icon.inline),
                )
            }
        }
    }
}

private fun AccountBalanceEntity.isSameAccountAs(other: AccountBalanceEntity?): Boolean {
    if (other == null) return false
    // Balance rows receive a new database id as balances are refreshed. The
    // bank/tail pair is the stable account identity used by the entry flows.
    return bankName.equals(other.bankName, ignoreCase = true) &&
        accountLast4 == other.accountLast4
}

@Composable
private fun AccountBalanceEntity.accountSubtitle(accountType: AccountType): String {
    // Placeholder codes ("S025") are not shown as digits. With an alias, the bank
    // and the digits move here so the row still says which account it is.
    val named = !alias.isNullOrBlank()
    return listOfNotNull(
        accountType.localizedDisplayName(),
        bankName.takeIf { named },
        maskedAccountDigits(accountLast4).takeIf { named },
    ).joinToString(" · ")
}

@Composable
private fun AccountType.localizedDisplayName(): String = when (this) {
    AccountType.SAVINGS -> stringResource(R.string.account_type_savings)
    AccountType.CURRENT -> stringResource(R.string.account_type_current)
    AccountType.CREDIT -> stringResource(R.string.account_type_credit)
    AccountType.CASH -> stringResource(R.string.account_type_cash)
    AccountType.WALLET -> stringResource(R.string.account_type_wallet)
    AccountType.LOAN -> stringResource(R.string.account_type_loan)
    AccountType.INVESTMENT -> stringResource(R.string.account_type_investment)
    AccountType.PROPERTY -> stringResource(R.string.account_type_property)
}

private fun AccountType.icon() = when (this) {
    AccountType.CASH -> Iconax.WalletMoney
    AccountType.WALLET -> Iconax.Wallet3
    AccountType.CREDIT -> Iconax.Card
    AccountType.SAVINGS, AccountType.CURRENT -> Iconax.Balance
    AccountType.LOAN -> Iconax.WalletMinus
    AccountType.INVESTMENT -> Iconax.StatusUp
    AccountType.PROPERTY -> Iconax.Home
}
