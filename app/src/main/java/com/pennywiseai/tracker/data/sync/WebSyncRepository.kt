package com.pennywiseai.tracker.data.sync

import android.util.Log
import com.pennywiseai.tracker.BuildConfig
import com.pennywiseai.tracker.data.backup.BackupRestoreListener
import com.pennywiseai.tracker.data.database.PennyWiseDatabase
import com.pennywiseai.tracker.data.database.dao.SyncDao
import com.pennywiseai.tracker.data.database.withTransaction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.URI
import javax.inject.Inject
import javax.inject.Singleton

/** Starts and stops sync runs; WorkManager's side is WebSyncScheduler, in the worker package. */
interface WebSyncTrigger {
    fun syncNow()

    fun cancelAll()

    /** True while a sync run is running. */
    fun running(): Flow<Boolean>
}

/** What the Sync screen shows. */
data class WebSyncStatus(
    val paired: Boolean = false,
    /** Unpaired on the site (or the token was lost): sync stopped until paired again. */
    val revoked: Boolean = false,
    val serverUrl: String? = null,
    val deviceName: String? = null,
    val lastSyncAt: Long? = null,
    /** A code: `network`, `rejected:<n>`, `unauthorized`, an `http_<status>` or the server's error code. */
    val lastError: String? = null,
    val pending: Int = 0,
    val firstSyncPending: Boolean = false,
)

sealed interface PairResult {
    data object Paired : PairResult
    data object BadUrl : PairResult
    data object BadCode : PairResult
    data object CodeRefused : PairResult
    data object TooManyPhones : PairResult
    data object TryLater : PairResult
    data object Failed : PairResult
}

/** Server addresses and pairing codes as the user types them (or as the site's QR holds them). */
internal object SyncPairingInput {
    private const val ALPHABET = "23456789ABCDEFGHJKMNPQRSTVWXYZ"
    private val LOCAL_HOSTS = setOf("10.0.2.2", "localhost", "127.0.0.1")

    /**
     * The site's address without a trailing slash, or null. HTTPS only; plain HTTP only to the
     * emulator's host or this device, and only in a debug build.
     */
    fun url(input: String, allowLocalHttp: Boolean = BuildConfig.DEBUG): String? {
        val text = input.trim().trimEnd('/')
        val uri = runCatching { URI(text) }.getOrNull() ?: return null
        val host = uri.host?.lowercase() ?: return null
        if (uri.rawQuery != null || uri.rawFragment != null || uri.rawUserInfo != null) return null
        return when (uri.scheme?.lowercase()) {
            "https" -> text
            "http" -> text.takeIf { allowLocalHttp && host in LOCAL_HOSTS }
            else -> null
        }
    }

    /** `ABCD-EFGH` from a code typed in any case, with or without spaces and dash; null when it can't be one. */
    fun code(input: String): String? {
        val raw = input.uppercase().filter { it.isLetterOrDigit() }
        if (raw.length != 8 || raw.any { it !in ALPHABET }) return null
        return raw.take(4) + "-" + raw.drop(4)
    }

    /** The site's QR text `{"url": …, "code": …}`, pasted into a field: both parts, or null. */
    fun qr(text: String): Pair<String, String>? = runCatching {
        val o = Json.parseToJsonElement(text.trim()) as JsonObject
        o.getValue("url").jsonPrimitive.content to o.getValue("code").jsonPrimitive.content
    }.getOrNull()
}

/**
 * Pairing, unpairing and the state the Sync screen shows. Nothing is sent anywhere before
 * the user pairs; unpairing stops the triggers and forgets every sync id and the token.
 */
