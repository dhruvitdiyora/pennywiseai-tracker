package com.pennywiseai.tracker.data.sync

import android.content.Context
import androidx.room3.Room
import androidx.room3.useWriterConnection
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.sqlite.execSQL
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pennywiseai.tracker.data.database.PennyWiseDatabase
import com.pennywiseai.tracker.data.database.PennyWiseMigrations
import com.pennywiseai.tracker.data.database.SCHEMA_VERSION
import com.pennywiseai.tracker.di.DatabaseCallback
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

/**
 * Web sync's schema, in the fork's step 76 → 77: from upstream's 76 and from the fork's own old 76
 * (sync builds, which already had the sync tables) it keeps the rows and ends with the same sync
 * tables, indices and triggers as a fresh install, and the triggers record every allow-listed table's insert,
 * update and delete in the outbox — and nothing while sync is off or muted.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class SyncSchemaTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val schemas = File("schemas/com.pennywiseai.tracker.data.database.PennyWiseDatabase")

    @Before
    fun setUp() {
        listOf(MIGRATED, FRESH).forEach { context.deleteDatabase(it) }
        context.getDatabasePath(MIGRATED).parentFile?.mkdirs()
    }

    @After
    fun tearDown() = listOf(MIGRATED, FRESH).forEach { context.deleteDatabase(it) }

    @Test
    fun `upstream 76 upgrades to 77 with the same sync schema as a fresh install`() = runBlocking {
        assertEquals(77, SCHEMA_VERSION)
        createFrom(File(schemas, "76.json"), MIGRATED) {
            execSQL(
                "INSERT INTO transactions (id, amount, merchant_name, category, transaction_type, date_time, " +
                    "transaction_hash, is_recurring, created_at, updated_at, currency) VALUES " +
                    "(1, '250.00', 'Example Shop', 'Shopping', 'EXPENSE', '2026-01-02T10:15:30', 'h1', 0, " +
                    "'2026-01-02T10:15:30', '2026-01-02T10:15:30', 'INR')",
            )
        }
        val migrated = open(MIGRATED)
        assertEquals("Example Shop", migrated.transactionDao().getAllTransactions().first().single().merchantName)
        val migratedSchema = migrated.useWriterConnection { it.usePrepared(SYNC_OBJECTS) { st -> st.rows() } }
        val version = migrated.useWriterConnection { it.usePrepared("PRAGMA user_version") { st -> st.step(); st.getLong(0) } }
        migrated.close()

        val fresh = open(FRESH, callback = true)
        fresh.transactionDao().getAllTransactions().first()
        val freshSchema = fresh.useWriterConnection { it.usePrepared(SYNC_OBJECTS) { st -> st.rows() } }
        fresh.close()

        assertEquals(77L, version)
        // 3 tables, 2 indices, 4 triggers on each of the 35 tables.
        assertEquals(3 + 2 + 4 * SyncTables.ALL.size, freshSchema.size)
        assertEquals(freshSchema, migratedSchema)
    }

    @Test
    fun `the fork's old 76 upgrades to 77, keeps its sync state and gains refund links' and split's triggers`() = runBlocking {
        createFrom(File("src/test/resources/fork-schemas/fork-76.json"), MIGRATED) {
            // The old 76's own step: sync tables and the triggers of every table it synced.
            SyncSchema.create(this, SyncTables.ALL.filter { it.name !in NEW_IN_77 })
            execSQL(
                "INSERT INTO transactions (id, amount, merchant_name, category, transaction_type, date_time, " +
                    "transaction_hash, is_recurring, created_at, updated_at, currency) VALUES " +
                    "(1, '250.00', 'Example Shop', 'Shopping', 'EXPENSE', '2026-01-02T10:15:30', 'h1', 0, " +
                    "'2026-01-02T10:15:30', '2026-01-02T10:15:30', 'INR')",
            )
            execSQL("INSERT INTO sync_ids (tbl, local_key, sync_id) VALUES ('transactions', '1', 's-1')")
            execSQL("INSERT INTO sync_state (name, value) VALUES ('capture', '1')")
        }
        val migrated = open(MIGRATED)
        assertEquals("Example Shop", migrated.transactionDao().getAllTransactions().first().single().merchantName)
        val migratedSchema = migrated.useWriterConnection { it.usePrepared(SYNC_OBJECTS) { st -> st.rows() } }
        val kept = migrated.useWriterConnection { t ->
            t.usePrepared("SELECT (SELECT sync_id FROM sync_ids), (SELECT value FROM sync_state WHERE name = 'capture')") { st ->
                st.rows().single()
            }
        }
        migrated.close()

        val fresh = open(FRESH, callback = true)
        fresh.transactionDao().getAllTransactions().first()
        val freshSchema = fresh.useWriterConnection { it.usePrepared(SYNC_OBJECTS) { st -> st.rows() } }
        fresh.close()

        assertEquals(listOf("s-1", "1"), kept)
        assertEquals(freshSchema, migratedSchema)
        assertTrue(migratedSchema.any { it[1] == "sync_refund_links_ai" })
        assertTrue(migratedSchema.any { it[1] == "sync_people_group_members_ai" })
        assertTrue(migratedSchema.any { it[1] == "sync_borrowed_bills_ad" })
    }

    @Test
    fun `the step runs twice without harm`() = runBlocking {
        val db = open(FRESH, callback = true)
        db.useWriterConnection { it.usePrepared("SELECT 1") { st -> st.step() } }
        db.close()
        val raw = AndroidSQLiteDriver().open(context.getDatabasePath(FRESH).path)
        try {
            PennyWiseMigrations.forkSync(raw)
        } finally {
            raw.close()
        }
    }

    @Test
    fun `triggers record insert, update and delete on every synced table`() = runBlocking {
        val db = open(FRESH, callback = true)
        val rows = RowMaker(File(schemas, "$SCHEMA_VERSION.json"))
        db.useWriterConnection { t ->
            clearSeeds(t)
            t.usePrepared("INSERT INTO sync_state (name, value) VALUES ('capture', '1')") { it.step() }
            // Parents first, so the foreign keys hold.
            SyncTables.ALL.forEach { spec -> t.usePrepared(rows.insert(spec.sqlTable)) { it.step() } }
        }
        assertEquals(SyncTables.ALL.map { Triple(it.name, rows.key(it), "upsert") }, outbox(db))

        clearOutbox(db)
        db.useWriterConnection { t ->
            SyncTables.ALL.forEach { spec ->
                val col = spec.keyColumns.first()
                t.usePrepared("UPDATE `${spec.sqlTable}` SET `$col` = `$col`") { it.step() }
            }
        }
        assertEquals(SyncTables.ALL.map { Triple(it.name, rows.key(it), "upsert") }, outbox(db))

        clearOutbox(db)
        // Children first, so no cascade records a child twice.
        db.useWriterConnection { t ->
            SyncTables.ALL.reversed().forEach { spec -> t.usePrepared("DELETE FROM `${spec.sqlTable}`") { it.step() } }
        }
        assertEquals(SyncTables.ALL.reversed().map { Triple(it.name, rows.key(it), "delete") }, outbox(db))
        db.close()
    }

    @Test
    fun `a key change records the old key's delete`() = runBlocking {
        val db = open(FRESH, callback = true)
        db.useWriterConnection { t ->
            clearSeeds(t)
            t.usePrepared("INSERT INTO sync_state (name, value) VALUES ('capture', '1')") { it.step() }
            t.usePrepared(
                "INSERT INTO merchant_mappings (merchant_name, category, created_at, updated_at) " +
                    "VALUES ('Old name', 'Food', '2026-01-01T00:00:00', '2026-01-01T00:00:00')",
            ) { it.step() }
            t.usePrepared("UPDATE merchant_mappings SET merchant_name = 'New name'") { it.step() }
        }
        // SQLite doesn't promise an order between two triggers on one statement; keys coalesce apart.
        val recorded = outbox(db)
        assertEquals(Triple("merchant_mappings", "Old name", "upsert"), recorded.first())
        assertEquals(
            setOf(Triple("merchant_mappings", "New name", "upsert"), Triple("merchant_mappings", "Old name", "delete")),
            recorded.drop(1).toSet(),
        )
        assertEquals(3, recorded.size)
        db.close()
    }

    @Test
    fun `nothing is recorded while sync is off or muted`() = runBlocking {
        val db = open(FRESH, callback = true)
        val rows = RowMaker(File(schemas, "$SCHEMA_VERSION.json"))
        // Off: no capture row at all (never paired).
        db.useWriterConnection { t -> clearSeeds(t); t.usePrepared(rows.insert("categories")) { it.step() } }
        // Muted: paired, but writing pulled rows.
        db.useWriterConnection { t ->
            t.usePrepared("INSERT INTO sync_state (name, value) VALUES ('capture', '0')") { it.step() }
            t.usePrepared("UPDATE categories SET name = 'Other'") { it.step() }
            t.usePrepared("DELETE FROM categories") { it.step() }
        }
        assertEquals(emptyList<Triple<String, String, String>>(), outbox(db))
        db.close()
    }

    @Test
    fun `changed_at is the time of the change in milliseconds`() = runBlocking {
        val db = open(FRESH, callback = true)
        val before = System.currentTimeMillis()
        db.useWriterConnection { t ->
            clearSeeds(t)
            t.usePrepared("INSERT INTO sync_state (name, value) VALUES ('capture', '1')") { it.step() }
            t.usePrepared(RowMaker(File(schemas, "$SCHEMA_VERSION.json")).insert("tags")) { it.step() }
        }
        val at = db.useWriterConnection { t -> t.usePrepared("SELECT changed_at FROM sync_outbox") { it.step(); it.getLong(0) } }
        assertTrue("$at not within the test's time", at in (before - 1_000)..(System.currentTimeMillis() + 1_000))
        db.close()
    }

    private fun open(name: String, callback: Boolean = false): PennyWiseDatabase =
        Room.databaseBuilder(context, PennyWiseDatabase::class.java, name)
            .setDriver(AndroidSQLiteDriver())
            .addMigrations(*PennyWiseMigrations.ALL_MIGRATIONS)
            .apply { if (callback) addCallback(DatabaseCallback()) }
            .build()

    private suspend fun outbox(db: PennyWiseDatabase): List<Triple<String, String, String>> =
        db.useWriterConnection { t ->
            t.usePrepared("SELECT tbl, local_key, op FROM sync_outbox ORDER BY seq") { st ->
                buildList { while (st.step()) add(Triple(st.getText(0), st.getText(1), st.getText(2))) }
            }
        }

    /** The create callback's default categories and profiles, which would hold ids 1. */
    private suspend fun clearSeeds(t: androidx.room3.Transactor) {
        t.usePrepared("DELETE FROM categories") { it.step() }
        t.usePrepared("DELETE FROM profiles") { it.step() }
    }

    private suspend fun clearOutbox(db: PennyWiseDatabase) =
        db.useWriterConnection { t -> t.usePrepared("DELETE FROM sync_outbox") { it.step() } }

    /** A database file as [schema] describes it (tables, indices, identity, version), then [rows]. */
    private fun createFrom(schema: File, name: String, rows: SQLiteConnection.() -> Unit) {
        val database = Json.parseToJsonElement(schema.readText()).jsonObject.getValue("database").jsonObject
        val db = AndroidSQLiteDriver().open(context.getDatabasePath(name).path)
        try {
            for (entity in database.getValue("entities").jsonArray.map { it.jsonObject }) {
                val table = entity.getValue("tableName").jsonPrimitive.content
                fun sql(element: JsonObject) =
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

    private fun androidx.sqlite.SQLiteStatement.rows(): List<List<String?>> = buildList {
        while (step()) add(List(getColumnCount()) { if (isNull(it)) null else getText(it) })
    }

    private companion object {
        const val MIGRATED = "sync-schema-migrated.db"
        const val FRESH = "sync-schema-fresh.db"

        /** Synced from 77 on: the old fork 76 had no triggers on these (and no split tables). */
        val NEW_IN_77 = setOf("refund_links", "people_groups", "people_group_members", "people_group_bills", "borrowed_bills")
        const val SYNC_OBJECTS = "SELECT type, name, tbl_name, sql FROM sqlite_master " +
            "WHERE name LIKE 'sync%' OR name LIKE 'index_sync%' ORDER BY type, name"
    }
}

/**
 * One made-up row per table, from the exported schema: every NOT NULL column without a default
 * gets 1 (text '1'), so foreign keys point at each parent's row 1 and keys come out as `1` or `1:1`.
 */
internal class RowMaker(schema: File) {
    private val entities = Json.parseToJsonElement(schema.readText()).jsonObject.getValue("database").jsonObject
        .getValue("entities").jsonArray.map { it.jsonObject }
        .associateBy { it.getValue("tableName").jsonPrimitive.content }

    fun insert(table: String): String {
        val fields = entities.getValue(table).getValue("fields").jsonArray.map { it.jsonObject }
        val needed = fields.filter {
            it["notNull"]?.jsonPrimitive?.boolean == true && it["defaultValue"] == null
        }
        val columns = needed.joinToString { "`${it.getValue("columnName").jsonPrimitive.content}`" }
        val values = needed.joinToString { if (it.getValue("affinity").jsonPrimitive.content == "TEXT") "'1'" else "1" }
        return "INSERT INTO `$table` ($columns) VALUES ($values)"
    }

    fun key(spec: SyncTableSpec): String = spec.keyColumns.joinToString(":") { "1" }
}
