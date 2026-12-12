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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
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
 * Each shape of change the site writes (phase 4, docs/sync-protocol.md "Edits made on the site"),
 * pulled by the engine from [FakeSyncServer]: no device, the server's time, the phone's own fields.
 * Made-up rows only.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class SyncWebEditsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var db: PennyWiseDatabase
    private val server = FakeSyncServer()
    private val api = SyncApi(server.engine)
    private val tokens = FakeTokens()
    private val clock = FakeClock()
    private lateinit var engine: SyncEngine
    private lateinit var repository: WebSyncRepository
    private val type = SyncRowTypes.of("transactions")!!

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(context, PennyWiseDatabase::class.java)
            .setDriver(AndroidSQLiteDriver())
            .addCallback(DatabaseCallback())
            .build()
        engine = SyncEngine(db, api, tokens, FakePreferences(), clock, "test", balancesOf(db))
        repository = WebSyncRepository(db, api, tokens, mockk(relaxed = true), mockk(relaxed = true))
    }

    @After
    fun tearDown() = db.close()

    private suspend fun pair() {
        assertEquals(PairResult.Paired, repository.pair("https://pennywise.example.test/", "k7qm-4xrt", "Test phone"))
    }

    private fun tx(id: Long, merchant: String = "Example Cafe", category: String = "Food") = TransactionEntity(
        id = id,
        amount = BigDecimal("12.50"),
        merchantName = merchant,
        category = category,
        transactionType = TransactionType.EXPENSE,
        dateTime = LocalDateTime.of(2026, 12, 8, 13, 10),
        transactionHash = "h$id",
        currency = "EUR",
        updatedAt = LocalDateTime.of(2026, 12, 8, 13, 10),
    )

    private suspend fun run(): SyncEngine.Outcome {
        clock.tick()
        return engine.run(SyncEngine.Reason.MANUAL).also { assertTrue(it.toString(), it is SyncEngine.Outcome.Synced) }
    }

    private suspend fun outboxSize(): Long =
        db.useWriterConnection { c -> c.usePrepared("SELECT COUNT(*) FROM sync_outbox") { it.step(); it.getLong(0) } }

    private fun serverTx(id: Long) = server.row(SyncIds.seed("transactions", id.toString()))!!

    private suspend fun local(id: Long) = db.transactionDao().getTransactionById(id)!!

    /** A site edit: the held row with fields changed and `updatedAt` set, as web.ts writes it. */
    private fun edited(data: JsonObject, vararg fields: Pair<String, Any?>): JsonObject = data.with(
        *fields.map { (k, v) ->
            k to when (v) {
                null -> kotlinx.serialization.json.JsonNull
                is Boolean -> JsonPrimitive(v)
                else -> JsonPrimitive(v.toString())
            }
        }.toTypedArray(),
        "updatedAt" to JsonPrimitive("2026-12-09T15:00:00"),
    )

    /** Nothing the pull wrote comes back up: the server still holds the site's version. */
    private suspend fun assertNoBounce(vararg syncIds: String) {
        assertEquals(0L, outboxSize())
        for (id in syncIds) assertNull("$id went back up", server.row(id)!!.deviceId)
        val pushes = server.pushedBodies.size
        run()
        assertEquals(pushes, server.pushedBodies.size)
    }

    @Test
    fun `category, note and the exclude flag arrive and stay`() = runBlocking {
        db.transactionDao().insertTransaction(tx(1))
        pair()
        run()
        val t1 = serverTx(1)
        server.webWrite(
            "transactions", t1.syncId,
            edited(t1.data!!, "category" to "Travel", "description" to "Shared with a friend", "excludedFromAnalytics" to true),
            clock.now + 60_000,
        )
        run()

        val row = local(1)
        assertEquals("Travel", row.category)
        assertEquals("Shared with a friend", row.description)
        assertTrue(row.excludedFromAnalytics)
        assertEquals(BigDecimal("12.50"), row.amount)
        assertNoBounce(t1.syncId)
    }

    @Test
    fun `trash on the site moves it to the trash here, restore brings it back`() = runBlocking {
        db.transactionDao().insertTransaction(tx(1))
        pair()
        run()
        val t1 = serverTx(1)
        // web.ts trashedRow: the last data, flagged and with the phone's trash hash.
        server.webDelete(
            "transactions", t1.syncId,
            t1.data!!.with("isDeleted" to JsonPrimitive(true), "transactionHash" to JsonPrimitive("DELETED_1_h1")),
            clock.now + 60_000,
        )
        run()
        assertTrue(local(1).isDeleted)
        assertEquals("DELETED_1_h1", local(1).transactionHash)
        assertEquals(0L, outboxSize())
        assertNull(server.row(t1.syncId)!!.deviceId)

        // Restore: the trashed data, live again (the hash stays, as the phone's own undo keeps it).
        val held = server.row(t1.syncId)!!.data!!
        server.webWrite("transactions", t1.syncId, edited(held, "isDeleted" to false), clock.now + 120_000)
        run()
        assertFalse(local(1).isDeleted)
        assertEquals("Example Cafe", local(1).merchantName)
        assertEquals(1, db.transactionDao().getAllTransactions().first().size)
        assertNoBounce(t1.syncId)
    }

    @Test
    fun `a transaction added on the site gets an id here, goes back with it, and is never doubled`() = runBlocking {
        db.transactionDao().insertTransaction(tx(1))
        pair()
        run()
        // web.ts addTransaction: no id, a MANUAL_ hash, the site's own sync id.
        val webId = "3c0ffee0-1234-4abc-8def-000000000001"
        val added = JsonObject(type.encodeAny(tx(0, "Corner Shop", "Groceries")) - "id")
            .with("transactionHash" to JsonPrimitive("4f1b2c3d4e5f60718293a4b5c6d7e8f9"))
        server.webWrite("transactions", webId, added, clock.now + 60_000)
        run()

        val rows = db.transactionDao().getAllTransactions().first()
        assertEquals(2, rows.size)
        val made = rows.single { it.merchantName == "Corner Shop" }
        assertTrue(made.id > 1)
        // The server now has this phone's id on the same row, from this phone.
        val held = server.row(webId)!!
        assertEquals(made.id, held.data!!["id"]!!.jsonPrimitive.content.toLong())
        assertEquals(FakeSyncServer.DEVICE, held.deviceId)
        assertEquals(2, server.live("transactions").size)
        assertEquals(0L, outboxSize())

        // A later site edit of it (now by its phone id) lands on the same row, not a new one.
        server.webWrite("transactions", webId, edited(held.data!!, "category" to "Food"), clock.now + 120_000)
        run()
        val after = db.transactionDao().getAllTransactions().first()
        assertEquals(2, after.size)
        assertEquals("Food", local(made.id).category)
        assertEquals(2, server.live("transactions").size)
    }

    @Test
    fun `a category renamed on the site arrives with every row that named it`() = runBlocking {
        db.transactionDao().insertTransaction(tx(1, category = "Food & Dining"))
        db.transactionDao().insertTransaction(tx(2, "Example Bakery", category = "Food & Dining"))
        pair()
        run()
        val food = db.categoryDao().getCategoryByName("Food & Dining")!!
        val catId = server.syncIdOf("categories", food.id)!!
        val at = clock.now + 60_000
        // web.ts editCategory: the category and each row naming it, each its own change.
        server.webWrite("categories", catId, edited(server.row(catId)!!.data!!, "name" to "Meals"), at)
        for (id in listOf(1L, 2L)) {
            server.webWrite("transactions", serverTx(id).syncId, edited(serverTx(id).data!!, "category" to "Meals"), at)
        }
        run()

        assertNull(db.categoryDao().getCategoryByName("Food & Dining"))
        assertEquals(food.id, db.categoryDao().getCategoryByName("Meals")!!.id)
        assertEquals(listOf("Meals", "Meals"), listOf(local(1).category, local(2).category))
        assertNoBounce(catId, serverTx(1).syncId, serverTx(2).syncId)
    }

    @Test
    fun `edits made on the site before this phone paired are kept, unless the phone changed it later`() = runBlocking {
        db.transactionDao().insertTransaction(tx(1))
        db.transactionDao().insertTransaction(tx(2, "Example Bakery"))
        db.transactionDao().insertTransaction(tx(3, "Example Kiosk").copy(updatedAt = LocalDateTime.now()))
        // An imported backup, then site edits on top of it, all before this phone ever synced.
        for (id in 1L..3L) server.webWrite("transactions", SyncIds.seed("transactions", "$id"), type.encodeAny(local(id)), 0)
        val soon = System.currentTimeMillis() + 60_000
        val hourAgo = System.currentTimeMillis() - 3_600_000
        server.webWrite("transactions", SyncIds.seed("transactions", "1"), edited(serverTx(1).data!!, "category" to "Travel"), soon)
        server.webDelete(
            "transactions", SyncIds.seed("transactions", "2"),
            serverTx(2).data!!.with("isDeleted" to JsonPrimitive(true), "transactionHash" to JsonPrimitive("DELETED_2_h2")), soon,
        )
        // Row 3 changed on the phone after the site's edit: the phone's stays.
        server.webWrite("transactions", SyncIds.seed("transactions", "3"), edited(serverTx(3).data!!, "category" to "Travel"), hourAgo)
        pair()
        run()

        assertEquals("Travel", local(1).category)
        assertTrue(local(2).isDeleted)
        assertEquals("Food", local(3).category)
        assertEquals("Travel", serverTx(1).data!!["category"]!!.jsonPrimitive.content)
        assertTrue(serverTx(2).deleted)
        assertEquals("Food", serverTx(3).data!!["category"]!!.jsonPrimitive.content)
        // Live rows: 1 and 3; nothing doubled.
        assertEquals(listOf(1L, 3L), db.transactionDao().getAllTransactions().first().map { it.id }.sorted())
    }
}
