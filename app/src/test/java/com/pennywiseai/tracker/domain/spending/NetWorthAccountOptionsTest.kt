package com.pennywiseai.tracker.domain.spending

import com.pennywiseai.tracker.data.database.entity.AccountBalanceEntity
import com.pennywiseai.tracker.data.database.entity.LoanDirection
import com.pennywiseai.tracker.data.database.entity.LoanEntity
import com.pennywiseai.tracker.data.database.entity.LoanStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime

/** Which accounts net worth counts: included ones; excluded ones are listed apart; archived ones in neither. */
class NetWorthAccountOptionsTest {
    private val at = LocalDateTime.of(2026, 11, 1, 9, 0)

    private fun account(
        last4: String,
        balance: String,
        type: String = "SAVINGS",
        include: Boolean = true,
        hidden: Boolean = false,
        archived: Boolean = false,
    ) = AccountBalanceEntity(
        bankName = "Test Bank", accountLast4 = last4, balance = BigDecimal(balance), timestamp = at,
        accountType = type, isCreditCard = type == "CREDIT", currency = "INR",
        includeInNetWorth = include, isHidden = hidden, isArchived = archived,
    )

    @Test
    fun `an excluded account is listed under not counted and left out of the total`() {
        val snapshot = netWorthSnapshot(
            listOf(account("1111", "1000"), account("2222", "5000000", type = "PROPERTY", include = false)),
            lentBorrowed = null,
        )

        assertEquals(listOf("1111"), snapshot.accounts.map { it.accountLast4 })
        assertEquals(listOf("2222"), snapshot.notCounted.map { it.accountLast4 })
        assertEquals(BigDecimal("1000"), snapshot.totals.single().net)
    }

    @Test
    fun `an archived account is in neither list nor any total`() {
        val snapshot = netWorthSnapshot(
            listOf(account("1111", "1000"), account("3333", "250", archived = true), account("4444", "9", include = false, archived = true)),
            lentBorrowed = null,
        )

        assertEquals(listOf("1111"), snapshot.accounts.map { it.accountLast4 })
        assertTrue(snapshot.notCounted.isEmpty())
        assertEquals(BigDecimal("1000"), snapshot.totals.single().net)
    }

    @Test
    fun `a hidden account still counts in net worth`() {
        val snapshot = netWorthSnapshot(listOf(account("1111", "1000"), account("5555", "200", hidden = true)), null)

        assertEquals(BigDecimal("1200"), snapshot.totals.single().net)
    }

    @Test
    fun `investment and property are assets, a card is taken off`() {
        val snapshot = netWorthSnapshot(
            listOf(account("1111", "1000", type = "INVESTMENT"), account("2222", "4000", type = "PROPERTY"), account("3333", "300", type = "CREDIT")),
            null,
        )
        val total = snapshot.totals.single()

        assertEquals(BigDecimal("5000"), total.assets)
        assertEquals(BigDecimal("300"), total.cards)
        assertEquals(BigDecimal("4700"), total.net)
    }

    @Test
    fun `the trend follows only the counted accounts`() {
        val snapshot = netWorthSnapshot(listOf(account("1111", "1000"), account("2222", "700", include = false)), null)
        val today = LocalDate.of(2026, 11, 1)

        val series = NetWorthHistory.series(snapshot.accounts, emptyList(), listOf(today), today)

        assertEquals(BigDecimal("1000"), series.single().points.single().net)
    }

    @Test
    fun `lent and borrowed are summed per currency, settled loans left out`() {
        val loans = listOf(
            loan(LoanDirection.LENT, "500", "INR"),
            loan(LoanDirection.LENT, "250", "INR"),
            loan(LoanDirection.BORROWED, "40", "usd"),
            loan(LoanDirection.LENT, "999", "INR", status = LoanStatus.SETTLED),
        )

        val lentBorrowed = NetWorth.lentBorrowed(loans)

        assertEquals(mapOf("INR" to BigDecimal("750")), lentBorrowed.lent)
        assertEquals(mapOf("USD" to BigDecimal("40")), lentBorrowed.borrowed)
    }

    @Test
    fun `lent and borrowed adjust their own currency's net worth only`() {
        val snapshot = netWorthSnapshot(
            listOf(account("1111", "1000")),
            LentBorrowed(lent = mapOf("INR" to BigDecimal("200")), borrowed = mapOf("USD" to BigDecimal("30"))),
        )
        val byCurrency = snapshot.totals.associateBy { it.currency }

        assertTrue(snapshot.countsLentBorrowed)
        assertEquals(BigDecimal("1200"), byCurrency.getValue("INR").net)
        assertEquals(BigDecimal("200"), byCurrency.getValue("INR").receivables)
        assertEquals(BigDecimal("-30"), byCurrency.getValue("USD").net)
        assertFalse(netWorthSnapshot(listOf(account("1111", "1000")), null).countsLentBorrowed)
    }

    private fun loan(direction: LoanDirection, remaining: String, currency: String, status: LoanStatus = LoanStatus.ACTIVE) =
        LoanEntity(
            personName = "Example person", direction = direction, originalAmount = BigDecimal(remaining),
            remainingAmount = BigDecimal(remaining), currency = currency, status = status,
        )
}
