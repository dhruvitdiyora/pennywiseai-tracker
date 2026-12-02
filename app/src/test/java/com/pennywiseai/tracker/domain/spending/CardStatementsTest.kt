package com.pennywiseai.tracker.domain.spending

import com.pennywiseai.tracker.data.database.entity.AccountBalanceEntity
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate

/** Card bills by statement cycle: spend, entered bill, payments and the open cycle. */
class CardStatementsTest {
    private fun d(s: String) = BigDecimal(s)
    private fun date(s: String) = LocalDate.parse(s)
    private var nextId = 1L
    private val today = date("2026-03-20")

    private fun card(statementDay: Int? = 12, bill: String? = null, enteredOn: String? = null) = AccountBalanceEntity(
        bankName = "Test Bank", accountLast4 = "0000", balance = d("2000"),
        timestamp = today.atStartOfDay(), isCreditCard = true, currency = "INR",
        statementDay = statementDay, cardDueDay = 2, cardBillAmount = bill?.let(::d),
        cardBillAsOf = enteredOn?.let { date(it).atTime(9, 0) },
    )

    private fun tx(
        on: String,
        amount: String,
        type: TransactionType,
        account: String = "0000",
        to: String? = null,
        merchant: String = "Sample Store",
        currency: String = "INR",
    ) = TransactionEntity(
        id = nextId, amount = d(amount), merchantName = merchant, category = "Shopping", transactionType = type,
        dateTime = date(on).atTime(12, 0), currency = currency, transactionHash = "h${nextId++}",
        bankName = "Test Bank", accountNumber = account, toAccount = to,
    )

    private val transactions = listOf(
        // Cycle 13 Jan - 12 Feb: 700 spent, paid in full on 20 Feb.
        tx("2026-01-20", "700", TransactionType.CREDIT),
        tx("2026-02-20", "700", TransactionType.INCOME, merchant = "Payment"),
        // Cycle 13 Feb - 12 Mar: 1500 spent, 200 refunded.
        tx("2026-02-20", "1000", TransactionType.CREDIT),
        tx("2026-03-01", "500", TransactionType.EXPENSE),
        tx("2026-03-05", "200", TransactionType.INCOME, merchant = "Refund"),
        // Another currency is never mixed in.
        tx("2026-03-06", "50", TransactionType.CREDIT, currency = "USD"),
        // Paid 800 from a bank account after the March statement.
        tx("2026-03-15", "800", TransactionType.TRANSFER, account = "9999", to = "0000"),
        // Open cycle.
        tx("2026-03-18", "300", TransactionType.CREDIT),
    )

    private fun assertAmount(expected: String, actual: BigDecimal) =
        assertEquals("expected $expected but was $actual", 0, d(expected).compareTo(actual))

    @Test
    fun `current bill is the latest closed cycle with its payments`() {
        val statements = CardStatementCycles.build(card(), transactions, today)
        val current = statements.current!!

        assertEquals(date("2026-02-13"), current.periodStart)
        assertEquals(date("2026-03-12"), current.statementDate)
        assertEquals(date("2026-04-02"), current.dueDate)
        assertAmount("1300", current.spent)
        assertAmount("1300", current.amount)
        assertFalse(current.isEntered)
        assertAmount("800", current.paid)
        assertAmount("500", current.remaining)
        assertFalse(current.isOverdue(today))

        assertAmount("300", statements.unbilled)
        assertEquals(date("2026-03-13"), statements.unbilledFrom)
        assertTrue(statements.hasStatementDay)
        assertEquals("INR", statements.currency)
    }

    @Test
    fun `past bills count payments made before the next close`() {
        val past = CardStatementCycles.build(card(), transactions, today).past

        assertEquals(CardStatementCycles.CYCLES - 1, past.size)
        val february = past.first()
        assertEquals(date("2026-02-12"), february.statementDate)
        assertAmount("700", february.amount)
        assertAmount("700", february.paid)
        assertTrue(february.isPaid)
        // Nothing earlier was charged.
        assertAmount("0", past[1].amount)
    }

    @Test
    fun `entered bill replaces the worked out amount for its statement only`() {
        val statements = CardStatementCycles.build(card(bill = "1500", enteredOn = "2026-03-14"), transactions, today)

        assertTrue(statements.current!!.isEntered)
        assertAmount("1500", statements.current!!.amount)
        assertAmount("700", statements.current!!.remaining)
        assertFalse(statements.past.first().isEntered)
    }

