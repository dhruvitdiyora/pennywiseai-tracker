package com.pennywiseai.tracker.presentation.subscriptions

import com.pennywiseai.tracker.data.database.entity.SubscriptionDirection
import com.pennywiseai.tracker.data.database.entity.SubscriptionEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate

/** Where a bill opened from Home sits in the Bills list, so the screen can scroll to it. */
class BillFocusIndexTest {

    private fun bill(id: Long, income: Boolean = false) = SubscriptionEntity(
        id = id,
        merchantName = "Service $id",
        amount = BigDecimal("100"),
        nextPaymentDate = LocalDate.of(2026, 12, 20),
        direction = if (income) SubscriptionDirection.INCOME else SubscriptionDirection.EXPENSE,
    )

    private val bills = listOf(bill(1), bill(2), bill(3, income = true), bill(4))

    @Test
    fun `a cost bill sits under the summary and its section header`() {
        // summary, "Active" header, bills 1, 2, 4
        assertEquals(3, billIndex(2L, hasPlanSwitch = false, hasSuggestions = false, bills = bills))
    }

    @Test
    fun `an income plan comes after every cost bill and its own header`() {
        // summary, header, 1, 2, 4, "Income" header, 3
        assertEquals(6, billIndex(3L, hasPlanSwitch = false, hasSuggestions = false, bills = bills))
    }

    @Test
    fun `suggestions and Plan's switch push the bill down`() {
        assertEquals(6, billIndex(2L, hasPlanSwitch = true, hasSuggestions = true, bills = bills))
    }

    @Test
    fun `a bill that isn't listed has no row`() {
        assertNull(billIndex(9L, hasPlanSwitch = false, hasSuggestions = false, bills = bills))
    }
}
