package com.pennywiseai.tracker.presentation.accounts.rewards

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** #424: the Accounts card tile shows the same due date as Card bills. */
class CardTileDatesTest {
    @Test
    fun closedBillNotYetDue_comesFirst() {
        // Closes on the 24th, due on the 13th: on Nov 30 the Nov 24 bill is due Dec 13.
        val dates = cardTileDates(statementDay = 24, dueDay = 13, today = LocalDate.of(2026, 11, 30))
        assertTrue(dates.billDue)
        assertFalse(dates.dueIsEstimate)
        assertEquals(LocalDate.of(2026, 12, 13), dates.due)
        assertEquals(LocalDate.of(2026, 12, 24), dates.nextClose)
    }

    @Test
    fun afterTheDueDate_showsTheNextStatement() {
        val dates = cardTileDates(statementDay = 24, dueDay = 13, today = LocalDate.of(2026, 12, 15))
        assertFalse(dates.billDue)
        assertEquals(LocalDate.of(2026, 12, 24), dates.nextClose)
        assertEquals(LocalDate.of(2027, 1, 13), dates.due)
    }

    @Test
    fun noDueDay_isAnEstimate() {
        val dates = cardTileDates(statementDay = 10, dueDay = null, today = LocalDate.of(2026, 11, 5))
        assertTrue(dates.dueIsEstimate)
        // The Oct 10 bill is estimated due Oct 28, already past: the next close leads.
        assertFalse(dates.billDue)
        assertEquals(LocalDate.of(2026, 11, 10), dates.nextClose)
        assertEquals(LocalDate.of(2026, 11, 28), dates.due)
    }

    @Test
    fun nothingToPay_neverSaysBillDue() {
        val dates = cardTileDates(statementDay = 24, dueDay = 13, today = LocalDate.of(2026, 11, 30), hasBill = false)
        assertFalse(dates.billDue)
        assertEquals(LocalDate.of(2026, 12, 24), dates.nextClose)
        assertEquals(LocalDate.of(2027, 1, 13), dates.due)
    }
}
