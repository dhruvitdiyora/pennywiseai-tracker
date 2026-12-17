package com.pennywiseai.tracker.data.sync

import androidx.room3.PooledConnection
import androidx.room3.useWriterConnection
import com.pennywiseai.tracker.data.database.PennyWiseDatabase
import java.security.MessageDigest

/** What a phone holds of its own besides transactions, as the takeover sheet names it. */
enum class PhoneDataKind { ACCOUNTS, LOANS, PEOPLE, BUDGETS, GOALS, CATEGORIES, TRASH, OTHER }

/**
 * What this phone holds in the synced tables beyond what a new install makes (the built-in
 * categories and the two starting profiles): [transactions] not in the trash, and the [kinds] of
 * everything else. Exchange rates and unread bank texts don't count: the app fetches and rescans
 * those by itself.
 */
internal data class PhoneData(val transactions: Int, val kinds: Set<PhoneDataKind>) {
    val any: Boolean get() = transactions > 0 || kinds.isNotEmpty()

    internal companion object {
        val NONE = PhoneData(0, emptySet())

        private val NOT_COUNTED = setOf("exchange_rates", "unrecognized_sms")

        /** Rows a new install has, which aren't the person's own. */
        private val FRESH = mapOf(
            "categories" to "is_system = 0",
            "profiles" to "id NOT IN (1, 2)",
        )

        private val KIND = mapOf(
            "account_balances" to PhoneDataKind.ACCOUNTS,
            "cards" to PhoneDataKind.ACCOUNTS,
            "loans" to PhoneDataKind.LOANS,
            "loan_events" to PhoneDataKind.LOANS,
            "loan_shares" to PhoneDataKind.LOANS,
            "people" to PhoneDataKind.PEOPLE,
            "people_groups" to PhoneDataKind.PEOPLE,
            "people_group_members" to PhoneDataKind.PEOPLE,
            "people_group_bills" to PhoneDataKind.PEOPLE,
            "borrowed_bills" to PhoneDataKind.PEOPLE,
            "budgets" to PhoneDataKind.BUDGETS,
            "budget_categories" to PhoneDataKind.BUDGETS,
            "budget_month_snapshots" to PhoneDataKind.BUDGETS,
            "budget_category_month_snapshots" to PhoneDataKind.BUDGETS,
            "goals" to PhoneDataKind.GOALS,
            "goal_contributions" to PhoneDataKind.GOALS,
            "card_spend_goals" to PhoneDataKind.GOALS,
            "categories" to PhoneDataKind.CATEGORIES,
        )

        suspend fun of(database: PennyWiseDatabase): PhoneData = database.useWriterConnection { c ->
            var transactions = 0
            val kinds = sortedSetOf<PhoneDataKind>()
            for (spec in SyncTables.ALL) {
                if (spec.name in NOT_COUNTED) continue
                if (spec.name == "transactions") {
                    transactions = c.long("SELECT COUNT(*) FROM transactions WHERE is_deleted = 0").toInt()
                    if (c.long("SELECT COUNT(*) FROM transactions WHERE is_deleted = 1") > 0) kinds += PhoneDataKind.TRASH
                    continue
                }
                val where = FRESH[spec.name]?.let { " WHERE $it" }.orEmpty()
                if (c.long("SELECT EXISTS (SELECT 1 FROM `${spec.sqlTable}`$where)") > 0) kinds += KIND[spec.name] ?: PhoneDataKind.OTHER
            }
            PhoneData(transactions, kinds)
        }

        private suspend fun PooledConnection.long(sql: String): Long = usePrepared(sql) { it.step(); it.getLong(0) }
    }
}

/** How many of the oldest transactions go in the sign-in's sample (the site reads at most 50). */
internal const val SAMPLE_SIZE = 50

/** A transaction hash without the prefixes a delete (DELETED_<id>_) or a merged restore (MERGED_) puts on it. */
internal fun plainHash(hash: String): String {
    var h = hash
    while (true) {
        val next = h.replaceFirst(DELETED_PREFIX, "").removePrefix("MERGED_")
        if (next == h) return h
        h = next
    }
}

private val DELETED_PREFIX = Regex("^DELETED_\\d+_")

/**
 * This phone's oldest transactions, live or in the trash, as the sign-in sends them: each id with
 * the sha256 of its [plainHash], never the hash, an amount or SMS text. The site compares them with
 * an import's rows to tell whether that import is this phone's own backup (protocol, One phone).
 * Oldest first, because those were there when any earlier backup was made: ids are never reused.
 */
internal suspend fun phoneSample(database: PennyWiseDatabase): List<SampleItem> = database.useWriterConnection { c ->
    c.usePrepared("SELECT id, transaction_hash FROM transactions ORDER BY id LIMIT $SAMPLE_SIZE") { st ->
        buildList {
            while (st.step()) add(SampleItem(st.getLong(0), sha256Hex(plainHash(st.getText(1)))))
        }
    }
}

private fun sha256Hex(text: String): String =
    MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }

/**
 * A digest of every synced row this phone holds (exchange rates aside, which the app refreshes by
 * itself): equal digests mean nothing was added, changed or removed in between. A replace compares
 * it with the one taken with the backup, so what was typed after the backup isn't wiped unsaved.
 */
internal suspend fun PooledConnection.syncFingerprint(): String {
    val md = MessageDigest.getInstance("SHA-256")
    for (spec in SyncTables.ALL) {
        if (spec.name == "exchange_rates") continue
        md.update("\u0001${spec.name}".toByteArray(Charsets.UTF_8))
        val order = spec.keyColumns.joinToString(", ") { "`$it`" }
        usePrepared("SELECT * FROM `${spec.sqlTable}` ORDER BY $order") { st ->
            val columns = st.getColumnCount()
            while (st.step()) {
                md.update(ROW)
                for (i in 0 until columns) {
                    if (st.isNull(i)) md.update(NULL) else md.update((st.getText(i) + "\u0000").toByteArray(Charsets.UTF_8))
                }
            }
        }
    }
    return md.digest().joinToString("") { "%02x".format(it) }
}

internal suspend fun syncFingerprint(database: PennyWiseDatabase): String = database.useWriterConnection { it.syncFingerprint() }

private val ROW = byteArrayOf(2)
private val NULL = byteArrayOf(3)

/** A backup saved and read back, and the [fingerprint] of the rows it holds. */
internal data class CheckedBackup(val saved: SavedBackup, val fingerprint: String)

/**
 * Saves a backup with [backups] while nothing changes: should a row change during the save, the
 * file may hold half of it, so it is saved again (a few times at most). Null when it can't be saved.
 */
internal suspend fun saveCheckedBackup(database: PennyWiseDatabase, backups: TakeoverBackup): CheckedBackup? {
    repeat(BACKUP_TRIES) {
        val before = syncFingerprint(database)
        val saved = backups.save() ?: return null
        if (syncFingerprint(database) == before) return CheckedBackup(saved, before)
    }
    return null
}

private const val BACKUP_TRIES = 3
