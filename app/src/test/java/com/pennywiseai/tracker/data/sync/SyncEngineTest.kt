package com.pennywiseai.tracker.data.sync

import android.content.Context
import androidx.room3.Room
import androidx.room3.useWriterConnection
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pennywiseai.tracker.data.database.PennyWiseDatabase
import com.pennywiseai.tracker.data.database.entity.CategoryEntity
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionType
import com.pennywiseai.tracker.data.repository.AccountBalanceRepository
import com.pennywiseai.tracker.data.sync.FakeSyncServer.Companion.with
import com.pennywiseai.tracker.di.DatabaseCallback
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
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

/** The sync engine against [FakeSyncServer]: real Room with the real triggers, made-up rows. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class SyncEngineTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var db: PennyWiseDatabase
    private val server = FakeSyncServer()
    private val api = SyncApi(server.engine)
    private val tokens = FakeTokens()
    private val prefs = FakePreferences()
    private val clock = FakeClock()
    private lateinit var engine: SyncEngine
    private lateinit var repository: WebSyncRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(context, PennyWiseDatabase::class.java)
            .setDriver(AndroidSQLiteDriver())
            .addCallback(DatabaseCallback())
            .build()
        engine = SyncEngine(db, api, tokens, prefs, clock, "test", balancesOf(db))
        repository = WebSyncRepository(db, api, tokens, mockk(relaxed = true), mockk(relaxed = true))
    }

    @After
    fun tearDown() = db.close()

    // ── helpers ──

    private suspend fun pair() {
        assertEquals(PairResult.Paired, repository.pair("https://pennywise.example.test/", "k7qm-4xrt", "Test phone"))
    }

    private suspend fun addTransaction(id: Long, merchant: String = "Example Cafe", category: String = "Food") =
        db.transactionDao().insertTransaction(
            TransactionEntity(
                id = id,
                amount = BigDecimal("12.50"),
                merchantName = merchant,
                category = category,
                transactionType = TransactionType.EXPENSE,
                dateTime = LocalDateTime.of(2026, 12, 8, 13, 10),
                transactionHash = "h$id",
                currency = "EUR",
            ),
        )

    private suspend fun run(reason: SyncEngine.Reason = SyncEngine.Reason.MANUAL): SyncEngine.Outcome {
        clock.tick()
        return engine.run(reason)
    }

    private suspend fun count(sql: String): Long =
        db.useWriterConnection { c -> c.usePrepared(sql) { it.step(); it.getLong(0) } }

    private suspend fun outboxSize() = count("SELECT COUNT(*) FROM sync_outbox")

    private fun serverTx(id: Long) = server.row(SyncIds.seed("transactions", id.toString()))

    // ── tests ──

    @Test
    fun `nothing is sent before pairing`() = runBlocking {
        addTransaction(1)
        assertEquals(SyncEngine.Outcome.NotPaired, run())
        assertEquals(0, server.requests)
        assertEquals(0L, outboxSize())
    }

    @Test
    fun `first sync pushes every row under its seed id, then settles`() = runBlocking {
        addTransaction(1)
        addTransaction(2, "Example Bakery")
        pair()
        val outcome = run()
        assertTrue(outcome.toString(), outcome is SyncEngine.Outcome.Synced)

        assertEquals(2, server.live("transactions").size)
        val t1 = serverTx(1)!!
        assertEquals("b7306c57-988c-56d8-b137-12d44a793f4d", t1.syncId)
        assertEquals("Example Cafe", t1.data!!["merchantName"]!!.jsonPrimitive.content)
        assertEquals("12.50", t1.data!!["amount"]!!.jsonPrimitive.content)
        assertEquals(1L, t1.data!!["id"]!!.jsonPrimitive.content.toLong())
        // The create callback's default categories and profiles go too, and the settings row.
        val categories = db.categoryDao().getAllCategories().first().size
        assertEquals(categories, server.live("categories").size)
        assertEquals(2, server.live("profiles").size)
        assertNotNull(server.row(SyncIds.PREFERENCES_ID))
        assertEquals(0L, outboxSize())
        assertEquals(null, db.syncDao().state(SyncState.FULL_RESYNC))

        // Nothing changed and no pull due: no network at all.
        val before = server.requests
        assertEquals(SyncEngine.Outcome.Idle, run(SyncEngine.Reason.CHANGES))
        assertEquals(before, server.requests)
        // A second full pass would cost no new revs either.
        val rev = server.rev
        assertTrue(run() is SyncEngine.Outcome.Synced)
        assertEquals(rev, server.rev)
    }

    @Test
    fun `an edit goes up once however often the row changed`() = runBlocking {
        addTransaction(1)
        pair()
        run()
        server.pushedBodies.clear()
        repeat(3) { i -> db.transactionDao().updateCategoryById(1, "Category $i", LocalDateTime.of(2026, 12, 9, 10, i)) }
        assertEquals(3L, outboxSize())

        assertTrue(run(SyncEngine.Reason.CHANGES) is SyncEngine.Outcome.Synced)
        val changes = server.pushedBodies.single().getValue("changes").jsonArray
        assertEquals(1, changes.size)
        assertEquals("Category 2", serverTx(1)!!.data!!["category"]!!.jsonPrimitive.content)
        assertEquals(0L, outboxSize())
    }

    @Test
    fun `deletes go up as tombstones`() = runBlocking {
        addTransaction(1)
        val category = db.categoryDao().insertCategory(CategoryEntity(name = "Made-up category", color = "#4caf50"))
        pair()
        run()
        val categoryId = SyncIds.seed("categories", category.toString())
        assertNotNull(server.row(categoryId)?.data)

        db.transactionDao().softDeleteTransaction(1)
        db.categoryDao().deleteCustomCategoryForReassignment(category)
        run(SyncEngine.Reason.CHANGES)

        assertTrue(serverTx(1)!!.deleted)
        assertTrue(server.row(categoryId)!!.deleted)
        // A row that's gone loses its binding; a trashed one keeps it for a restore.
        assertNull(db.syncDao().syncIdOf("categories", category.toString()))
        assertNotNull(db.syncDao().syncIdOf("transactions", "1"))
    }

    @Test
    fun `pulled insert, update and delete land here without bouncing back`() = runBlocking {
        addTransaction(1)
        pair()
        run()
        val t1 = serverTx(1)!!
        val later = clock.now + 60_000

        // A row made on the web: no local id.
        val webId = "11111111-2222-4333-8444-555555555555"
        server.webWrite("transactions", webId, t1.data!!.minus("id").let { JsonObject(it) }
            .with("merchantName" to JsonPrimitive("Web Shop"), "transactionHash" to JsonPrimitive("web-1")), later)
        // An edit made on the web.
        server.webWrite("transactions", t1.syncId, t1.data!!.with("category" to JsonPrimitive("Travel")), later)
        run()

        val local = db.transactionDao().getAllTransactions().first().associateBy { it.merchantName }
        assertEquals("Travel", local.getValue("Example Cafe").category)
        val web = local.getValue("Web Shop")
        assertTrue(web.id > 1)
        // The web row went back up with this phone's id; the edit didn't bounce.
        assertEquals(web.id, server.row(webId)!!.data!!["id"]!!.jsonPrimitive.content.toLong())
        assertEquals(FakeSyncServer.DEVICE, server.row(webId)!!.deviceId)
        assertNull(serverTx(1)!!.deviceId)
        assertEquals(0L, outboxSize())

        // A delete from the web moves it to the trash here, as the app's own delete does.
        server.webWrite("transactions", t1.syncId, null, later + 1)
        run()
        assertTrue(db.transactionDao().getTransactionById(1)!!.isDeleted)
        assertEquals(0L, outboxSize())
    }

    @Test
    fun `last write wins per row, both ways`() = runBlocking {
        addTransaction(1)
        pair()
        run()
        val t1 = serverTx(1)!!

        // The web changed it half an hour ago; this phone just now, offline: the phone wins.
        server.webWrite("transactions", t1.syncId, t1.data!!.with("category" to JsonPrimitive("Web")), System.currentTimeMillis() - 1_800_000)
        db.transactionDao().updateCategoryById(1, "Phone", LocalDateTime.of(2026, 12, 9, 10, 30))
        run()
        assertEquals("Phone", serverTx(1)!!.data!!["category"]!!.jsonPrimitive.content)
        assertEquals("Phone", db.transactionDao().getTransactionById(1)!!.category)

        // The phone changed it first, the web later: the push is stale and the pull brings the web's.
        db.transactionDao().updateCategoryById(1, "Phone again", LocalDateTime.of(2026, 12, 9, 11, 0))
        val phoneChange = System.currentTimeMillis()
        server.webWrite("transactions", t1.syncId, serverTx(1)!!.data!!.with("category" to JsonPrimitive("Web later")), phoneChange + 10_000)
        // The outbox entry carries the (earlier) time of the phone's edit.
        db.useWriterConnection { c -> c.usePrepared("UPDATE sync_outbox SET changed_at = $phoneChange") { it.step() } }
        run()
        assertEquals("Web later", serverTx(1)!!.data!!["category"]!!.jsonPrimitive.content)
        assertEquals("Web later", db.transactionDao().getTransactionById(1)!!.category)
        assertEquals(0L, outboxSize())
    }

    // ── what counts as a conflict ──

    private val webId = "11111111-2222-4333-8444-555555555555"

    /** A transaction made on the site: no local id. */
    private fun webAdds(like: Long = 1) = server.webWrite(
        "transactions", webId,
        JsonObject(serverTx(like)!!.data!! - "id").with("merchantName" to JsonPrimitive("Web Shop"), "transactionHash" to JsonPrimitive("web-1")),
        clock.now,
    )

    private suspend fun webShop() = db.transactionDao().getAllTransactions().first().single { it.merchantName == "Web Shop" }

    private fun seenRevs() = server.pushedBodies.map { it["seenRev"]?.jsonPrimitive?.content?.toLong() }

    @Test
    fun `a row made on the site gets its id here without a conflict, and can be edited`() = runBlocking {
        addTransaction(1)
        pair()
        run()
        webAdds()
        val made = server.rev
        server.pushedBodies.clear()
        run()
        assertEquals("the cursor stored with the page it came in", listOf(made), seenRevs())
        run()
        db.transactionDao().updateCategoryById(webShop().id, "Phone", LocalDateTime.of(2026, 12, 9, 10, 30))
        run(SyncEngine.Reason.CHANGES)
        assertEquals("Phone", server.row(webId)!!.data!!["category"]!!.jsonPrimitive.content)
        assertEquals(emptyList<FakeSyncServer.Row>(), server.conflicts)
    }

    @Test
    fun `editing a row right after its site edit came down is no conflict, crossing it is one`() = runBlocking {
        addTransaction(1)
        pair()
        run()
        val t1 = serverTx(1)!!
        server.webWrite("transactions", t1.syncId, t1.data!!.with("category" to JsonPrimitive("Web")), clock.now)
        run()
        db.transactionDao().updateCategoryById(1, "Phone", LocalDateTime.of(2026, 12, 9, 10, 30))
        run()
        assertEquals("Phone", serverTx(1)!!.data!!["category"]!!.jsonPrimitive.content)
        assertEquals(emptyList<FakeSyncServer.Row>(), server.conflicts)

        server.webWrite("transactions", t1.syncId, t1.data!!.with("category" to JsonPrimitive("Web again")), System.currentTimeMillis() - 1_800_000)
        db.transactionDao().updateCategoryById(1, "Phone again", LocalDateTime.of(2026, 12, 9, 10, 31))
        // A push that fails first is sent again with what was true all along.
        server.failNextPush = true
        assertTrue(run() is SyncEngine.Outcome.Retry)
        run()
        run()
        assertEquals("Phone again", serverTx(1)!!.data!!["category"]!!.jsonPrimitive.content)
        assertEquals(listOf("Web again"), server.conflicts.map { it.data!!["category"]!!.jsonPrimitive.content })
    }

    @Test
    fun `an edit made here while the site's is on its way down is a conflict, also when its push is a later run's`() = runBlocking {
        addTransaction(1)
        pair()
        run()
        val t1 = serverTx(1)!!
        webAdds()
        server.webWrite("transactions", t1.syncId, t1.data!!.with("category" to JsonPrimitive("Web")), System.currentTimeMillis() - 1_800_000)
        server.duringNextPull = {
            runBlocking { db.transactionDao().updateCategoryById(1, "Phone", LocalDateTime.of(2026, 12, 9, 10, 30)) }
            server.failNextPush = true
        }
        assertTrue(run() is SyncEngine.Outcome.Retry)
        assertEquals("Phone", db.transactionDao().getTransactionById(1)!!.category)

        // The app was closed in between: only what is stored is left to go by.
        engine = SyncEngine(db, api, tokens, prefs, clock, "test", balancesOf(db))
        run()
        run()
        assertEquals("Phone", serverTx(1)!!.data!!["category"]!!.jsonPrimitive.content)
        assertEquals("only the row that crossed", listOf("Web"), server.conflicts.map { it.data!!["category"]!!.jsonPrimitive.content })
        assertNull(db.syncDao().state(SyncState.KEPT))
    }

    @Test
    fun `a first sync logs the versions it replaces, not the rows it takes`() = runBlocking {
        val type = SyncRowTypes.of("transactions")!!
        addTransaction(1)
        addTransaction(2)
        // Another phone's version of row 1, and a row made on the site.
        val one = type.encodeAny(db.transactionDao().getTransactionById(1)!!)
        server.webWrite("transactions", SyncIds.seed("transactions", "1"), one.with("category" to JsonPrimitive("Theirs")), clock.now - 60_000)
        server.giveToOtherPhone()
        webAdds()
        pair()
        // Cut short after the pull: the next run starts over, with the site's row already here.
        server.failNextPush = true
        assertTrue(run() is SyncEngine.Outcome.Retry)
        assertTrue(webShop().id > 0)
        run()
        run()
        assertEquals(webShop().id, server.row(webId)!!.data!!["id"]!!.jsonPrimitive.content.toLong())
        assertEquals(listOf("Example Cafe" to "Theirs"), server.conflicts.map { c ->
            c.data!!["merchantName"]!!.jsonPrimitive.content to c.data["category"]!!.jsonPrimitive.content
        })
    }

    @Test
    fun `after a resync the cursor sent is the new server's`() = runBlocking {
        addTransaction(1)
        pair()
        run()
        repeat(5) { webAdds() }
        run()
        server.reset()
        server.pushedBodies.clear()
        run()
        assertTrue("${seenRevs()}", seenRevs().all { it == 0L })
        webAdds()
        run()
        run()
        assertEquals(emptyList<FakeSyncServer.Row>(), server.conflicts)
    }

    @Test
    fun `unpaired on the site - stop and ask to pair again`() = runBlocking {
        addTransaction(1)
        pair()
        run()
        server.revokeAll()
        db.transactionDao().updateCategoryById(1, "Other", LocalDateTime.of(2026, 12, 9, 10, 0))

        assertEquals(SyncEngine.Outcome.Revoked, run())
        val status = repository.status.first()
        assertTrue(status.revoked)
        assertFalse(status.paired)
        assertNull(tokens.token)
        // Stopped: no more runs reach the network, and the triggers are off.
        val before = server.requests
        assertEquals(SyncEngine.Outcome.Revoked, run())
        assertEquals(before, server.requests)
        val outbox = outboxSize()
        db.transactionDao().updateCategoryById(1, "Again", LocalDateTime.of(2026, 12, 9, 11, 0))
        assertEquals(outbox, outboxSize())

        // Pairing again (a new code from the site) starts over with a full sync.
        server.newCode()
        pair()
        assertTrue(run() is SyncEngine.Outcome.Synced)
        assertEquals("Again", serverTx(1)!!.data!!["category"]!!.jsonPrimitive.content)
    }

    @Test
    fun `cursor_ahead - the server lost data, so everything goes up again`() = runBlocking {
        addTransaction(1)
        addTransaction(2)
        pair()
        run()
        server.reset()

        val outcome = run()
        assertTrue(outcome.toString(), outcome is SyncEngine.Outcome.Synced)
        assertEquals(2, server.live("transactions").size)
        assertEquals(SyncIds.seed("transactions", "2"), serverTx(2)!!.syncId)
    }

    @Test
    fun `a lost answer is retried with the same batch id and nothing is applied twice`() = runBlocking {
        addTransaction(1)
        pair()
        run()
        db.transactionDao().updateCategoryById(1, "Retry", LocalDateTime.of(2026, 12, 9, 10, 0))
        server.loseNextAnswer = true
        server.pushedBodies.clear()

        assertTrue(run(SyncEngine.Reason.CHANGES) is SyncEngine.Outcome.Retry)
        assertEquals(1L, outboxSize())
        val rev = server.rev

        assertTrue(run(SyncEngine.Reason.CHANGES) is SyncEngine.Outcome.Synced)
        assertEquals(2, server.pushedBodies.size)
        assertEquals(
            server.pushedBodies[0].getValue("batchId").jsonPrimitive.content,
            server.pushedBodies[1].getValue("batchId").jsonPrimitive.content,
        )
        assertEquals(rev, server.rev)
        assertEquals(0L, outboxSize())
        assertEquals(null, repository.status.first().lastError)

        // A failure before anything is stored: kept, and sent next time.
        db.transactionDao().updateCategoryById(1, "Second", LocalDateTime.of(2026, 12, 9, 11, 0))
        server.failNextPush = true
        assertTrue(run(SyncEngine.Reason.CHANGES) is SyncEngine.Outcome.Retry)
        assertEquals("server_error", repository.status.first().lastError)
        assertTrue(run(SyncEngine.Reason.CHANGES) is SyncEngine.Outcome.Synced)
        assertEquals("Second", serverTx(1)!!.data!!["category"]!!.jsonPrimitive.content)
    }

    @Test
    fun `a backup restore is matched with the server again, without copies`() = runBlocking {
        addTransaction(1)
        addTransaction(2)
        pair()
        run()
        val live = server.rows.values.count { !it.deleted }

        // As BackupImporter does: muted while it writes, then a full resync.
        repository.beforeRestore()
        db.transactionDao().updateCategoryById(2, "Restored", LocalDateTime.of(2026, 12, 9, 10, 0))
        addTransaction(3, "Restored row")
        repository.afterRestore(restored = true)
        assertEquals("1", db.syncDao().state(SyncState.FULL_RESYNC))
        assertEquals(0L, outboxSize())

        assertTrue(run() is SyncEngine.Outcome.Synced)
        assertEquals(live + 1, server.rows.values.count { !it.deleted })
        assertEquals("Restored", serverTx(2)!!.data!!["category"]!!.jsonPrimitive.content)
        assertEquals("Restored row", serverTx(3)!!.data!!["merchantName"]!!.jsonPrimitive.content)
    }

    @Test
    fun `a server seeded from an imported backup gets no copies, and loses what the phone deleted`() = runBlocking {
        addTransaction(1)
        val row = db.transactionDao().getTransactionById(1)!!
        val type = SyncRowTypes.of("transactions")!!
        // The import: this phone's row 1 as it was, and a row 9 deleted here since.
        server.webWrite("transactions", SyncIds.seed("transactions", "1"), type.encodeAny(row), 0)
        server.webWrite("transactions", SyncIds.seed("transactions", "9"), type.encodeAny(row.copy(id = 9, transactionHash = "h9")), 0)
        pair()
        run()

        assertEquals(1, server.live("transactions").size)
        assertTrue(serverTx(9)!!.deleted)
        assertEquals(listOf(1L), db.transactionDao().getAllTransactions().first().map { it.id })
    }

    @Test
    fun `a new install pairing to a server gets its data`() = runBlocking {
        val type = SyncRowTypes.of("transactions")!!
        val row = TransactionEntity(
            id = 5, amount = BigDecimal("3.20"), merchantName = "Example Kiosk", category = "Food",
            transactionType = TransactionType.EXPENSE, dateTime = LocalDateTime.of(2026, 12, 1, 9, 0),
            transactionHash = "h5", currency = "EUR",
        )
        server.webWrite("transactions", SyncIds.seed("transactions", "5"), type.encodeAny(row), 0)
        pair()
        run()
        assertEquals("Example Kiosk", db.transactionDao().getTransactionById(5)!!.merchantName)
        assertFalse(serverTx(5)!!.deleted)
    }

    @Test
    fun `a new install takes the account's categories, profiles and settings, not its own defaults`() = runBlocking {
        // What another phone holds: a default category and profile renamed, and its currency.
        val category = db.categoryDao().getAllCategories().first().first()
        val theirs = SyncRowTypes.of("categories")!!.encodeAny(category.copy(name = "Renamed elsewhere", color = "#123456"))
        server.webWrite("categories", SyncIds.seed("categories", "${category.id}"), theirs, clock.now - 60_000)
        val profile = db.profileDao().getAllProfiles().first { it.id == 1L }
        server.webWrite(
            "profiles", SyncIds.seed("profiles", "1"),
            SyncRowTypes.of("profiles")!!.encodeAny(profile.copy(name = "Renamed profile")), clock.now - 60_000,
        )
        // As another phone's rows, not the site's.
        server.giveToOtherPhone()
        server.webWrite("preferences", SyncIds.PREFERENCES_ID, FakePreferences().apply { baseCurrency = "JOD" }.current(), clock.now - 60_000)
        pair()
        run()

        assertEquals("Renamed elsewhere", db.categoryDao().getAllCategories().first().single { it.id == category.id }.name)
        assertEquals("Renamed profile", db.profileDao().getAllProfiles().single { it.id == 1L }.name)
        assertEquals("JOD", prefs.baseCurrency)
        assertEquals("Renamed elsewhere", server.row(SyncIds.seed("categories", "${category.id}"))!!.data!!["name"]!!.jsonPrimitive.content)
        assertEquals("Renamed profile", server.row(SyncIds.seed("profiles", "1"))!!.data!!["name"]!!.jsonPrimitive.content)
    }

    @Test
    fun `a phone joining an account another phone syncs with numbers its rows from a range of its own`() = runBlocking {
        val type = SyncRowTypes.of("transactions")!!
        addTransaction(1)
        val row = db.transactionDao().getTransactionById(1)!!
        server.webWrite("transactions", SyncIds.seed("transactions", "1"), type.encodeAny(row), clock.now - 60_000)
        db.transactionDao().deleteAllTransactions()
        server.giveToOtherPhone()
        pair()
        run()
        assertEquals("pulled rows keep their ids", "Example Cafe", db.transactionDao().getTransactionById(1)!!.merchantName)
        val id = db.transactionDao().insertTransaction(row.copy(id = 0, transactionHash = "new"))
        assertTrue("$id", id > SyncEngine.ID_RANGE && id < Int.MAX_VALUE)
        val category = db.categoryDao().insertCategory(CategoryEntity(name = "Made-up category", color = "#4caf50"))
        assertTrue("$category", category > SyncEngine.ID_RANGE)

        // Signing in again doesn't move it.
        repository.unpair()
        server.newCode()
        pair()
        run()
        assertEquals(id + 1, db.transactionDao().insertTransaction(row.copy(id = 0, transactionHash = "newer")))
    }

    @Test
    fun `the only phone of an account keeps counting as before`() = runBlocking {
        addTransaction(1)
        pair()
        run()
        val row = db.transactionDao().getTransactionById(1)!!
        assertEquals(2, db.transactionDao().insertTransaction(row.copy(id = 0, transactionHash = "new")))
    }

    @Test
    fun `settings go up as the one preferences row and come down from another phone`() = runBlocking {
        pair()
        run()
        val row = server.row(SyncIds.PREFERENCES_ID)!!
        assertEquals("preferences", row.tbl)
        assertEquals("EUR", row.data!!["settings"]!!.jsonObject["strings"]!!.jsonObject["base_currency"]!!.jsonPrimitive.content)

        // Unchanged settings don't go up again; a change does.
        server.pushedBodies.clear()
        prefs.baseCurrency = "INR"
        run(SyncEngine.Reason.CHANGES)
        assertEquals(1, server.pushedBodies.size)

        server.webWrite("preferences", SyncIds.PREFERENCES_ID, prefs.current().let { p ->
            JsonObject(p + ("from" to JsonPrimitive("other phone")))
        }, clock.now + 60_000)
        run()
        assertEquals(1, prefs.applied)
    }

    @Test
    fun `pairing refuses a bad address or code before any network call`() = runBlocking {
        assertEquals(PairResult.BadUrl, repository.pair("http://pennywise.example.test", FakeSyncServer.CODE, "x"))
        assertEquals(PairResult.BadUrl, repository.pair("ftp://pennywise.example.test", FakeSyncServer.CODE, "x"))
        assertEquals(PairResult.BadCode, repository.pair("https://pennywise.example.test", "ABCD-EFG0", "x"))
        assertEquals(0, server.requests)
        assertEquals(PairResult.CodeRefused, repository.pair("https://pennywise.example.test", "ABCD-EFGH", "x"))
        assertFalse(repository.status.first().paired)
    }

    @Test
    fun `unpair forgets the server and stops the triggers`() = runBlocking {
        addTransaction(1)
        pair()
        run()
        repository.unpair()
        assertNull(tokens.token)
        assertFalse(repository.status.first().paired)
        assertEquals(0L, count("SELECT COUNT(*) FROM sync_ids"))
        addTransaction(2)
        assertEquals(0L, outboxSize())
        assertEquals(SyncEngine.Outcome.NotPaired, run())
    }
}

