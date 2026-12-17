package com.pennywiseai.tracker.data.backup

import android.content.Context
import android.net.Uri
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pennywiseai.tracker.data.database.PennyWiseDatabase
import com.pennywiseai.tracker.data.database.entity.AccountBalanceEntity
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionType
import com.pennywiseai.tracker.data.preferences.IgnoredAccountsStore
import com.pennywiseai.tracker.data.preferences.LearnedSendersStore
import com.pennywiseai.tracker.data.preferences.TrackedNotificationAppsStore
import com.pennywiseai.tracker.data.preferences.UserPreferences
import com.pennywiseai.tracker.data.preferences.UserPreferencesRepository
import com.pennywiseai.tracker.data.sync.readsBack
import com.pennywiseai.tracker.data.webhook.WebhookPreferences
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File
import java.math.BigDecimal
import java.time.LocalDateTime

/**
 * The backup a phone saves before the website's data replaces its own holds the whole trash: a
 * row typed by hand and then deleted comes back into the trash after a restore, in both
 * strategies, and counts in no total or balance. The normal backup keeps only deleted SMS rows.
 * Real exporter, real importer, real Room; made-up rows.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class TakeoverTrashRestoreTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private fun newDb() = Room.inMemoryDatabaseBuilder(context, PennyWiseDatabase::class.java)
        .setDriver(AndroidSQLiteDriver()).build()
    private val source = newDb()
    private val target = newDb()

    private val prefs = mockk<UserPreferencesRepository>(relaxed = true) {
        every { userPreferences } returns flowOf(UserPreferences())
        every { getSystemPrompt() } returns flowOf(null)
        coEvery { exportSettings(any()) } returns SettingsSnapshot()
        every { getFirstLaunchTime() } returns flowOf(null)
        every { getHasShownReviewPrompt() } returns flowOf(false)
        every { getLastReviewPromptTime() } returns flowOf(null)
        every { getLastScanTimestamp() } returns flowOf(null)
        every { getLastScanPeriod() } returns flowOf(null)
        coEvery { getSmsScanUseCustomDate() } returns false
        coEvery { getSmsScanCustomDate() } returns null
        every { upiId } returns flowOf(null)
        every { dismissedRecurringSuggestions } returns flowOf(emptySet())
    }
    private val exporter = BackupExporter(
        context, source, prefs,
        mockk<IgnoredAccountsStore> { every { keys() } returns emptySet() },
        mockk<TrackedNotificationAppsStore> { every { all() } returns emptySet() },
        mockk<LearnedSendersStore> { every { raw() } returns emptyMap() },
        mockk<WebhookPreferences> { every { intervalHours } returns flowOf(6) },
    )
    private val importer = BackupImporter(
        context, target, mockk(relaxed = true), mockk(relaxed = true), mockk(relaxed = true),
        mockk(relaxed = true), mockk(relaxed = true),
    )

    @After fun close() {
        source.close()
        target.close()
    }

    private fun tx(merchant: String, amount: String, hash: String, sms: String? = null) = TransactionEntity(
        amount = BigDecimal(amount), merchantName = merchant, category = "Shopping", transactionType = TransactionType.EXPENSE,
        dateTime = LocalDateTime.of(2026, 12, 1, 10, 0), transactionHash = hash, currency = "INR",
        bankName = "Example Bank", accountNumber = "1234", smsBody = sms, smsSender = sms?.let { "EXMPLBNK" },
    )

    /** One live row with its balance, one hand-typed row and one SMS row, both deleted. */
    private suspend fun fill() {
        val dao = source.transactionDao()
        val live = dao.insertTransaction(tx("Live Shop", "100.00", "live-1"))
        source.accountBalanceDao().insertBalance(
            AccountBalanceEntity(bankName = "Example Bank", accountLast4 = "1234", balance = BigDecimal("1000.00"),
                timestamp = LocalDateTime.of(2026, 12, 1, 10, 0), transactionId = live, sourceType = "TRANSACTION"),
        )
        dao.softDeleteTransaction(dao.insertTransaction(tx("Typed Cafe", "40.00", "typed-1")))
        dao.softDeleteTransaction(dao.insertTransaction(tx("Sms Store", "60.00", "sms-1", sms = "Synthetic debit of 60.00 at Sms Store")))
    }

    private suspend fun export(wholeTrash: Boolean): File =
        (exporter.exportBackup(ExportPrivacy.FULL, wholeTrash = wholeTrash) as ExportResult.Success).file

    private fun uri(file: File): Uri = Uri.fromFile(file)

    @Test
    fun `the normal backup keeps only deleted SMS rows, the takeover backup the whole trash`() = runBlocking {
        fill()
        val names = { f: File -> backupJson.decodeFromString<PennyWiseBackup>(f.readText()).database.transactions.filter { it.isDeleted }.map { it.merchantName }.sorted() }
        assertEquals(listOf("Sms Store"), names(export(wholeTrash = false)))
        val takeover = export(wholeTrash = true)
        assertEquals(listOf("Sms Store", "Typed Cafe"), names(takeover))
        // The read-back check counts the whole trash: 1 live + 2 deleted.
        assertTrue(readsBack(takeover.inputStream(), 3))
        assertFalse(readsBack(takeover.inputStream(), 2))
    }

    @Test
    fun `a full restore puts the hand-typed row back in the trash, uncounted`() = restoresIntoTrash(ImportStrategy.REPLACE_ALL)

    @Test
    fun `a merge puts the hand-typed row back in the trash, uncounted`() = restoresIntoTrash(ImportStrategy.MERGE)

    private fun restoresIntoTrash(strategy: ImportStrategy) = runBlocking {
        fill()
        val file = export(wholeTrash = true)
        val result = importer.importBackup(uri(file), strategy)
        assertTrue("$result", result is ImportResult.Success)
        assertEquals(0, (result as ImportResult.Success).skippedRows)

        val dao = target.transactionDao()
        // In the trash, as the Trash page lists it.
        assertEquals(listOf("Sms Store", "Typed Cafe"), dao.observeTrash().first().map { it.merchantName }.sorted())
        val typed = dao.observeTrash().first().single { it.merchantName == "Typed Cafe" }
        assertTrue(typed.isDeleted)
        assertEquals(null, typed.smsBody)
        // Counted nowhere: the live rows and a period's rows hold only the live one.
        assertEquals(listOf("Live Shop"), dao.getAllTransactions().first().map { it.merchantName })
        val period = dao.getTransactionsBetweenDates(LocalDateTime.of(2026, 11, 1, 0, 0), LocalDateTime.of(2027, 1, 1, 0, 0)).first()
        assertEquals(listOf("Live Shop"), period.map { it.merchantName })
        // The account's balance is the one that was there; no balance row points at a trashed row.
        val balances = target.accountBalanceDao().getAllBalances().first()
        assertEquals(listOf("1000.00"), balances.map { it.balance.toPlainString() })
        val trashedIds = dao.observeTrash().first().map { it.id }.toSet()
        assertTrue(balances.none { it.transactionId in trashedIds })
    }
}
