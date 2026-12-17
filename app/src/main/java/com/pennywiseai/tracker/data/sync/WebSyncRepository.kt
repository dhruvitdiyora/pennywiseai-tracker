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
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive
import java.net.URI
import java.time.Instant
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
    /** Taking the account's data in place of this phone's own: downloading, or waiting for a connection. */
    val replacing: Boolean = false,
    /** Rows of the account downloaded so far while [replacing]; null before the first page. */
    val replaceProgress: Int? = null,
    /** The replace is done and the person hasn't closed its note yet. */
    val replaceDone: Boolean = false,
    /** Where the backup of this phone's own data went before the replace. */
    val backupLocation: String? = null,
    /** The account's rows the replace couldn't write here; they are still on the website. */
    val replaceSkipped: Int = 0,
    /** Signed out because the account is signed in on this phone now (its name; empty when the site didn't say). */
    val replacedBy: String? = null,
)

/**
 * What the person is asked before a sign-in moves the account to this phone (docs/sync-protocol.md,
 * "One phone"). [otherPhone] is null when no other phone is signed in and only this phone's own
 * data is at stake.
 */
data class TakeoverInfo(
    val otherPhone: String?,
    /** When that phone last synced (ms), when the site knows. */
    val otherLastSyncedAt: Long? = null,
    /** More phones than [otherPhone], from before one phone per account. */
    val morePhones: Int = 0,
    val accountTransactions: Int = 0,
    val phoneTransactions: Int = 0,
    /** What else this phone holds of its own (accounts, loans, its trash…), said when it has no transactions. */
    val phoneOther: Set<PhoneDataKind> = emptySet(),
    /** This phone takes the account's data (false: it was the account's last phone, and merges as before). */
    val takesAccountData: Boolean = true,
    /** This phone's data is replaced by the account's (after a backup). */
    val replacesPhoneData: Boolean = false,
    /** No phone has synced yet, and the account's data is an import of another phone's backup. */
    val foreignImport: Boolean = false,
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

    /** Another phone is signed in, or this phone's data would be replaced: ask first ([WebSyncRepository.confirmTakeover]). */
    data class Confirm(val info: TakeoverInfo) : PairResult

    /** The backup of this phone's data couldn't be saved or read back: nothing was signed out or replaced. */
    data object BackupFailed : PairResult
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
    private val phoneKeys: PhoneKeyStore = PhoneKeyStore { "" },
    private val backups: TakeoverBackup = TakeoverBackup { null },
) : BackupRestoreListener {
    /** A way back in the website: kept in memory only, while the person reads the takeover sheet. */
    private sealed interface Credential {
        val url: String
        val method: String

        data class Code(override val url: String, val code: String) : Credential {
            override val method get() = SyncSignIn.CODE
        }

        data class Password(override val url: String, val email: String, val password: String) : Credential {
            override val method get() = SyncSignIn.PASSWORD
            override fun toString() = "Password($url)"
        }

        data class Google(override val url: String, val idToken: String) : Credential {
            override val method get() = SyncSignIn.GOOGLE
            override fun toString() = "Google($url)"
        }
    }

    private class Pending(val credential: Credential, val name: String, val info: TakeoverInfo)

    @Volatile private var pending: Pending? = null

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
            // A replace isn't a first sync that sends everything.
            firstSyncPending = s[SyncState.FULL_RESYNC] == "1" && s[SyncState.REPLACE] != "1",
            accountEmail = s[SyncState.ACCOUNT_EMAIL],
            signInMethod = s[SyncState.SIGN_IN_METHOD],
            replacing = s[SyncState.REPLACE] == "1",
            replaceProgress = s[SyncState.REPLACE_PROGRESS]?.toIntOrNull(),
            replaceDone = s[SyncState.REPLACE_DONE] == "1",
            backupLocation = s[SyncState.BACKUP_LOCATION],
            replaceSkipped = s[SyncState.REPLACE_SKIPPED]?.toIntOrNull() ?: 0,
            replacedBy = s[SyncState.REPLACED_BY].takeIf { s[SyncState.STATUS] == SyncState.REVOKED },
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
        return start(Credential.Password(url, email, password), deviceName.trim().take(60).ifEmpty { "Phone" })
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
        return start(Credential.Google(url, idToken), deviceName.trim().take(60).ifEmpty { "Phone" })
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
        return start(Credential.Code(url, code), deviceName.trim().take(60).ifEmpty { "Phone" })
    }

    /**
     * The person read the sheet and goes on: this phone's own transactions are saved to a backup
     * file first (when they are to be replaced), and only once that is saved and read back is the
     * other phone signed out. A backup that fails stops here: nothing anywhere has changed.
     */
    suspend fun confirmTakeover(): PairResult {
        val p = pending ?: return PairResult.Failed
        val saved = if (p.info.replacesPhoneData) saveCheckedBackup(database, backups) ?: return PairResult.BackupFailed else null
        return start(p.credential, p.name, takeOver = true, backup = saved)
    }

    /** Cancel on the sheet: nothing was signed out or changed anywhere; the credentials are dropped. */
    fun cancelTakeover() {
        pending = null
    }

    /**
     * Signs in with [credential]. A site with one phone per account answers whether this phone
     * merges (it was the account's last phone, or the account is empty) or takes the account's data
     * (protocol, One phone); one that wants the person to agree first is answered with
     * [PairResult.Confirm]. An older site says nothing of it: the phone merges, as before.
     */
    private suspend fun start(credential: Credential, name: String, takeOver: Boolean = false, backup: CheckedBackup? = null): PairResult {
        val phoneData = PhoneData.of(database)
        val phoneTransactions = phoneData.transactions
        // What a replace must find unchanged, or it saves a backup again first: the backup's rows, or these.
        val fingerprint = backup?.fingerprint ?: syncFingerprint(database)
        val claim = PhoneClaim(
            phoneKeys.get().takeIf { it.isNotEmpty() }, takeOver, phoneTransactions,
            phoneHasData = phoneData.kinds.isNotEmpty(), phoneSample = phoneSample(database),
        )
        val answer = try {
            when (credential) {
                is Credential.Code -> api.pair(credential.url, credential.code, name, claim)
                is Credential.Password -> api.signIn(credential.url, credential.email, credential.password, name, claim)
                is Credential.Google -> api.signInWithGoogle(credential.url, credential.idToken, name, claim)
            }
        } catch (e: SyncException) {
            takeoverInfo(e, phoneData)?.let { info ->
                pending = Pending(credential, name, info)
                return PairResult.Confirm(info)
            }
            pending = null
            return if (credential is Credential.Code) pairFailure(e) else signInFailure(e)
        }
        pending = null
        val replace = answer.mode == MODE_REPLACE
        var saved = backup
        if (replace && phoneData.any && saved == null) {
            // The site didn't ask first (it can't know this phone's data from an older answer): save it now, or give the token back.
            saved = saveCheckedBackup(database, backups) ?: run {
                forget(credential.url, answer.token)
                return PairResult.BackupFailed
            }
        }
        // An older site doesn't name the account when pairing: ask it once (best effort).
        val account = answer.account ?: if (credential is Credential.Code) {
            try {
                withTimeoutOrNull(UNPAIR_TIMEOUT_MS) { api.status(credential.url, answer.token).account }
            } catch (e: SyncException) {
                null
            }
        } else {
            null
        }
        adopt(credential.url, answer.copy(account = account), name, credential.method, replace, saved?.saved, saved?.fingerprint ?: fingerprint)
        return PairResult.Paired
    }

    /** The sheet's facts from a `phone_in_use` or `replaces_phone_data` refusal; null for any other. */
    private fun takeoverInfo(e: SyncException, phoneData: PhoneData): TakeoverInfo? {
        if (e.code != "phone_in_use" && e.code != "replaces_phone_data") return null
        val d = e.details ?: JsonObject(emptyMap())
        fun JsonObject.text(k: String) = (this[k] as? JsonPrimitive)?.takeIf { it.isString }?.content
        fun JsonObject.int(k: String) = (this[k] as? JsonPrimitive)?.content?.toIntOrNull()
        val phone = d["phone"] as? JsonObject
        return TakeoverInfo(
            otherPhone = if (e.code == "phone_in_use") phone?.text("name")?.trim()?.take(60)?.ifEmpty { null } ?: "" else null,
            otherLastSyncedAt = phone?.text("lastSyncedAt")?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() },
            morePhones = ((d.int("others") ?: 1) - 1).coerceAtLeast(0),
            accountTransactions = d.int("accountTransactions") ?: 0,
            phoneTransactions = phoneData.transactions,
            phoneOther = phoneData.kinds,
            takesAccountData = d.text("mode") != MODE_MERGE,
            replacesPhoneData = d.text("mode") != MODE_MERGE && phoneData.any,
            foreignImport = (d["foreignImport"] as? JsonPrimitive)?.content == "true",
        )
    }

    private fun pairFailure(e: SyncException): PairResult = when {
        e.code == "code_invalid" -> PairResult.CodeRefused
        e.code == "too_many_devices" -> PairResult.TooManyPhones
        e.code == "rate_limited" -> PairResult.RateLimited
        e.kind == SyncException.Kind.RETRY -> PairResult.TryLater
        else -> PairResult.Failed
    }

    /** A token this phone won't use after all goes back (best effort). */
    private suspend fun forget(url: String, token: String) {
        try {
            withTimeoutOrNull(UNPAIR_TIMEOUT_MS) { api.unpair(url, token) }
        } catch (e: SyncException) {
            Log.i(TAG, "Server not told of the unused token (${e.code})")
        }
    }

    /** The person read that the replace is done: the note goes. */
    suspend fun dismissReplaceNote() {
        database.withTransaction {
            dao.clearState(SyncState.REPLACE_DONE)
            dao.clearState(SyncState.BACKUP_LOCATION)
            dao.clearState(SyncState.REPLACE_SKIPPED)
        }
    }

    /**
     * Keeps a new device token and starts syncing at once. [replace]: the first run takes the
     * account's data in place of this phone's (capture stays off until it is done, so nothing of
     * this phone's goes up); otherwise it is a full sync that matches and merges, as before.
     */
    private suspend fun adopt(
        url: String,
        answer: PairResponse,
        name: String,
        method: String,
        replace: Boolean = false,
        backup: SavedBackup? = null,
        fingerprint: String? = null,
    ) {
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
            dao.setState(SyncState.SIGN_IN_METHOD, method)
            answer.account?.email?.takeIf { it.isNotBlank() }?.let { dao.setState(SyncState.ACCOUNT_EMAIL, it) }
            if (replace) {
                dao.setState(SyncState.REPLACE, "1")
                backup?.let { dao.setState(SyncState.BACKUP_LOCATION, it.location) }
                fingerprint?.let { dao.setState(SyncState.BACKUP_FINGERPRINT, it) }
                dao.setState(SyncSchema.CAPTURE, "0")
            } else {
                dao.setState(SyncState.FULL_RESYNC, "1")
                dao.setState(SyncSchema.CAPTURE, "1")
            }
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

    private suspend fun replacing() = dao.state(SyncState.REPLACE) == "1"

    /** A restore now would be wiped by the replace that is waiting: the person finishes or cancels the sign-in first. */
    override suspend fun blocksRestore(): Boolean = isPaired() && replacing()

    /** A restored database is a new start: next run matches it with the server again. */
    override suspend fun afterRestore(restored: Boolean) {
        if (!isPaired()) return
        // Still taking the account's data: that run replaces what was restored, and captures nothing before it.
        if (replacing()) {
            if (restored) scheduler.syncNow()
            return
        }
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
        const val MODE_REPLACE = "replace"
        const val MODE_MERGE = "merge"
    }
}
