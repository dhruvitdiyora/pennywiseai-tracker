package com.pennywiseai.tracker.domain.usecase

import android.content.Context
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pennywiseai.tracker.data.database.PennyWiseDatabase
import com.pennywiseai.tracker.data.database.entity.AccountBalanceEntity
import com.pennywiseai.tracker.data.database.entity.GoalContributionEntity
import com.pennywiseai.tracker.data.database.entity.GoalEntity
import com.pennywiseai.tracker.data.database.entity.LoanDirection
import com.pennywiseai.tracker.data.database.entity.LoanEntity
import com.pennywiseai.tracker.data.database.entity.LoanShareEntity
import com.pennywiseai.tracker.data.database.entity.LoanStatus
import com.pennywiseai.tracker.data.database.entity.ProfileEntity
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionGroupEntity
import com.pennywiseai.tracker.data.database.entity.TransactionType
import com.pennywiseai.tracker.data.repository.GoalRepository
import com.pennywiseai.tracker.data.repository.LoanRepository
import com.pennywiseai.tracker.data.repository.TransactionRepository
import com.pennywiseai.tracker.data.sync.balancesOf
import com.pennywiseai.tracker.di.DatabaseCallback
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.math.BigDecimal
import java.time.LocalDateTime

/**
 * Restoring from the Trash a row deleted long ago and read back from the database: each case the
 * Trash brief names, on a real (in-memory) database. Made-up rows only.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class TrashRestoreTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var db: PennyWiseDatabase
    private lateinit var transactions: TransactionRepository
    private lateinit var loans: LoanRepository
    private lateinit var delete: DeleteTransactionUseCase
    private lateinit var restore: RestoreTransactionUseCase
    private val t0 = LocalDateTime.of(2026, 11, 2, 13, 10)

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(context, PennyWiseDatabase::class.java)
            .setDriver(AndroidSQLiteDriver())
            .addCallback(DatabaseCallback())
            .build()
        val goals = GoalRepository(db.goalDao(), db.transactionDao(), db)
        transactions = TransactionRepository(db.transactionDao(), db.transactionSplitDao(), mockk(relaxed = true), db.categoryDao(), goals, db.refundLinkDao())
        loans = LoanRepository(db.loanDao(), db.personDao(), db.transactionDao(), db)
        val balances = balancesOf(db)
        delete = DeleteTransactionUseCase(db, transactions, balances)
        restore = RestoreTransactionUseCase(db, transactions, balances, null, loans)
    }

    @After
    fun tearDown() = db.close()

    private fun tx(id: Long, hash: String = "h$id", merchant: String = "Example Cafe") = TransactionEntity(
        id = id,
        amount = BigDecimal("12.50"),
        merchantName = merchant,
        category = "Food",
        transactionType = TransactionType.EXPENSE,
        dateTime = t0,
        transactionHash = hash,
        currency = "EUR",
        updatedAt = t0,
    )

    private suspend fun add(row: TransactionEntity): Long = db.transactionDao().insertTransaction(row)
    private suspend fun row(id: Long) = db.transactionDao().getTransactionById(id)!!
    private suspend fun trash() = db.transactionDao().observeTrash().first()
    private suspend fun deleted(row: TransactionEntity): TransactionEntity {
        delete(row)
        return row(row.id)
    }

    @Test
    fun `a row deleted long ago comes back with its marked hash, its balance and nothing doubled`() = runBlocking {
        // A hand-kept account: opening 1,000, then the 12.50 spend.
        db.accountBalanceDao().insertBalance(balanceRow("OPENING", "1000.00", t0.minusDays(30)))
        db.accountBalanceDao().insertBalance(balanceRow("MANUAL", "987.50", t0.plusMinutes(1)))
        add(tx(1).copy(bankName = "Example Bank", accountNumber = "1234", smsBody = "Spent EUR 12.50 at Example Cafe", smsSender = "EXBANK"))
        deleted(row(1))
        assertEquals(BigDecimal("1000.00"), latestBalance())

        val result = restore.fromTrash(listOf(1))

        assertEquals(listOf(1L), result.restored)
        assertFalse(row(1).isDeleted)
        assertEquals("DELETED_1_h1", row(1).transactionHash)
        assertEquals(0, BigDecimal("987.50").compareTo(latestBalance()))
        assertTrue(trash().isEmpty())
        // A rescan finds the SMS by its text and adds nothing.
        assertEquals(1L, db.transactionDao().getAnyBySms("Spent EUR 12.50 at Example Cafe", "EXBANK")!!.id)
        // Restoring again is a no-op.
        assertTrue(restore.fromTrash(listOf(1)).restored.isEmpty())
        assertEquals(1, db.transactionDao().getAllTransactions().first().size)
    }

    @Test
    fun `a copy entered again by hand keeps it in the Trash, with the reason`() = runBlocking {
        add(tx(1, hash = "MANUAL_hash"))
        deleted(row(1))
        // The same entry typed again takes the plain hash.
        add(tx(2, hash = "MANUAL_hash"))

        val result = restore.fromTrash(listOf(1))

        assertEquals(mapOf(1L to TrashRefusal.ALREADY_IN_LIST), result.refused)
        assertTrue(row(1).isDeleted)
        assertEquals(listOf(1L), trash().map { it.id })
    }

    @Test
    fun `a copy the app merged into a live row is left out of the Trash and never restored`() = runBlocking {
        val sms = "Paid EUR 12.50 to Example Cafe ref 1234"
        add(tx(1).copy(smsBody = sms, smsSender = "EXBANK"))
        add(tx(2).copy(smsBody = sms, smsSender = "EXBANK"))
        db.transactionDao().softDeleteDuplicate(2, 1)
        // A GPay copy: same UPI reference and amount.
        add(tx(3).copy(reference = "UPI0001", merchantName = "Example Store"))
        add(tx(4).copy(reference = "UPI0001", amount = BigDecimal("12.5"), merchantName = "EXAMPLE STORE"))
        db.transactionDao().softDeleteDuplicate(4, 3)
        // One the person deleted.
        add(tx(5, merchant = "Example Books"))
        deleted(row(5))

        assertEquals(listOf(5L), trash().map { it.id })
        assertEquals(TrashRefusal.ALREADY_IN_LIST, restore.fromTrash(listOf(2)).refused[2L])
        assertTrue(row(2).isDeleted)
    }

    @Test
    fun `the same message on another day is another payment, not a copy`() = runBlocking {
        val sms = "Paid EUR 12.50 at Example Cafe"
        add(tx(1).copy(smsBody = sms, smsSender = "EXBANK"))
        add(tx(2).copy(smsBody = sms, smsSender = "EXBANK", dateTime = t0.plusDays(1)))
        deleted(row(2))
        assertEquals(listOf(2L), trash().map { it.id })
        assertEquals(listOf(2L), restore.fromTrash(listOf(2)).restored)
    }

    @Test
    fun `a loan deleted since lets the row come back as a plain transaction`() = runBlocking {
        val loanId = db.loanDao().insertLoan(loan(LoanStatus.ACTIVE))
        add(tx(1).copy(loanId = loanId, transactionType = TransactionType.INCOME))
        deleted(row(1))
        // A delete pulled from the website removes the loan row and leaves the link behind.
        db.loanDao().deleteLoan(db.loanDao().getLoanById(loanId)!!)

        assertEquals(listOf(1L), restore.fromTrash(listOf(1)).restored)
        assertNull(row(1).loanId)
    }

    @Test
    fun `a repayment on a settled loan stays in the Trash`() = runBlocking {
        val loanId = db.loanDao().insertLoan(loan(LoanStatus.SETTLED))
        add(tx(1).copy(loanId = loanId, transactionType = TransactionType.INCOME))
        deleted(row(1))
        assertEquals(mapOf(1L to TrashRefusal.LOAN_SETTLED), restore.fromTrash(listOf(1)).refused)
        assertTrue(row(1).isDeleted)
    }

    @Test
    fun `a repayment on an active loan counts again in what is left`() = runBlocking {
        // Lent 100, repaid 12.50 (the row restored), so 87.50 is left once it is back.
        val loanId = db.loanDao().insertLoan(loan(LoanStatus.ACTIVE).copy(remainingAmount = BigDecimal("100.00")))
        add(tx(9, hash = "lent").copy(loanId = loanId, amount = BigDecimal("100.00"), transactionType = TransactionType.EXPENSE))
        add(tx(1).copy(loanId = loanId, transactionType = TransactionType.INCOME))
        deleted(row(1))

        assertEquals(listOf(1L), restore.fromTrash(listOf(1)).restored)
        assertEquals(0, BigDecimal("87.50").compareTo(db.loanDao().getLoanById(loanId)!!.remainingAmount))
    }

    @Test
    fun `a trip, profile or category deleted since does not stop it or crash`() = runBlocking {
        val tripId = db.transactionGroupDao().insertGroup(TransactionGroupEntity(name = "Example trip"))
        db.profileDao().insert(ProfileEntity(id = 7, name = "Example profile", colorHex = "#123456"))
        add(tx(1).copy(groupId = tripId, profileId = 7, category = "Example category"))
        deleted(row(1))
        db.transactionGroupDao().deleteGroup(db.transactionGroupDao().getGroupById(tripId)!!)
        db.profileDao().deleteById(7)

        assertEquals(listOf(1L), restore.fromTrash(listOf(1)).restored)
        assertNull(row(1).groupId)
        assertNull(row(1).profileId)
        // A category name with no category row shows as its name, like any row whose category went.
        assertEquals("Example category", row(1).category)
    }

    @Test
    fun `an account deleted since is not brought back by a restore`() = runBlocking {
        add(tx(1).copy(bankName = "Example Bank", accountNumber = "9876"))
        deleted(row(1))
        assertEquals(listOf(1L), restore.fromTrash(listOf(1)).restored)
        assertNull(db.accountBalanceDao().getLatestBalance("Example Bank", "9876"))
    }

    @Test
    fun `a split whose people are gone comes back as a whole bill`() = runBlocking {
        val loanId = db.loanDao().insertLoan(loan(LoanStatus.ACTIVE))
        add(tx(1).copy(amount = BigDecimal("30.00"), lentSharesTotal = BigDecimal("10.00")))
        db.loanDao().insertShare(LoanShareEntity(transactionId = 1, loanId = loanId, amount = BigDecimal("10.00")))
        deleted(row(1))
        loans.deleteLoan(loanId)

        assertEquals(listOf(1L), restore.fromTrash(listOf(1)).restored)
        assertNull(row(1).lentSharesTotal)
    }

    @Test
    fun `a goal counts the restored row again, as Undo does`() = runBlocking {
        val goalId = db.goalDao().insertGoal(GoalEntity(name = "Example goal", targetAmount = BigDecimal("12.50"), currency = "EUR"))
        add(tx(1))
        db.goalDao().insertContribution(GoalContributionEntity(goalId = goalId, amount = BigDecimal("12.50"), transactionId = 1))
        deleted(row(1))

        assertEquals(listOf(1L), restore.fromTrash(listOf(1)).restored)
        assertEquals(1, db.goalDao().getContributionsForTransaction(1).size)
    }

    @Test
    fun `several at once, newest delete first, the ones that can come back do, one gone is named`() = runBlocking {
        add(tx(1))
        add(tx(2, merchant = "Example Books"))
        add(tx(3, hash = "MANUAL_again"))
        deleted(row(1))
        Thread.sleep(5)
        deleted(row(2))
        Thread.sleep(5)
        deleted(row(3))
        add(tx(4, hash = "MANUAL_again"))
        assertEquals(listOf(3L, 2L, 1L), trash().map { it.id })

        val result = restore.fromTrash(listOf(1, 2, 3, 99))

        assertEquals(listOf(1L, 2L), result.restored)
        assertEquals(mapOf(3L to TrashRefusal.ALREADY_IN_LIST, 99L to TrashRefusal.GONE), result.refused)
        assertEquals(listOf(3L), trash().map { it.id })
    }

    @Test
    fun `the plain hash comes off every delete mark`() {
        assertEquals("h5", RestoreTransactionUseCase.plainHash(tx(5, hash = "DELETED_5_DELETED_5_h5")))
        assertEquals("DELETED_4_h5", RestoreTransactionUseCase.plainHash(tx(5, hash = "DELETED_4_h5")))
    }

    private fun loan(status: LoanStatus) = LoanEntity(
        personName = "Example Person",
        direction = LoanDirection.LENT,
        originalAmount = BigDecimal("100.00"),
        remainingAmount = if (status == LoanStatus.SETTLED) BigDecimal.ZERO else BigDecimal("87.50"),
        currency = "EUR",
        status = status,
    )

    private fun balanceRow(source: String, balance: String, at: LocalDateTime) = AccountBalanceEntity(
        bankName = "Example Bank",
        accountLast4 = "1234",
        balance = BigDecimal(balance),
        timestamp = at,
        sourceType = source,
        currency = "EUR",
    )

    private suspend fun latestBalance(): BigDecimal {
        val latest = db.accountBalanceDao().getLatestBalance("Example Bank", "1234")
        assertNotNull(latest)
        return latest!!.balance
    }
}
