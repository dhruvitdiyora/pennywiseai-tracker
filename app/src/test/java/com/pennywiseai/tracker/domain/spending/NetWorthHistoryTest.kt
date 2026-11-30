package com.pennywiseai.tracker.domain.spending

import com.pennywiseai.tracker.data.database.entity.AccountBalanceEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime

class NetWorthHistoryTest {
    private val today = LocalDate.of(2026, 11, 20)

    private fun row(
        last4: String,
        balance: String,
        at: LocalDateTime,
        type: String? = "SAVINGS",
        currency: String = "INR",
        card: Boolean = false,
        id: Long = 0,
    ) = AccountBalanceEntity(
        id = id, bankName = "Test Bank", accountLast4 = last4, balance = BigDecimal(balance),
        timestamp = at, isCreditCard = card, accountType = type, currency = currency,
    )

    private fun on(month: Int, day: Int, year: Int = 2026) = LocalDateTime.of(year, month, day, 12, 0)

    private fun points(range: NetWorthRange = NetWorthRange.SIX_MONTHS, earliest: LocalDate? = null) =
        NetWorthHistory.points(range, today, earliest)

    @Test
    fun `points are each month end in range, then today`() {
        assertEquals(
            listOf(
                LocalDate.of(2026, 5, 31), LocalDate.of(2026, 6, 30), LocalDate.of(2026, 7, 31),
                LocalDate.of(2026, 8, 31), LocalDate.of(2026, 9, 30), LocalDate.of(2026, 10, 31), today,
            ),
            points(),
        )
    }

    @Test
    fun `all time starts at the earliest snapshot's month`() {
        val all = points(NetWorthRange.ALL, earliest = LocalDate.of(2025, 12, 3))
        assertEquals(LocalDate.of(2025, 12, 31), all.first())
        assertEquals(today, all.last())
        assertEquals(12, all.size)
    }

    @Test
    fun `history since the last month end is plotted day by day`() {
        // Balances first recorded a week ago: month ends alone would leave just today.
        val since = today.minusDays(6)
        val daily = points(NetWorthRange.ALL, earliest = since)
        assertEquals(7, daily.size)
        assertEquals(since, daily.first())
        assertEquals(today, daily.last())
        assertEquals(daily, points(NetWorthRange.SIX_MONTHS, earliest = since))
    }

    @Test
    fun `a balance carries forward until the next snapshot`() {
        val latest = row("1111", "300", on(11, 5))
        val history = listOf(row("1111", "100", on(6, 10)), row("1111", "200", on(8, 15)), latest)

        val series = NetWorthHistory.series(listOf(latest), history, points(), today).single()

        assertEquals(
            listOf("100", "100", "200", "200", "200", "300"),
            series.points.map { it.net.toPlainString() },
        )
        // Before the first snapshot there's nothing to plot, not a zero.
        assertEquals(LocalDate.of(2026, 6, 30), series.points.first().date)
    }

    @Test
    fun `an account appearing mid range only counts from its first snapshot`() {
        val a = row("1111", "1000", on(5, 1))
        val b = row("2222", "500", on(9, 10))

        val series = NetWorthHistory.series(listOf(a, b), listOf(a, b), points(), today).single()

        assertEquals(BigDecimal("1000"), series.points.first { it.date == LocalDate.of(2026, 8, 31) }.net)
        assertEquals(BigDecimal("1500"), series.points.first { it.date == LocalDate.of(2026, 9, 30) }.net)
    }

    @Test
    fun `currencies are kept apart`() {
        val inr = row("1111", "1000", on(5, 1))
        val usd = row("2222", "50", on(5, 1), currency = "USD")

        val series = NetWorthHistory.series(listOf(inr, usd), listOf(inr, usd), points(), today)

        assertEquals(setOf("INR", "USD"), series.map { it.currency }.toSet())
        assertTrue(series.first { it.currency == "INR" }.points.all { it.net == BigDecimal("1000") })
        assertTrue(series.first { it.currency == "USD" }.points.all { it.net == BigDecimal("50") })
    }

    @Test
    fun `today's point is today's net worth total, cards and loans taken off`() {
        val accounts = listOf(
            row("1111", "50000", on(11, 1)),
            row("3333", "12000", on(11, 2), type = "CREDIT", card = true),
            row("4444", "30000", on(11, 3), type = "LOAN"),
        )
        val history = accounts + listOf(
            row("1111", "40000", on(7, 1)),
            row("3333", "5000", on(7, 1), type = "CREDIT", card = true),
        )

        val series = NetWorthHistory.series(accounts, history, points(), today).single()
        val now = NetWorth.totals(accounts).single()

        val last = series.points.last()
        assertEquals(today, last.date)
        assertEquals(now.assets, last.assets)
        assertEquals(now.cards, last.cards)
        assertEquals(now.loans, last.loans)
        assertEquals(now.net, last.net)
        // July: 40000 held, 5000 owed on the card, the loan not yet tracked.
        assertEquals(BigDecimal("35000"), series.points.first { it.date == LocalDate.of(2026, 7, 31) }.net)
    }

    @Test
    fun `rows of accounts net worth doesn't count are left out`() {
        val counted = row("1111", "1000", on(5, 1))
        val ignored = row("9999", "999999", on(5, 1))

        val series = NetWorthHistory.series(listOf(counted), listOf(counted, ignored), points(), today).single()

        assertTrue(series.points.all { it.net == BigDecimal("1000") })
    }

    @Test
    fun `a row typed later counts in the group the account has now`() {
        // An older row stored before the account was marked a loan.
        val old = row("4444", "20000", on(6, 1), type = null)
        val now = row("4444", "18000", on(11, 1), type = "LOAN")

        val series = NetWorthHistory.series(listOf(now), listOf(old, now), points(), today).single()

        assertEquals(BigDecimal("-20000"), series.points.first().net)
    }
}
