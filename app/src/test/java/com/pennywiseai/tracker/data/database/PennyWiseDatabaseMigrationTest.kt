package com.pennywiseai.tracker.data.database

import android.content.Context
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.sqlite.execSQL
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class PennyWiseDatabaseMigrationTest {
    private lateinit var context: Context
    private lateinit var db: SQLiteConnection

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase(TEST_DATABASE)
        context.getDatabasePath(TEST_DATABASE).parentFile?.mkdirs()
        db = AndroidSQLiteDriver().open(context.getDatabasePath(TEST_DATABASE).path)
        db.execSQL(
            "CREATE TABLE `loans` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`person_name` TEXT NOT NULL, " +
                "`person_id` INTEGER DEFAULT NULL)",
        )
    }

    @After
    fun tearDown() {
        db.close()
        context.deleteDatabase(TEST_DATABASE)
    }

    @Test
    fun forkPeople_handlesPreexistingPersonColumnWithoutDuplicates() = runBlocking {
        db.execSQL("INSERT INTO `loans` (`person_name`) VALUES ('Example')")

        PennyWiseMigrations.forkPeople(db)
        PennyWiseMigrations.forkPeople(db)

        db.prepare("PRAGMA table_info(`loans`)").use { stmt ->
            val nameIndex = stmt.getColumnNames().indexOf("name")
            var personIdColumns = 0
            while (stmt.step()) {
                if (stmt.getText(nameIndex) == "person_id") personIdColumns++
            }
            assertEquals(1, personIdColumns)
        }
        db.prepare("SELECT COUNT(*) FROM `people`").use { stmt ->
            assertTrue(stmt.step())
            assertEquals(1L, stmt.getLong(0))
        }
        db.prepare("SELECT `person_id` FROM `loans` LIMIT 1").use { stmt ->
            assertTrue(stmt.step())
            assertTrue(stmt.getLong(0) > 0L)
        }
    }

    @Test
    fun forkLoanTerms_addsNullableColumnsOnceAndKeepsRows() = runBlocking {
        db.execSQL(
            "CREATE TABLE `subscriptions` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`merchant_name` TEXT NOT NULL, `amount` TEXT NOT NULL, " +
                "`total_payments` INTEGER DEFAULT NULL, `payments_made` INTEGER NOT NULL DEFAULT 0)",
        )
        db.execSQL("INSERT INTO `subscriptions` (`merchant_name`, `amount`, `total_payments`) VALUES ('Synthetic EMI', '1500.00', 12)")

        PennyWiseMigrations.forkLoanTerms(db)
        PennyWiseMigrations.forkLoanTerms(db)

        db.prepare("PRAGMA table_info(`subscriptions`)").use { stmt ->
            val nameIndex = stmt.getColumnNames().indexOf("name")
            val names = mutableListOf<String>()
            while (stmt.step()) names += stmt.getText(nameIndex)
            assertEquals(1, names.count { it == "loan_principal" })
            assertEquals(1, names.count { it == "interest_rate" })
        }
        db.prepare("SELECT `merchant_name`, `loan_principal` IS NULL, `interest_rate` IS NULL FROM `subscriptions`").use { stmt ->
            assertTrue(stmt.step())
            assertEquals("Synthetic EMI", stmt.getText(0))
            assertEquals(1L, stmt.getLong(1))
            assertEquals(1L, stmt.getLong(2))
        }
    }

    @Test
    fun forkLoanEvents_createsTableAndBaseColumnsOnceAndKeepsRows() = runBlocking {
        db.execSQL(
            "CREATE TABLE `subscriptions` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`merchant_name` TEXT NOT NULL, `amount` TEXT NOT NULL, " +
                "`total_payments` INTEGER DEFAULT NULL, `payments_made` INTEGER NOT NULL DEFAULT 0, " +
                "`loan_principal` TEXT DEFAULT NULL, `interest_rate` TEXT DEFAULT NULL)",
        )
        db.execSQL("INSERT INTO `subscriptions` (`merchant_name`, `amount`, `total_payments`) VALUES ('Synthetic EMI', '1500.00', 12)")

        PennyWiseMigrations.forkLoanEvents(db)
        PennyWiseMigrations.forkLoanEvents(db)

        db.prepare("PRAGMA table_info(`subscriptions`)").use { stmt ->
            val nameIndex = stmt.getColumnNames().indexOf("name")
            val names = mutableListOf<String>()
            while (stmt.step()) names += stmt.getText(nameIndex)
            assertEquals(1, names.count { it == "emi_base_amount" })
            assertEquals(1, names.count { it == "emi_base_total_payments" })
        }
        db.execSQL(
            "INSERT INTO `loan_events` (`uid`, `subscription_id`, `date`, `type`, `amount`, `effect`, `created_at`) " +
                "VALUES ('u-1', 1, '2026-01-05', 'PREPAYMENT', '10000', 'REDUCE_TENURE', '2026-01-05T10:00:00')",
        )
        db.prepare("SELECT `type`, `amount`, `new_rate` IS NULL FROM `loan_events`").use { stmt ->
            assertTrue(stmt.step())
            assertEquals("PREPAYMENT", stmt.getText(0))
            assertEquals("10000", stmt.getText(1))
            assertEquals(1L, stmt.getLong(2))
        }
        db.prepare("SELECT `merchant_name`, `emi_base_amount` IS NULL FROM `subscriptions`").use { stmt ->
            assertTrue(stmt.step())
            assertEquals("Synthetic EMI", stmt.getText(0))
            assertEquals(1L, stmt.getLong(1))
        }
    }

    /**
     * The fork's step must be safe to run twice: a phone that already holds some or all
     * of the fork schema (its own 72 or 73) takes it again.
     */
    @Test
    fun forkStep_runsTwiceAndAddsEveryForkTableAndColumn() = runBlocking {
        db.execSQL(
            "CREATE TABLE `subscriptions` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`merchant_name` TEXT NOT NULL, `amount` TEXT NOT NULL, " +
                "`total_payments` INTEGER DEFAULT NULL, `payments_made` INTEGER NOT NULL DEFAULT 0, " +
                "`loan_principal` TEXT DEFAULT NULL)",
        )
        db.execSQL("CREATE TABLE `cards` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL)")
        db.execSQL("CREATE TABLE `transactions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `amount` TEXT NOT NULL)")
        db.execSQL("INSERT INTO `loans` (`person_name`) VALUES ('Example')")
        db.execSQL("INSERT INTO `subscriptions` (`merchant_name`, `amount`) VALUES ('Synthetic EMI', '1500.00')")

        db.execSQL("CREATE TABLE `account_balances` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `bank_name` TEXT NOT NULL)")

        db.execSQL("CREATE TABLE `transaction_groups` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL)")

        // The heal a fork 72/73 takes before upstream's 73→74 body, then the fork tables of the 76→77 step, each twice.
        repeat(2) {
            PennyWiseMigrations.healForkUpstreamSteps(db)
            PennyWiseMigrations.forkSchema(db)
        }

        for (table in listOf("people", "card_spend_goals", "reward_hints", "loan_events", "webhook_profiles", "trip_exclusions")) {
            db.prepare("SELECT COUNT(*) FROM sqlite_master WHERE type = 'table' AND name = ?").use { stmt ->
                stmt.bindText(1, table)
                assertTrue(stmt.step())
                assertEquals(table, 1L, stmt.getLong(0))
            }
        }
        val expected = mapOf(
            "transaction_groups" to listOf("trip_start", "trip_end"),
            "subscriptions" to listOf("loan_principal", "interest_rate", "emi_base_amount", "emi_base_total_payments"),
            "cards" to listOf("catalog_card_id", "anniversary_date", "cap_period_override", "custom_reward_program"),
            "transactions" to listOf(
                "reward_tier_id", "reward_channel", "reward_excluded",
                "reimbursement_status", "reimbursed_by_id",
            ),
            "account_balances" to listOf("include_in_net_worth", "is_hidden", "is_archived", "account_group"),
            "loans" to listOf("person_id"),
        )
        for ((table, columns) in expected) {
            val names = columnNames(table)
            for (column in columns) assertEquals("$table.$column", 1, names.count { it == column })
        }
        db.prepare("SELECT COUNT(*) FROM `subscriptions`").use { stmt ->
            assertTrue(stmt.step())
            assertEquals(1L, stmt.getLong(0))
        }
    }

    /**
     * The account options step adds the options and a card's annual fee. Existing accounts
     * keep today's behaviour (counted, listed, not archived), and the step runs
     * twice without a duplicate column.
     */
    @Test
    fun forkAccountOptions_addsColumnsWithDefaultsOnceAndKeepsRows() = runBlocking {
        db.execSQL(
            "CREATE TABLE `account_balances` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `bank_name` TEXT NOT NULL, " +
                "`account_last4` TEXT NOT NULL, `balance` TEXT NOT NULL, `timestamp` TEXT NOT NULL)",
        )
        db.execSQL("CREATE TABLE `cards` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `card_last4` TEXT NOT NULL)")
        db.execSQL(
            "INSERT INTO `account_balances` (`bank_name`, `account_last4`, `balance`, `timestamp`) " +
                "VALUES ('Example Bank', '0000', '2500.00', '2026-01-02T10:15:30')",
        )
        db.execSQL("INSERT INTO `cards` (`card_last4`) VALUES ('0000')")

        PennyWiseMigrations.forkAccountOptions(db)
        PennyWiseMigrations.forkAccountOptions(db)

        val accountColumns = listOf("include_in_net_worth", "is_hidden", "is_archived", "account_group", "account_icon", "account_note")
        val names = columnNames("account_balances")
        for (column in accountColumns) assertEquals(column, 1, names.count { it == column })
        assertEquals(1, columnNames("cards").count { it == "annual_fee" })
        db.prepare(
            "SELECT `include_in_net_worth`, `is_hidden`, `is_archived`, `account_group` IS NULL, " +
                "`account_icon` IS NULL, `account_note` IS NULL, `balance` FROM `account_balances`",
        ).use { stmt ->
            assertTrue(stmt.step())
            assertEquals(1L, stmt.getLong(0))
            assertEquals(0L, stmt.getLong(1))
            assertEquals(0L, stmt.getLong(2))
            assertEquals(1L, stmt.getLong(3))
            assertEquals(1L, stmt.getLong(4))
            assertEquals(1L, stmt.getLong(5))
            assertEquals("2500.00", stmt.getText(6))
        }
        db.prepare("SELECT `annual_fee` IS NULL FROM `cards`").use { stmt ->
            assertTrue(stmt.step())
            assertEquals(1L, stmt.getLong(0))
        }
    }

    private fun columnNames(table: String): List<String> =
        db.prepare("PRAGMA table_info(`$table`)").use { stmt ->
            val nameIndex = stmt.getColumnNames().indexOf("name")
            buildList { while (stmt.step()) add(stmt.getText(nameIndex)) }
        }

    private companion object {
        const val TEST_DATABASE = "people-migration-test.db"
    }
}
