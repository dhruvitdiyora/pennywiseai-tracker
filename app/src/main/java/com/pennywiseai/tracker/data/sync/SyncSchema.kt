package com.pennywiseai.tracker.data.sync

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

/**
 * One synced table: its name in the protocol (the backup's `database` key), its SQLite table
 * and the columns that make its local key (docs: pennywise-web-app/docs/sync-protocol.md, Ids).
 */
internal data class SyncTableSpec(val name: String, val sqlTable: String, val keyColumns: List<String> = listOf("id")) {
    /** SQL for this row's local key as text, from the trigger row [row] (`NEW` / `OLD`) or a table alias. */
    fun keySql(row: String): String =
        if (keyColumns.size == 1) "CAST($row.`${keyColumns[0]}` AS TEXT)"
        else keyColumns.joinToString(" || ':' || ") { "$row.`$it`" }
}

/** The protocol's allow-list, parents before children (the order rows are pushed and applied in). */
internal object SyncTables {
    const val PREFERENCES = "preferences"

    val ALL: List<SyncTableSpec> = listOf(
        SyncTableSpec("profiles", "profiles"),
        SyncTableSpec("people", "people"),
        SyncTableSpec("categories", "categories"),
        SyncTableSpec("tags", "tags"),
        SyncTableSpec("cards", "cards"),
        SyncTableSpec("account_balances", "account_balances"),
        SyncTableSpec("subscriptions", "subscriptions"),
        SyncTableSpec("loans", "loans"),
        SyncTableSpec("transaction_groups", "transaction_groups"),
        SyncTableSpec("rules", "transaction_rules"),
        SyncTableSpec("budgets", "budgets"),
        SyncTableSpec("goals", "goals"),
        SyncTableSpec("transactions", "transactions"),
        SyncTableSpec("transaction_splits", "transaction_splits"),
        SyncTableSpec("transaction_tag_cross_refs", "transaction_tag_cross_ref", listOf("transaction_id", "tag_id")),
        SyncTableSpec("rule_applications", "rule_applications"),
        SyncTableSpec("loan_shares", "loan_shares"),
        SyncTableSpec("goal_contributions", "goal_contributions"),
        SyncTableSpec("trip_exclusions", "trip_exclusions", listOf("group_id", "transaction_hash")),
        SyncTableSpec("budget_categories", "budget_categories"),
        SyncTableSpec("budget_month_snapshots", "budget_month_snapshots"),
        SyncTableSpec("budget_category_month_snapshots", "budget_category_month_snapshots"),
        SyncTableSpec("merchant_mappings", "merchant_mappings", listOf("merchant_name")),
        SyncTableSpec("merchant_aliases", "merchant_aliases", listOf("merchant_name")),
        SyncTableSpec("unrecognized_sms", "unrecognized_sms"),
        SyncTableSpec("exchange_rates", "exchange_rates"),
        SyncTableSpec("recurring_transactions", "recurring_transactions"),
        SyncTableSpec("card_spend_goals", "card_spend_goals"),
        SyncTableSpec("reward_hints", "reward_hints"),
        SyncTableSpec("loan_events", "loan_events"),
        // Money back (upstream #1745): each links two transactions, so it goes after them.
        SyncTableSpec("refund_links", "refund_links"),
        // Split groups (fork, schema 77): after people, transactions and loans, which they point at.
        SyncTableSpec("people_groups", "people_groups"),
        SyncTableSpec("people_group_members", "people_group_members", listOf("group_id", "person_id")),
        SyncTableSpec("people_group_bills", "people_group_bills", listOf("transaction_id")),
        SyncTableSpec("borrowed_bills", "borrowed_bills", listOf("transaction_id")),
    )

    private val byName = ALL.associateBy { it.name }

    fun spec(name: String): SyncTableSpec? = byName[name]
}

