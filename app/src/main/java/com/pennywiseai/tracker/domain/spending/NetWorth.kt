package com.pennywiseai.tracker.domain.spending

import com.pennywiseai.tracker.data.database.entity.AccountBalanceEntity
import com.pennywiseai.tracker.data.database.entity.LoanDirection
import com.pennywiseai.tracker.data.database.entity.LoanEntity
import com.pennywiseai.tracker.data.database.entity.LoanStatus
import com.pennywiseai.tracker.utils.sumByCurrency
import java.math.BigDecimal

enum class NetWorthGroup { ASSETS, CARDS, LOANS }

/** Which part of net worth [account] counts in: a liability is taken off, the rest is held. */
val AccountBalanceEntity.netWorthGroup: NetWorthGroup
    get() = when {
        isLoan -> NetWorthGroup.LOANS
        isCreditCard -> NetWorthGroup.CARDS
        else -> NetWorthGroup.ASSETS
    }

/** One currency's net worth: what's held minus everything owed on cards and loan accounts. */
data class NetWorthTotal(
    val currency: String,
    val assets: BigDecimal,
    /** The full outstanding on cards, billed and not yet billed. */
    val cards: BigDecimal,
    val loans: BigDecimal,
    /** Money lent to people and not yet repaid; zero unless the user counts it. */
    val receivables: BigDecimal = BigDecimal.ZERO,
    /** Money borrowed from people and not yet repaid; zero unless the user counts it. */
    val payables: BigDecimal = BigDecimal.ZERO,
) {
    val net: BigDecimal get() = assets - cards - loans + receivables - payables
}

/** What people owe the user and what the user owes them, each per currency. */
data class LentBorrowed(
    val lent: Map<String, BigDecimal> = emptyMap(),
    val borrowed: Map<String, BigDecimal> = emptyMap(),
) {
    val currencies: Set<String> get() = lent.keys + borrowed.keys

    companion object {
        val NONE = LentBorrowed()
    }
}

object NetWorth {
    /**
     * One total per currency, never summed across, the currency with most accounts
     * first. A liability's balance is what's owed ([AccountBalanceEntity.isLiability]),
     * so it is taken off; goals aren't assets and aren't here at all. With
     * [lentBorrowed], money lent is added and money borrowed taken off in its own
     * currency, and a currency held only in loans to people gets its own total.
     */
    fun totals(
        accounts: List<AccountBalanceEntity>,
        lentBorrowed: LentBorrowed = LentBorrowed.NONE,
    ): List<NetWorthTotal> {
        val byCurrency = accounts.groupBy { it.currency }
        val currencies = byCurrency.keys + lentBorrowed.currencies
        return currencies.map { currency ->
            val held = byCurrency[currency].orEmpty()
            fun sum(group: NetWorthGroup) =
                held.filter { it.netWorthGroup == group }.fold(BigDecimal.ZERO) { total, it -> total + it.balance }
            NetWorthTotal(
                currency = currency,
                assets = sum(NetWorthGroup.ASSETS),
                cards = sum(NetWorthGroup.CARDS),
                loans = sum(NetWorthGroup.LOANS),
                receivables = lentBorrowed.lent[currency] ?: BigDecimal.ZERO,
                payables = lentBorrowed.borrowed[currency] ?: BigDecimal.ZERO,
            )
        }.sortedByDescending { total -> accounts.count { it.currency == total.currency } }
    }

    /**
     * The open balance of every active loan to or from a person, per currency
     * ([sumByCurrency] never adds two currencies). Settled loans owe nothing.
     */
    fun lentBorrowed(loans: List<LoanEntity>): LentBorrowed {
        val open = loans.filter { it.status == LoanStatus.ACTIVE && it.remainingAmount.signum() > 0 }
        fun total(direction: LoanDirection) = open
            .filter { it.direction == direction }
            .sumByCurrency({ it.currency.uppercase() }, { it.remainingAmount })
            .mapValues { (_, money) -> money.amount }
        return LentBorrowed(lent = total(LoanDirection.LENT), borrowed = total(LoanDirection.BORROWED))
    }
}
