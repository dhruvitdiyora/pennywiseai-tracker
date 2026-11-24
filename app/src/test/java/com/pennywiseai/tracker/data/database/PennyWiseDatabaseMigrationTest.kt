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
    fun peopleMigration71To72_handlesPreexistingPersonColumnWithoutDuplicates() = runBlocking {
        db.execSQL("INSERT INTO `loans` (`person_name`) VALUES ('Example')")

        PennyWiseMigrations.MIGRATION_71_72.migrate(db)
        PennyWiseMigrations.MIGRATION_71_72.migrate(db)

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
    fun loanTermsMigration73To74_addsNullableColumnsOnceAndKeepsRows() = runBlocking {
        db.execSQL(
            "CREATE TABLE `subscriptions` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`merchant_name` TEXT NOT NULL, `amount` TEXT NOT NULL, " +
                "`total_payments` INTEGER DEFAULT NULL, `payments_made` INTEGER NOT NULL DEFAULT 0)",
        )
        db.execSQL("INSERT INTO `subscriptions` (`merchant_name`, `amount`, `total_payments`) VALUES ('Synthetic EMI', '1500.00', 12)")

        PennyWiseMigrations.MIGRATION_73_74.migrate(db)
        PennyWiseMigrations.MIGRATION_73_74.migrate(db)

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

    private companion object {
        const val TEST_DATABASE = "people-migration-test.db"
    }
}
