package com.pennywiseai.tracker.data.database

import android.content.Context
import androidx.room3.Room
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.sqlite.execSQL
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pennywiseai.tracker.data.database.entity.ReimbursementStatus
import com.pennywiseai.tracker.data.sync.SyncTables
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

/**
 * The fork's 72, 73, 75 and 76 share their numbers with upstream's, so every way in is opened here
 * by the real database with the real migrations: Room checks the migrated tables against the
 * entities, and the stored identity hash is compared with the exported schema's. Fixtures in
 * `fork-schemas` are the fork's old 72, 73, 75 and 76, and the split branch's 75 (fork 75 plus the
 * split tables), kept for this test only. The rows are made up.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class ForkUpgradeTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val schemas = File("schemas/com.pennywiseai.tracker.data.database.PennyWiseDatabase")
    private val forkSchemas = File("src/test/resources/fork-schemas")

    @Before
    fun setUp() {
        context.deleteDatabase(NAME)
        context.getDatabasePath(NAME).parentFile?.mkdirs()
    }

    @After
    fun tearDown() {
        context.deleteDatabase(NAME)
        context.deleteDatabase(EXPORTED)
    }

    @Test
    fun `upstream 71 upgrades`() = upgrades(File(schemas, "71.json"))

    @Test
    fun `upstream 72 upgrades and keeps reimbursements`() = upgrades(
        File(schemas, "72.json"),
        seed = { execSQL("UPDATE transactions SET reimbursement_status = 'PENDING', reimbursed_by_id = 2 WHERE id = 1") },
        reimbursement = ReimbursementStatus.PENDING to 2L,
    )

    @Test
    fun `upstream 73 upgrades and keeps a trip with its exclusion`() = upgrades(
        File(schemas, "73.json"),
        seed = {
            execSQL("UPDATE transactions SET reimbursement_status = 'PENDING', reimbursed_by_id = 2 WHERE id = 1")
            execSQL(
                "UPDATE transaction_groups SET trip_start = '2026-01-01T00:00:00', trip_end = '2026-01-09T00:00:00'",
            )
            execSQL("INSERT INTO trip_exclusions (group_id, transaction_hash) VALUES (1, 'h2')")
        },
        reimbursement = ReimbursementStatus.PENDING to 2L,
        trip = true,
    )

    @Test
    fun `upstream 74 upgrades and keeps a trip with its exclusion`() = upgrades(
        File(schemas, "74.json"),
        seed = {
            execSQL("UPDATE transactions SET reimbursement_status = 'PENDING', reimbursed_by_id = 2 WHERE id = 1")
            execSQL(
                "UPDATE transaction_groups SET trip_start = '2026-01-01T00:00:00', trip_end = '2026-01-09T00:00:00'",
            )
            execSQL("INSERT INTO trip_exclusions (group_id, transaction_hash) VALUES (1, 'h2')")
        },
        reimbursement = ReimbursementStatus.PENDING to 2L,
        trip = true,
    )

    @Test
    fun `upstream 75 upgrades and keeps a trip with its exclusion`() = upgrades(
        File(schemas, "75.json"),
        seed = {
            execSQL("UPDATE transactions SET reimbursement_status = 'PENDING', reimbursed_by_id = 2 WHERE id = 1")
            execSQL(
                "UPDATE transaction_groups SET trip_start = '2026-01-01T00:00:00', trip_end = '2026-01-09T00:00:00'",
            )
            execSQL("INSERT INTO trip_exclusions (group_id, transaction_hash) VALUES (1, 'h2')")
        },
        reimbursement = ReimbursementStatus.PENDING to 2L,
        trip = true,
    )

    @Test
    fun `upstream 76 upgrades and keeps a refund link`() = upgrades(
        File(schemas, "76.json"),
        seed = { seedRefundLink() },
        refundLink = true,
    )

    @Test
    fun `fork 72 upgrades`() = upgrades(
        File(forkSchemas, "fork-72.json"),
        seed = { seedFork72() },
        fork72 = true,
    )

    @Test
    fun `fork 73 upgrades and keeps account options`() = upgrades(
        File(forkSchemas, "fork-73.json"),
        seed = {
            seedFork72()
            execSQL("UPDATE account_balances SET is_hidden = 1, account_group = 'Savings' WHERE id = 1")
        },
        fork72 = true,
        hidden = true,
    )

    @Test
    fun `fork 75 (the real phone's) upgrades, keeps the fork rows and gains upstream 75 and 76`() = upgrades(
        File(forkSchemas, "fork-75.json"),
        seed = {
            seedFork72()
            execSQL("UPDATE transactions SET reimbursement_status = 'PENDING', reimbursed_by_id = 2 WHERE id = 1")
            execSQL("UPDATE account_balances SET is_hidden = 1, account_group = 'Savings' WHERE id = 1")
        },
        reimbursement = ReimbursementStatus.PENDING to 2L,
        fork72 = true,
        hidden = true,
    )

    @Test
    fun `fork 76 (sync builds) upgrades, keeps the fork rows and gains upstream 75 and 76`() = upgrades(
        File(forkSchemas, "fork-76.json"),
        seed = {
            seedFork72()
            execSQL("UPDATE account_balances SET is_hidden = 1, account_group = 'Savings' WHERE id = 1")
            execSQL("INSERT INTO sync_ids (tbl, local_key, sync_id) VALUES ('transactions', '1', 's-1')")
        },
        fork72 = true,
        hidden = true,
    )

    @Test
    fun `split 75 (the split demo build) upgrades and keeps its groups and bills others paid`() = upgrades(
        File(forkSchemas, "split-75.json"),
        seed = {
            seedFork72()
            execSQL("UPDATE account_balances SET is_hidden = 1, account_group = 'Savings' WHERE id = 1")
            seedSplit()
        },
        fork72 = true,
        hidden = true,
        split = true,
    )

    @Test
    fun `a fresh install opens`() = runBlocking {
        val room = open()
        assertEquals(0, room.transactionDao().getAllTransactions().first().size)
        room.close()
        assertIdentity()
    }

    private fun upgrades(
        schema: File,
        seed: SQLiteConnection.() -> Unit = {},
        reimbursement: Pair<ReimbursementStatus, Long>? = null,
        fork72: Boolean = false,
        hidden: Boolean = false,
        trip: Boolean = false,
        refundLink: Boolean = false,
        split: Boolean = false,
    ) = runBlocking {
        create(schema) {
            execSQL(
                "INSERT INTO transactions (id, amount, merchant_name, category, transaction_type, date_time, " +
                    "transaction_hash, is_recurring, created_at, updated_at, currency) VALUES " +
                    "(1, '250.00', 'Example Shop', 'Shopping', 'EXPENSE', '2026-01-02T10:15:30', 'h1', 0, " +
                    "'2026-01-02T10:15:30', '2026-01-02T10:15:30', 'INR'), " +
                    "(2, '90.00', 'Example Pay', 'Income', 'INCOME', '2026-01-03T10:15:30', 'h2', 0, " +
                    "'2026-01-03T10:15:30', '2026-01-03T10:15:30', 'USD')",
            )
            execSQL(
                "INSERT INTO account_balances (id, bank_name, account_last4, balance, timestamp, created_at) " +
                    "VALUES (1, 'Example Bank', '0000', '2500.00', '2026-01-02T10:15:30', '2026-01-02T10:15:30')",
            )
            execSQL(
                "INSERT INTO loans (id, person_name, direction, original_amount, remaining_amount, currency, status, " +
                    "created_at, updated_at) VALUES (1, 'Example', 'LENT', '500', '500', 'INR', 'ACTIVE', " +
                    "'2026-01-02T10:15:30', '2026-01-02T10:15:30')",
            )
            execSQL(
                "INSERT INTO transaction_groups (id, name, created_at, updated_at) " +
                    "VALUES (1, 'Example group', '2026-01-02T10:15:30', '2026-01-02T10:15:30')",
            )
            seed()
        }
        val room = open()
        val rows = room.transactionDao().getAllTransactions().first().associateBy { it.id }
        assertEquals(setOf(1L, 2L), rows.keys)
        assertEquals("250.00", rows.getValue(1).amount.toPlainString())
        assertEquals("USD", rows.getValue(2).currency)
        assertEquals(reimbursement?.first, rows.getValue(1).reimbursementStatus)
        assertEquals(reimbursement?.second, rows.getValue(1).reimbursedById)
        if (fork72) assertEquals("dining", rows.getValue(1).rewardTierId) else assertNull(rows.getValue(1).rewardTierId)
        room.close()
        val db = AndroidSQLiteDriver().open(context.getDatabasePath(NAME).path)
        try {
            assertEquals(listOf("2500.00", "1", if (hidden) "1" else "0", if (hidden) "Savings" else null), db.row(
                "SELECT balance, include_in_net_worth, is_hidden, account_group FROM account_balances",
            ))
            val dates = if (trip) listOf("2026-01-01T00:00:00", "2026-01-09T00:00:00") else listOf(null, null)
            assertEquals(listOf("Example group") + dates, db.row("SELECT name, trip_start, trip_end FROM transaction_groups"))
            assertEquals(listOf(if (trip) "h2" else null), db.row("SELECT MAX(transaction_hash) FROM trip_exclusions"))
            // The people step links the loan; a fork database keeps the person it already had.
            assertEquals(listOf("Example", "1", "1"), db.row(
                "SELECT l.person_name, l.person_id, (SELECT COUNT(*) FROM people) FROM loans l",
            ))
            if (fork72) assertEquals(listOf("u-1"), db.row("SELECT uid FROM loan_events"))
            assertEquals(
                if (refundLink) listOf("1", "2", "40.00", "40.00", "40.00") else listOf(null, null, null, null, null),
                db.row(
                    "SELECT MAX(l.purchase_id), MAX(l.refund_id), MAX(l.amount), " +
                        "(SELECT refunded_total FROM transactions WHERE id = 1), " +
                        "(SELECT refund_linked_total FROM transactions WHERE id = 2) FROM refund_links l",
                ),
            )
            // Upstream 74→75's index, which a fork 75 or 76 never had (also in the structure check below).
            assertEquals(listOf("index_transactions_date_time"), db.row(
                "SELECT name FROM sqlite_master WHERE type = 'index' AND name = 'index_transactions_date_time'",
            ))
            // Web sync's outbox triggers on every synced table, refund links included.
            assertEquals(
                listOf("${4 * SyncTables.ALL.size}"),
                db.row("SELECT COUNT(*) FROM sqlite_master WHERE type = 'trigger' AND name LIKE 'sync_%'"),
            )
            if (schema.name == "fork-76.json") assertEquals(listOf("s-1"), db.row("SELECT sync_id FROM sync_ids"))
            // Split groups and bills others paid: kept from a split 75, empty tables everywhere else.
            assertEquals(
                if (split) listOf("g-1", "Example flat", "1", "1", "1", "1", "80.00", "240.00") else listOf(null, null, "0", "0", "0", null, null, null),
                db.row(
                    "SELECT MAX(g.uid), MAX(g.name), (SELECT COUNT(*) FROM people_group_members), " +
                        "(SELECT COUNT(*) FROM people_group_bills), (SELECT COUNT(*) FROM borrowed_bills), " +
                        "(SELECT MAX(loan_id) FROM borrowed_bills), (SELECT MAX(amount) FROM borrowed_bills), " +
                        "(SELECT MAX(bill_total) FROM borrowed_bills) FROM people_groups g",
                ),
            )
            val migrated = db.structure()
            create(File(schemas, "$SCHEMA_VERSION.json"), EXPORTED) {
                val exported = structure()
                // Every table but Room's and SQLite's own, whichever side has it.
                for (table in exported.keys + migrated.keys) assertEquals(table, exported[table], migrated[table])
            }
        } finally {
            db.close()
        }
        assertIdentity()
    }

    private fun SQLiteConnection.seedRefundLink() {
        execSQL("UPDATE transactions SET refunded_total = '40.00' WHERE id = 1")
        execSQL("UPDATE transactions SET refund_linked_total = '40.00' WHERE id = 2")
        execSQL(
            "INSERT INTO refund_links (id, purchase_id, refund_id, amount, created_at) " +
                "VALUES (1, 1, 2, '40.00', '2026-01-04T10:00:00')",
        )
    }

    private fun SQLiteConnection.seedSplit() {
        execSQL(
            "INSERT INTO people_groups (id, uid, name, created_at, updated_at) " +
                "VALUES (1, 'g-1', 'Example flat', '2026-01-02T10:15:30', '2026-01-02T10:15:30')",
        )
        execSQL("INSERT INTO people_group_members (group_id, person_id) VALUES (1, 1)")
        execSQL("INSERT INTO people_group_bills (transaction_id, group_id) VALUES (1, 1)")
        execSQL("INSERT INTO borrowed_bills (transaction_id, loan_id, amount, bill_total) VALUES (1, 1, '80.00', '240.00')")
    }

    private fun SQLiteConnection.seedFork72() {
        execSQL("UPDATE transactions SET reward_tier_id = 'dining' WHERE id = 1")
        execSQL(
            "INSERT INTO people (id, name, normalized_name, created_at, updated_at) " +
                "VALUES (1, 'Example', 'example', '2026-01-02T10:15:30', '2026-01-02T10:15:30')",
        )
        execSQL("UPDATE loans SET person_id = 1")
        execSQL(
            "INSERT INTO loan_events (uid, subscription_id, date, type, amount, created_at) " +
                "VALUES ('u-1', 1, '2026-01-05', 'PREPAYMENT', '10000', '2026-01-05T10:00:00')",
        )
    }

    private fun open(): PennyWiseDatabase =
        Room.databaseBuilder(context, PennyWiseDatabase::class.java, NAME)
            .setDriver(AndroidSQLiteDriver())
            .addMigrations(*PennyWiseMigrations.ALL_MIGRATIONS)
            .build()

    /** A database file as [schema] describes it: its tables, indices, identity and version. */
    private fun create(schema: File, name: String = NAME, rows: SQLiteConnection.() -> Unit) {
        val database = Json.parseToJsonElement(schema.readText()).jsonObject.getValue("database").jsonObject
        val db = AndroidSQLiteDriver().open(context.getDatabasePath(name).path)
        try {
            for (entity in database.getValue("entities").jsonArray.map { it.jsonObject }) {
                val table = entity.getValue("tableName").jsonPrimitive.content
                fun sql(element: kotlinx.serialization.json.JsonObject) =
                    element.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", table)
                db.execSQL(sql(entity))
                entity["indices"]?.jsonArray?.forEach { db.execSQL(sql(it.jsonObject)) }
            }
            database.getValue("setupQueries").jsonArray.forEach { db.execSQL(it.jsonPrimitive.content) }
            db.execSQL("PRAGMA user_version = ${database.getValue("version").jsonPrimitive.content}")
            rows(db)
        } finally {
            db.close()
        }
    }

    private fun assertIdentity() {
        val exported = Json.parseToJsonElement(File(schemas, "$SCHEMA_VERSION.json").readText())
            .jsonObject.getValue("database").jsonObject.getValue("identityHash").jsonPrimitive.content
        val db = AndroidSQLiteDriver().open(context.getDatabasePath(NAME).path)
        try {
            assertEquals(listOf(exported), db.row("SELECT identity_hash FROM room_master_table WHERE id = 42"))
            assertEquals(listOf("$SCHEMA_VERSION"), db.row("PRAGMA user_version"))
        } finally {
            db.close()
        }
    }

    /** Each table's columns, indices and foreign keys; ADD COLUMN may differ in order only. */
    private fun SQLiteConnection.structure(): Map<String, Set<List<String?>>> =
        rows(
            "SELECT name FROM sqlite_master WHERE type = 'table' " +
                "AND name NOT LIKE 'sqlite_%' AND name NOT IN ('android_metadata', 'room_master_table')",
        ).associate { (name) ->
            val table = name!!
            val columns = rows("PRAGMA table_info(`$table`)").map { listOf("column") + it.drop(1) }
            val indices = rows("PRAGMA index_list(`$table`)").map { index ->
                val on = rows("PRAGMA index_xinfo(`${index[1]}`)").map { it.drop(2).joinToString() }
                listOf("index", index[1], index[2]) + on
            }
            val keys = rows("PRAGMA foreign_key_list(`$table`)").map { listOf("foreign key") + it.drop(1) }
            table to (columns + indices + keys).toSet()
        }

    private fun SQLiteConnection.rows(sql: String): List<List<String?>> = prepare(sql).use { stmt ->
        buildList { while (stmt.step()) add(List(stmt.getColumnCount()) { if (stmt.isNull(it)) null else stmt.getText(it) }) }
    }

    private fun SQLiteConnection.row(sql: String): List<String?> = prepare(sql).use { stmt ->
        check(stmt.step()) { "no row: $sql" }
        List(stmt.getColumnCount()) { if (stmt.isNull(it)) null else stmt.getText(it) }
    }

    private companion object {
        const val NAME = "fork-upgrade-test.db"
        const val EXPORTED = "fork-upgrade-test-exported.db"
    }
}
