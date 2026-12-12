package com.pennywiseai.tracker.data.repository

import android.content.Context
import androidx.room3.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pennywiseai.tracker.data.database.PennyWiseDatabase
import com.pennywiseai.tracker.data.database.entity.LoanDirection
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionType
import com.pennywiseai.tracker.domain.loan.SplitShare
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.math.BigDecimal
import java.time.LocalDateTime

/**
 * A bill somebody else paid is already a debt to them: every write that would also split it,
 * lend it or move it between your own accounts refuses it, whatever the screen offered.
 * Made-up rows and names.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class PaidByOtherGuardsTest {
    private lateinit var database: PennyWiseDatabase
    private lateinit var loans: LoanRepository
    private lateinit var transactions: TransactionRepository
    private val at = LocalDateTime.of(2026, 10, 1, 20, 0)
    private var owedId = 0L

    @Before
    fun setUp() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, PennyWiseDatabase::class.java).allowMainThreadQueries().build()
        loans = LoanRepository(database.loanDao(), database.personDao(), database.transactionDao(), database)
        transactions = TransactionRepository(
            database.transactionDao(), database.transactionSplitDao(), mockk(relaxed = true), mockk(relaxed = true),
            GoalRepository(database.goalDao(), database.transactionDao(), database), database.refundLinkDao(),
        )
        owedId = row("owed")
        loans.saveBorrowedBill(owedId, "Person A", BigDecimal("900"))
    }

    @After
    fun tearDown() = database.close()

    private suspend fun row(hash: String, type: TransactionType = TransactionType.EXPENSE, amount: String = "300"): Long =
        database.transactionDao().insertTransaction(
            TransactionEntity(
                amount = BigDecimal(amount), merchantName = "Example dinner", category = "Food", transactionType = type,
                dateTime = at, transactionHash = hash, currency = "INR",
            ),
        )

    private suspend fun stored(id: Long = owedId) = requireNotNull(transactions.getTransactionById(id))

    private suspend fun refuses(write: suspend () -> Unit) {
        val before = stored()
        assertTrue(runCatching { write() }.isFailure)
        assertEquals(before, stored())
    }

    @Test
    fun `it can't be marked as a loan, new or existing, or as a repayment`() = runBlocking {
        val other = loans.createLoan("Person B", LoanDirection.LENT, BigDecimal("300"), "INR", null, row("lent"))
        val owing = loans.createLoan("Person C", LoanDirection.BORROWED, BigDecimal("300"), "INR", null, row("in", TransactionType.INCOME))
        refuses { loans.createLoan("Person D", LoanDirection.LENT, BigDecimal("300"), "INR", null, owedId) }
        refuses { loans.addToExistingLoan(other, BigDecimal("300"), owedId) }
        refuses { loans.recordRepayment(owing, owedId) }
    }

    @Test
    fun `it can't be split`() = runBlocking {
        refuses { loans.saveSplit(owedId, listOf(SplitShare("Person B", BigDecimal("100")))) }
        assertTrue(database.loanDao().getSharesForTransaction(owedId).isEmpty())
    }

    @Test
    fun `it can't be one side of a transfer, and a plain pair still can`() = runBlocking {
        val income = row("in", TransactionType.INCOME)
        assertFalse(transactions.markAsTransferPair(stored(), stored(income)))
        assertEquals(TransactionType.EXPENSE, stored().transactionType)
        assertEquals(TransactionType.INCOME, stored(income).transactionType)
        assertNull(stored(income).transferPairId)

        assertTrue(transactions.markAsTransferPair(stored(row("out")), stored(income)))
        assertEquals(TransactionType.TRANSFER, stored(income).transactionType)
    }

    @Test
    fun `no edit changes its type or currency, the rest is written`() = runBlocking {
        transactions.updateTransaction(
            stored().copy(transactionType = TransactionType.TRANSFER, currency = "USD", transferPairId = "p", category = "Travel", amount = BigDecimal("350")),
        )
        val after = stored()
        assertEquals(TransactionType.EXPENSE, after.transactionType)
        assertEquals("INR", after.currency)
        assertNull(after.transferPairId)
        assertEquals("Travel", after.category)
        assertEquals(0, BigDecimal("350").compareTo(after.amount))
    }

    @Test
    fun `a split duplicate's shares don't land on it`() = runBlocking {
        val duplicate = row("dup")
        loans.saveSplit(duplicate, listOf(SplitShare("Person B", BigDecimal("100"))))
        assertFalse(transactions.deleteDuplicate(duplicateId = duplicate, keeperId = owedId))
        assertFalse(stored(duplicate).isDeleted)
        assertNull(stored().lentSharesTotal)
    }

    @Test
    fun `once the debt is removed it's a plain bill again`() = runBlocking {
        loans.removeBorrowedBill(owedId)
        loans.saveSplit(owedId, listOf(SplitShare("Person B", BigDecimal("100"))))
        assertEquals(0, BigDecimal("100").compareTo(stored().lentSharesTotal))
    }
}
