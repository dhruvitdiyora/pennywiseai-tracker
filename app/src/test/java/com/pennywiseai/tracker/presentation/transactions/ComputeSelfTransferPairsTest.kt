package com.pennywiseai.tracker.presentation.transactions

import com.pennywiseai.tracker.data.database.entity.ReimbursementStatus
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDateTime

/**
 * Unit tests for [computeSelfTransferPairs] — the self-transfer suggestion
 * heuristic. Focus is #611: account-less manual rows must be pairable.
 */
class ComputeSelfTransferPairsTest {

    private val base: LocalDateTime = LocalDateTime.of(2026, 8, 1, 12, 0)

    private fun tx(
        id: Long,
        type: TransactionType,
        amount: String = "500",
        minutesFromBase: Long = 0,
        bankName: String? = null,
        accountNumber: String? = null,
        currency: String = "INR",
    ): TransactionEntity = TransactionEntity(
        id = id,
        amount = BigDecimal(amount),
        merchantName = "M",
        category = "Others",
        transactionType = type,
        dateTime = base.plusMinutes(minutesFromBase),
        bankName = bankName,
        accountNumber = accountNumber,
        transactionHash = "hash-$id",
        currency = currency,
    )

    /** #611: two manual rows with NO account, same amount, within window → suggested. */
    @Test
    fun `account-less manual expense and income are paired`() {
        val expense = tx(1, TransactionType.EXPENSE)
        val income = tx(2, TransactionType.INCOME, minutesFromBase = 5)

        val pairs = computeSelfTransferPairs(listOf(expense, income))

        assertEquals(2L, pairs[1L])
        assertEquals(1L, pairs[2L])
    }

    /** Same KNOWN account is not a transfer — must NOT be suggested. */
    @Test
    fun `same known account is not paired`() {
        val expense = tx(1, TransactionType.EXPENSE, bankName = "HDFC", accountNumber = "1234")
        val income = tx(2, TransactionType.INCOME, minutesFromBase = 5, bankName = "HDFC", accountNumber = "1234")

        val pairs = computeSelfTransferPairs(listOf(expense, income))

        assertTrue(pairs.isEmpty())
    }

    /** Different known accounts → suggested (unchanged existing behaviour). */
    @Test
    fun `different known accounts are paired`() {
        val expense = tx(1, TransactionType.EXPENSE, bankName = "HDFC", accountNumber = "1234")
        val income = tx(2, TransactionType.INCOME, minutesFromBase = 5, bankName = "ICICI", accountNumber = "9999")

        val pairs = computeSelfTransferPairs(listOf(expense, income))

        assertEquals(2L, pairs[1L])
        assertEquals(1L, pairs[2L])
    }

    /** One account-less leg + one known-account leg → still a valid suggestion. */
    @Test
    fun `mixed known and account-less legs are paired`() {
        val expense = tx(1, TransactionType.EXPENSE) // manual, no account
        val income = tx(2, TransactionType.INCOME, minutesFromBase = 5, bankName = "HDFC", accountNumber = "1234")

        val pairs = computeSelfTransferPairs(listOf(expense, income))

        assertEquals(2L, pairs[1L])
    }

    /** Outside the match window → not suggested. */
    @Test
    fun `pair outside the time window is not paired`() {
        val expense = tx(1, TransactionType.EXPENSE)
        val income = tx(2, TransactionType.INCOME, minutesFromBase = 120) // 2h > 60m window

        val pairs = computeSelfTransferPairs(listOf(expense, income))

        assertTrue(pairs.isEmpty())
    }

    private val out = tx(1, TransactionType.EXPENSE, bankName = "Bank A", accountNumber = "1111")
    private val into = tx(2, TransactionType.INCOME, minutesFromBase = 5, bankName = "Bank B", accountNumber = "2222")

    /** A row that is already something else is never one side of a suggested transfer. */
    @Test
    fun `a row already spoken for is not paired`() {
        val ten = BigDecimal.TEN
        val expenses = mapOf(
            "money back" to out.copy(refundedTotal = ten),
            "split" to out.copy(lentSharesTotal = ten),
            "loan" to out.copy(loanId = 7),
            "reimbursable" to out.copy(reimbursementStatus = ReimbursementStatus.PENDING),
            "reimbursed" to out.copy(reimbursementStatus = ReimbursementStatus.REIMBURSED, reimbursedById = 9),
            "pair" to out.copy(transferPairId = "p"),
        )
        expenses.forEach { (why, expense) -> assertTrue(why, computeSelfTransferPairs(listOf(expense, into)).isEmpty()) }
        val incomes = mapOf(
            "paid a purchase back" to into.copy(refundLinkedTotal = ten),
            "loan" to into.copy(loanId = 7),
            "pair" to into.copy(transferPairId = "p"),
        )
        incomes.forEach { (why, income) -> assertTrue(why, computeSelfTransferPairs(listOf(out, income)).isEmpty()) }
    }

    /** A bill somebody else paid, and a payment that paid an expense back, are known by id only. */
    @Test
    fun `a row linked elsewhere is not paired`() {
        assertTrue(computeSelfTransferPairs(listOf(out, into), linkedElsewhere = setOf(1L)).isEmpty())
        assertTrue(computeSelfTransferPairs(listOf(out, into), linkedElsewhere = setOf(2L)).isEmpty())
        assertEquals(2L, computeSelfTransferPairs(listOf(out, into), linkedElsewhere = setOf(3L))[1L])
    }

    /** The excluded row is nearer and listed first, and still doesn't take the other side of the real pair. */
    @Test
    fun `an excluded row leaves the real pair alone`() {
        val owed = out.copy(id = 3, dateTime = into.dateTime)
        assertEquals(mapOf(1L to 2L, 2L to 1L), computeSelfTransferPairs(listOf(owed, out, into), linkedElsewhere = setOf(3L)))
        val refund = into.copy(id = 4, refundLinkedTotal = BigDecimal.ONE, dateTime = out.dateTime)
        assertEquals(mapOf(1L to 2L, 2L to 1L), computeSelfTransferPairs(listOf(refund, out, into)))
    }

    /** Amount mismatch → not suggested. */
    @Test
    fun `different amounts are not paired`() {
        val expense = tx(1, TransactionType.EXPENSE, amount = "500")
        val income = tx(2, TransactionType.INCOME, amount = "600", minutesFromBase = 5)

        val pairs = computeSelfTransferPairs(listOf(expense, income))

        assertTrue(pairs.isEmpty())
    }
}
