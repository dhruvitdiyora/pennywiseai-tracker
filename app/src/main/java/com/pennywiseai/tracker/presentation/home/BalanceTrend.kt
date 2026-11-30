package com.pennywiseai.tracker.presentation.home

import com.pennywiseai.tracker.data.database.entity.AccountBalanceEntity
import java.math.BigDecimal
import java.time.LocalDate

internal data class BalanceTrendResult(
    val values: List<BigDecimal>,
    val isApproximate: Boolean,
)

/**
 * Builds a daily portfolio series without ever mixing native currencies. The
 * latest row for an account on each day wins and is carried forward until that
 * account receives another balance update.
 *
 * With [creditCardsAsLiabilities] the series is net worth (Cashiro's Home
 * definition): liabilities (credit-card and loan-account outstanding balances,
 * see [AccountBalanceEntity.isLiability]) are subtracted. Otherwise liabilities
 * are left out and the series is the cash-account total.
 */
internal suspend fun buildBalanceTrend(
    balances: List<AccountBalanceEntity>,
    startDate: LocalDate,
    endDate: LocalDate,
    selectedProfileId: Long?,
    hiddenAccounts: Set<String>,
    selectedCurrency: String,
    unifiedMode: Boolean,
    creditCardsAsLiabilities: Boolean = false,
    convert: suspend (amount: BigDecimal, fromCurrency: String, toCurrency: String) -> BigDecimal?,
): BalanceTrendResult {
    if (endDate < startDate) return BalanceTrendResult(emptyList(), false)

    // As a net-worth trend, each account counts the way the Net worth screen counts it
    // today (#408): its newest row decides. An account set to "Not counted", or
    // archived, is left out of every point, so the last point is the headline figure.
    val countedNow: Set<Pair<String, String>>? = if (creditCardsAsLiabilities) {
        balances
            .groupBy { it.bankName to it.accountLast4 }
            .mapValues { (_, rows) -> rows.maxWith(compareBy({ it.timestamp }, { it.id })) }
            .filterValues { it.countsInNetWorth }
            .keys
    } else {
        null
    }

    val eligible = balances
        .asSequence()
        .filter { creditCardsAsLiabilities || !it.isLiability }
        .filter { countedNow == null || (it.bankName to it.accountLast4) in countedNow }
        .filter { it.timestamp.toLocalDate() <= endDate }
        .filter { selectedProfileId == null || it.profileId == selectedProfileId }
        .filterNot { "${it.bankName}_${it.accountLast4}" in hiddenAccounts }
        .sortedBy { it.timestamp }
        .toList()

    var missingConversion = false
    val convertedRows = buildList {
        for (row in eligible) {
            val convertedBalance = when {
                row.currency.equals(selectedCurrency, ignoreCase = true) -> row.balance
                !unifiedMode -> null
                else -> convert(row.balance, row.currency, selectedCurrency).also {
                    if (it == null) missingConversion = true
                }
            }
            if (convertedBalance != null) {
                add(row to if (row.isLiability) convertedBalance.negate() else convertedBalance)
            }
        }
    }

    // A line needs at least two recorded portfolio states. Carrying one lone
    // snapshot across 180 days would imply history the app never observed.
    val observedDays = convertedRows
        .map { (row, _) -> row.timestamp.toLocalDate().coerceAtLeast(startDate) }
        .distinct()
    if (observedDays.size < 2) {
        return BalanceTrendResult(emptyList(), missingConversion)
    }

    data class AccountKey(val bankName: String, val accountLast4: String, val isLiability: Boolean)

    val latestByAccount = mutableMapOf<AccountKey, BigDecimal>()
    val rowsByDay = convertedRows.groupBy { (row, _) -> row.timestamp.toLocalDate() }
    convertedRows
        .filter { (row, _) -> row.timestamp.toLocalDate() < startDate }
        .forEach { (row, value) ->
            latestByAccount[AccountKey(row.bankName, row.accountLast4, row.isLiability)] = value
        }

    val firstObservedDay = observedDays.minOrNull() ?: return BalanceTrendResult(emptyList(), missingConversion)
    val values = mutableListOf<BigDecimal>()
    var day = firstObservedDay
    while (!day.isAfter(endDate)) {
        rowsByDay[day]
            .orEmpty()
            .sortedBy { (row, _) -> row.timestamp }
            .forEach { (row, value) ->
                latestByAccount[AccountKey(row.bankName, row.accountLast4, row.isLiability)] = value
            }
        if (latestByAccount.isNotEmpty()) {
            values += latestByAccount.values.fold(BigDecimal.ZERO, BigDecimal::add)
        }
        day = day.plusDays(1)
    }

    return BalanceTrendResult(values, missingConversion)
}

/**
 * The value [values] held on [date], where [values] is a [buildBalanceTrend]
 * series ending on [endDate] (one entry per day, contiguous). Null when [date]
 * falls outside the recorded series.
 */
internal fun balanceTrendValueOn(
    values: List<BigDecimal>,
    endDate: LocalDate,
    date: LocalDate,
): BigDecimal? {
    if (values.isEmpty() || date.isAfter(endDate)) return null
    val daysBack = java.time.temporal.ChronoUnit.DAYS.between(date, endDate)
    val index = values.lastIndex - daysBack
    return if (index < 0 || index > values.lastIndex) null else values[index.toInt()]
}
