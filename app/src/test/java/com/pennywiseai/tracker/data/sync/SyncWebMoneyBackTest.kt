package com.pennywiseai.tracker.data.sync

import android.content.Context
import androidx.room3.Room
import androidx.room3.useWriterConnection
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pennywiseai.tracker.data.database.PennyWiseDatabase
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionType
import com.pennywiseai.tracker.data.sync.FakeSyncServer.Companion.with
import com.pennywiseai.tracker.di.DatabaseCallback
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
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
 * A transaction with money back linked, trashed or restored on the site, comes with the other
 * side's totals (pennywise-web-app/src/server/sync/money-back.ts). The phone must end with the
 * totals its own trash and restore give ([twin] did the action itself), send nothing back, and
 * put them right when its own newer edit of one side crossed the site's. Made-up rows only:
 * purchase 1 (800) was paid back by 2 (300) and by 60 of 3 (100).
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class SyncWebMoneyBackTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var db: PennyWiseDatabase
    private lateinit var twin: PennyWiseDatabase
    private val server = FakeSyncServer()
    private val api = SyncApi(server.engine)
    private val tokens = FakeTokens()
    private val clock = FakeClock()
    private lateinit var engine: SyncEngine
    private lateinit var repository: WebSyncRepository

    private val purchase = SyncIds.seed("transactions", "1")
    private val refund = SyncIds.seed("transactions", "2")

    private fun database() = Room.inMemoryDatabaseBuilder(context, PennyWiseDatabase::class.java)
        .setDriver(AndroidSQLiteDriver())
        .addCallback(DatabaseCallback())
        .build()

    @Before
    fun setUp() = runBlocking {
        db = database()
        twin = database()
        engine = SyncEngine(db, api, tokens, FakePreferences(), clock, "test", balancesOf(db))
        repository = WebSyncRepository(db, api, tokens, mockk(relaxed = true), mockk(relaxed = true))
        for (d in listOf(db, twin)) {
            d.transactionDao().insertTransaction(tx(1, "800", TransactionType.EXPENSE))
            d.transactionDao().insertTransaction(tx(2, "300", TransactionType.INCOME))
            d.transactionDao().insertTransaction(tx(3, "100", TransactionType.INCOME))
            assertEquals(2, d.refundLinkDao().link(1, listOf(2L to null, 3L to BigDecimal("60"))).size)
        }
        assertEquals(PairResult.Paired, repository.pair("https://pennywise.example.test/", "k7qm-4xrt", "Test phone"))
        run()
        assertTotals(1, "360", null)
    }

    @After
    fun tearDown() {
        db.close()
        twin.close()
    }

    private fun tx(id: Long, amount: String, type: TransactionType) = TransactionEntity(
        id = id,
        amount = BigDecimal(amount),
        merchantName = "Example Shop",
        category = "Shopping",
        transactionType = type,
        dateTime = LocalDateTime.of(2026, 12, 2, 13, 10),
        transactionHash = "h$id",
        currency = "INR",
        updatedAt = LocalDateTime.of(2026, 12, 2, 13, 10),
    )

    private suspend fun run() {
        clock.tick()
        val outcome = engine.run(SyncEngine.Reason.MANUAL)
        assertTrue(outcome.toString(), outcome is SyncEngine.Outcome.Synced)
    }

    private suspend fun local(id: Long, of: PennyWiseDatabase = db) = of.transactionDao().getTransactionById(id)!!

    private fun same(expected: BigDecimal?, actual: BigDecimal?) =
        if (expected == null || actual == null) assertEquals(expected, actual) else assertEquals(0, expected.compareTo(actual))

    private suspend fun assertTotals(id: Long, refunded: String?, linked: String?) {
        same(refunded?.let(::BigDecimal), local(id).refundedTotal)
        same(linked?.let(::BigDecimal), local(id).refundLinkedTotal)
    }

    private suspend fun assertLikeTwin() {
        for (id in 1L..3L) {
            assertEquals(local(id, twin).isDeleted, local(id).isDeleted)
            same(local(id, twin).refundedTotal, local(id).refundedTotal)
            same(local(id, twin).refundLinkedTotal, local(id).refundLinkedTotal)
        }
    }

    private fun serverTotal(syncId: String, field: String) = server.row(syncId)!!.data!![field]!!.jsonPrimitive.contentOrNull

    private suspend fun outboxSize(): Long =
        db.useWriterConnection { c -> c.usePrepared("SELECT COUNT(*) FROM sync_outbox") { it.step(); it.getLong(0) } }

    /** Nothing is waiting to go up, and another run pushes nothing. */
    private suspend fun assertSettled() {
        assertEquals(0L, outboxSize())
        val pushes = server.pushedBodies.size
        run()
        assertEquals(pushes, server.pushedBodies.size)
    }

    private fun text(v: String?): JsonElement = v?.let { JsonPrimitive(it) } ?: JsonNull

    /** The site trashes refund 2 at [at], as web.ts writes it: the tombstone and the purchase's new total, one batch. */
    private fun siteTrashesRefund(at: Long) {
        server.webDelete(
            "transactions", refund,
            server.row(refund)!!.data!!.with(
                "isDeleted" to JsonPrimitive(true), "transactionHash" to JsonPrimitive("DELETED_2_h2"), "refundLinkedTotal" to JsonNull,
            ),
            at,
        )
        sitePurchaseTotal("60", at)
    }

    private fun sitePurchaseTotal(total: String?, at: Long) = server.webWrite(
        "transactions", purchase,
        server.row(purchase)!!.data!!.with("refundedTotal" to text(total), "updatedAt" to JsonPrimitive("2026-12-09T15:00:00")),
        at,
    )

    @Test
    fun `a trash and a restore on the site give the totals of the phone's own, and nothing goes back`() = runBlocking {
        siteTrashesRefund(clock.now + 60_000)
        run()
        twin.transactionDao().softDeleteTransaction(2)
        twin.refundLinkDao().syncWithCounterparts(2)
        assertTotals(1, "60", null)
        assertTotals(2, null, null)
        assertLikeTwin()
        assertNull(server.row(purchase)!!.deviceId)
        assertNull(server.row(refund)!!.deviceId)
        assertSettled()

        val at = clock.now + 120_000
        server.webWrite(
            "transactions", refund,
            server.row(refund)!!.data!!.with("isDeleted" to JsonPrimitive(false), "refundLinkedTotal" to JsonPrimitive("300")),
            at,
        )
        sitePurchaseTotal("360", at)
        run()
        twin.transactionDao().updateTransaction(local(2, twin).copy(isDeleted = false))
        twin.refundLinkDao().syncWithCounterparts(2)
        assertTotals(1, "360", null)
        assertTotals(2, null, "300")
        assertLikeTwin()
        assertNull(server.row(purchase)!!.deviceId)
        assertNull(server.row(refund)!!.deviceId)
        assertSettled()
    }

    @Test
    fun `a newer edit of the purchase here keeps the edit, and its total follows the site's trash`() = runBlocking {
        siteTrashesRefund(clock.now - 5_000)
        // Edited here after the site's trash, before this phone heard of it: its row, old total and all, wins.
        db.transactionDao().updateCategoryById(1, "Gifts", LocalDateTime.now())
        run()
        assertTrue(local(2).isDeleted)
        assertEquals("Gifts", local(1).category)
        assertTotals(1, "60", null)
        assertEquals("60", serverTotal(purchase, "refundedTotal"))
        assertEquals("Gifts", serverTotal(purchase, "category"))
        assertSettled()
    }

    @Test
    fun `a newer edit of the refund here wins over the site's trash, and the purchase counts it again`() = runBlocking {
        siteTrashesRefund(clock.now - 5_000)
        db.transactionDao().updateCategoryById(2, "Refunds", LocalDateTime.now())
        run()
        assertFalse(local(2).isDeleted)
        assertFalse(server.row(refund)!!.deleted)
        assertTotals(1, "360", null)
        assertTotals(2, null, "300")
        assertEquals("360", serverTotal(purchase, "refundedTotal"))
        assertSettled()
    }

    @Test
    fun `a link the site's restore dropped leaves both totals, even where the phone's own row won`() = runBlocking {
        val link = db.refundLinkDao().getLinksOf(2).single()
        server.webWrite("refund_links", server.syncIdOf("refund_links", link.id)!!, null, clock.now - 5_000)
        db.transactionDao().updateCategoryById(1, "Gifts", LocalDateTime.now())
        run()
        assertEquals(listOf(3L), db.refundLinkDao().getAllLinks().map { it.refundId })
        assertTotals(1, "60", null)
        assertTotals(2, null, null)
        assertEquals("60", serverTotal(purchase, "refundedTotal"))
        assertSettled()
    }
}
