package com.pennywiseai.tracker.presentation.add

import com.pennywiseai.tracker.data.database.entity.SubscriptionDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The add form's "Ends after" and "Already paid" (#1061). */
class SubscriptionPlanFieldsTest {
    private fun form(total: String, made: String = "", direction: SubscriptionDirection = SubscriptionDirection.EXPENSE) =
        SubscriptionUiState(
            serviceName = "Synthetic EMI", amount = "1500", category = "EMI",
            totalPayments = total, paymentsMade = made, direction = direction,
        )

    @Test
    fun `already paid has to leave a payment to make`() {
        assertFalse(form("12", "3").paymentsMadeError)
        assertTrue(form("12", "3").isValid)
        assertTrue(form("12", "12").paymentsMadeError)
        assertFalse(form("12", "12").isValid)
    }

    @Test
    fun `no end means already paid is ignored`() {
        assertNull(form("").endsAfter)
        assertNull(form("0").endsAfter)
        assertFalse(form("", "5").paymentsMadeError)
        // An income has no end, even with the digits left over from the expense side.
        assertNull(form("12", "20", SubscriptionDirection.INCOME).endsAfter)
        assertFalse(form("12", "20", SubscriptionDirection.INCOME).paymentsMadeError)
        assertEquals(12, form("12").endsAfter)
    }

    @Test
    fun `loan amount and rate suggest the EMI`() {
        val plan = form("12").copy(loanPrincipal = "100000", interestRate = "12")
        assertEquals(java.math.BigDecimal("8884.88"), plan.suggestedEmi)
        assertTrue(plan.isValid)
        // Either one alone suggests nothing.
        assertNull(form("12").copy(loanPrincipal = "100000").suggestedEmi)
        assertNull(form("12").copy(interestRate = "12").suggestedEmi)
        // No end, no loan terms.
        assertNull(form("").copy(loanPrincipal = "100000", interestRate = "12").loanPrincipalValue)
    }

    @Test
    fun `a rate above 100 percent is an error`() {
        val plan = form("12").copy(interestRate = "120")
        assertTrue(plan.interestRateError)
        assertFalse(plan.isValid)
        // A blank rate is fine; so is one left over once the end is cleared.
        assertFalse(form("12").interestRateError)
        assertFalse(form("").copy(interestRate = "120").interestRateError)
    }
}
