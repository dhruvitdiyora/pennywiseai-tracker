package com.pennywiseai.tracker.data.sync

import android.content.Context
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pennywiseai.tracker.data.database.PennyWiseDatabase
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionType
import com.pennywiseai.tracker.data.repository.GoalRepository
import com.pennywiseai.tracker.data.repository.LoanRepository
import com.pennywiseai.tracker.data.repository.TransactionRepository
import com.pennywiseai.tracker.data.sync.FakeSyncServer.Companion.with
import com.pennywiseai.tracker.di.DatabaseCallback
import com.pennywiseai.tracker.domain.usecase.DeleteTransactionUseCase
import com.pennywiseai.tracker.domain.usecase.RestoreTransactionUseCase
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonPrimitive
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
 * The Trash and sync: a row the website moved to its trash shows in the phone's Trash, and a
 * restore there goes back up as restored, as the site's own Restore would leave it. Made-up rows.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class TrashSyncTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var db: PennyWiseDatabase
    private val server = FakeSyncServer()
    private val api = SyncApi(server.engine)
    private val tokens = FakeTokens()
    private val clock = FakeClock()
    private lateinit var engine: SyncEngine
    private lateinit var repository: WebSyncRepository
    private lateinit var restore: RestoreTransactionUseCase
    private lateinit var delete: DeleteTransactionUseCase

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(context, PennyWiseDatabase::class.java)
            .setDriver(AndroidSQLiteDriver())
            .addCallback(DatabaseCallback())
            .build()
        engine = SyncEngine(db, api, tokens, FakePreferences(), clock, "test", balancesOf(db))
        repository = WebSyncRepository(db, api, tokens, mockk(relaxed = true), mockk(relaxed = true))
        val transactions = TransactionRepository(
            db.transactionDao(), db.transactionSplitDao(), mockk(relaxed = true), db.categoryDao(),
            GoalRepository(db.goalDao(), db.transactionDao(), db), db.refundLinkDao(),
        )
        restore = RestoreTransactionUseCase(db, transactions, balancesOf(db), null, LoanRepository(db.loanDao(), db.personDao(), db.transactionDao(), db))
        delete = DeleteTransactionUseCase(db, transactions, balancesOf(db))
    }

    @After
    fun tearDown() = db.close()

    private fun tx(id: Long) = TransactionEntity(
        id = id,
        amount = BigDecimal("12.50"),
        merchantName = "Example Cafe",
        category = "Food",
        transactionType = TransactionType.EXPENSE,
        dateTime = LocalDateTime.of(2026, 12, 8, 13, 10),
        transactionHash = "h$id",
        currency = "EUR",
        updatedAt = LocalDateTime.of(2026, 12, 8, 13, 10),
    )

    private suspend fun run() {
        clock.tick()
        val outcome = engine.run(SyncEngine.Reason.MANUAL)
        assertTrue(outcome.toString(), outcome is SyncEngine.Outcome.Synced)
    }

    private fun serverTx(id: Long) = server.row(SyncIds.seed("transactions", id.toString()))!!

    @Test
    fun `a row the website trashed shows in Trash, and restoring it here restores it there`() = runBlocking {
        db.transactionDao().insertTransaction(tx(1))
        assertEquals(PairResult.Paired, repository.pair("https://pennywise.example.test/", "k7qm-4xrt", "Test phone"))
        run()
        val held = serverTx(1)
        server.webDelete(
            "transactions", held.syncId,
            held.data!!.with("isDeleted" to JsonPrimitive(true), "transactionHash" to JsonPrimitive("DELETED_1_h1")),
            // A minute ago on the site: the phone's restore, stamped with the time now, is newer.
            clock.now - 60_000,
        )
        run()
        assertEquals(listOf(1L), db.transactionDao().observeTrash().first().map { it.id })

        assertEquals(listOf(1L), restore.fromTrash(listOf(1)).restored)
        run()

        val back = serverTx(1)
        assertFalse(back.deleted)
        assertFalse(back.data!!["isDeleted"]!!.jsonPrimitive.boolean)
        assertEquals("DELETED_1_h1", back.data!!["transactionHash"]!!.jsonPrimitive.content)
        assertEquals(FakeSyncServer.DEVICE, back.deviceId)
        assertTrue(db.transactionDao().observeTrash().first().isEmpty())
    }

    @Test
    fun `a row deleted here goes up as a delete and comes back up restored`() = runBlocking {
        db.transactionDao().insertTransaction(tx(1))
        assertEquals(PairResult.Paired, repository.pair("https://pennywise.example.test/", "k7qm-4xrt", "Test phone"))
        run()
        delete(db.transactionDao().getTransactionById(1)!!)
        run()
        assertTrue(serverTx(1).deleted)

        restore.fromTrash(listOf(1))
        run()
        assertFalse(serverTx(1).deleted)
        assertEquals(1, server.live("transactions").size)
    }
}