@Singleton
class WebSyncRepository @Inject internal constructor(
    private val database: PennyWiseDatabase,
    private val api: SyncApi,
    private val tokens: SyncTokenStore,
    private val scheduler: WebSyncTrigger,
) : BackupRestoreListener {
    private val dao: SyncDao get() = database.syncDao()

    val status: Flow<WebSyncStatus> = combine(dao.observeState(), dao.observePending()) { rows, pending ->
        val s = rows.associate { it.name to it.value }
        WebSyncStatus(
            paired = s[SyncState.URL] != null && s[SyncState.STATUS] == SyncState.PAIRED,
            revoked = s[SyncState.STATUS] == SyncState.REVOKED,
            serverUrl = s[SyncState.URL],
            deviceName = s[SyncState.DEVICE_NAME],
            lastSyncAt = s[SyncState.LAST_SYNC]?.toLongOrNull(),
            lastError = s[SyncState.LAST_ERROR],
            pending = pending,
            firstSyncPending = s[SyncState.FULL_RESYNC] == "1",
        )
    }

    suspend fun pair(urlInput: String, codeInput: String, deviceName: String): PairResult {
        val url = SyncPairingInput.url(urlInput) ?: return PairResult.BadUrl
        val code = SyncPairingInput.code(codeInput) ?: return PairResult.BadCode
        val name = deviceName.trim().take(60).ifEmpty { "Phone" }
        val answer = try {
            api.pair(url, code, name)
        } catch (e: SyncException) {
            return when {
                e.code == "code_invalid" -> PairResult.CodeRefused
                e.code == "too_many_devices" -> PairResult.TooManyPhones
                e.kind == SyncException.Kind.RETRY -> PairResult.TryLater
                else -> PairResult.Failed
            }
        }
        tokens.set(answer.token)
        database.withTransaction {
            dao.clearIds()
            dao.clearOutbox()
            dao.clearAllState()
            dao.setState(SyncState.URL, url)
            dao.setState(SyncState.DEVICE_ID, answer.deviceId.lowercase())
            dao.setState(SyncState.DEVICE_NAME, name)
            dao.setState(SyncState.STATUS, SyncState.PAIRED)
            dao.setState(SyncState.PAIRED_AT, System.currentTimeMillis().toString())
            dao.setState(SyncState.FULL_RESYNC, "1")
            dao.setState(SyncSchema.CAPTURE, "1")
        }
        scheduler.syncNow()
        return PairResult.Paired
    }

    /**
     * Stops syncing and forgets this server here. The server is told too (best effort, a few
     * seconds at most); the site's Settings → Phones can always remove the phone as well.
     */
    suspend fun unpair() {
        val url = dao.state(SyncState.URL)
        val token = tokens.get()
        if (url != null && token != null) {
            try {
                withTimeoutOrNull(UNPAIR_TIMEOUT_MS) { api.unpair(url, token) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: SyncException) {
                Log.i(TAG, "Server not told of the unpair (${e.code})")
            }
        }
        tokens.clear()
        database.withTransaction {
            dao.clearAllState() // no capture row: the triggers stop
            dao.clearIds()
            dao.clearOutbox()
        }
        scheduler.cancelAll()
    }

    fun syncNow() = scheduler.syncNow()

    fun running(): Flow<Boolean> = scheduler.running()

    // ── backup restore ──

    override suspend fun beforeRestore() {
        if (isPaired()) dao.setState(SyncSchema.CAPTURE, "0")
    }

    /** A restored database is a new start: next run matches it with the server again. */
    override suspend fun afterRestore(restored: Boolean) {
        if (!isPaired()) return
        database.withTransaction {
            if (restored) {
                dao.clearIds()
                dao.clearOutbox()
                dao.setState(SyncState.FULL_RESYNC, "1")
            }
            dao.setState(SyncSchema.CAPTURE, "1")
        }
        if (restored) scheduler.syncNow()
    }

    private suspend fun isPaired() = dao.state(SyncState.URL) != null && dao.state(SyncState.STATUS) == SyncState.PAIRED

    private companion object {
        const val TAG = "WebSync"
        const val UNPAIR_TIMEOUT_MS = 5_000L
    }
}