/**
 * Web sync's tables and outbox triggers, in one guarded, idempotent step: the fork's 76→77
 * migration and a fresh install's create callback both run it, so the two end up the same
 * (checked by SyncSchemaTest). Plain CREATE TABLE / INDEX / TRIGGER … IF NOT EXISTS with a
 * subquery in WHEN: valid on SQLite 3.18 (minSdk 26).
 *
 * Fork rule (docs/database-migrations.md): the call stays in the fork's one step on top of
 * upstream (76→77 now), unchanged; a table added to [SyncTables.ALL] gets its triggers there.
 */
internal object SyncSchema {
    /** The `sync_state` row whose value `1` turns the triggers on (paired, and not muted). */
    const val CAPTURE = "capture"

    // Room's own CREATE statements for the sync entities (77.json), so a migrated database and
    // a fresh one hold byte-identical schema text.
    private val TABLES = listOf(
        "CREATE TABLE IF NOT EXISTS `sync_ids` (`tbl` TEXT NOT NULL, `local_key` TEXT NOT NULL, " +
            "`sync_id` TEXT NOT NULL, PRIMARY KEY(`tbl`, `local_key`))",
        "CREATE UNIQUE INDEX IF NOT EXISTS `index_sync_ids_sync_id` ON `sync_ids` (`sync_id`)",
        "CREATE TABLE IF NOT EXISTS `sync_outbox` (`seq` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
            "`tbl` TEXT NOT NULL, `local_key` TEXT NOT NULL, `op` TEXT NOT NULL, `changed_at` INTEGER NOT NULL)",
        "CREATE INDEX IF NOT EXISTS `index_sync_outbox_tbl_local_key` ON `sync_outbox` (`tbl`, `local_key`)",
        "CREATE TABLE IF NOT EXISTS `sync_state` (`name` TEXT NOT NULL, `value` TEXT, PRIMARY KEY(`name`))",
    )

    // ms since 1970 from julianday: strftime('%s') has whole seconds only.
    private const val NOW_MS = "CAST((julianday('now') - 2440587.5) * 86400000.0 AS INTEGER)"
    private const val CAPTURING = "(SELECT `value` FROM `sync_state` WHERE `name` = '$CAPTURE') = '1'"

    /** Trigger names per table: insert, update, key change (the old key's delete), delete. */
    fun triggerNames(spec: SyncTableSpec): List<String> =
        listOf("ai", "au", "ak", "ad").map { "sync_${spec.sqlTable}_$it" }

    fun triggerSql(spec: SyncTableSpec): List<String> {
        val t = spec.sqlTable
        val (ai, au, ak, ad) = triggerNames(spec)
        fun record(row: String, op: String) =
            "INSERT INTO `sync_outbox` (`tbl`, `local_key`, `op`, `changed_at`) " +
                "VALUES ('${spec.name}', ${spec.keySql(row)}, '$op', $NOW_MS);"
        return listOf(
            "CREATE TRIGGER IF NOT EXISTS `$ai` AFTER INSERT ON `$t` WHEN $CAPTURING " +
                "BEGIN ${record("NEW", "upsert")} END",
            "CREATE TRIGGER IF NOT EXISTS `$au` AFTER UPDATE ON `$t` WHEN $CAPTURING " +
                "BEGIN ${record("NEW", "upsert")} END",
            "CREATE TRIGGER IF NOT EXISTS `$ak` AFTER UPDATE ON `$t` WHEN $CAPTURING " +
                "AND ${spec.keySql("OLD")} IS NOT ${spec.keySql("NEW")} " +
                "BEGIN ${record("OLD", "delete")} END",
            "CREATE TRIGGER IF NOT EXISTS `$ad` AFTER DELETE ON `$t` WHEN $CAPTURING " +
                "BEGIN ${record("OLD", "delete")} END",
        )
    }

    /** The sync tables, and the triggers on each of [tables] (every synced table; a test passes fewer). */
    fun create(db: SQLiteConnection, tables: List<SyncTableSpec> = SyncTables.ALL) {
        TABLES.forEach { db.execSQL(it) }
        tables.forEach { spec -> triggerSql(spec).forEach { db.execSQL(it) } }
    }
}
