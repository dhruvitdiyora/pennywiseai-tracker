package com.pennywiseai.tracker.presentation.transactions

import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDateTime

/** The currency the detail page's "≈" line converts into. */
class OwnCurrencyOfTest {
    private fun spend(currency: String, bank: String?) = TransactionEntity(
        id = 1, amount = BigDecimal("9"), merchantName = "Store A", category = "Others",
        transactionType = TransactionType.EXPENSE, dateTime = LocalDateTime.of(2026, 1, 1, 10, 0),
        transactionHash = "h", currency = currency, bankName = bank
    )

    @Test
    fun `a bill in one of the bank's own currencies is not converted`() {
        assertEquals("JOD", ownCurrencyOf(spend("JOD", "Arab Bank"), accountCurrency = null))
        assertEquals("EGP", ownCurrencyOf(spend("EGP", "Arab Bank"), accountCurrency = null))
    }

    @Test
    fun `a known account's currency wins, so a foreign spend on it still converts`() {
        assertEquals("EGP", ownCurrencyOf(spend("JOD", "Arab Bank"), accountCurrency = "EGP"))
        assertEquals("JOD", ownCurrencyOf(spend("USD", "Arab Bank"), accountCurrency = "JOD"))
    }

    @Test
    fun `a foreign spend with no known account converts into the bank's currency`() {
        assertEquals("EGP", ownCurrencyOf(spend("USD", "Arab Bank"), accountCurrency = null))
        assertEquals("INR", ownCurrencyOf(spend("USD", "HDFC Bank"), accountCurrency = null))
    }

    @Test
    fun `no bank, or one no parser knows, keeps the bill's own currency`() {
        assertEquals("JOD", ownCurrencyOf(spend("JOD", null), accountCurrency = null))
        assertEquals("JOD", ownCurrencyOf(spend("JOD", ""), accountCurrency = null))
        assertEquals("USD", ownCurrencyOf(spend("USD", "Bank A"), accountCurrency = null))
    }
}
