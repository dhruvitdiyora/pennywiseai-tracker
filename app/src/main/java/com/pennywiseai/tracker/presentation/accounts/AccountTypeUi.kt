package com.pennywiseai.tracker.presentation.accounts

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.domain.model.AccountType
import com.pennywiseai.tracker.ui.icons.iconax.Balance
import com.pennywiseai.tracker.ui.icons.iconax.Card
import com.pennywiseai.tracker.ui.icons.iconax.Home
import com.pennywiseai.tracker.ui.icons.iconax.Iconax
import com.pennywiseai.tracker.ui.icons.iconax.StatusUp
import com.pennywiseai.tracker.ui.icons.iconax.Wallet3
import com.pennywiseai.tracker.ui.icons.iconax.WalletMinus
import com.pennywiseai.tracker.ui.icons.iconax.WalletMoney

/**
 * Formats account type for UI display
 */
@Composable
@ReadOnlyComposable
fun AccountType.displayName(): String = stringResource(
    when (this) {
        AccountType.SAVINGS -> R.string.account_type_savings
        AccountType.CURRENT -> R.string.account_type_current
        AccountType.CREDIT -> R.string.account_type_credit_card
        AccountType.CASH -> R.string.account_type_cash
        AccountType.WALLET -> R.string.account_type_wallet
        AccountType.LOAN -> R.string.account_type_loan
        AccountType.INVESTMENT -> R.string.account_type_investment
        AccountType.PROPERTY -> R.string.account_type_property
    }
)

/** Icon for an account type, shared by every account picker. */
val AccountType.icon: ImageVector
    get() = when (this) {
        AccountType.SAVINGS, AccountType.CURRENT -> Iconax.Balance
        AccountType.CREDIT -> Iconax.Card
        AccountType.CASH -> Iconax.WalletMoney
        AccountType.WALLET -> Iconax.Wallet3
        AccountType.LOAN -> Iconax.WalletMinus
        AccountType.INVESTMENT -> Iconax.StatusUp
        AccountType.PROPERTY -> Iconax.Home
    }