    @Test
    fun `without a statement day cycles follow calendar months`() {
        val statements = CardStatementCycles.build(card(statementDay = null), transactions, today)

        assertFalse(statements.hasStatementDay)
        assertEquals(date("2026-02-28"), statements.current!!.statementDate)
        assertEquals(date("2026-03-01"), statements.unbilledFrom)
        // March so far: 500 + 300 spent, 200 refunded.
        assertAmount("600", statements.unbilled)
    }

    @Test
    fun `earliest needed covers every cycle shown`() {
        val from = CardStatementCycles.earliestNeeded(card(), today)
        val statements = CardStatementCycles.build(card(), transactions, today)
        assertEquals(statements.past.last().periodStart, from)
    }

    @Test
    fun `a cycle with nothing charged or paid is empty`() {
        val statements = CardStatementCycles.build(card(), transactions, today)
        val oldest = statements.past.last()
        assertTrue(oldest.isEmpty)
        assertFalse(statements.current!!.isEmpty)
    }

    @Test
    fun `an unpaid earlier bill is due with the current one and the bills add up to outstanding`() {
        // The February bill is unpaid, nothing was charged in March; 1000 outstanding, 300 of it unbilled.
        val rows = listOf(
            tx("2026-01-20", "700", TransactionType.CREDIT),
            tx("2026-03-18", "300", TransactionType.CREDIT),
        )
        val statements = CardStatementCycles.build(card().copy(balance = d("1000")), rows, today)

        assertAmount("0", statements.current!!.remaining)
        assertAmount("700", statements.carried)
        assertAmount("700", statements.billed)
        assertAmount("1000", statements.billed + statements.unbilled)
        // Nothing left on the current bill, but the one carried into it was due on 2 March (#602).
        assertFalse(statements.current!!.isOverdue(today))
        assertTrue(statements.hasCarriedOverdue(today))
        assertEquals(CardDueStatus.Overdue, statements.dueStatus(today))
    }

    @Test
    fun `bills never ask for more than the card owes, the newest keeping its share first`() {
        // No payment recorded for any of them, but only 500 is still owed.
        val rows = listOf(
            tx("2025-12-20", "400", TransactionType.CREDIT),
            tx("2026-01-20", "700", TransactionType.CREDIT),
            tx("2026-02-20", "450", TransactionType.CREDIT),
        )
        val statements = CardStatementCycles.build(card().copy(balance = d("500")), rows, today)

        assertAmount("450", statements.current!!.remaining)
        assertAmount("50", statements.past[0].remaining)
        assertTrue(statements.past[1].isPaid)
        assertAmount("500", statements.billed)
    }

    @Test
    fun `a card owing nothing has no bill to pay`() {
        val rows = listOf(tx("2026-02-20", "450", TransactionType.CREDIT))
        val statements = CardStatementCycles.build(card().copy(balance = d("0")), rows, today)

        assertAmount("0", statements.billed)
        assertEquals(CardDueStatus.NothingToPay, statements.dueStatus(today))
    }

    @Test
    fun `an unpaid current bill is due on its own date, then overdue`() {
        val rows = listOf(tx("2026-02-20", "450", TransactionType.CREDIT))
        val statements = CardStatementCycles.build(card().copy(balance = d("450")), rows, today)

        assertEquals(CardDueStatus.Due(date("2026-04-02")), statements.dueStatus(today))
        assertEquals(CardDueStatus.Due(date("2026-04-02")), statements.dueStatus(date("2026-04-02")))
        assertEquals(CardDueStatus.Overdue, statements.dueStatus(date("2026-04-03")))
        assertFalse(statements.hasCarriedOverdue(date("2026-04-03")))
    }

    @Test
    fun `without a due day an unpaid bill is never overdue`() {
        val rows = listOf(tx("2026-01-20", "700", TransactionType.CREDIT))
        val statements = CardStatementCycles.build(card().copy(balance = d("700"), cardDueDay = null), rows, today)

        assertAmount("700", statements.billed)
        assertEquals(CardDueStatus.Due(null), statements.dueStatus(today))
    }
}
