package com.pennywiseai.tracker.data.sync

import android.content.Context
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pennywiseai.tracker.data.database.PennyWiseDatabase
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionType
import com.pennywiseai.tracker.data.sync.FakeSyncServer.Companion.with
import com.pennywiseai.tracker.di.DatabaseCallback
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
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
import java.io.IOException
import java.math.BigDecimal
import java.time.LocalDateTime

/**
 * The change history on the phone, against the fake site: reading a page, each state the screen
 * shows, and Undo's order (sync up, check nothing waits, undo, sync down). Made-up data only.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class ChangeHistoryRepositoryTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var db: PennyWiseDatabase
    private val server = FakeSyncServer()
    private val api = SyncApi(server.engine)
    private val tokens = FakeTokens()
    private val clock = FakeClock()
    private lateinit var engine: SyncEngine
    private lateinit var webSync: WebSyncRepository
    private lateinit var history: ChangeHistoryRepository
    private val now = LocalDateTime.of(2026, 12, 15, 14, 5, 30, 123_000_000)

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(context, PennyWiseDatabase::class.java)
            .setDriver(AndroidSQLiteDriver())
            .addCallback(DatabaseCallback())
            .build()
        engine = SyncEngine(db, api, tokens, FakePreferences(), clock, "test", balancesOf(db))
        webSync = WebSyncRepository(db, api, tokens, mockk(relaxed = true), mockk(relaxed = true))
        history = ChangeHistoryRepository(db, api, tokens, engine) { now }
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

    private suspend fun pairAndSync() {
        assertEquals(PairResult.Paired, webSync.pair("https://pennywise.example.test/", "k7qm-4xrt", "Test phone"))
        clock.tick()
        assertTrue(engine.run(SyncEngine.Reason.MANUAL) is SyncEngine.Outcome.Synced)
    }

    @Test
    fun `not signed in, nothing is asked of any site`() = runBlocking {
        assertEquals(HistoryLoad.Unavailable(HistoryAccess.NotPaired), history.load(ActivityQuery()))
        assertEquals(UndoOutcome.Unavailable(HistoryAccess.NotPaired), history.undo(1, redo = false))
        assertEquals(0, server.requests)
    }

    @Test
    fun `signed in but never synced says so and reads nothing`() = runBlocking {
        assertEquals(PairResult.Paired, webSync.pair("https://pennywise.example.test/", "k7qm-4xrt", "Test phone"))
        val before = server.requests
        assertEquals(HistoryLoad.Unavailable(HistoryAccess.NeverSynced), history.load(ActivityQuery()))
        assertEquals(before, server.requests)
    }

    @Test
    fun `a page is read with its filters, and what it doesn't know is kept as plain JSON`() = runBlocking {
        pairAndSync()
        server.activityPage = """{"entries":[
            {"id":812,"at":"2026-12-15T08:35:00.000Z","deviceId":"${FakeSyncServer.DEVICE}","deviceName":"Test phone",
             "kind":"change","action":"changed","tbl":"transactions","syncId":"s1","label":"Example Cafe","fromSms":false,
             "info":{"amount":"12.50","currency":"EUR","fields":{"category":["Food","Travel"]},"also":["balance"],"somethingNew":{"x":1}},
             "undoOf":null,"undoneBy":null,"undone":false,"undo":"available","row":{"pageId":42,"trashed":false},"addedLater":true},
            {"id":811,"at":"2026-12-15T08:30:00.000Z","deviceId":null,"deviceName":null,"kind":"merge","action":"merged",
             "tbl":"wallets","syncId":null,"label":"","fromSms":false,"info":{},"undo":"none","reason":"Not yet."}],
            "nextBefore":811,"hasMore":true}"""

        val loaded = history.load(ActivityQuery(before = 900, device = ActivityQuery.WEB, kind = "change", hideSms = true, tbl = "transactions", syncId = "s1"))

        val page = (loaded as HistoryLoad.Loaded).page
        assertEquals(listOf(812L, 811L), page.entries.map { it.id })
        assertEquals(811L, page.nextBefore)
        assertTrue(page.hasMore)
        val first = page.entries[0]
        assertEquals("available", first.undo)
        assertEquals("Travel", first.info!!["fields"]!!.jsonObject["category"]!!.jsonArray[1].jsonPrimitive.content)
        assertEquals("merge", page.entries[1].kind)
        assertEquals("Not yet.", page.entries[1].reason)
        assertEquals(
            "before=900&device=web&hideSms=1&kind=change&limit=50&syncId=s1&tbl=transactions",
            server.activityQueries.single(),
        )
    }

    @Test
    fun `a website from before the change history is told apart from an error`() = runBlocking {
        pairAndSync()
        server.activityMissing = true
        assertEquals(HistoryLoad.OldSite, history.load(ActivityQuery()))
        server.activityMissing = false
        server.activityPage = "not json"
        assertEquals(HistoryLoad.Failed("bad_answer"), history.load(ActivityQuery()))
    }

    @Test
    fun `signed out by the website stops sync, as a run's 401 does, and forgets the token`() = runBlocking {
        pairAndSync()
        server.revokeAll()

        assertEquals(HistoryLoad.Unavailable(HistoryAccess.SignedOut), history.load(ActivityQuery()))

        assertTrue(webSync.status.first().revoked)
        assertNull(tokens.get())
        assertEquals(HistoryAccess.SignedOut, history.access())
    }

    @Test
    fun `no network, offline, and Undo doesn't reach the site`() = runBlocking {
        pairAndSync()
        val down = SyncApi(MockEngine { throw IOException("down") })
        val offline = ChangeHistoryRepository(db, down, tokens, SyncEngine(db, down, tokens, FakePreferences(), clock, "test", balancesOf(db))) { now }
        val calls = server.calls.size

        assertEquals(HistoryLoad.Offline, offline.load(ActivityQuery()))
        assertEquals(UndoOutcome.Offline, offline.undo(812, redo = false))
        assertEquals(calls, server.calls.size)
    }

    @Test
    fun `undo syncs up first, then undoes, then syncs down, and the phone has the undone row`() = runBlocking {
        db.transactionDao().insertTransaction(tx(1))
        pairAndSync()
        // A change made here since: it must reach the site before the undo.
        db.transactionDao().updateTransaction(db.transactionDao().getTransactionById(1)!!.copy(description = "Lunch"))
        val syncId = server.syncIdOf("transactions", 1)!!
        // The site's undo puts the category back, as a site edit.
        server.onUndo = {
            server.webWrite(
                "transactions", syncId,
                server.row(syncId)!!.data!!.with("category" to JsonPrimitive("Travel"), "updatedAt" to JsonPrimitive("2026-12-15T14:05:30")),
                clock.now + 1,
            )
        }
        server.calls.clear()

        val outcome = history.undo(812, redo = false)

        assertTrue(outcome.toString(), outcome is UndoOutcome.Done && outcome.pulled)
        assertEquals(812L, (outcome as UndoOutcome.Done).entry!!.undoOf)
        val push = server.calls.indexOf("push")
        val undo = server.calls.indexOf("undo")
        assertTrue(server.calls.toString(), push in 0 until undo)
        assertTrue(server.calls.toString(), server.calls.subList(undo + 1, server.calls.size).contains("pull"))
        assertEquals("Lunch", server.row(syncId)!!.data!!["description"]!!.jsonPrimitive.content)
        assertEquals("Travel", db.transactionDao().getTransactionById(1)!!.category)
        assertEquals("""{"clientTime":"2026-12-15T14:05:30"}""", server.undoBodies.single())
    }

    @Test
    fun `redo goes to the redo address`() = runBlocking {
        pairAndSync()
        server.calls.clear()
        assertTrue(history.undo(812, redo = true) is UndoOutcome.Done)
        assertTrue(server.calls.toString(), "redo" in server.calls && "undo" !in server.calls)
    }

    @Test
    fun `a refusal carries the site's reason, and nothing changes here`() = runBlocking {
        db.transactionDao().insertTransaction(tx(1))
        pairAndSync()
        server.undoAnswer = HttpStatusCode.Conflict to """{"error":"undo_refused","message":"The category was changed again since: it is “Travel” now. Undo that change first, or change it by hand."}"""

        assertEquals(UndoOutcome.Refused("The category was changed again since: it is “Travel” now. Undo that change first, or change it by hand."), history.undo(812, redo = false))
        assertEquals("Food", db.transactionDao().getTransactionById(1)!!.category)
        assertEquals("pull", server.calls.last { it != "undo" })
    }

    @Test
    fun `an entry the site no longer has is gone`() = runBlocking {
        pairAndSync()
        server.undoAnswer = HttpStatusCode.NotFound to """{"error":"not_found","message":"That entry isn't in your activity."}"""
        assertEquals(UndoOutcome.Gone, history.undo(812, redo = false))
    }

    @Test
    fun `when the sync before it fails, nothing is undone`() = runBlocking {
        pairAndSync()
        val broken = SyncApi(MockEngine { respond("{}", HttpStatusCode.InternalServerError) })
        val failing = ChangeHistoryRepository(db, api, tokens, SyncEngine(db, broken, tokens, FakePreferences(), clock, "test", balancesOf(db))) { now }
        server.calls.clear()

        assertEquals(UndoOutcome.Waiting, failing.undo(812, redo = false))
        assertFalse("undo" in server.calls)
    }

    @Test
    fun `an undo the site did but whose answer was lost is not called nothing done, and the phone pulls it`() = runBlocking {
        db.transactionDao().insertTransaction(tx(1))
        pairAndSync()
        val syncId = server.syncIdOf("transactions", 1)!!
        // The site makes the change, then the connection drops before its answer arrives.
        server.onUndo = {
            server.webWrite(
                "transactions", syncId,
                server.row(syncId)!!.data!!.with("category" to JsonPrimitive("Travel"), "updatedAt" to JsonPrimitive("2026-12-15T14:05:30")),
                clock.now + 1,
            )
            throw IOException("connection reset")
        }
        server.calls.clear()

        assertEquals(UndoOutcome.Unknown, history.undo(812, redo = false))
        // It syncs after, so the list and this phone show what really happened.
        assertEquals("pull", server.calls.last())
        assertEquals("Travel", db.transactionDao().getTransactionById(1)!!.category)
    }

    @Test
    fun `a server error or timeout on the undo itself is unknown, a rate limit is not`() = runBlocking {
        pairAndSync()
        for (status in listOf(HttpStatusCode.BadGateway, HttpStatusCode.InternalServerError, HttpStatusCode.GatewayTimeout)) {
            server.undoAnswer = status to "{}"
            assertEquals(status.toString(), UndoOutcome.Unknown, history.undo(812, redo = false))
        }
        // Turned away before the site looked at it: nothing was done, and it says so.
        server.undoAnswer = HttpStatusCode.TooManyRequests to """{"error":"rate_limited","message":"Too many tries. Wait a few minutes and try again."}"""
        assertEquals(UndoOutcome.Failed("rate_limited"), history.undo(812, redo = false))
    }

    @Test
    fun `offline before the undo is sent still says nothing was undone`() = runBlocking {
        pairAndSync()
        val down = SyncApi(MockEngine { throw IOException("down") })
        val offline = ChangeHistoryRepository(db, api, tokens, SyncEngine(db, down, tokens, FakePreferences(), clock, "test", balancesOf(db))) { now }
        server.calls.clear()

        assertEquals(UndoOutcome.Offline, offline.undo(812, redo = false))
        assertFalse("undo" in server.calls)
    }

    @Test
    fun `signed out between the list and the undo, the site isn't asked`() = runBlocking {
        pairAndSync()
        server.revokeAll()
        server.calls.clear()
        assertEquals(UndoOutcome.Unavailable(HistoryAccess.SignedOut), history.undo(812, redo = false))
        assertFalse("undo" in server.calls)
        assertTrue(webSync.status.first().revoked)
    }

    @Test
    fun `a transaction's sync id is found for its History`() = runBlocking {
        db.transactionDao().insertTransaction(tx(1))
        assertNull(history.transactionSyncId(1))
        pairAndSync()
        assertEquals(server.syncIdOf("transactions", 1), history.transactionSyncId(1))
    }
}
