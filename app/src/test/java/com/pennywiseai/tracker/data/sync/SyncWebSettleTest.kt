package com.pennywiseai.tracker.data.sync

import android.content.Context
import androidx.room3.Room
import androidx.room3.useWriterConnection
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pennywiseai.tracker.data.database.PennyWiseDatabase
import com.pennywiseai.tracker.data.database.entity.BorrowedBillEntity
import com.pennywiseai.tracker.data.database.entity.LoanDirection
import com.pennywiseai.tracker.data.database.entity.LoanEntity
import com.pennywiseai.tracker.data.database.entity.LoanShareEntity
import com.pennywiseai.tracker.data.database.entity.LoanStatus
import com.pennywiseai.tracker.data.database.entity.PeopleGroupBillEntity
import com.pennywiseai.tracker.data.database.entity.PeopleGroupEntity
import com.pennywiseai.tracker.data.database.entity.PeopleGroupMemberEntity
import com.pennywiseai.tracker.data.database.entity.PersonEntity
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionType
import com.pennywiseai.tracker.data.repository.LoanRepository
import com.pennywiseai.tracker.data.sync.FakeSyncServer.Companion.with
import com.pennywiseai.tracker.di.DatabaseCallback
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.math.BigDecimal
import java.time.LocalDateTime

