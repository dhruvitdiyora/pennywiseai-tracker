package com.pennywiseai.tracker.domain.spending

import com.pennywiseai.tracker.data.database.entity.AccountBalanceEntity
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

/** Net worth in one currency at the end of [date]. */
data class NetWorthPoint(
    val date: LocalDate,
    val assets: BigDecimal,
    val cards: BigDecimal,
    val loans: BigDecimal,
) {
    val net: BigDecimal get() = assets - cards - loans
}

/** One currency's net worth over time, oldest point first. */
data class NetWorthSeries(val currency: String, val points: List<NetWorthPoint>)

/** How far back the trend reaches. */
enum class NetWorthRange(val months: Long?) { SIX_MONTHS(6), ONE_YEAR(12), ALL(null) }

/**
 * Net worth over time, read from the balance history: each account's latest snapshot
 * at or before each point, grouped the way [NetWorth.totals] groups today's figure.
 */
object NetWorthHistory {

    /**
     * The points a trend plots: each month end from the month [range] reaches back to
     * (or [earliest]'s month for [NetWorthRange.ALL]) that's before [today], then today.
     *
     * With less history than that gives two points for (balances first recorded since
     * the last month end), it is one point a day from [earliest] instead, so the trend
     * shows as soon as balances span two days, as Home's does (#407).
     */
    fun points(range: NetWorthRange, today: LocalDate, earliest: LocalDate?): List<LocalDate> {
        val firstMonth = when (val months = range.months) {
            null -> YearMonth.from(earliest ?: today)
            else -> YearMonth.from(today).minusMonths(months)
        }
        val monthEnds = generateSequence(firstMonth) { it.plusMonths(1) }
            .map { it.atEndOfMonth() }
            .takeWhile { it.isBefore(today) }
            .toList()
        val monthly = monthEnds + today
        if (earliest == null || !earliest.isBefore(today)) return monthly
        if (monthly.count { !it.isBefore(earliest) } >= 2) return monthly
        return generateSequence(earliest) { it.plusDays(1) }.takeWhile { !it.isAfter(today) }.toList()
    }

    /**
     * One series per currency, never summed across. [accounts] are the accounts net worth
     * counts today ([NetWorthLoader]'s): each one's group and currency come from there, so
     * an older row stored before the account was typed still counts in the right place,
     * and the last point, [today], is exactly today's [NetWorth.totals].
     *
     * At an earlier point an account counts its latest row in [snapshots] at or before the
     * end of that day; one with no row yet counts nothing. Points before any account of a
     * currency has a row are left out, so a trend doesn't start on a made-up zero.
     */
    fun series(
        accounts: List<AccountBalanceEntity>,
        snapshots: List<AccountBalanceEntity>,
        points: List<LocalDate>,
        today: LocalDate,
    ): List<NetWorthSeries> {
        val byKey = accounts.associateBy { it.bankName to it.accountLast4 }
        // Same tie-break as the latest-balance read: newest timestamp, then newest row.
        val history = snapshots
            .filter { (it.bankName to it.accountLast4) in byKey }
            .groupBy { it.bankName to it.accountLast4 }
            .mapValues { (_, rows) -> rows.sortedWith(compareBy({ it.timestamp }, { it.id })) }

        val currencies = NetWorth.totals(accounts).map { it.currency }
        return currencies.map { currency ->
            val inCurrency = accounts.filter { it.currency == currency }
            val series = points.mapNotNull { date ->
                val balances = inCurrency.mapNotNull { account ->
                    val balance = if (!date.isBefore(today)) {
                        account.balance
                    } else {
                        val end = date.atTime(LocalTime.MAX)
                        history[account.bankName to account.accountLast4]
                            ?.lastOrNull { !it.timestamp.isAfter(end) }
                            ?.balance
                    }
                    balance?.let { account.netWorthGroup to it }
                }
                if (balances.isEmpty()) return@mapNotNull null
                fun sum(group: NetWorthGroup) =
                    balances.filter { it.first == group }.fold(BigDecimal.ZERO) { total, it -> total + it.second }
                NetWorthPoint(
                    date = date,
                    assets = sum(NetWorthGroup.ASSETS),
                    cards = sum(NetWorthGroup.CARDS),
                    loans = sum(NetWorthGroup.LOANS),
                )
            }
            NetWorthSeries(currency, series)
        }
    }
}
