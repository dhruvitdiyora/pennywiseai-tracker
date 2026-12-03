package com.pennywiseai.tracker.data.backup

import android.content.Context
import android.net.Uri
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.database.PennyWiseDatabase
import com.pennywiseai.tracker.data.database.entity.LoanEventType
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

/**
 * A backup of the fork's old database 73 restores with everything the fork added, as a file, as
 * cloud snapshot bytes, and as the {"first", "second"} snapshot some fork builds wrote. Real
 * importer, real Room. The fixture has none of upstream's later keys.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class ForkBackupRestoreTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val db = Room.inMemoryDatabaseBuilder(context, PennyWiseDatabase::class.java)
        .setDriver(AndroidSQLiteDriver()).build()
    private val importer = BackupImporter(
        context, db, mockk(relaxed = true), mockk(relaxed = true), mockk(relaxed = true),
        mockk(relaxed = true), mockk(relaxed = true),
    )
    private val fork73 = File("src/test/resources/fork-schemas/fork-73-backup.json").readText()
    private val wrapped = "{\"first\":$fork73,\"second\":2}"

    @After fun close() = db.close()

    @Test
    fun `file, merge`() = restores { importer.importBackup(file(fork73), ImportStrategy.MERGE) }

    @Test
    fun `file, replace`() = restores { importer.importBackup(file(fork73), ImportStrategy.REPLACE_ALL) }

    @Test
    fun `snapshot bytes`() = restores { importer.importBackupBytes(fork73.toByteArray(), ImportStrategy.REPLACE_ALL) }

    @Test
    fun `wrapped snapshot, merge`() = restores { importer.importBackupBytes(wrapped.toByteArray(), ImportStrategy.MERGE) }

    @Test
    fun `wrapped snapshot, replace`() =
        restores { importer.importBackupBytes(wrapped.toByteArray(), ImportStrategy.REPLACE_ALL) }

    @Test
    fun `a wrapped backup keeps its version gate`() = runBlocking {
        val newer = wrapped.replace("PennyWise Backup v1.3", "PennyWise Backup v2.0")
        assertEquals(
            ImportResult.Error("Incompatible backup version"),
            importer.importBackupBytes(newer.toByteArray(), ImportStrategy.MERGE),
        )
    }

    @Test
    fun `a file with no backup in it fails and keeps what is there`() = runBlocking {
        importer.importBackupBytes(fork73.toByteArray(), ImportStrategy.REPLACE_ALL)
        for (text in listOf("{}", "{\"first\":{},\"second\":0}", "{\"other\":{\"database\":{}}}", "{\"database\":null}")) {
            assertTrue(text, importer.importBackupBytes(text.toByteArray(), ImportStrategy.REPLACE_ALL) is ImportResult.Error)
            assertEquals(
                ImportResult.Error(context.getString(R.string.settings_backup_restore_unreadable)),
                importer.importBackup(file(text), ImportStrategy.REPLACE_ALL),
            )
        }
        assertEquals(1, db.transactionDao().getAllTransactions().first().size)
    }

    @Test
    fun `an old backup with only some keys still restores`() = runBlocking {
        for (text in listOf("{\"database\":{}}", "{\"_format\":\"PennyWise Backup v1.0\"}")) {
            val result = importer.importBackupBytes(text.toByteArray(), ImportStrategy.MERGE)
            assertTrue("$text: $result", result is ImportResult.Success)
        }
    }

    private fun file(text: String): Uri =
        Uri.fromFile(File.createTempFile("backup", ".json", context.cacheDir).apply { writeText(text) })

    private fun restores(import: suspend () -> ImportResult) = runBlocking {
        val result = import()
        assertTrue("$result", result is ImportResult.Success)
        assertEquals(0, (result as ImportResult.Success).skippedRows)

        val transaction = db.transactionDao().getAllTransactions().first().single()
        assertEquals("450.00", transaction.amount.toPlainString())
        assertEquals(listOf("online-spend", "ONLINE", false), listOf(transaction.rewardTierId, transaction.rewardChannel, transaction.rewardExcluded))
        assertNull(transaction.reimbursementStatus)

        val card = db.cardDao().getAllCards().first().single()
        assertEquals(
            listOf("sample-card", "2025-02-14", "STATEMENT_CYCLE", "{\"tiers\":[]}", "999"),
            listOf(
                card.catalogCardId, card.anniversaryDate?.toString(), card.capPeriodOverride,
                card.customRewardProgram, card.annualFee?.toPlainString(),
            ),
        )
        val goal = db.cardRewardsDao().getAllGoals().single()
        assertEquals(listOf(card.id, "fee-waiver", "INR"), listOf(goal.cardId, goal.goalKey, goal.currency))
        val hint = db.cardRewardsDao().getAllHints().single()
        assertEquals(listOf(card.id, "example shop"), listOf(hint.cardId, hint.merchant))

        val account = db.accountBalanceDao().getAllBalances().first().single()
        assertFalse(account.includeInNetWorth)
        assertTrue(account.isHidden && account.isArchived)
        assertEquals(listOf("Savings", "bank", "Example note"), listOf(account.accountGroup, account.accountIcon, account.accountNote))

        val plan = db.subscriptionDao().getAllSubscriptions().first().single()
        assertEquals(
            listOf("100000", "9.5", "9000", "12"),
            listOf(
                plan.loanPrincipal?.toPlainString(), plan.interestRate?.toPlainString(),
                plan.emiBaseAmount?.toPlainString(), plan.emiBaseTotalPayments?.toString(),
            ),
        )
        val event = db.loanEventDao().getAll().single()
        assertEquals(listOf("u-1", plan.id, LoanEventType.PREPAYMENT, transaction.id), listOf(event.uid, event.subscriptionId, event.type, event.transactionId))

        val person = db.personDao().getAllPeople().first().single()
        assertEquals("Example", person.name)
        assertEquals(person.id, db.loanDao().getAllLoans().first().single().personId)
    }
}