/**
 * Stage 3: split groups travel with web sync, and "Settle up" on the site's person page lands on
 * the phone exactly as the phone's own Settle up (LoanRepository.settleLoans) would: every open
 * loan with that person SETTLED with nothing left, shares, bills, balances and loan events
 * untouched. A twin database that settled on the phone is the reference. Made-up rows only.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class SyncWebSettleTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var db: PennyWiseDatabase
    private lateinit var twin: PennyWiseDatabase
    private val server = FakeSyncServer()
    private val api = SyncApi(server.engine)
    private val tokens = FakeTokens()
    private val clock = FakeClock()
    private lateinit var engine: SyncEngine
    private lateinit var repository: WebSyncRepository

    private val stamp = LocalDateTime.of(2026, 12, 1, 9, 0)
    private val webNow = "2026-12-11T21:30:00"

    private fun database() = Room.inMemoryDatabaseBuilder(context, PennyWiseDatabase::class.java)
        .setDriver(AndroidSQLiteDriver())
        .addCallback(DatabaseCallback())
        .build()

    @Before
    fun setUp() {
        db = database()
        twin = database()
        engine = SyncEngine(db, api, tokens, FakePreferences(), clock, "test", balancesOf(db))
        repository = WebSyncRepository(db, api, tokens, mockk(relaxed = true), mockk(relaxed = true))
    }

    @After
    fun tearDown() {
        db.close()
        twin.close()
    }

    private suspend fun run() {
        clock.tick()
        val outcome = engine.run(SyncEngine.Reason.MANUAL)
        assertTrue(outcome.toString(), outcome is SyncEngine.Outcome.Synced)
    }

    private suspend fun outboxSize(): Long =
        db.useWriterConnection { c -> c.usePrepared("SELECT COUNT(*) FROM sync_outbox") { it.step(); it.getLong(0) } }

    /** A person with a split bill (lent share), a bill they paid for you (borrowed), in one group; and someone else. */
    private suspend fun seed(of: PennyWiseDatabase) {
        of.personDao().insertPerson(PersonEntity(id = 1, name = "Alex Example", normalizedName = "alex example"))
        of.personDao().insertPerson(PersonEntity(id = 2, name = "Sam Example", normalizedName = "sam example"))
        val bill = TransactionEntity(
            id = 1, amount = BigDecimal("90.00"), merchantName = "Example Pizza", category = "Food",
            transactionType = TransactionType.EXPENSE, dateTime = LocalDateTime.of(2026, 12, 3, 20, 0),
            transactionHash = "h1", currency = "EUR", lentSharesTotal = BigDecimal("30.00"),
            createdAt = stamp, updatedAt = stamp,
        )
        val theirs = bill.copy(id = 2, amount = BigDecimal("20.00"), merchantName = "Example Cinema", transactionHash = "h2", lentSharesTotal = null)
        of.transactionDao().insertTransaction(bill)
        of.transactionDao().insertTransaction(theirs)
        fun loan(id: Long, person: Long, direction: LoanDirection, original: String, remaining: String) = LoanEntity(
            id = id, personName = if (person == 1L) "Alex Example" else "Sam Example", personId = person, direction = direction,
            originalAmount = BigDecimal(original), remainingAmount = BigDecimal(remaining), currency = "EUR",
            createdAt = stamp, updatedAt = stamp,
        )
        of.loanDao().insertLoan(loan(1, 1, LoanDirection.LENT, "30.00", "30.00"))
        of.loanDao().insertLoan(loan(2, 1, LoanDirection.BORROWED, "20.00", "20.00"))
        of.loanDao().insertLoan(loan(3, 2, LoanDirection.LENT, "15.00", "15.00"))
        of.loanDao().insertShare(LoanShareEntity(id = 1, transactionId = 1, loanId = 1, amount = BigDecimal("30.00"), createdAt = stamp))
        of.peopleGroupDao().insertGroup(PeopleGroupEntity(id = 1, uid = "pg-1", name = "Example flat", createdAt = stamp, updatedAt = stamp))
        of.peopleGroupDao().insertMember(PeopleGroupMemberEntity(groupId = 1, personId = 1))
        of.peopleGroupDao().insertMember(PeopleGroupMemberEntity(groupId = 1, personId = 2))
        of.peopleGroupDao().insertBillIfAbsent(PeopleGroupBillEntity(transactionId = 1, groupId = 1))
        of.peopleGroupDao().insertBorrowed(BorrowedBillEntity(transactionId = 2, loanId = 2, amount = BigDecimal("20.00"), billTotal = BigDecimal("40.00")))
    }

    @Test
    fun `split tables go up with their seed ids and keys`() = runBlocking {
        seed(db)
        assertEquals(PairResult.Paired, repository.pair("https://pennywise.example.test/", "k7qm-4xrt", "Test phone"))
        run()
        assertEquals("Example flat", server.row(SyncIds.seed("people_groups", "1"))!!.data!!["name"]!!.let { (it as JsonPrimitive).content })
        for (key in listOf("1:1", "1:2")) assertTrue(key, server.row(SyncIds.seed("people_group_members", key)) != null)
        assertTrue(server.row(SyncIds.seed("people_group_bills", "1")) != null)
        assertEquals("40.00", (server.row(SyncIds.seed("borrowed_bills", "2"))!!.data!!["billTotal"] as JsonPrimitive).content)

        // Removing a member on the phone goes up as a delete of that key.
        db.useWriterConnection { c -> c.usePrepared("DELETE FROM people_group_members WHERE person_id = 2") { it.step() } }
        run()
        assertTrue(server.row(SyncIds.seed("people_group_members", "1:2"))!!.deleted)
    }

    @Test
    fun `a settle up from the site lands as the phone's own settle up`() = runBlocking {
        seed(db)
        seed(twin)
        assertEquals(PairResult.Paired, repository.pair("https://pennywise.example.test/", "k7qm-4xrt", "Test phone"))
        run()

        // The phone's own Settle up with Alex, on the twin.
        LoanRepository(twin.loanDao(), twin.personDao(), twin.transactionDao(), twin).settleLoans(listOf(1L, 2L))

        // The same on the site (server/sync/web.ts, settlePerson): each open loan with Alex, only
        // status, remainingAmount, settledAt and updatedAt changed, as LoanDao.settleLoans does.
        val at = clock.now + 60_000
        for (id in listOf(1L, 2L)) {
            val held = server.row(SyncIds.seed("loans", "$id"))!!
            server.webWrite(
                "loans", held.syncId,
                held.data!!.with(
                    "status" to JsonPrimitive("SETTLED"), "remainingAmount" to JsonPrimitive("0"),
                    "settledAt" to JsonPrimitive(webNow), "updatedAt" to JsonPrimitive(webNow),
                ),
                at,
            )
        }
        run()

        val pulled = db.loanDao().getAllLoans().first().sortedBy { it.id }
        val reference = twin.loanDao().getAllLoans().first().sortedBy { it.id }
        assertEquals(reference.map { it.status }, pulled.map { it.status })
        assertEquals(listOf(LoanStatus.SETTLED, LoanStatus.SETTLED, LoanStatus.ACTIVE), pulled.map { it.status })
        for ((a, b) in pulled.zip(reference)) {
            assertEquals(0, a.remainingAmount.compareTo(b.remainingAmount))
            assertEquals(0, a.originalAmount.compareTo(b.originalAmount))
            assertEquals(a.settledAt == null, b.settledAt == null)
        }
        // Nothing else moved: the bill still counts only your part, the share and the bill others paid stay.
        assertEquals(0, BigDecimal("30.00").compareTo(db.transactionDao().getTransactionById(1)!!.lentSharesTotal))
        assertEquals(1, db.loanDao().getSharesForLoan(1).size)
        assertEquals(1L, db.useWriterConnection { c -> c.usePrepared("SELECT COUNT(*) FROM borrowed_bills") { it.step(); it.getLong(0) } })
        // Nothing bounced back up.
        assertEquals(0L, outboxSize())
        for (id in listOf(1L, 2L)) assertNull(server.row(SyncIds.seed("loans", "$id"))!!.deviceId)
        val pushes = server.pushedBodies.size
        run()
        assertEquals(pushes, server.pushedBodies.size)
    }
}
