package com.pennywiseai.tracker.data.database

import androidx.sqlite.execSQL
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 75 → 76 (web sync) on the device's own SQLite: rows are kept, Room validates the new
 * tables, and the outbox triggers work there (run it on the Api26_Migration AVD: SQLite 3.18).
 */
@RunWith(AndroidJUnit4::class)
class SyncMigrationTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @get:Rule val helper = pennyWiseMigrationHelper(instrumentation, NAME)

    @After fun cleanUp() { instrumentation.targetContext.deleteDatabase(NAME) }

    @Test fun upgradeFrom75AddsSyncAndKeepsRows() = runBlocking {
        helper.createDatabase(75).apply {
            execSQL("""INSERT INTO transactions (id, amount, merchant_name, category, transaction_type, date_time,
                transaction_hash, is_recurring, created_at, updated_at, currency) VALUES
                (1, '250.75', 'Synthetic store', 'Food', 'EXPENSE', '2025-01-01T10:00:00', 'synthetic-1', 0,
                '2025-01-01T10:00:00', '2025-01-01T10:00:00', 'INR')""")
            close()
        }
        helper.runMigrationsAndValidate(76, listOf(PennyWiseMigrations.MIGRATION_75_76)).use { db ->
            assertEquals(listOf(listOf("Synthetic store")), db.rows("SELECT merchant_name FROM transactions"))
            assertEquals(listOf(listOf("120")), db.rows("SELECT COUNT(*) FROM sqlite_master WHERE type = 'trigger' AND name LIKE 'sync_%'"))
            // Off until paired: nothing recorded.
            db.execSQL("UPDATE transactions SET category = 'Shopping' WHERE id = 1")
            assertEquals(listOf(listOf("0")), db.rows("SELECT COUNT(*) FROM sync_outbox"))
            // On: the update is recorded with the row's key.
            db.execSQL("INSERT INTO sync_state (name, value) VALUES ('capture', '1')")
            db.execSQL("UPDATE transactions SET category = 'Food' WHERE id = 1")
            assertEquals(listOf(listOf("transactions", "1", "upsert")), db.rows("SELECT tbl, local_key, op FROM sync_outbox"))
        }
        Unit
    }

    private companion object {
        const val NAME = "sync-migration-test.db"
    }
}
