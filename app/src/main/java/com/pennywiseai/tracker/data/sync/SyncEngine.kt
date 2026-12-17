package com.pennywiseai.tracker.data.sync

import android.util.Log
import androidx.room3.PooledConnection
import androidx.room3.useWriterConnection
import androidx.room3.withWriteTransaction
import com.pennywiseai.tracker.BuildConfig
import com.pennywiseai.tracker.data.database.PennyWiseDatabase
import com.pennywiseai.tracker.data.database.SCHEMA_VERSION
import com.pennywiseai.tracker.data.database.dao.SyncDao
import com.pennywiseai.tracker.data.database.entity.CategoryEntity
import com.pennywiseai.tracker.data.database.entity.RefundLinkEntity
import com.pennywiseai.tracker.data.database.entity.SyncIdEntity
import com.pennywiseai.tracker.data.database.entity.SyncOutboxEntity
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.repository.AccountBalanceRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.security.MessageDigest
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

/** Names of the `sync_state` rows. */
internal object SyncState {
    const val URL = "url"
    const val DEVICE_ID = "device_id"
    const val DEVICE_NAME = "device_name"
    const val STATUS = "status"
    const val CURSOR = "cursor"
    const val FULL_RESYNC = "full_resync"
    const val LAST_SYNC = "last_sync_at"
    const val LAST_PULL = "last_pull_at"
    const val LAST_ERROR = "last_error"
    const val PREFS_HASH = "prefs_hash"
    const val ORPHANS = "orphans"
    const val KEPT = "kept"
    const val PAIRED_AT = "paired_at"
    const val ACCOUNT_EMAIL = "account_email"
    const val SIGN_IN_METHOD = "sign_in_method"

    /** "1" from a sign-in that takes the account's data until the replace is done (protocol, One phone). */
    const val REPLACE = "replace"

    /** Rows of the account downloaded so far, while replacing. */
    const val REPLACE_PROGRESS = "replace_progress"

    /** Transactions this phone holds after a replace, until the person has read that it is done. */
    const val REPLACE_DONE = "replace_done"

    /** Where the backup of this phone's own data was saved before the replace. */
    const val BACKUP_LOCATION = "backup_location"

    /** The phone that took over from this one (a `replaced` 401). */
    const val REPLACED_BY = "replaced_by"

    /** [syncFingerprint] of this phone's rows when the backup before the replace was saved (or, with nothing to save, at sign-in). */
    const val BACKUP_FINGERPRINT = "backup_fingerprint"

    /** "1" from the replace's commit until the step after it (widgets, SMS rescan) has been started. */
    const val AFTER_REPLACE = "after_replace"

    /** The account's settings, kept with the replace's commit until they are applied here. */
    const val REPLACE_PREFS = "replace_prefs"

    /** The account's rows a replace couldn't write here (left on the website), until the person closes the note. */
    const val REPLACE_SKIPPED = "replace_skipped"

    const val PAIRED = "paired"
    const val REVOKED = "revoked"
}

/**
 * Keeps this phone and the web app in step (pennywise-web-app/docs/sync-protocol.md).
 *
 * A run pushes the outbox (many changes of one row go up once, as the row is now), then pulls
 * from the stored cursor and writes the pulled rows with the triggers muted, so they don't
 * bounce back. Each push says how far this phone has read (`seenRev`), so the server can tell an
 * edit of what it sent from one that crosses it. The first run after pairing, a restore or a
 * `cursor_ahead` is a full sync: it matches what the server already holds by local key, gives
 * every other row its seed id, and pushes everything. One run at a time.
 */
