package com.pennywiseai.tracker.data.sync

import android.content.Context
import androidx.room3.Room
import androidx.room3.useWriterConnection
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pennywiseai.tracker.data.database.PennyWiseDatabase
import com.pennywiseai.tracker.data.database.entity.AccountBalanceEntity
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionType
import com.pennywiseai.tracker.data.repository.AccountBalanceRepository
import com.pennywiseai.tracker.data.sync.FakeSyncServer.Companion.with
import com.pennywiseai.tracker.di.DatabaseCallback
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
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
 * Phase 4b: a transaction added or trashed on the site comes with the balance rows the site
 * wrote for it (pennywise-web-app/src/server/sync/balances.ts). The phone applies those rows
 * as they are and shifts nothing itself, so its balance lands where its own action would have
 * put it. A twin database that did the action on the phone ([twin]) is the reference.
 * Made-up rows only.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class SyncWebBalancesTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var db: PennyWiseDatabase
    private lateinit var twin: PennyWiseDatabase
    private val server = FakeSyncServer()
    private val api = SyncApi(server.engine)
    private val tokens = FakeTokens()
    private val clock = FakeClock()
    private lateinit var engine: SyncEngine
    private lateinit var repository: WebSyncRepository
    private val balanceType = SyncRowTypes.of("account_balances")!!
    private val txType = SyncRowTypes.of("transactions")!!

    private val bank = "Example Bank"
    private val opened = LocalDateTime.of(2026, 12, 1, 9, 0)
    private val webNow = "2026-12-09T15:00:00"

    private fun database() = Room.inMemoryDatabaseBuilder(context, PennyWiseDatabase::class.java)
        .setDriver(AndroidSQLiteDriver())
        .addCallback(DatabaseCallback())
        .build()

    private fun balances(of: PennyWiseDatabase) = AccountBalanceRepository(
        of.accountBalanceDao(), of.transactionDao(), of, mockk(relaxed = true), CoroutineScope(Dispatchers.Unconfined),
    )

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

    private suspend fun pairAndSync() {
        assertEquals(PairResult.Paired, repository.pair("https://pennywise.example.test/", "k7qm-4xrt", "Test phone"))
        run()
    }

    private suspend fun run() {
        clock.tick()
        val outcome = engine.run(SyncEngine.Reason.MANUAL)
        assertTrue(outcome.toString(), outcome is SyncEngine.Outcome.Synced)
    }

    private suspend fun outboxSize(): Long =
        db.useWriterConnection { c -> c.usePrepared("SELECT COUNT(*) FROM sync_outbox") { it.step(); it.getLong(0) } }

    private suspend fun bothHave(vararg rows: AccountBalanceEntity) {
        for (row in rows) {
            db.accountBalanceDao().insertBalance(row)
            twin.accountBalanceDao().insertBalance(row)
        }
    }

    private suspend fun bothHave(vararg rows: TransactionEntity) {
        for (row in rows) {
            db.transactionDao().insertTransaction(row)
            twin.transactionDao().insertTransaction(row)
        }
    }

    /** A balance row as balances.ts writes it: the held row's data with fields changed (no `id` for a new row). */
    private fun balanceRow(from: JsonObject, newRow: Boolean, vararg fields: Pair<String, Any?>): JsonObject {
        val base = if (newRow) JsonObject(from - "id") else from
        return base.with(*fields.map { (k, v) -> k to (v?.let { JsonPrimitive(it.toString()) } ?: JsonNull) }.toTypedArray())
    }

    private suspend fun latest(of: PennyWiseDatabase, last4: String) = of.accountBalanceDao().getLatestBalance(bank, last4)!!

    /**
     * Nothing bounces: the outbox is empty, the rows the site wrote with an id are still the
     * site's, the new rows went back once (now with this phone's id), and a further run sends nothing.
     */
    private suspend fun assertSettled(siteRows: List<String>, newRows: List<String>) {
        assertEquals(0L, outboxSize())
        for (id in siteRows) assertNull("$id went back up", server.row(id)!!.deviceId)
        for (id in newRows) {
            val held = server.row(id)!!
            assertEquals(FakeSyncServer.DEVICE, held.deviceId)
            assertNotNull("$id has no id on the server", held.data!!["id"]?.jsonPrimitive?.content?.toLongOrNull())
        }
        val pushes = server.pushedBodies.size
        run()
        assertEquals(pushes, server.pushedBodies.size)
    }

    @Test
    fun `an add here and an add on the site that crossed both count in a hand-kept balance`() = runBlocking {
        balances(db).seedManualAccount(
            AccountBalanceEntity(bankName = bank, accountLast4 = "0009", balance = BigDecimal.ZERO, timestamp = opened, currency = "INR"),
            BigDecimal("500.00"),
        )
        pairAndSync()
        val held = server.row(server.syncIdOf("account_balances", latest(db, "0009").id)!!)!!
        fun expense(amount: String, hash: String) = TransactionEntity(
            amount = BigDecimal(amount), merchantName = "Corner Shop", category = "Groceries", transactionType = TransactionType.EXPENSE,
            dateTime = LocalDateTime.of(2026, 12, 9, 14, 30), transactionHash = hash, bankName = bank, accountNumber = "0009", currency = "INR",
        )
        // The site's add and its balance, then this phone's own before it has seen them: its balance row is the newer.
        val webTx = "3c0ffee0-1234-4abc-8def-0000000000b1"
        server.webWrite("transactions", webTx, JsonObject(txType.encodeAny(expense("7.50", "web")) - "id"), clock.now - 1)
        server.webWrite("account_balances", held.syncId, balanceRow(held.data!!, false, "balance" to "492.50"), clock.now - 1)
        assertTrue(balances(db).insertTransactionWithBalance(expense("10.00", "here"), bank, "0009") > 0)
        run()

        assertEquals(0, BigDecimal("482.50").compareTo(latest(db, "0009").balance))
        val onServer = server.row(held.syncId)!!.data!!.getValue("balance").jsonPrimitive.content
        assertEquals("the site has it too", 0, BigDecimal("482.50").compareTo(BigDecimal(onServer)))
        assertSettled(siteRows = emptyList(), newRows = listOf(webTx))
    }

    @Test
    fun `an add on an SMS-tracked account lands where the phone's own add would, shifted once`() = runBlocking {
        val account = AccountBalanceEntity(
            bankName = bank, accountLast4 = "0001", balance = BigDecimal("1000.00"), timestamp = opened,
            smsSource = "Made-up balance notice", sourceType = "SMS_BALANCE", currency = "INR",
        )
        bothHave(account)
        pairAndSync()
        val accountRow = server.row(server.syncIdOf("account_balances", latest(db, "0001").id)!!)!!

        // The phone's own add, on the twin.
        val added = TransactionEntity(
            amount = BigDecimal("250.00"), merchantName = "Corner Shop", category = "Groceries",
            transactionType = TransactionType.EXPENSE, dateTime = LocalDateTime.of(2026, 12, 9, 14, 30),
            transactionHash = "5b1e7f3c9a2d4e6f8a0b1c2d3e4f5a6b", bankName = bank, accountNumber = "0001", currency = "INR",
            createdAt = LocalDateTime.of(2026, 12, 9, 15, 0), updatedAt = LocalDateTime.of(2026, 12, 9, 15, 0),
        )
        assertTrue(balances(twin).insertTransactionWithBalance(added, bank, "0001") > 0)

        // The same add on the site: the transaction and its balance row, both with no id, one batch.
        val webTx = "3c0ffee0-1234-4abc-8def-0000000000a1"
        val webBalance = "3c0ffee0-1234-4abc-8def-0000000000a2"
        val at = clock.now + 60_000
        server.webWrite("transactions", webTx, JsonObject(txType.encodeAny(added) - "id"), at)
        server.webWrite(
            "account_balances", webBalance,
            balanceRow(accountRow.data!!, true, "balance" to "750.00", "timestamp" to webNow, "transactionId" to null,
                "sourceType" to "TRANSACTION", "smsSource" to null),
            at,
        )
        run()

        assertEquals(0, BigDecimal("750.00").compareTo(latest(db, "0001").balance))
        assertEquals(0, latest(twin, "0001").balance.compareTo(latest(db, "0001").balance))
        // One new row, as on the twin: nothing shifted the pulled transaction a second time.
        assertEquals(
            twin.accountBalanceDao().getBalanceHistoryForAccount(bank, "0001").size,
            db.accountBalanceDao().getBalanceHistoryForAccount(bank, "0001").size,
        )
        assertSettled(siteRows = emptyList(), newRows = listOf(webTx, webBalance))
    }

    @Test
    fun `a trash on a manual account pins the same opening and re-derives the same balance`() = runBlocking {
        // A legacy manual account: its latest row is MANUAL, with no SMS history and no OPENING yet.
        val account = AccountBalanceEntity(
            bankName = bank, accountLast4 = "0002", balance = BigDecimal("500.00"), timestamp = opened,
            sourceType = "MANUAL", accountType = "CASH", currency = "EUR",
        )
        bothHave(account)
        val spent = TransactionEntity(
            id = 1, amount = BigDecimal("12.50"), merchantName = "Example Cafe", category = "Food",
            transactionType = TransactionType.EXPENSE, dateTime = LocalDateTime.of(2026, 12, 2, 13, 10),
            transactionHash = "h1", bankName = bank, accountNumber = "0002", currency = "EUR",
            updatedAt = LocalDateTime.of(2026, 12, 2, 13, 10),
        )
        val other = spent.copy(id = 2, amount = BigDecimal("30"), transactionHash = "h2", currency = "USD")
        bothHave(spent, other)
        pairAndSync()
        val manualId = latest(db, "0002").id
        val manualRow = server.row(server.syncIdOf("account_balances", manualId)!!)!!
        val txRow = server.row(SyncIds.seed("transactions", "1"))!!

        // The phone's own trash, on the twin.
        val twinBalances = balances(twin)
        twinBalances.deleteWithBalanceShift(spent) { twin.transactionDao().softDeleteTransaction(1) }

        // The same trash on the site: the tombstone, a new OPENING row (500.00 + 12.50, the USD row
        // not counted, just before the first row) and the MANUAL row re-derived.
        val at = clock.now + 60_000
        server.webDelete(
            "transactions", txRow.syncId,
            txRow.data!!.with("isDeleted" to JsonPrimitive(true), "transactionHash" to JsonPrimitive("DELETED_1_h1"),
                "updatedAt" to JsonPrimitive(webNow)),
            at,
        )
        val webOpening = "3c0ffee0-1234-4abc-8def-0000000000b1"
        server.webWrite(
            "account_balances", webOpening,
            balanceRow(manualRow.data!!, true, "balance" to "512.50", "timestamp" to "2026-12-01T08:59:59.999999999",
                "transactionId" to null, "sourceType" to "OPENING", "smsSource" to null),
            at,
        )
        server.webWrite("account_balances", manualRow.syncId, balanceRow(manualRow.data, false, "balance" to "512.50", "timestamp" to webNow), at)
        run()

        assertTrue(db.transactionDao().getTransactionById(1)!!.isDeleted)
        assertEquals(0, latest(twin, "0002").balance.compareTo(latest(db, "0002").balance))
        assertEquals(0, BigDecimal("512.50").compareTo(latest(db, "0002").balance))
        assertEquals(manualId, latest(db, "0002").id)
        val opening = db.accountBalanceDao().getOpeningRow(bank, "0002")!!
        assertEquals(0, twin.accountBalanceDao().getOpeningRow(bank, "0002")!!.balance.compareTo(opening.balance))
        assertTrue(opening.timestamp < opened)
        assertSettled(siteRows = listOf(txRow.syncId, manualRow.syncId), newRows = listOf(webOpening))

        // The phone's own rule, run on what it pulled, agrees: re-deriving changes nothing.
        balances(db).recomputeManualBalance(bank, "0002")
        assertEquals(0, BigDecimal("512.50").compareTo(latest(db, "0002").balance))
    }
}
