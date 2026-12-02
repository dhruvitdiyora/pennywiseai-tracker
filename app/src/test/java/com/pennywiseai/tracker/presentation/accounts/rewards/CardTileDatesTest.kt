package com.pennywiseai.tracker.presentation.accounts.rewards

import com.pennywiseai.tracker.domain.spending.CardDueStatus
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
        val dates = cardTileDates(statementDay = 24, dueDay = 13, today = LocalDate.of(2026, 11, 30), status = CardDueStatus.Due(LocalDate.of(2026, 12, 13)))
        assertEquals(CardTileBill.DUE, dates.bill)
        assertFalse(dates.dueIsEstimate)
        assertEquals(LocalDate.of(2026, 12, 13), dates.due)
        assertEquals(LocalDate.of(2026, 12, 24), dates.nextClose)
    }

    @Test
    fun afterTheDueDate_showsTheNextStatement() {
        val dates = cardTileDates(statementDay = 24, dueDay = 13, today = LocalDate.of(2026, 12, 15), status = CardDueStatus.NothingToPay)
        assertEquals(CardTileBill.NEXT, dates.bill)
        assertEquals(LocalDate.of(2026, 12, 24), dates.nextClose)
        assertEquals(LocalDate.of(2027, 1, 13), dates.due)
    }

    @Test
    fun noDueDay_isAnEstimate() {
        val dates = cardTileDates(statementDay = 10, dueDay = null, today = LocalDate.of(2026, 11, 5), status = CardDueStatus.Due(null))
        assertTrue(dates.dueIsEstimate)
        // The Oct 10 bill is estimated due Oct 28, already past: the next close leads.
        assertEquals(CardTileBill.NEXT, dates.bill)
        assertEquals(LocalDate.of(2026, 11, 10), dates.nextClose)
        assertEquals(LocalDate.of(2026, 11, 28), dates.due)
    }

    @Test
    fun nothingToPay_neverSaysBillDue() {
        val dates = cardTileDates(statementDay = 24, dueDay = 13, today = LocalDate.of(2026, 11, 30), status = CardDueStatus.NothingToPay)
        assertEquals(CardTileBill.NEXT, dates.bill)
        assertEquals(LocalDate.of(2026, 12, 24), dates.nextClose)
        assertEquals(LocalDate.of(2027, 1, 13), dates.due)
    }

    @Test
    fun overdueBill_leadsWithTheNextStatement() {
        // The current statement's own due date (Nov 30) has passed, and an earlier bill is unpaid (#602).
        val dates = cardTileDates(statementDay = 10, dueDay = 30, today = LocalDate.of(2026, 12, 2), status = CardDueStatus.Overdue)
        assertEquals(CardTileBill.OVERDUE, dates.bill)
        assertEquals(LocalDate.of(2026, 12, 10), dates.nextClose)
    }

    @Test
    fun billClosingToday_isDue() {
        val due = LocalDate.of(2026, 12, 30)
        val dates = cardTileDates(statementDay = 10, dueDay = 30, today = LocalDate.of(2026, 12, 10), status = CardDueStatus.Due(due))
        assertEquals(CardTileBill.DUE, dates.bill)
        assertEquals(due, dates.due)
        assertEquals(LocalDate.of(2027, 1, 10), dates.nextClose)
    }
}
