package com.pennywiseai.tracker.presentation.home

import com.pennywiseai.tracker.data.database.entity.LoanDirection
import com.pennywiseai.tracker.data.database.entity.LoanEntity
import com.pennywiseai.tracker.data.repository.summarizePersonLoans
import com.pennywiseai.tracker.presentation.loans.loanBalancesByCurrency
import com.pennywiseai.tracker.utils.AmountPrivacy
import com.pennywiseai.tracker.utils.CurrencyFormatter
import com.pennywiseai.tracker.utils.Money
import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigDecimal

/**
 * Home's "Owed to you" / "You owe" tiles: one total per currency from every active loan, nothing
 * converted, the same in both modes. Made-up names and amounts.
 */
class HomeLoanSummaryTest {

    private fun loan(name: String, amount: String, currency: String, direction: LoanDirection = LoanDirection.LENT) = LoanEntity(
        personName = name,
        direction = direction,
        originalAmount = BigDecimal(amount),
        remainingAmount = BigDecimal(amount),
        currency = currency,
    )

    private fun money(amount: String, currency: String) = Money(BigDecimal(amount), currency)

    private val mixed = listOf(
        loan("Asha", "100", "INR"),
        loan("Ben", "20", "USD"),
        loan("Chris", "50", "INR"),
        loan("Dana", "7.5", "EUR"),
        loan("Eli", "300", "INR", LoanDirection.BORROWED),
        loan("Fay", "15", "USD", LoanDirection.BORROWED),
    )

    private fun summary(loans: List<LoanEntity>, unified: Boolean, display: String = "INR", selected: String = "INR") =
        homeLoanSummary(loans, unified, display, selected, emptyMap())

    @Test
    fun `native mode counts every currency, the selected one first, the rest by code`() {
        val s = summary(mixed, unified = false, selected = "USD")
        assertEquals(listOf(money("20", "USD"), money("7.5", "EUR"), money("150", "INR")), s.owedToYou)
        assertEquals(listOf(money("15", "USD"), money("300", "INR")), s.youOwe)
        assertEquals("USD", s.firstCurrency)
    }

    @Test
    fun `unified mode gives the same totals, unconverted, the display currency first`() {
        val s = summary(mixed, unified = true, display = "EUR", selected = "USD")
        assertEquals(listOf(money("7.5", "EUR"), money("150", "INR"), money("20", "USD")), s.owedToYou)
        assertEquals(listOf(money("300", "INR"), money("15", "USD")), s.youOwe)
        assertEquals("EUR", s.firstCurrency)
        // The same figures as native mode, only in another order.
        assertEquals(summary(mixed, unified = false).owedToYou.toSet(), s.owedToYou.toSet())
    }

    @Test
    fun `a currency with no exchange rate is counted, not dropped`() {
        // No rate source is involved at all: an unusual code still shows by itself.
        val s = summary(listOf(loan("Asha", "100", "INR"), loan("Ben", "2500", "XAF")), unified = true)
        assertEquals(listOf(money("100", "INR"), money("2500", "XAF")), s.owedToYou)
    }

    @Test
    fun `switching the selected currency only changes the order`() {
        val before = summary(mixed, unified = false, selected = "INR")
        val after = summary(mixed, unified = false, selected = "EUR")
        assertEquals(listOf("INR", "EUR", "USD"), before.owedToYou.map { it.currency })
        assertEquals(listOf("EUR", "INR", "USD"), after.owedToYou.map { it.currency })
        assertEquals(before.owedToYou.toSet(), after.owedToYou.toSet())
        // A side with nothing in the selected currency doesn't invent a zero for it.
        assertEquals(listOf("INR", "USD"), after.youOwe.map { it.currency })
    }

    @Test
    fun `lent and borrowed in different currencies stay on their own sides`() {
        val s = summary(listOf(loan("Asha", "40", "GBP"), loan("Ben", "900", "INR", LoanDirection.BORROWED)), unified = false, selected = "INR")
        assertEquals(listOf(money("40", "GBP")), s.owedToYou)
        assertEquals(listOf(money("900", "INR")), s.youOwe)
    }

    @Test
    fun `codes are counted as People writes them, and a zero total is left out`() {
        val s = summary(
            listOf(loan("Asha", "10", "usd"), loan("Ben", "5", " USD "), loan("Chris", "0", "EUR")),
            unified = false,
            selected = "inr",
        )
        assertEquals(listOf(money("15", "USD")), s.owedToYou)
        assertEquals("INR", s.firstCurrency)
    }

    @Test
    fun `the faces come from every loan counted, in every currency`() {
        val s = summary(mixed, unified = false, selected = "USD")
        assertEquals(listOf("Asha", "Ben", "Chris", "Dana"), s.lentPeople.map { it.name })
        assertEquals(listOf("Eli", "Fay"), s.borrowedPeople.map { it.name })
    }

    @Test
    fun `Home agrees with the Loans breakdown and the People page, currency by currency`() {
        val home = summary(mixed, unified = true, display = "USD")
        val loans = loanBalancesByCurrency(mixed)
        assertEquals(loans.filter { it.lent.signum() != 0 }.associate { it.currency to it.lent }, home.owedToYou.associate { it.currency to it.amount })
        assertEquals(loans.filter { it.borrowed.signum() != 0 }.associate { it.currency to it.borrowed }, home.youOwe.associate { it.currency to it.amount })
        val people = summarizePersonLoans(-1L, "", mixed)
        assertEquals(people.lentByCurrency, home.owedToYou.associate { it.currency to it.amount })
        assertEquals(people.borrowedByCurrency, home.youOwe.associate { it.currency to it.amount })
    }

    @Test
    fun `a tile shows zero in the first currency, up to three lines, and one mask while hidden`() {
        val zero = CurrencyFormatter.formatCurrency(BigDecimal.ZERO, "USD", maskIfHidden = false)
        assertEquals(LendBorrowLines(listOf(zero), 0), lendBorrowLines(emptyList(), "USD", hidden = false))
        val one = money("20", "USD")
        assertEquals(LendBorrowLines(listOf(one.format(maskIfHidden = false)), 0), lendBorrowLines(listOf(one), "USD", hidden = false))
        val four = listOf(money("20", "USD"), money("7.5", "EUR"), money("150", "INR"), money("3", "GBP"))
        assertEquals(3, lendBorrowLines(four.take(3), "USD", hidden = false).amounts.size)
        val cut = lendBorrowLines(four, "USD", hidden = false)
        assertEquals(2, cut.amounts.size)
        assertEquals(2, cut.more)
        assertEquals(LendBorrowLines(listOf(AmountPrivacy.MASK), 0), lendBorrowLines(four, "USD", hidden = true))
    }
}
