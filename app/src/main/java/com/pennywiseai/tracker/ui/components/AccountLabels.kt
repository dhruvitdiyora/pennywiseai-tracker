package com.pennywiseai.tracker.ui.components

import androidx.compose.runtime.staticCompositionLocalOf
import com.pennywiseai.tracker.data.database.entity.AccountBalanceEntity

/*
 * How an account is named on screen. Imported accounts can carry a placeholder code
 * instead of real digits (e.g. "S025"); masking that as "••S025" reads like a broken
 * account number, so only real digits are ever shown masked.
 */

/**
 * "••1234" when [accountLast4]'s last four characters are digits; null for a wallet
 * marker, a blank, or a non-numeric code.
 */
fun maskedAccountDigits(accountLast4: String?): String? {
    val code = accountLast4?.trim().orEmpty()
    if (code.isEmpty() || code == AccountBalanceEntity.WALLET_ACCOUNT_MARKER) return null
    val tail = code.takeLast(4)
    return if (tail.all(Char::isDigit)) "••$tail" else null
}

/**
 * The name an account goes by: the user's alias when set, else the bank name with its
 * masked digits ("HDFC ••1234"), or the bare name when there are no real digits.
 */
fun accountDisplayName(bankName: String, accountLast4: String?, alias: String? = null): String {
    alias?.trim()?.takeIf(String::isNotEmpty)?.let { return it }
    return maskedAccountDigits(accountLast4)?.let { "$bankName $it" } ?: bankName
}

/** [accountDisplayName] for a saved account. */
val AccountBalanceEntity.shownName: String
    get() = accountDisplayName(bankName, accountLast4, alias)

/**
 * Account aliases keyed by [accountAliasKey], for rows that name *another* account (a
 * transfer's other leg). Screens that list transactions provide it from their saved
 * accounts ([aliasesByKey]); without it rows fall back to bank name and digits.
 */
val LocalAccountAliases = staticCompositionLocalOf<Map<String, String>> { emptyMap() }

/** The key [LocalAccountAliases] uses: the same "bank_last4" pair accounts are keyed by elsewhere. */
fun accountAliasKey(bankName: String?, accountLast4: String?): String = "${bankName}_$accountLast4"

/** The aliases the user set on these accounts, by [accountAliasKey]. */
fun Iterable<AccountBalanceEntity>.aliasesByKey(): Map<String, String> =
    mapNotNull { account ->
        account.alias?.trim()?.takeIf(String::isNotEmpty)?.let { accountAliasKey(account.bankName, account.accountLast4) to it }
    }.toMap()

/**
 * How to name the account on one leg of a transfer: its alias, else "Bank ••1234", the
 * bank alone, or the digits alone. Null when there is nothing worth showing.
 */
fun transferLegName(bankName: String?, accountNumber: String?, aliases: Map<String, String>): String? {
    val number = accountNumber?.trim()
    val alias = aliases[accountAliasKey(bankName, number)]
        ?: number?.takeLast(4)?.let { aliases[accountAliasKey(bankName, it)] }
    if (alias != null) return alias
    val digits = maskedAccountDigits(number)
    val bank = bankName?.trim()?.takeIf(String::isNotEmpty)
    return when {
        bank != null && digits != null -> "$bank $digits"
        bank != null -> bank
        else -> digits
    }
}