internal fun balancesOf(db: PennyWiseDatabase) = AccountBalanceRepository(
    db.accountBalanceDao(), db.transactionDao(), db, mockk(relaxed = true), CoroutineScope(Dispatchers.Unconfined),
)

internal class FakeTokens : SyncTokenStore {
    var token: String? = null
    override suspend fun get() = token
    override suspend fun set(token: String) { this.token = token }
    override suspend fun clear() { token = null }
}

internal class FakePreferences : SyncPreferences {
    var baseCurrency = "EUR"
    var applied = 0

    /** The next apply fails, as if the app stopped there. */
    var failNextApply = false
    override suspend fun current() = JsonObject(
        mapOf(
            "settings" to JsonObject(mapOf("strings" to JsonObject(mapOf("base_currency" to JsonPrimitive(baseCurrency))))),
            "app" to JsonObject(mapOf("ignored_accounts" to FakeSyncServer.strings())),
        ),
    )
    override suspend fun apply(data: JsonObject) {
        if (failNextApply) {
            failNextApply = false
            error("stopped while applying settings")
        }
        applied++
        data["settings"]?.jsonObject?.get("strings")?.jsonObject?.get("base_currency")?.let { baseCurrency = it.jsonPrimitive.content }
    }
}

internal class FakeClock : SyncClock {
    // The triggers stamp changes with the real time, so this follows it (plus what a test adds).
    var offset = 0L
    val now: Long get() = nowMillis()

    /**
     * The next run's time is later than this one's: waits for the real clock to move on. (Adding to
     * [offset] instead put this clock ahead of the triggers' by a millisecond a run, so a site write
     * stamped [now] could beat a phone edit made a moment later, which the real site never sees:
     * there a tie goes to the phone.)
     */
    fun tick() {
        val from = nowMillis()
        while (nowMillis() <= from) Thread.onSpinWait()
    }
    override fun nowMillis() = System.currentTimeMillis() + offset
    override fun localNow(): LocalDateTime = LocalDateTime.of(2026, 12, 9, 14, 5)
}
