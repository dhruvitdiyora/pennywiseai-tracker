package com.pennywiseai.tracker.data.database

import android.content.Context
import androidx.room3.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pennywiseai.tracker.data.database.entity.BorrowedBillEntity
import com.pennywiseai.tracker.data.database.entity.LoanDirection
import com.pennywiseai.tracker.data.database.entity.LoanEntity
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionGroupEntity
import com.pennywiseai.tracker.data.database.entity.TransactionType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.math.BigDecimal
import java.time.LocalDateTime

/**
 * One model per bill, in the queries: a bill somebody else paid (split groups) takes no money
 * back (#1745), and marking a trip's bills reimbursable leaves out split bills, bills with
 * money back and bills somebody else paid. Made-up rows.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class SplitMoneyBackRulesTest {
    private lateinit var database: PennyWiseDatabase
    private val at = LocalDateTime.of(2026, 10, 1, 20, 0)

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, PennyWiseDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    private suspend fun bill(
        hash: String,
        type: TransactionType = TransactionType.EXPENSE,
        groupId: Long? = null,
        lentShares: String? = null,
        refunded: String? = null,
    ): TransactionEntity {
        val row = TransactionEntity(
            amount = BigDecimal("300"), merchantName = "Example dinner", category = "Food", transactionType = type,
            dateTime = at, transactionHash = hash, currency = "INR", groupId = groupId,
            lentSharesTotal = lentShares?.let(::BigDecimal), refundedTotal = refunded?.let(::BigDecimal),
        )
        return row.copy(id = database.transactionDao().insertTransaction(row))
    }

    private suspend fun paidByOther(txn: TransactionEntity) {
        val loanId = database.loanDao().insertLoan(
            LoanEntity(
                personName = "Example", direction = LoanDirection.BORROWED, originalAmount = txn.amount,
                remainingAmount = txn.amount, currency = "INR",
            ),
        )
        database.peopleGroupDao().insertBorrowed(BorrowedBillEntity(txn.id, loanId, txn.amount, BigDecimal("900")))
    }

    @Test
    fun `a bill somebody else paid takes no money back`() = runTest {
        val plain = bill("h1")
        val owed = bill("h2").also { paidByOther(it) }
        val refund = bill("h3", TransactionType.INCOME)
        val links = database.refundLinkDao()
        assertTrue(links.canTakeMoneyBack(plain))
        assertFalse(links.canTakeMoneyBack(owed))
        assertTrue(links.link(owed.id, listOf(refund.id to null)).isEmpty())
        assertEquals(1, links.link(plain.id, listOf(refund.id to null)).size)
    }

    @Test
    fun `bills others paid and payments that paid an expense back are linked elsewhere`() = runTest {
        bill("h1")
        val owed = bill("h2").also { paidByOther(it) }
        val payment = bill("h3", TransactionType.INCOME)
        val expense = bill("h4")
        database.transactionDao().setReimbursement(expense.id, "REIMBURSED", payment.id, at)
        assertEquals(setOf(owed.id, payment.id), database.refundLinkDao().observeLinkedElsewhereIds().first().toSet())
    }

    @Test
    fun `marking a trip reimbursable skips split bills, money back and bills others paid`() = runTest {
        val groupId = database.transactionGroupDao().insertGroup(
            TransactionGroupEntity(name = "Example trip", createdAt = at, updatedAt = at),
        )
        val plain = bill("h1", groupId = groupId)
        val card = bill("h2", TransactionType.CREDIT, groupId = groupId)
        val split = bill("h3", groupId = groupId, lentShares = "200")
        val moneyBack = bill("h4", groupId = groupId, refunded = "50")
        val owed = bill("h5", groupId = groupId).also { paidByOther(it) }
        val markable = database.transactionGroupDao().getMarkableForReimbursement(
            groupId, listOf(plain, card, split, moneyBack, owed).map { it.id },
        )
        assertEquals(setOf(plain.id, card.id), markable.toSet())
    }
}