@Singleton
internal class SyncEngine(
    private val database: PennyWiseDatabase,
    private val api: SyncApi,
    private val tokens: SyncTokenStore,
    private val preferences: SyncPreferences,
    private val clock: SyncClock,
    private val appVersion: String,
    private val balances: AccountBalanceRepository,
    /** Saves this phone's data again when it changed after the backup a replace was signed in with. */
    private val backups: TakeoverBackup = TakeoverBackup { null },
) {
    @Inject constructor(
        database: PennyWiseDatabase,
        api: SyncApi,
        tokens: SyncTokenStore,
        preferences: SyncPreferences,
        balances: AccountBalanceRepository,
        backups: TakeoverBackup,
    ) : this(database, api, tokens, preferences, SyncClock.System, BuildConfig.VERSION_NAME, balances, backups)

    enum class Reason { CHANGES, APP_OPEN, PERIODIC, MANUAL }

    sealed interface Outcome {
        data object NotPaired : Outcome
        data object Revoked : Outcome
        /** Nothing changed here and no pull was due: no network was used. */
        data object Idle : Outcome
        data class Synced(val pushed: Int, val pulled: Int) : Outcome

        /** This phone took the account's data (protocol, One phone); [transactions] it holds now. */
        data class Replaced(val transactions: Int) : Outcome
        data class Retry(val code: String) : Outcome
        data class Failed(val code: String) : Outcome
    }

    private val dao: SyncDao get() = database.syncDao()
    private val mutex = Mutex()

    /** Tests only: runs between the replace's backup check and its transaction, where the person may still type. */
    internal var beforeReplaceTransaction: (suspend () -> Unit)? = null

    // Per run.
    private var pushed = 0
    private var pulled = 0
    private var rejected = 0

    /** The rev up to which this phone has written what the server holds; null until this run knows. */
    private var seenRev: Long? = null

    /** A full sync is matching and pushing everything. */
    private var full = false

    /**
     * Sync ids of the rows whose pulled version wasn't written here: this phone keeps its own (a
     * newer edit) or couldn't write it. [seenRev] isn't true of them, so they go up without it and
     * the server can still log the version they replace. Stored, as the push may be a later run's;
     * a full sync works it out again.
     */
    private val kept = mutableSetOf<String>()

    /** Pulled transactions, and both ends of pulled money-back links, until [settleMoneyBack]; a failed run keeps them. */
    private val pulledTransactions = mutableSetOf<Long>()
    private val pulledLinkEnds = mutableSetOf<Long>()

    /** A pulled change touched a transaction or a balance row; kept like the sets above. */
    private var pulledMoney = false

    suspend fun run(reason: Reason): Outcome = mutex.withLock {
        val url = dao.state(SyncState.URL) ?: return@withLock Outcome.NotPaired
        if (dao.state(SyncState.STATUS) == SyncState.REVOKED) return@withLock Outcome.Revoked
        val token = tokens.get() ?: return@withLock revoke("token_lost")
        pushed = 0
        pulled = 0
        rejected = 0
        full = false
        seenRev = dao.state(SyncState.CURSOR)?.toLongOrNull()
        kept.clear()
        dao.state(SyncState.KEPT)?.split(",")?.let { kept += it }
        try {
            // A replace that committed before the app stopped: its settings first, before anything of this phone's goes up.
            if (dao.state(SyncState.REPLACE) != "1") applyReplacePrefs()
            if (dao.state(SyncState.REPLACE) == "1") {
                // Nothing goes up before the replace is done: it runs first, then a usual run.
                val transactions = replaceSync(url, token)
                // Only a finished replace goes on to a usual run; otherwise this phone's data stays as it was.
                check(dao.state(SyncState.REPLACE) != "1") { "replace not finished" }
                incremental(url, token, Reason.MANUAL)
                dao.setState(SyncState.LAST_SYNC, clock.nowMillis().toString())
                if (rejected > 0) dao.setState(SyncState.LAST_ERROR, "rejected:$rejected") else dao.clearState(SyncState.LAST_ERROR)
                return@withLock Outcome.Replaced(transactions)
            }
            val needsFull = dao.state(SyncState.FULL_RESYNC) == "1" || dao.state(SyncState.CURSOR) == null
            val worked = if (needsFull) {
                fullSync(url, token)
                true
            } else {
                incremental(url, token, reason)
            }
            if (!worked) return@withLock Outcome.Idle
            dao.setState(SyncState.LAST_SYNC, clock.nowMillis().toString())
            if (rejected > 0) dao.setState(SyncState.LAST_ERROR, "rejected:$rejected") else dao.clearState(SyncState.LAST_ERROR)
            Outcome.Synced(pushed, pulled)
        } catch (e: SyncException) {
            when (e.kind) {
                SyncException.Kind.UNAUTHORIZED -> revoke(e.code, replacedBy(e))
                SyncException.Kind.FATAL -> {
                    dao.setState(SyncState.LAST_ERROR, e.code)
                    Outcome.Failed(e.code)
                }
                else -> {
                    dao.setState(SyncState.LAST_ERROR, e.code)
                    Outcome.Retry(e.code)
                }
            }
        }
    }

    /**
     * The step after a replace (widgets, the SMS rescan) is still to do: [start] it, and only then
     * does the stored mark go. So a run that fails after the replace's commit (no connection), or
     * an app killed there, leaves it for the next run, whatever that run's outcome. True when it ran.
     */
    suspend fun followUpReplace(start: suspend () -> Unit): Boolean {
        if (dao.state(SyncState.AFTER_REPLACE) != "1") return false
        start()
        dao.clearState(SyncState.AFTER_REPLACE)
        return true
    }

    /**
     * The site turned this phone's token away outside a run (the change history's 401): stop
     * syncing as a run's 401 does, so the Sync screen asks to sign in again.
     */
    suspend fun signedOutBySite(e: SyncException? = null) {
        mutex.withLock {
            if (dao.state(SyncState.URL) != null && dao.state(SyncState.STATUS) == SyncState.PAIRED) {
                revoke(e?.code ?: "unauthorized", e?.let { replacedBy(it) })
            }
        }
    }

    /** The phone named in a `replaced` 401 (another phone signed in to the account). */
    private fun replacedBy(e: SyncException): String? =
        if (e.code != "replaced") null
        else ((e.details?.get("by") as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.take(60)?.ifEmpty { null } ?: "")

    private suspend fun revoke(code: String, replacedBy: String? = null): Outcome {
        // An older site's 401 says nothing more: "unauthorized", as before.
        val known = if (code == "replaced") code else "unauthorized"
        replacedBy?.let { dao.setState(SyncState.REPLACED_BY, it) }
        dao.setState(SyncState.STATUS, SyncState.REVOKED)
        dao.setState(SyncSchema.CAPTURE, "0")
        dao.setState(SyncState.LAST_ERROR, if (code == "token_lost") code else known)
        tokens.clear()
        return Outcome.Revoked
    }

    // ── incremental ──

    private suspend fun incremental(url: String, token: String, reason: Reason): Boolean {
        val prefs = preferencesChange()
        val swept = sweep()
        val outbox = dao.maxOutboxSeq() > 0
        val lastPull = dao.state(SyncState.LAST_PULL)?.toLongOrNull() ?: 0L
        val pullDue = when (reason) {
            Reason.MANUAL, Reason.PERIODIC -> true
            Reason.APP_OPEN -> clock.nowMillis() - lastPull >= APP_OPEN_PULL_AFTER_MS
            Reason.CHANGES -> false
        }
        if (!outbox && swept.isEmpty() && prefs == null && orphans().isEmpty() && !pullDue) return false
        pushPending(url, token, swept, prefs)
        try {
            pull(url, token)
        } catch (e: SyncException) {
            if (e.kind != SyncException.Kind.CURSOR_AHEAD) throw e
            // The server was restored from an older copy: give it everything again.
            dao.setState(SyncState.FULL_RESYNC, "1")
            fullSync(url, token)
            return true
        }
        // Rows from the web that got a local id here go back up with it.
        if (dao.maxOutboxSeq() > 0) pushPending(url, token, emptyList(), null)
        return true
    }

    /**
     * Rows the triggers missed: live rows with no sync id yet, and ids whose row is gone. Only
     * a fault (or a write while muted that wasn't a pulled row) leaves any; cheap anti-joins.
     */
    private suspend fun sweep(): List<Pending> = database.useWriterConnection { c ->
        val now = clock.nowMillis()
        buildList {
            for (spec in SyncTables.ALL) {
                val key = spec.keySql("r")
                c.texts(
                    "SELECT $key FROM `${spec.sqlTable}` AS r WHERE $key NOT IN " +
                        "(SELECT local_key FROM sync_ids WHERE tbl = ?)",
                    spec.name,
                ).forEach { add(Pending(spec.name, it, 0, now)) }
                c.texts(
                    "SELECT local_key FROM sync_ids WHERE tbl = ? AND local_key NOT IN " +
                        "(SELECT $key FROM `${spec.sqlTable}` AS r)",
                    spec.name,
                ).forEach { add(Pending(spec.name, it, 0, now)) }
            }
        }
    }

    // ── push ──

    /** One row to push: the latest of its outbox entries ([maxSeq]) at [changedAt]. */
    private data class Pending(val tbl: String, val key: String, val maxSeq: Long, val changedAt: Long)

    private data class Planned(
        val tbl: String,
        val key: String?,
        val syncId: String,
        val op: String,
        val changedAt: Long,
        val data: JsonObject?,
        val maxSeq: Long,
        /** A delete whose row no longer exists here: its id binding goes once pushed. */
        val gone: Boolean = false,
    ) {
        fun json(): JsonObject = buildJsonObject {
            put("tbl", tbl)
            put("syncId", syncId)
            put("op", op)
            put("changedAt", changedAt)
            if (data != null) put("data", data)
        }
    }

    private suspend fun pushPending(url: String, token: String, extra: List<Pending>, prefs: JsonObject?) {
        var first = true
        while (true) {
            val entries = dao.outbox(OUTBOX_READ)
            val pending = (entries.map { Pending(it.tbl, it.localKey, it.seq, it.changedAt) } + if (first) extra else emptyList())
                .groupBy { it.tbl to it.key }
                .map { (_, list) -> Pending(list[0].tbl, list[0].key, list.maxOf { it.maxSeq }, list.maxOf { it.changedAt }) }
            val planned = plan(pending).toMutableList()
            if (first) {
                prefs?.let { planned += Planned(SyncTables.PREFERENCES, null, SyncIds.PREFERENCES_ID, "upsert", clock.nowMillis(), it, 0) }
                planned += orphans().map { (tbl, id) -> Planned(tbl, null, id, "delete", clock.nowMillis(), null, 0) }
            }
            send(url, token, planned)
            if (prefs != null && first) dao.setState(SyncState.PREFS_HASH, hash(prefs.toString()))
            first = false
            if (entries.size < OUTBOX_READ) break
        }
    }

    /** What each pending row means now: an upsert of the row as it is, or a delete. */
    private suspend fun plan(pending: List<Pending>): List<Planned> = buildList {
        for ((tbl, group) in pending.groupBy { it.tbl }) {
            val type = SyncRowTypes.of(tbl)
            if (type == null) {
                group.forEach { dao.dropOutbox(it.tbl, it.key, it.maxSeq) }
                continue
            }
            val rows = type.load(dao, group.map { it.key })
            for (p in group) {
                val row = rows[p.key]
                val bound = dao.syncIdOf(tbl, p.key)
                if (row != null && type.isLiveAny(row)) {
                    val id = bound ?: bindNew(tbl, p.key, SyncIds.random())
                    add(Planned(tbl, p.key, id, "upsert", p.changedAt, type.encodeAny(row), p.maxSeq))
                } else if (bound != null) {
                    add(Planned(tbl, p.key, bound, "delete", p.changedAt, null, p.maxSeq, gone = row == null))
                } else {
                    // Made and removed before it ever went up.
                    dao.dropOutbox(tbl, p.key, p.maxSeq)
                }
            }
        }
    }

    private suspend fun bindNew(tbl: String, key: String, preferred: String): String {
        val id = if (dao.bySyncId(preferred) == null) preferred else SyncIds.random()
        dao.bind(SyncIdEntity(tbl, key, id))
        return id
    }

    private suspend fun send(url: String, token: String, planned: List<Planned>) {
        // A batch says once what this phone has seen, so the kept rows go in batches of their own.
        val ordered = planned.sortedWith(compareBy({ SyncRowTypes.order(it.tbl) }, { it.syncId in kept }))
        var batch = mutableListOf<Planned>()
        var bytes = 0
        for (p in ordered) {
            val size = p.json().toString().length
            val noRoom = batch.size >= BATCH_CHANGES || bytes + size > BATCH_BYTES
            if (batch.isNotEmpty() && (noRoom || (p.syncId in kept) != (batch[0].syncId in kept))) {
                sendBatch(url, token, batch)
                batch = mutableListOf()
                bytes = 0
            }
            batch += p
            bytes += size
        }
        if (batch.isNotEmpty()) sendBatch(url, token, batch)
    }

    private suspend fun sendBatch(url: String, token: String, batch: List<Planned>) {
        val changes = JsonArray(batch.map { it.json() })
        val changesText = changes.toString()
        // The same changes give the same id, so a retry after a lost answer is answered, not
        // applied twice; anything new in a batch makes a new id (applying afresh is harmless).
        val body = buildJsonObject {
            put("batchId", "b-" + hash(changesText).take(40))
            put("clientTime", clock.localNow().format(CLIENT_TIME))
            put("appVersion", appVersion.take(60))
            put("databaseVersion", SCHEMA_VERSION)
            if (batch[0].syncId !in kept) seenRev?.let { put("seenRev", it) }
            put("changes", changes)
        }.toString()
        val response = try {
            api.push(url, token, body)
        } catch (e: SyncException) {
            if (e.kind == SyncException.Kind.TOO_LARGE && batch.size > 1) {
                sendBatch(url, token, batch.subList(0, batch.size / 2))
                sendBatch(url, token, batch.subList(batch.size / 2, batch.size))
                return
            }
            throw e
        }
        if (response.results.size != batch.size) throw SyncException(SyncException.Kind.FATAL, "bad_answer")
        val doneOrphans = mutableSetOf<String>()
        database.withWriteTransaction {
            response.results.forEachIndexed { i, result ->
                val p = batch[i]
                when (result.status) {
                    "applied" -> pushed++
                    // The server holds a newer version: the pull that follows brings it.
                    "stale" -> Unit
                    else -> {
                        rejected++
                        Log.w(TAG, "${p.tbl} change refused: ${result.reason}")
                    }
                }
                if (p.key == null) {
                    if (p.op == "delete") doneOrphans += "${p.tbl}|${p.syncId}"
                } else {
                    dao.dropOutbox(p.tbl, p.key, p.maxSeq)
                    if (p.op == "delete" && p.gone) dao.unbind(p.tbl, p.key)
                }
            }
            if (doneOrphans.isNotEmpty()) setOrphans(orphans().filterNot { "${it.first}|${it.second}" in doneOrphans })
            if (kept.removeAll(batch.map { it.syncId }.toSet())) saveKept()
        }
    }

    // ── pull ──

    private suspend fun pull(url: String, token: String) {
        var since = dao.state(SyncState.CURSOR)?.toLongOrNull() ?: 0L
        val failed = mutableListOf<PulledChange>()
        do {
            val page = api.pull(url, token, since, PULL_PAGE, includeOwn = false)
            failed += applyPage(page.changes, page.nextSince)
            since = page.nextSince
        } while (page.hasMore)
        retryFailed(failed)
        if (failed.isNotEmpty()) saveKept()
        settleMoneyBack()
        if (pulledMoney) balances.settleManualBalances()
        pulledMoney = false
        dao.setState(SyncState.LAST_PULL, clock.nowMillis().toString())
    }

    /**
     * Money back (#1525) after a pull: a row is trashed or restored with the totals of its links'
     * other sides in changes of their own, and a newer edit here can win over one of those and
     * keep a total from before. So the totals of every pulled row with links, and of their other
     * sides, are worked out from the links again, as after the app's own delete. A no-op when
     * they agree, as they do unless the two crossed; a live row's corrected total goes up.
     */
    private suspend fun settleMoneyBack() {
        if (pulledTransactions.isEmpty() && pulledLinkEnds.isEmpty()) return
        val refundLinks = database.refundLinkDao()
        database.withWriteTransaction {
            val linked = refundLinks.getAllLinks()
                .filter { it.purchaseId in pulledTransactions || it.refundId in pulledTransactions }
                .flatMap { listOf(it.purchaseId, it.refundId) }
            for (id in pulledLinkEnds + linked) {
                val row = refundLinks.getTransaction(id) ?: continue
                // A row in the trash goes up as a bare delete: its totals are this phone's own business.
                if (row.isDeleted) muted { refundLinks.syncRefundTotals(id) } else refundLinks.syncRefundTotals(id)
            }
        }
        pulledTransactions.clear()
        pulledLinkEnds.clear()
    }

    /** Remembers for [settleMoneyBack] and the hand-kept balances what writing or deleting the [tbl] row [key] touches. */
    private suspend fun noteMoney(tbl: String, key: String) {
        if (tbl == "transactions" || tbl == "account_balances") pulledMoney = true
        if (tbl == "transactions") key.toLongOrNull()?.let { pulledTransactions += it }
        if (tbl == "refund_links") {
            val link = SyncRowTypes.of(tbl)?.load(dao, listOf(key))?.get(key) as? RefundLinkEntity ?: return
            pulledLinkEnds += listOf(link.purchaseId, link.refundId)
        }
    }

    /** A child that came before its parent: once more now that every page is in, then skipped. */
    private suspend fun retryFailed(failed: List<PulledChange>) {
        if (failed.isEmpty()) return
        val still = applyEach(failed)
        if (still.isNotEmpty()) Log.w(TAG, "${still.size} pulled rows couldn't be written and were skipped")
    }

    /**
     * Writes one page in one transaction with the triggers muted, and stores the cursor with it.
     * Should the page fail (a row this database refuses), each row is written on its own instead,
     * so one bad row doesn't hold the rest back. Returns the rows that failed.
     */
    private suspend fun applyPage(changes: List<PulledChange>, nextSince: Long?): List<PulledChange> {
        val prefs = changes.lastOrNull { it.tbl == SyncTables.PREFERENCES }
        val rows = ordered(changes)
        val ids = rows.map { it.syncId.lowercase() }
        kept += ids
        val failed = try {
            database.withWriteTransaction {
                muted { rows.forEach { applyOne(this, it) } }
                nextSince?.let { saveCursor(it) }
            }
            emptyList()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Pulled page failed as a whole (${e.javaClass.simpleName}); writing its rows one by one")
            kept += ids
            applyEach(rows).also { if (nextSince != null) database.withWriteTransaction { saveCursor(nextSince) } }
        }
        if (nextSince != null) seenRev = nextSince
        if (prefs?.op == "upsert" && prefs.data != null) {
            preferences.apply(prefs.data)
            dao.setState(SyncState.PREFS_HASH, hash(preferences.current().toString()))
            pulled++
        }
        return failed
    }

    private suspend fun saveCursor(cursor: Long) {
        dao.setState(SyncState.CURSOR, cursor.toString())
        saveKept()
    }

    /** Only rows this phone has can go up over the version it didn't take. */
    private suspend fun saveKept() {
        if (full) return
        kept.retainAll(kept.filter { dao.bySyncId(it) != null }.toSet())
        if (kept.isEmpty()) dao.clearState(SyncState.KEPT) else dao.setState(SyncState.KEPT, kept.joinToString(","))
    }

    private suspend fun applyEach(rows: List<PulledChange>): List<PulledChange> = rows.filter { change ->
        try {
            database.withWriteTransaction { muted { applyOne(this, change) } }
            false
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            true
        }
    }

    /** Synced rows only: upserts parents first, then deletes children first. */
    private fun ordered(changes: List<PulledChange>): List<PulledChange> {
        val rows = changes.filter { it.tbl != SyncTables.PREFERENCES && SyncRowTypes.of(it.tbl) != null }
        return rows.filter { it.op == "upsert" }.sortedBy { SyncRowTypes.order(it.tbl) } +
            rows.filter { it.op == "delete" }.sortedByDescending { SyncRowTypes.order(it.tbl) }
    }

    private suspend fun <T> muted(block: suspend () -> T): T {
        dao.setState(SyncSchema.CAPTURE, "0")
        val result = block()
        dao.setState(SyncSchema.CAPTURE, "1")
        return result
    }

    /** A local change newer than [changedAt] is waiting to go up: it wins, so the pulled one is skipped. */
    private suspend fun localIsNewer(tbl: String, key: String, changedAt: Long): Boolean =
        (dao.pendingChangedAt(tbl, key) ?: Long.MIN_VALUE) > changedAt

    private suspend fun applyOne(connection: PooledConnection, change: PulledChange) {
        val type = SyncRowTypes.of(change.tbl) ?: return
        val tbl = change.tbl
        val syncId = change.syncId.lowercase()
        val bound = dao.bySyncId(syncId)?.takeIf { it.tbl == tbl }
        if (change.op == "delete") {
            if (bound == null || localIsNewer(tbl, bound.localKey, change.changedAt)) return
            noteMoney(tbl, bound.localKey)
            type.delete(database, connection, bound.localKey)
            if (type.load(dao, listOf(bound.localKey)).isEmpty()) dao.unbind(tbl, bound.localKey)
            dao.dropOutboxOlder(tbl, bound.localKey, change.changedAt)
            kept -= syncId
            pulled++
            return
        }
        if (change.op != "upsert") return
        val data = change.data ?: return
        var row: Any = runCatching { type.decode(data) as Any }.getOrElse {
            Log.w(TAG, "$tbl row from the server doesn't fit this app; skipped")
            return
        }
        if (bound != null) {
            if (localIsNewer(tbl, bound.localKey, change.changedAt)) return
            if (type.needsIdAny(row)) {
                // Rows only lose their id on the web side; keep this phone's.
                row = type.decode(JsonObject(data + ("id" to idValue(bound.localKey))))
            }
            val key = type.keyOfAny(row)
            if (key != bound.localKey) {
                type.delete(database, connection, bound.localKey)
                dao.unbind(tbl, bound.localKey)
            }
        } else if (!type.needsIdAny(row)) {
            val key = type.keyOfAny(row)
            val other = dao.syncIdOf(tbl, key)
            if (other != null && other != syncId) {
                val fresh = runCatching { type.decode(JsonObject(data - "id")) as Any }.getOrNull()
                if (fresh != null && type.needsIdAny(fresh)) {
                    // Its id is another row's here: give it a new one and push it back with that.
                    row = fresh
                } else {
                    // Same natural key under two ids: this one wins here; the other goes on the server.
                    setOrphans(orphans() + (tbl to other))
                    dao.unbind(tbl, key)
                }
            } else if (other == null && localIsNewer(tbl, key, change.changedAt)) {
                return
            }
        }
        val newId = type.needsIdAny(row)
        val result = type.writeAny(dao, row)
        val key = if (newId) {
            if (result <= 0) return
            result.toString()
        } else {
            type.keyOfAny(row)
        }
        // An update that matched nothing (another unique key held it) wrote nothing.
        if (result == -1L && type.load(dao, listOf(key)).isEmpty()) return
        dao.bind(SyncIdEntity(tbl, key, syncId))
        dao.dropOutboxOlder(tbl, key, change.changedAt)
        kept -= syncId
        noteMoney(tbl, key)
        if (newId) {
            // The web's row, now with this phone's id: it goes back up with it (protocol, Ids).
            // Later than the web's version, or the server would keep that one (and its missing id).
            val at = maxOf(clock.nowMillis(), change.changedAt + 1)
            dao.addOutbox(SyncOutboxEntity(tbl = tbl, localKey = key, op = "upsert", changedAt = at))
        }
        pulled++
    }

    private fun idValue(key: String): JsonPrimitive = key.toLongOrNull()?.let { JsonPrimitive(it) } ?: JsonPrimitive(key)

    // ── replace (a new phone takes the account's data) ──

    /**
     * Brings the whole account here in place of this phone's own synced rows (protocol, One
     * phone): first everything is downloaded, then one database transaction, with capture off
     * throughout, empties the synced tables and writes the account's rows. So nothing of what is
     * wiped is ever sent, and a crash or a lost connection leaves either the old data or the new,
     * never half of each: until the transaction commits, [SyncState.REPLACE] stays and the next run
     * starts over. A deleted transaction's tombstone is written as the row in the trash it keeps,
     * so an SMS rescan doesn't add it again. What doesn't sync (AI chat, receipt photos, the app's
     * own settings) isn't touched. Returns the live transactions this phone then holds.
     *
     * Nothing typed here since the backup is lost: right before the transaction, and again inside
     * it, this phone's rows are checked against the backup's [SyncState.BACKUP_FINGERPRINT]; when
     * they changed, a new backup is saved and checked first (or, failing that, nothing is replaced
     * and the next run tries again). The account's settings are applied only after the commit, and
     * the step after it is marked to do ([followUpReplace]), both kept in the transaction.
     */
    private suspend fun replaceSync(url: String, token: String): Int {
        dao.setState(SyncSchema.CAPTURE, "0")
        val all = LinkedHashMap<String, PulledChange>()
        var since = 0L
        do {
            val page = api.pull(url, token, since, PULL_PAGE, includeOwn = true)
            page.changes.forEach { all[it.syncId.lowercase()] = it }
            since = page.nextSince
            dao.setState(SyncState.REPLACE_PROGRESS, all.size.toString())
        } while (page.hasMore)
        val changes = all.values.map { c ->
            if (c.op == "delete" && c.tbl == "transactions" && c.data != null) {
                c.copy(op = "upsert", data = JsonObject(c.data + ("isDeleted" to JsonPrimitive(true))))
            } else {
                c
            }
        }
        val accountPrefs = changes.lastOrNull { it.tbl == SyncTables.PREFERENCES && it.op == "upsert" }?.data
        val rows = ordered(changes)
        full = true
        kept.clear()
        // A row this app can't hold rolls the whole transaction back (Room ends it so), so it is
        // noted and the transaction runs again without it: one bad row doesn't keep the rest out.
        val skip = mutableSetOf<String>()
        var tries = 0
        var changedAgain = 0
        while (true) {
            val expected = backupUpToDate()
            val failed = mutableSetOf<String>()
            beforeReplaceTransaction?.invoke()
            try {
                database.withWriteTransaction {
                    if (syncFingerprint() != expected) throw ChangedAfterBackup()
                    dao.setState(SyncSchema.CAPTURE, "0")
                    // Children first: the list is parents first.
                    for (spec in SyncTables.ALL.reversed()) usePrepared("DELETE FROM `${spec.sqlTable}`") { it.step() }
                    dao.clearIds()
                    dao.clearOutbox()
                    for (change in rows) {
                        if (change.syncId.lowercase() in skip) continue
                        try {
                            applyOne(this, change)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            failed += change.syncId.lowercase()
                        }
                    }
                    // Much of the account doesn't fit this app: keep this phone's data rather than a part of the account's.
                    if ((skip.size + failed.size) * 100 > rows.size * MAX_UNWRITABLE_PERCENT) throw TooMuchUnwritable()
                    listOf(
                        SyncState.REPLACE, SyncState.REPLACE_PROGRESS, SyncState.FULL_RESYNC, SyncState.KEPT, SyncState.ORPHANS,
                        SyncState.BACKUP_FINGERPRINT, SyncState.PREFS_HASH, SyncState.LAST_ERROR,
                    ).forEach { dao.clearState(it) }
                    dao.setState(SyncState.CURSOR, since.toString())
                    if (accountPrefs != null) {
                        dao.setState(SyncState.REPLACE_PREFS, accountPrefs.toString())
                    } else {
                        dao.setState(SyncState.PREFS_HASH, hash(preferences.current().toString()))
                    }
                    if (skip.isEmpty()) dao.clearState(SyncState.REPLACE_SKIPPED) else dao.setState(SyncState.REPLACE_SKIPPED, skip.size.toString())
                    dao.setState(SyncState.AFTER_REPLACE, "1")
                    dao.setState(SyncState.REPLACE_DONE, "1")
                    dao.setState(SyncSchema.CAPTURE, "1")
                }
                Unit
            } catch (e: ChangedAfterBackup) {
                // Something was typed or came in between the check and the transaction: save it too.
                if (++changedAgain >= REPLACE_ATTEMPTS) throw SyncException(SyncException.Kind.RETRY, PHONE_BUSY)
                continue
            } catch (e: TooMuchUnwritable) {
                Log.w(TAG, "${skip.size + failed.size} of ${rows.size} of the account's rows don't fit this app; nothing replaced")
                throw SyncException(SyncException.Kind.FATAL, NEEDS_UPDATE)
            }
            if (dao.state(SyncState.REPLACE) != "1") break
            if (failed.isEmpty() || ++tries >= REPLACE_ATTEMPTS) break // rolled back for another reason: the next run starts over
            skip += failed
            pulled = 0
        }
        if (dao.state(SyncState.REPLACE) != "1") applyReplacePrefs()
        if (skip.isNotEmpty()) Log.w(TAG, "${skip.size} of the account's rows couldn't be written here and were skipped")
        full = false
        seenRev = since
        // The rows came with their totals and balances as the account holds them: nothing to work out again.
        pulledTransactions.clear()
        pulledLinkEnds.clear()
        pulledMoney = false
        return database.useWriterConnection { it.texts("SELECT COUNT(*) FROM transactions WHERE is_deleted = 0").single().toInt() }
    }

    /**
     * The fingerprint the replace must find: the one taken with the backup when nothing changed
     * since. When rows changed (and this phone holds anything to lose), a new backup is saved and
     * read back first, and the Sync page's note names that one. One that can't be saved stops the
     * replace: nothing is wiped, and the next run tries again.
     */
    private suspend fun backupUpToDate(): String {
        val now = syncFingerprint(database)
        if (now == dao.state(SyncState.BACKUP_FINGERPRINT)) return now
        if (!PhoneData.of(database).any) {
            dao.setState(SyncState.BACKUP_FINGERPRINT, now)
            return now
        }
        val backup = saveCheckedBackup(database, backups) ?: throw SyncException(SyncException.Kind.RETRY, BACKUP_FAILED)
        dao.setState(SyncState.BACKUP_LOCATION, backup.saved.location)
        dao.setState(SyncState.BACKUP_FINGERPRINT, backup.fingerprint)
        return backup.fingerprint
    }

    /** The account's settings a committed replace kept: applied here once, then this phone's settings sync as usual. */
    private suspend fun applyReplacePrefs() {
        val text = dao.state(SyncState.REPLACE_PREFS) ?: return
        runCatching { Json.parseToJsonElement(text) as JsonObject }.getOrNull()?.let { preferences.apply(it) }
        dao.setState(SyncState.PREFS_HASH, hash(preferences.current().toString()))
        dao.clearState(SyncState.REPLACE_PREFS)
    }

    private class ChangedAfterBackup : Exception()

    private class TooMuchUnwritable : Exception()

    // ── full sync ──

    private suspend fun fullSync(url: String, token: String) {
        full = true
        kept.clear()
        dao.clearState(SyncState.KEPT)
        dao.setState(SyncSchema.CAPTURE, "1")
        val startSeq = dao.maxOutboxSeq()
        val phoneIsEmpty = database.useWriterConnection { it.texts("SELECT COUNT(*) FROM transactions").single() == "0" }
        val seedDeletes = mutableListOf<Pair<String, String>>()
        val failed = mutableListOf<PulledChange>()

        // 1. What the server holds: rows this phone has (same local key) are matched; the rest
        //    are written here, except an imported backup's rows this phone has since deleted.
        var since = 0L
        var accountSettings: JsonObject? = null
        var sharesAccount = false
        do {
            val page = api.pull(url, token, since, PULL_PAGE, includeOwn = true)
            page.changes.lastOrNull { it.tbl == SyncTables.PREFERENCES && it.op == "upsert" }?.data?.let { accountSettings = it }
            sharesAccount = sharesAccount || page.changes.any { it.deviceId != null && it.deviceId != dao.state(SyncState.DEVICE_ID) }
            // Until it is written below: what this phone keeps of its own replaces a version it didn't take.
            kept += page.changes.map { it.syncId.lowercase() }
            val rest = database.withWriteTransaction { match(page.changes, phoneIsEmpty, seedDeletes) }
            failed += applyPage(rest, null)
            since = page.nextSince
        } while (page.hasMore)
        retryFailed(failed)
        seenRev = since
        settleMoneyBack()
        // A new install's settings are the app's defaults: it takes the account's.
        if (phoneIsEmpty) {
            accountSettings?.let { preferences.apply(it) }
            kept -= SyncIds.PREFERENCES_ID
        }
        if (sharesAccount) reserveIds()
        // It had nothing the pulled balances could have crossed with.
        if (phoneIsEmpty) pulledMoney = false

        // 2. Every other row here gets its seed id, so a server seeded from a backup meets it.
        database.withWriteTransaction {
            for (spec in SyncTables.ALL) {
                val key = spec.keySql("r")
                usePrepared(
                    "SELECT $key FROM `${spec.sqlTable}` AS r WHERE $key NOT IN (SELECT local_key FROM sync_ids WHERE tbl = ?)",
                ) { st ->
                    st.bindText(1, spec.name)
                    buildList { while (st.step()) add(st.getText(0)) }
                }.forEach { bindNew(spec.name, it, SyncIds.seed(spec.name, it)) }
            }
        }

        // 3. Push all of it (rows equal to the server's cost no new rev), the imported rows this
        //    phone deleted, and the settings.
        val now = clock.nowMillis()
        setOrphans(orphans() + seedDeletes)
        for (type in SyncRowTypes.ALL) {
            for (keys in dao.boundKeys(type.name).chunked(PUSH_CHUNK)) {
                val rows = type.load(dao, keys)
                val planned = keys.mapNotNull { key ->
                    val row = rows[key] ?: return@mapNotNull null
                    val id = dao.syncIdOf(type.name, key) ?: return@mapNotNull null
                    // A row in the trash goes as a delete: the server may hold it from before.
                    if (type.isLiveAny(row)) Planned(type.name, key, id, "upsert", now, type.encodeAny(row), 0)
                    else Planned(type.name, key, id, "delete", now, null, 0)
                }
                send(url, token, planned)
            }
        }
        dao.clearState(SyncState.PREFS_HASH)
        pushPending(url, token, emptyList(), preferences.current())

        // 4. Done: the outbox up to the start went up as rows; later changes stay for the next push.
        database.withWriteTransaction {
            dao.dropOutboxUpTo(startSeq)
            dao.setState(SyncState.CURSOR, since.toString())
            dao.clearState(SyncState.FULL_RESYNC)
        }
        full = false
        kept.clear()
        pushPending(url, token, emptyList(), null)
        pull(url, token)
    }

    /**
     * Another phone has synced to this account: from here on this one numbers its new rows from a
     * range of its own. Local ids travel with the rows (protocol, Ids), so two phones counting up
     * from the same number would give two new rows the same id, and one would replace the other.
     * The ranges start at a random whole [ID_RANGE] and stay within an Int.
     */
    private suspend fun reserveIds() = database.withWriteTransaction {
        val base = (1..Int.MAX_VALUE / ID_RANGE - 1).random() * ID_RANGE
        for (spec in SyncTables.ALL) {
            val counted = texts("SELECT name FROM sqlite_master WHERE name = ? AND sql LIKE '%AUTOINCREMENT%'", spec.sqlTable)
            if (counted.isEmpty()) continue
            val next = texts("SELECT seq FROM sqlite_sequence WHERE name = ?", spec.sqlTable).firstOrNull()?.toLongOrNull()
            val sql = when {
                next == null -> "INSERT INTO sqlite_sequence (seq, name) VALUES (?, ?)"
                next < ID_RANGE -> "UPDATE sqlite_sequence SET seq = ? WHERE name = ?"
                else -> continue // it has one
            }
            usePrepared(sql) { st ->
                st.bindLong(1, base.toLong())
                st.bindText(2, spec.sqlTable)
                st.step()
            }
        }
    }

    /**
     * Binds the server's rows to this phone's rows with the same local key, and returns the
     * rows still to write here. An imported backup's row (`changedAt` 0, no device) whose key
     * this phone no longer has is queued for a delete instead, unless the phone is empty (a new
     * install pairing to get its data back).
     *
     * A change made on the site (no device, `changedAt` after 0) to a row this phone has is
     * bound and also written here, so edits made there before this phone paired aren't lost to
     * the push that follows; a delete made there moves the row to the trash. The phone's own
     * row wins only when it changed later (its `updatedAt`).
     *
     * An empty phone (a new install) has only what the app itself puts there, such as the default
     * categories and profiles: it takes the account's version of those, whoever wrote it. Pushing
     * its own would undo what another phone renamed or recoloured.
     */
    private suspend fun match(
        changes: List<PulledChange>,
        phoneIsEmpty: Boolean,
        seedDeletes: MutableList<Pair<String, String>>,
    ): List<PulledChange> {
        val rest = mutableListOf<PulledChange>()
        val live = changes.filter {
            (it.op == "upsert" || (it.op == "delete" && it.fromSite)) && it.data != null && SyncRowTypes.of(it.tbl) != null
        }
        for ((tbl, group) in live.groupBy { it.tbl }) {
            val type = SyncRowTypes.of(tbl)!!
            val decoded = group.mapNotNull { c ->
                dao.bySyncId(c.syncId.lowercase())?.let { bound ->
                    // A site's new row that a first sync cut short already wrote here, with an id.
                    if (bound.tbl == tbl && writtenHere(type, bound.localKey, c.data!!)) kept -= bound.syncId
                    return@mapNotNull null
                }
                val row = runCatching { type.decode(c.data!!) as Any }.getOrNull() ?: return@mapNotNull null
                Triple(c, row, if (type.needsIdAny(row)) null else type.keyOfAny(row))
            }
            val existing = type.load(dao, decoded.mapNotNull { it.third })
            for ((c, _, key) in decoded) {
                when {
                    key != null && key in existing && dao.syncIdOf(tbl, key) == null -> {
                        dao.bind(SyncIdEntity(tbl, key, c.syncId.lowercase()))
                        if (phoneIsEmpty || (c.fromSite && !changedLater(existing.getValue(key), c.changedAt))) rest += c
                    }
                    c.op == "delete" -> Unit
                    key != null && key !in existing && c.deviceId == null && c.changedAt == 0L && !phoneIsEmpty ->
                        seedDeletes += tbl to c.syncId.lowercase()
                    else -> rest += c
                }
            }
        }
        return rest
    }

    /** [data], a row without this phone's id, is the row [key] here in everything else. */
    private suspend fun writtenHere(type: SyncRowType<*>, key: String, data: JsonObject): Boolean {
        val row = runCatching { type.decode(data) as Any }.getOrNull() ?: return false
        if (!type.needsIdAny(row)) return false
        return type.decode(JsonObject(data + ("id" to idValue(key)))) == type.load(dao, listOf(key))[key]
    }

    private val PulledChange.fromSite get() = deviceId == null && changedAt > 0L

    /** The phone's own row changed after [changedAt] (only rows that keep an `updatedAt` can tell). */
    private fun changedLater(local: Any, changedAt: Long): Boolean {
        val updated = when (local) {
            is TransactionEntity -> local.updatedAt
            is CategoryEntity -> local.updatedAt
            else -> return false
        }
        return updated.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() > changedAt
    }

    // ── preferences and helpers ──

    /** This phone's settings row when it differs from what last went up (or came down). */
    private suspend fun preferencesChange(): JsonObject? {
        val current = preferences.current()
        return current.takeIf { hash(it.toString()) != dao.state(SyncState.PREFS_HASH) }
    }

    private suspend fun orphans(): List<Pair<String, String>> =
        dao.state(SyncState.ORPHANS)?.split(",")?.filter { it.contains('|') }
            ?.map { it.substringBefore('|') to it.substringAfter('|') }.orEmpty()

    private suspend fun setOrphans(list: List<Pair<String, String>>) {
        if (list.isEmpty()) dao.clearState(SyncState.ORPHANS)
        else dao.setState(SyncState.ORPHANS, list.distinct().joinToString(",") { "${it.first}|${it.second}" })
    }

    private suspend fun PooledConnection.texts(sql: String, vararg args: String): List<String> =
        usePrepared(sql) { st ->
            args.forEachIndexed { i, a -> st.bindText(i + 1, a) }
            buildList { while (st.step()) add(st.getText(0)) }
        }

    internal companion object {
        private const val TAG = "WebSync"
        /** Tries at the replace transaction, each without the rows the one before couldn't write. */
        const val REPLACE_ATTEMPTS = 3

        /** More of the account's rows than this that can't be written here, and nothing is replaced. */
        const val MAX_UNWRITABLE_PERCENT = 5

        /** The backup of what changed after the first one couldn't be saved: nothing was replaced. */
        const val BACKUP_FAILED = "backup_failed"

        /** Rows kept changing during the replace: it tries again at the next run. */
        const val PHONE_BUSY = "phone_busy"

        /** Too much of the account doesn't fit this app's version: nothing was replaced. */
        const val NEEDS_UPDATE = "replace_needs_update"
        const val PULL_PAGE = 500
        const val BATCH_CHANGES = 500
        const val BATCH_BYTES = 4 * 1024 * 1024
        private const val OUTBOX_READ = 5_000
        private const val PUSH_CHUNK = 500
        const val ID_RANGE = 1_000_000
        const val APP_OPEN_PULL_AFTER_MS = 15 * 60 * 1000L
        private val CLIENT_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss")

        fun hash(text: String): String =
            MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }
}
