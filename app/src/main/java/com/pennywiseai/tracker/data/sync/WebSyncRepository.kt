package com.pennywiseai.tracker.data.sync

import android.content.Context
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
    /** The site account this phone syncs with, when the site told us. */
    val accountEmail: String? = null,
    /** How this phone got its token: [SyncSignIn.CODE], [SyncSignIn.PASSWORD] or [SyncSignIn.GOOGLE]. */
    val signInMethod: String? = null,
)

/** How a phone got its device token (the server's `signInMethod`). */
object SyncSignIn {
    const val CODE = "code"
    const val PASSWORD = "password"
    const val GOOGLE = "google"
}

/** What the website offers, read from its `/api/sync/config` before signing in. */
sealed interface SiteCheck {
    /** [googleClientId] is set when the site has Google sign-in on (its public web client id). */
    data class Ready(val url: String, val password: Boolean, val googleClientId: String?) : SiteCheck

    /** A site from before sign-in on the phone: pairing codes only. */
    data class CodeOnly(val url: String) : SiteCheck
    data object BadUrl : SiteCheck
    data object Unreachable : SiteCheck
}

sealed interface PairResult {
    data object Paired : PairResult
    data object BadUrl : PairResult
    data object BadCode : PairResult
    data object CodeRefused : PairResult
    data object TooManyPhones : PairResult
    data object TryLater : PairResult
    data object Failed : PairResult

    /** Email and password don't match (or the account has no password). */
    data object WrongPassword : PairResult
    data object BadEmail : PairResult

    /** Too many tries (from this network, or for this email): wait. */
    data object RateLimited : PairResult

    /** No account for this Google address: sign up on the website with an invite. */
    data object NeedsInvite : PairResult

    /** The site turned Google sign-in off, or Google's token didn't check out there. */
    data object GoogleRefused : PairResult
    data object GoogleCancelled : PairResult
    data object NoGoogleAccount : PairResult

    /** Google refused this app: the site's owner hasn't registered the Android client. */
    data object GoogleNotConfigured : PairResult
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
    private val google: GoogleIdTokenSource,
) : BackupRestoreListener {
    /** Whether this build can sign in with Google (not on F-Droid). */
    val googleSignInAvailable: Boolean get() = google.isAvailable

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
            accountEmail = s[SyncState.ACCOUNT_EMAIL],
            signInMethod = s[SyncState.SIGN_IN_METHOD],
        )
    }

    /** Reads the site's sign-in options. Nothing about this phone is sent. */
    suspend fun checkSite(urlInput: String): SiteCheck {
        val url = SyncPairingInput.url(urlInput) ?: return SiteCheck.BadUrl
        val config = try {
            api.config(url)
        } catch (e: SyncException) {
            return if (e.kind == SyncException.Kind.RETRY) SiteCheck.Unreachable else SiteCheck.CodeOnly(url)
        }
        val google = config.google?.webClientId?.takeIf { config.signIn.google && it.isNotBlank() }
        return SiteCheck.Ready(url, password = config.signIn.password, googleClientId = google)
    }

    suspend fun signIn(urlInput: String, emailInput: String, password: String, deviceName: String): PairResult {
        val url = SyncPairingInput.url(urlInput) ?: return PairResult.BadUrl
        val email = emailInput.trim()
        if (!email.contains('@') || email.length > 320) return PairResult.BadEmail
        if (password.isEmpty()) return PairResult.WrongPassword
        val name = deviceName.trim().take(60).ifEmpty { "Phone" }
        val answer = try {
            api.signIn(url, email, password, name)
        } catch (e: SyncException) {
            return signInFailure(e)
        }
        adopt(url, answer, name, SyncSignIn.PASSWORD)
        return PairResult.Paired
    }

    /** [activityContext]: the screen's Activity, over which Android shows Google's account sheet. */
    suspend fun signInWithGoogle(activityContext: Context, urlInput: String, webClientId: String, deviceName: String): PairResult {
        val url = SyncPairingInput.url(urlInput) ?: return PairResult.BadUrl
        if (!google.isAvailable) return PairResult.GoogleRefused
        val idToken = when (val r = google.idToken(activityContext, webClientId)) {
            is GoogleIdTokenResult.Token -> r.idToken
            GoogleIdTokenResult.Cancelled -> return PairResult.GoogleCancelled
            GoogleIdTokenResult.NoAccount -> return PairResult.NoGoogleAccount
            GoogleIdTokenResult.NotConfigured -> return PairResult.GoogleNotConfigured
            GoogleIdTokenResult.Failed -> return PairResult.Failed
        }
        val name = deviceName.trim().take(60).ifEmpty { "Phone" }
        val answer = try {
            api.signInWithGoogle(url, idToken, name)
        } catch (e: SyncException) {
            return signInFailure(e)
        }
        adopt(url, answer, name, SyncSignIn.GOOGLE)
        return PairResult.Paired
    }

    private fun signInFailure(e: SyncException): PairResult = when (e.code) {
        "sign_in_failed" -> PairResult.WrongPassword
        "rate_limited" -> PairResult.RateLimited
        "needs_invite" -> PairResult.NeedsInvite
        "google_off", "google_token_invalid", "google_email_unverified" -> PairResult.GoogleRefused
        "too_many_devices" -> PairResult.TooManyPhones
        else -> if (e.kind == SyncException.Kind.RETRY) PairResult.TryLater else PairResult.Failed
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
                e.code == "rate_limited" -> PairResult.RateLimited
                e.kind == SyncException.Kind.RETRY -> PairResult.TryLater
                else -> PairResult.Failed
            }
        }
        // An older site doesn't name the account when pairing: ask it once (best effort).
        val account = answer.account ?: try {
            withTimeoutOrNull(UNPAIR_TIMEOUT_MS) { api.status(url, answer.token).account }
        } catch (e: SyncException) {
            null
        }
        adopt(url, answer.copy(account = account), name, SyncSignIn.CODE)
        return PairResult.Paired
    }

    /** Keeps a new device token and starts syncing: the first run, a full sync, starts at once. */
    private suspend fun adopt(url: String, answer: PairResponse, name: String, method: String) {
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
            dao.setState(SyncState.SIGN_IN_METHOD, method)
            answer.account?.email?.takeIf { it.isNotBlank() }?.let { dao.setState(SyncState.ACCOUNT_EMAIL, it) }
            dao.setState(SyncSchema.CAPTURE, "1")
        }
        scheduler.syncNow()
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
