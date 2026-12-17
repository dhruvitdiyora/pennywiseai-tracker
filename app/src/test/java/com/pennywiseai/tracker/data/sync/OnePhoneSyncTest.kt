package com.pennywiseai.tracker.data.sync

import android.content.Context
import androidx.room3.Room
import androidx.room3.useWriterConnection
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pennywiseai.tracker.data.backup.DatabaseSnapshot
import com.pennywiseai.tracker.data.backup.PennyWiseBackup
import com.pennywiseai.tracker.data.backup.backupJson
import com.pennywiseai.tracker.data.database.PennyWiseDatabase
import com.pennywiseai.tracker.data.database.entity.AccountBalanceEntity
import com.pennywiseai.tracker.data.database.entity.LoanDirection
import com.pennywiseai.tracker.data.database.entity.LoanEntity
import com.pennywiseai.tracker.data.database.entity.LoanShareEntity
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionSplitEntity
import com.pennywiseai.tracker.data.database.entity.TransactionType
import com.pennywiseai.tracker.di.DatabaseCallback
import io.mockk.mockk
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.math.BigDecimal
import java.time.LocalDateTime

/**
 * One phone per account (pennywise-web-app/docs/sync-protocol.md, "One phone"): two made-up
 * phones against [FakeSyncServer] answering as a site with the rule. Made-up rows only.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class OnePhoneSyncTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val server = FakeSyncServer().apply { onePhone = true }
    private val url = "https://pennywise.example.test"

    /** A phone: its own database, token, key, engine and repository. */
    private inner class Phone(val name: String, key: String) {
        val db: PennyWiseDatabase = Room.inMemoryDatabaseBuilder(context, PennyWiseDatabase::class.java)
            .setDriver(AndroidSQLiteDriver())
            .addCallback(DatabaseCallback())
            .build()
        val tokens = FakeTokens()
        val prefs = FakePreferences()
        val clock = FakeClock()
        val api = SyncApi(server.engine) { key }
        var backupWorks = true
        var backups = 0
        val engine get() = SyncEngine(db, api, tokens, prefs, clock, "test", balancesOf(db))
        val repository = WebSyncRepository(
            db, api, tokens, mockk(relaxed = true), mockk(relaxed = true),
            phoneKeys = { key },
            backups = {
                backups++
                if (backupWorks) SavedBackup("Download/Kharcha Paani/test-$backups.pennywisebackup") else null
            },
        )

        suspend fun signIn(): PairResult = repository.signIn(url, FakeSyncServer.EMAIL, FakeSyncServer.PASSWORD, name)

        suspend fun run(): SyncEngine.Outcome {
            clock.tick()
            return engine.run(SyncEngine.Reason.MANUAL)
        }

        suspend fun status() = repository.status.first()

        suspend fun add(id: Long, merchant: String, amount: String = "12.50") = db.transactionDao().insertTransaction(tx(id, merchant, amount))

        suspend fun merchants(): List<String> = db.transactionDao().getAllTransactions().first().map { it.merchantName }.sorted()

        suspend fun count(sql: String): Long = db.useWriterConnection { c -> c.usePrepared(sql) { it.step(); it.getLong(0) } }

        /** Every synced row this phone holds, by its sync id, as it would go up. */
        suspend fun rows(): Map<String, JsonObject> = buildMap {
            val dao = db.syncDao()
            for (type in SyncRowTypes.ALL) {
                val keys = dao.boundKeys(type.name)
                val loaded = type.load(dao, keys)
                for (k in keys) put(dao.syncIdOf(type.name, k)!!, type.encodeAny(loaded.getValue(k)))
            }
        }
    }

    private lateinit var a: Phone
    private lateinit var b: Phone

    @Before
    fun setUp() {
        a = Phone("Phone A", "phone-key-aaaaaaaaaaaa")
        b = Phone("Phone B", "phone-key-bbbbbbbbbbbb")
    }

    @After
    fun tearDown() {
        a.db.close()
        b.db.close()
    }

    private fun tx(id: Long, merchant: String, amount: String = "12.50") = TransactionEntity(
        id = id,
        amount = BigDecimal(amount),
        merchantName = merchant,
        category = "Food",
        transactionType = TransactionType.EXPENSE,
        dateTime = LocalDateTime.of(2026, 12, 8, 13, 10),
        transactionHash = "h-$merchant-$id",
        currency = "EUR",
        updatedAt = LocalDateTime.of(2026, 12, 8, 13, 10),
    )

    /** Phone A holds the account: signed in first (an empty account: it merges), with [n] transactions synced. */
    private suspend fun accountOnA(n: Int = 3) {
        for (i in 1..n) a.add(i.toLong(), "Example Shop $i")
        assertEquals(PairResult.Paired, a.signIn())
        assertTrue(a.status().firstSyncPending)
        assertTrue(a.run() is SyncEngine.Outcome.Synced)
    }

    /** What the site holds: each row's data and whether it is deleted. */
    private fun serverRows() = server.rows.mapValues { (_, r) -> r.data to r.deleted }

    /** [phone] holds exactly what the site holds: every live row, and each trashed transaction as a row in its trash. */
    private suspend fun assertHoldsAccount(phone: Phone) {
        val expected = server.rows.values.filter { it.data != null && SyncRowTypes.of(it.tbl) != null }.associate { it.syncId to it.data!! }
        val held = phone.rows()
        assertEquals(expected.keys, held.keys)
        for ((id, data) in expected) assertEquals(id, data, held[id])
    }

    private suspend fun signInAndConfirm(phone: Phone, expectReplace: Boolean): TakeoverInfo {
        val asked = phone.signIn()
        assertTrue(asked.toString(), asked is PairResult.Confirm)
        val info = (asked as PairResult.Confirm).info
        assertEquals(expectReplace, info.replacesPhoneData)
        assertEquals(PairResult.Paired, phone.repository.confirmTakeover())
        return info
    }

    @Test
    fun `another phone signed in - the sheet names it, and Cancel changes nothing anywhere`() = runBlocking {
        accountOnA()
        b.add(1, "Own Cafe")
        val before = serverRows()
        val asked = b.signIn()
        assertTrue(asked is PairResult.Confirm)
        val info = (asked as PairResult.Confirm).info
        assertEquals("Phone A", info.otherPhone)
        assertTrue(info.otherLastSyncedAt != null)
        assertEquals(3, info.accountTransactions)
        assertEquals(1, info.phoneTransactions)
        assertTrue(info.takesAccountData)
        assertTrue(info.replacesPhoneData)
        b.repository.cancelTakeover()
        assertEquals(PairResult.Failed, b.repository.confirmTakeover()) // nothing pending any more
        assertEquals(before, serverRows())
        assertEquals(listOf("Phone A"), server.activeDevices().map { it.name })
        assertFalse(b.status().paired)
        assertEquals(0, b.backups)
        assertEquals(listOf("Own Cafe"), b.merchants())
        assertTrue(a.run() is SyncEngine.Outcome.Synced)
    }

    @Test
    fun `a new phone without transactions takes the account's data, and the old phone is told it moved`() = runBlocking {
        accountOnA()
        val info = signInAndConfirm(b, expectReplace = false)
        assertEquals("Phone A", info.otherPhone)
        assertEquals(0, b.backups)
        assertTrue(b.status().replacing)
        val outcome = b.run()
        assertEquals(SyncEngine.Outcome.Replaced(3), outcome)
        assertHoldsAccount(b)
        assertFalse(b.status().replacing)
        assertTrue(b.status().replaceDone)
        assertNull(b.status().backupLocation)

        assertEquals(SyncEngine.Outcome.Revoked, a.run())
        assertEquals("Phone B", a.status().replacedBy)
        assertTrue(a.status().revoked)
        assertEquals(3, a.merchants().size) // it keeps its copy
        // Every signed-in call carried the phone's key.
        assertTrue(server.phoneKeyHeaders.all { it == "phone-key-aaaaaaaaaaaa" || it == "phone-key-bbbbbbbbbbbb" })
        assertTrue(server.phoneKeyHeaders.contains("phone-key-bbbbbbbbbbbb"))
    }

    @Test
    fun `a new phone with transactions saves a backup first, and nothing it wiped is ever sent`() = runBlocking {
        accountOnA()
        for (i in 1L..4L) b.add(i, "Own Cafe $i", "99.00") // the same ids as the account's rows
        val before = serverRows()
        val pushesBefore = server.pushedBodies.size
        signInAndConfirm(b, expectReplace = true)
        assertEquals(1, b.backups)
        assertEquals("Download/Kharcha Paani/test-1.pennywisebackup", b.status().backupLocation)
        // Until the replace runs, nothing of this phone's is queued.
        assertEquals(0L, b.count("SELECT COUNT(*) FROM sync_outbox"))
        assertEquals(SyncEngine.Outcome.Replaced(3), b.run())
        assertEquals((1..3).map { "Example Shop $it" }, b.merchants())
        assertHoldsAccount(b)
        assertEquals(before, serverRows())
        val sent = server.pushedBodies.drop(pushesBefore).joinToString { it.toString() }
        assertFalse(sent, sent.contains("Own Cafe"))
        assertEquals("Download/Kharcha Paani/test-1.pennywisebackup", b.status().backupLocation)
        b.repository.dismissReplaceNote()
        assertFalse(b.status().replaceDone)
    }

    @Test
    fun `a backup that can't be saved stops before anything is signed out or replaced`() = runBlocking {
        accountOnA()
        b.add(1, "Own Cafe")
        b.backupWorks = false
        val asked = b.signIn()
        assertTrue(asked is PairResult.Confirm)
        assertEquals(PairResult.BackupFailed, b.repository.confirmTakeover())
        assertEquals(listOf("Phone A"), server.activeDevices().map { it.name })
        assertFalse(b.status().paired)
        assertEquals(listOf("Own Cafe"), b.merchants())
        assertTrue(a.run() is SyncEngine.Outcome.Synced)
    }

    @Test
    fun `a failed sign-in after the backup leaves both phones as they were`() = runBlocking {
        accountOnA()
        b.add(1, "Own Cafe")
        assertTrue(b.signIn() is PairResult.Confirm)
        server.failNextSignIn = true
        assertEquals(PairResult.TryLater, b.repository.confirmTakeover())
        assertEquals(1, b.backups)
        assertEquals(listOf("Phone A"), server.activeDevices().map { it.name })
        assertFalse(b.status().paired)
        assertEquals(listOf("Own Cafe"), b.merchants())
    }

    @Test
    fun `a lost connection during the download keeps this phone's data, and the next run finishes`() = runBlocking {
        for (i in 1..1200) a.add(i.toLong(), "Example Shop $i")
        assertEquals(PairResult.Paired, a.signIn())
        assertTrue(a.run() is SyncEngine.Outcome.Synced)
        b.add(1, "Own Cafe")
        val before = serverRows()
        signInAndConfirm(b, expectReplace = true)
        server.pullPagesBeforeFailing = 1
        val outcome = b.run()
        assertTrue(outcome.toString(), outcome is SyncEngine.Outcome.Retry)
        assertEquals(listOf("Own Cafe"), b.merchants())
        assertTrue(b.status().replacing)
        assertEquals(500, b.status().replaceProgress)
        assertEquals(0L, b.count("SELECT COUNT(*) FROM sync_outbox"))
        assertEquals(before, serverRows())
        server.pullPagesBeforeFailing = null
        // A new engine, as after the app was killed: it carries on from the state it finds.
        assertEquals(SyncEngine.Outcome.Replaced(1200), b.run())
        assertEquals(1200, b.merchants().size)
        assertHoldsAccount(b)
        assertEquals(before, serverRows())
    }

    @Test
    fun `a crash inside the replace leaves the old data whole, and the next run finishes`() = runBlocking {
        accountOnA()
        b.add(1, "Own Cafe")
        signInAndConfirm(b, expectReplace = true)
        b.db.useWriterConnection { c ->
            c.usePrepared("CREATE TRIGGER boom BEFORE INSERT ON transactions WHEN NEW.merchant_name = 'Example Shop 3' BEGIN SELECT RAISE(FAIL, 'boom'); END") { it.step() }
        }
        // FAIL undoes only the statement, which the replace skips; a crash is what stops the transaction.
        b.db.useWriterConnection { c ->
            c.usePrepared("CREATE TRIGGER crash BEFORE DELETE ON transactions BEGIN SELECT RAISE(ABORT, 'crash'); END") { it.step() }
        }
        try {
            b.run()
            fail("the replace should have stopped")
        } catch (e: Exception) {
            // As if the app died here.
        }
        assertEquals(listOf("Own Cafe"), b.merchants())
        assertTrue(b.status().replacing)
        assertEquals(0L, b.count("SELECT COUNT(*) FROM sync_outbox"))
        b.db.useWriterConnection { c -> c.usePrepared("DROP TRIGGER crash") { it.step() } }
        // One row this app can't take doesn't keep the rest out.
        val outcome = b.run()
        assertEquals(b.merchants().toString(), SyncEngine.Outcome.Replaced(2), outcome)
        assertEquals(listOf("Example Shop 1", "Example Shop 2"), b.merchants())
    }

    @Test
    fun `trashed rows, splits, loans, money back and balances are the same after the replace`() = runBlocking {
        val stamp = LocalDateTime.of(2026, 12, 3, 20, 0)
        with(a.db) {
            transactionDao().insertTransaction(tx(1, "Example Market", "30.50"))
            transactionSplitDao().insertSplits(
                listOf("Groceries" to "10.25", "Shopping" to "20.25").map { (c, amt) -> TransactionSplitEntity(transactionId = 1, category = c, amount = BigDecimal(amt)) },
            )
            transactionDao().insertTransaction(tx(2, "Example Shop", "800.00"))
            transactionDao().insertTransaction(tx(3, "Example Shop refund", "300.00").copy(transactionType = TransactionType.INCOME))
            assertEquals(1, refundLinkDao().link(2, listOf(3L to null)).size)
            transactionDao().insertTransaction(tx(4, "Example Pizza", "90.00").copy(lentSharesTotal = BigDecimal("30.00")))
            loanDao().insertLoan(
                LoanEntity(
                    id = 1, personName = "Alex Example", direction = LoanDirection.LENT, originalAmount = BigDecimal("30.00"),
                    remainingAmount = BigDecimal("30.00"), currency = "EUR", createdAt = stamp, updatedAt = stamp,
                ),
            )
            loanDao().insertShare(LoanShareEntity(id = 1, transactionId = 4, loanId = 1, amount = BigDecimal("30.00"), createdAt = stamp))
            accountBalanceDao().insertBalance(
                AccountBalanceEntity(bankName = "Example Bank", accountLast4 = "0001", balance = BigDecimal("1234.56"), timestamp = stamp, currency = "EUR"),
            )
            transactionDao().insertTransaction(tx(5, "Example Kiosk", "5.00"))
        }
        assertEquals(PairResult.Paired, a.signIn())
        assertTrue(a.run() is SyncEngine.Outcome.Synced)
        a.db.transactionDao().softDeleteTransaction(5)
        assertTrue(a.run() is SyncEngine.Outcome.Synced)
        assertTrue(server.rows.values.any { it.tombstone && it.data != null })

        b.add(9, "Own Cafe")
        signInAndConfirm(b, expectReplace = true)
        assertTrue(b.run() is SyncEngine.Outcome.Replaced)
        assertHoldsAccount(b)
        val aRows = a.rows()
        val bRows = b.rows()
        assertEquals(aRows.keys, bRows.keys)
        // A trashed row: the site keeps its last version with the trash marks (protocol, Model), which B holds (checked above).
        for ((id, row) in aRows) if (row["isDeleted"]?.jsonPrimitive?.content != "true") assertEquals(id, row, bRows[id])
        // The trashed one is in the trash, under its deleted hash, so an SMS rescan won't add it again.
        val trashed = b.db.transactionDao().getTransactionById(5)!!
        assertTrue(trashed.isDeleted)
        assertTrue(trashed.transactionHash.startsWith("DELETED_5_"))
        assertEquals(1L, b.count("SELECT COUNT(*) FROM loan_shares"))
        assertEquals(2L, b.count("SELECT COUNT(*) FROM transaction_splits"))
        assertEquals(1L, b.count("SELECT COUNT(*) FROM refund_links"))
        assertEquals(
            a.db.transactionDao().getTransactionById(2)!!.refundedTotal?.stripTrailingZeros(),
            b.db.transactionDao().getTransactionById(2)!!.refundedTotal?.stripTrailingZeros(),
        )
    }

    @Test
    fun `the same phone signing in again merges, with no question`() = runBlocking {
        accountOnA()
        a.repository.unpair()
        a.add(10, "Example Shop 10")
        assertEquals(PairResult.Paired, a.signIn())
        assertTrue(a.status().firstSyncPending)
        assertFalse(a.status().replacing)
        assertTrue(a.run() is SyncEngine.Outcome.Synced)
        assertEquals(4, server.live("transactions").size)
    }

    @Test
    fun `A then B then A - each takes the account's data in turn`() = runBlocking {
        accountOnA()
        b.add(1, "Own Cafe")
        signInAndConfirm(b, expectReplace = true)
        assertTrue(b.run() is SyncEngine.Outcome.Replaced)
        b.add(20, "Made on B")
        assertTrue(b.run() is SyncEngine.Outcome.Synced)
        assertEquals(SyncEngine.Outcome.Revoked, a.run())
        assertEquals("Phone B", a.status().replacedBy)

        // "Use this phone instead" on A: the same sign-in and the same sheet.
        a.add(30, "Made on A while signed out")
        val info = signInAndConfirm(a, expectReplace = true)
        assertEquals("Phone B", info.otherPhone)
        assertEquals(4, info.accountTransactions)
        assertTrue(a.run() is SyncEngine.Outcome.Replaced)
        assertEquals(((1..3).map { "Example Shop $it" } + "Made on B").sorted(), a.merchants())
        assertHoldsAccount(a)
        assertEquals(SyncEngine.Outcome.Revoked, b.run())
        assertEquals("Phone A", b.status().replacedBy)
    }

    @Test
    fun `an older website without the new answers signs in as before`() = runBlocking {
        server.onePhone = false
        b.add(1, "Own Cafe")
        assertEquals(PairResult.Paired, b.signIn())
        assertTrue(b.status().firstSyncPending)
        assertFalse(b.status().replacing)
        assertEquals(0, b.backups)
    }

    @Test
    fun `a backup file is read back before it counts`() = runBlocking {
        val two = listOf(tx(1, "Example Shop"), tx(2, "Example Cafe"))
        val text = backupJson.encodeToString(PennyWiseBackup.serializer(), PennyWiseBackup(database = DatabaseSnapshot(transactions = two)))
        assertTrue(readsBack(text.byteInputStream(), 2))
        assertFalse(readsBack(text.byteInputStream(), 3))
        assertFalse(readsBack(text.take(text.length / 2).byteInputStream(), 2))
    }

    @Test
    fun `the phone key is made once and keeps its shape`() {
        val key = newPhoneKey()
        assertTrue(key, key.matches(Regex("^[A-Za-z0-9_-]{16,64}$")))
        assertFalse(key == newPhoneKey())
    }

    @Test
    fun `the old phone's history page says where the account went`() = runBlocking {
        accountOnA()
        signInAndConfirm(b, expectReplace = false)
        assertTrue(b.run() is SyncEngine.Outcome.Replaced)
        // A's next call is a replaced 401: as an older app would, it stops; this one also names the phone.
        val e = runCatching { a.api.pull(url, a.tokens.token!!, 0, 10, false) }.exceptionOrNull() as SyncException
        assertEquals(SyncException.Kind.UNAUTHORIZED, e.kind)
        assertEquals("replaced", e.code)
        assertEquals("Phone B", e.details!!["by"]!!.jsonPrimitive.content)
        a.engine.signedOutBySite(e)
        assertEquals("Phone B", a.status().replacedBy)
    }
}
