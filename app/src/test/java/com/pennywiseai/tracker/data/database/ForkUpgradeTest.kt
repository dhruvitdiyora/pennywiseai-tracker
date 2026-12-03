package com.pennywiseai.tracker.data.database

import android.content.Context
import androidx.room3.Room
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.sqlite.execSQL
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pennywiseai.tracker.data.database.entity.ReimbursementStatus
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
 * The fork's 72 and 73 share their numbers with upstream's, so every way in is opened here by
 * the real database with the real migrations: Room checks the migrated tables against the
 * entities, and the stored identity hash is compared with the exported schema's. Fixtures in
 * `fork-schemas` are the fork's old 72 and 73, kept for this test only.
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
            // The people step links the loan; a fork database keeps the person it already had.
            assertEquals(listOf("Example", "1", "1"), db.row(
                "SELECT l.person_name, l.person_id, (SELECT COUNT(*) FROM people) FROM loans l",
            ))
            if (fork72) assertEquals(listOf("u-1"), db.row("SELECT uid FROM loan_events"))
        } finally {
            db.close()
        }
        assertIdentity()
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
    private fun create(schema: File, rows: SQLiteConnection.() -> Unit) {
        val database = Json.parseToJsonElement(schema.readText()).jsonObject.getValue("database").jsonObject
        val db = AndroidSQLiteDriver().open(context.getDatabasePath(NAME).path)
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

    private fun SQLiteConnection.row(sql: String): List<String?> = prepare(sql).use { stmt ->
        check(stmt.step()) { "no row: $sql" }
        List(stmt.getColumnCount()) { if (stmt.isNull(it)) null else stmt.getText(it) }
    }

    private companion object {
        const val NAME = "fork-upgrade-test.db"
    }
}
