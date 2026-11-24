package com.pennywiseai.tracker.worker

import com.pennywiseai.tracker.domain.spending.Bill
import com.pennywiseai.tracker.domain.spending.BillSource
import com.pennywiseai.tracker.domain.spending.CardBills
import com.pennywiseai.tracker.utils.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate

/** A card bill is reminded three days and one day before it falls due, and never otherwise. */
class CardBillReminderTest {

    private val today = LocalDate.of(2026, 3, 10)

    private fun card(last4: String, due: LocalDate, left: String = "1500") = Bill(
        name = "Card $last4",
        amount = Money(BigDecimal(left), "INR"),
        dueDate = due,
        source = BillSource.Card("Test Bank", last4),
    )

    private fun remindedDays(bills: List<Bill>, on: LocalDate = today) =
        BillReminderWorker.cardBillsDueSoon(bills, on).map { (bill, days) -> bill.name to days }

    @Test
    fun `card bills due in three days or tomorrow are reminded with the days left`() {
        val bills = listOf(card("0001", today.plusDays(3)), card("0002", today.plusDays(1)))
        assertEquals(listOf("Card 0001" to 3, "Card 0002" to 1), remindedDays(bills))
    }

    @Test
    fun `other days, the due day and overdue bills are not reminded`() {
        val bills = listOf(
            card("0003", today),
            card("0004", today.minusDays(2)),
            card("0005", today.plusDays(2)),
            card("0006", today.plusDays(4)),
        )
        assertEquals(emptyList<Pair<String, Int>>(), remindedDays(bills))
    }

    @Test
    fun `a paid off bill is not reminded`() {
        assertEquals(emptyList<Pair<String, Int>>(), remindedDays(listOf(card("0007", today.plusDays(1), left = "0"))))
    }

    @Test
    fun `subscriptions and templates are left to the subscription reminder`() {
        val sub = Bill("Rent", Money(BigDecimal("900"), "INR"), today.plusDays(1), BillSource.Subscription)
        val template = Bill("Gym", Money(BigDecimal("40"), "INR"), today.plusDays(3), BillSource.Recurring)
        assertEquals(emptyList<Pair<String, Int>>(), remindedDays(listOf(sub, template)))
    }

    @Test
    fun `a due date clamped to a short month is reminded three days before`() {
        // A card closing on 31 January with due day 31 falls due on the last day of February.
        val due = CardBills.dueDate(LocalDate.of(2026, 1, 31), 31)
        assertEquals(LocalDate.of(2026, 2, 28), due)
        assertEquals(listOf("Card 0008" to 3), remindedDays(listOf(card("0008", due)), on = LocalDate.of(2026, 2, 25)))
    }

    @Test
    fun `each card has its own stable notification tag`() {
        val a = BillSource.Card("Test Bank", "0001")
        assertEquals(BillReminderWorker.cardNotificationTag(a), BillReminderWorker.cardNotificationTag(a.copy()))
        assertNotEquals(BillReminderWorker.cardNotificationTag(a), BillReminderWorker.cardNotificationTag(a.copy(accountLast4 = "0002")))
    }
}
