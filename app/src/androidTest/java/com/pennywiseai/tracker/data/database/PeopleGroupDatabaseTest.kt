package com.pennywiseai.tracker.data.database

import androidx.room3.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.pennywiseai.tracker.data.database.entity.LoanDirection
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionType
import com.pennywiseai.tracker.data.ledger.countedAmount
import com.pennywiseai.tracker.data.repository.LoanRepository
import com.pennywiseai.tracker.data.repository.PeopleGroupRepository
import com.pennywiseai.tracker.domain.loan.SplitShare
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.math.BigDecimal
import java.time.LocalDateTime

/** People groups and bills somebody else paid, against real SQLite. */
@RunWith(AndroidJUnit4::class)
class PeopleGroupDatabaseTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @get:Rule
    val helper = pennyWiseMigrationHelper(instrumentation, "people-group-migration-test.db")

    private lateinit var db: PennyWiseDatabase
    private lateinit var loans: LoanRepository
    private lateinit var groups: PeopleGroupRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(instrumentation.targetContext, PennyWiseDatabase::class.java).build()
        loans = LoanRepository(db.loanDao(), db.personDao(), db.transactionDao(), db)
        groups = PeopleGroupRepository(db.peopleGroupDao(), db)
    }

    @After
    fun tearDown() = db.close()

    private fun d(v: String) = BigDecimal(v)

    private suspend fun bill(amount: String, hash: String, type: TransactionType = TransactionType.EXPENSE) =
        db.transactionDao().insertTransaction(
            TransactionEntity(
                amount = d(amount), merchantName = "Dinner", category = "Food", transactionType = type,
                dateTime = LocalDateTime.of(2026, 10, 1, 20, 0), transactionHash = hash, currency = "INR",
            ),
        )

    private suspend fun counted(id: Long) = db.transactionDao().getTransactionById(id)!!.countedAmount()

    @Test
    fun migration73To74() = runBlocking {
        helper.createDatabase(73).close()
        helper.runMigrationsAndValidate(74, listOf(PennyWiseMigrations.MIGRATION_73_74)).close()
    }

    @Test
    fun aGroupBillCountsOnlyYourPartAndDeletingTheGroupKeepsIt() = runBlocking {
        val names = listOf("Person A", "Person B", "Person C", "Person D")
        val groupId = groups.save(null, "Flatmates", names.map { loans.ensurePerson(it).id })
        assertEquals(names, groups.groups.first().single().members.map { it.name })

        val id = bill("500", "g1")
        loans.saveSplit(id, names.map { SplitShare(it, d("100")) })
        groups.setBillGroup(id, groupId)
        assertEquals(0, counted(id).compareTo(d("100")))
        assertEquals(4, groups.observeShares(groupId).first().size)

        groups.delete(groupId)
        assertNull(groups.groupIdOf(id))
        assertEquals(0, counted(id).compareTo(d("100")))
    }

    @Test
    fun aBillSomebodyElsePaidCountsAndIsOwed() = runBlocking {
        val id = bill("100", "b1")
        loans.saveBorrowedBill(id, "Person A", d("500"))
        val loan = db.loanDao().getAllLoans().first().single()
        assertEquals(LoanDirection.BORROWED, loan.direction)
        assertEquals(0, loan.remainingAmount.compareTo(d("100")))
        assertEquals(0, counted(id).compareTo(d("100")))

        // Paying it back doesn't count as spending again.
        val payment = bill("100", "p1")
        loans.recordRepayment(loan.id, payment)
        assertEquals(0, counted(payment).signum())
        assertEquals(0, loans.getLoanById(loan.id)!!.remainingAmount.signum())

        // Taking the payment off again keeps the debt.
        loans.unlinkTransaction(payment, loan.id)
        assertEquals(0, loans.getLoanById(loan.id)!!.remainingAmount.compareTo(d("100")))

        loans.removeBorrowedBill(id)
        assertNull(loans.getLoanById(loan.id))
        assertEquals(0, counted(id).compareTo(d("100")))
    }

    @Test
    fun aBorrowedBillCannotAlsoBeSplitAndFollowsAnEditWhenAsked() = runBlocking {
        val id = bill("100", "b2")
        loans.saveBorrowedBill(id, "Person A", d("500"))
        assertTrue(runCatching { loans.saveSplit(id, listOf(SplitShare("Person B", d("50")))) }.isFailure)

        db.transactionDao().updateTransaction(db.transactionDao().getTransactionById(id)!!.copy(amount = d("120")))
        loans.syncBorrowedBill(id)
        val loan = db.loanDao().getAllLoans().first().single()
        assertEquals(0, loan.remainingAmount.compareTo(d("120")))
        assertNotNull(db.peopleGroupDao().borrowed(id))
    }

    @Test
    fun aPayBackDoesNotCountAsIncome() = runBlocking {
        val id = bill("500", "g2")
        loans.saveSplit(id, listOf(SplitShare("Person A", d("100"))))
        val loan = db.loanDao().getAllLoans().first().single()
        val credit = bill("100", "c1", TransactionType.INCOME)
        loans.recordRepayment(loan.id, credit)
        assertEquals(0, counted(credit).signum())
        assertEquals(0, loans.getLoanById(loan.id)!!.remainingAmount.signum())
    }
}
