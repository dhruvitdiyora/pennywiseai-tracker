package com.pennywiseai.tracker.data.sync

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.pennywiseai.tracker.core.DeviceSecretBox
import com.pennywiseai.tracker.data.backup.SettingsSnapshot
import com.pennywiseai.tracker.data.preferences.IgnoredAccountsStore
import com.pennywiseai.tracker.data.preferences.UserPreferencesRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.time.LocalDateTime
import javax.inject.Inject
import javax.inject.Singleton

/** Where the device token lives. Never logged, never in a backup. */
internal interface SyncTokenStore {
    suspend fun get(): String?
    suspend fun set(token: String)
    suspend fun clear()
}

private val Context.webSyncStore: DataStore<Preferences> by preferencesDataStore(
    name = "web_sync_secret",
    // An unreadable file means "no token": the Sync screen then asks to pair again.
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

/**
 * The device token sealed with its own Android Keystore key ([DeviceSecretBox], as the folder
 * backup passphrase is), in an app-private DataStore outside PennyWise backups and Android
 * backup (allowBackup=false).
 */
@Singleton
internal class KeystoreSyncTokenStore @Inject constructor(@ApplicationContext private val context: Context) : SyncTokenStore {
    override suspend fun get(): String? {
        val sealed = context.webSyncStore.data.first()[KEY] ?: return null
        // A lost Keystore key (e.g. after a device restore) opens nothing: pair again.
        return runCatching { DeviceSecretBox.open(sealed, ALIAS) }.getOrNull()
    }

    override suspend fun set(token: String) {
        val sealed = DeviceSecretBox.seal(token, ALIAS)
        context.webSyncStore.edit { it[KEY] = sealed }
    }

    override suspend fun clear() {
        context.webSyncStore.edit { it.remove(KEY) }
        runCatching { DeviceSecretBox.delete(ALIAS) }
    }

    private companion object {
        const val ALIAS = "pennywise_web_sync_token"
        val KEY = stringPreferencesKey("token_sealed")
    }
}

/**
 * This install's phone key (docs/sync-protocol.md, "One phone"): a random id made once, which
 * tells the website the same phone signing in again from a new one.
 */
internal fun interface PhoneKeyStore {
    /** The key, made on first use. */
    suspend fun get(): String
}

/**
 * The phone key, sealed with an Android Keystore key of its own ([DeviceSecretBox]) in the same
 * app-private DataStore as the token. Not in our backup files, and excluded from Android backup and
 * device transfer; should a copy reach another phone anyway, its Keystore can't open it there, so
 * that phone makes a key of its own: a restored or cloned phone is never taken for this one.
 */
@Singleton
internal class KeystorePhoneKeyStore @Inject constructor(@ApplicationContext private val context: Context) : PhoneKeyStore {
    private val lock = Mutex()

    override suspend fun get(): String = lock.withLock {
        context.webSyncStore.data.first()[KEY]?.let { sealed ->
            runCatching { DeviceSecretBox.open(sealed, ALIAS) }.getOrNull()?.takeIf { it.matches(SHAPE) }?.let { return@withLock it }
        }
        val key = newPhoneKey()
        context.webSyncStore.edit { it[KEY] = DeviceSecretBox.seal(key, ALIAS) }
        key
    }

    private companion object {
        const val ALIAS = "kharcha_phone_key"
        val KEY = stringPreferencesKey("phone_key_sealed")
        val SHAPE = Regex("^[A-Za-z0-9_-]{16,64}$")
    }
}

/** 32 random characters from A–Z a–z 0–9 - _ (what the site accepts as a phone key). */
internal fun newPhoneKey(): String {
    val bytes = ByteArray(24).also { java.security.SecureRandom().nextBytes(it) }
    return java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
}

/** The one `preferences` row: the settings the site's figures follow (protocol, Tables). */
internal interface SyncPreferences {
    /** This phone's settings in the row's shape. */
    suspend fun current(): JsonObject

    /** Takes a pulled row's settings (from another phone); device-look settings stay this phone's. */
    suspend fun apply(data: JsonObject)
}

@Singleton
internal class DataStoreSyncPreferences @Inject constructor(
    private val userPreferences: UserPreferencesRepository,
    private val ignoredAccounts: IgnoredAccountsStore,
) : SyncPreferences {
    override suspend fun current(): JsonObject {
        val s = userPreferences.exportSettings(full = true)
        fun <T> pick(map: Map<String, T?>, keys: List<String>, wrap: (T) -> JsonPrimitive) =
            JsonObject(keys.mapNotNull { k -> map[k]?.let { k to wrap(it) } }.toMap())
        return JsonObject(
            mapOf(
                "settings" to JsonObject(
                    mapOf(
                        "booleans" to pick(s.booleans, BOOLEANS) { JsonPrimitive(it) },
                        "ints" to pick(s.ints, INTS) { JsonPrimitive(it) },
                        "longs" to pick(s.longs, LONGS) { JsonPrimitive(it) },
                        "strings" to pick(s.strings, STRINGS) { JsonPrimitive(it) },
                    ),
                ),
                "app" to JsonObject(mapOf("ignored_accounts" to JsonArray(ignoredAccounts.keys().sorted().map { JsonPrimitive(it) }))),
            ),
        )
    }

    override suspend fun apply(data: JsonObject) {
        val settings = (data["settings"] as? JsonObject) ?: JsonObject(emptyMap())
        fun section(name: String) = (settings[name] as? JsonObject)?.mapValues { it.value as? JsonPrimitive } ?: emptyMap()
        val snapshot = SettingsSnapshot(
            booleans = section("booleans").filterKeys { it in BOOLEANS && it !in DEVICE_LOOK }
                .mapNotNull { (k, v) -> v?.booleanOrNull?.let { k to it } }.toMap(),
            ints = section("ints").filterKeys { it in INTS }.mapNotNull { (k, v) -> v?.intOrNull?.let { k to it } }.toMap(),
            longs = section("longs").filterKeys { it in LONGS }.mapNotNull { (k, v) -> v?.longOrNull?.let { k to it } }.toMap(),
            strings = section("strings").filterKeys { it in STRINGS }
                .mapNotNull { (k, v) -> v?.takeIf { it.isString }?.contentOrNull?.let { k to it } }.toMap(),
        )
        userPreferences.restoreSettings(snapshot) { it }
        // Additive, as a backup restore is: an account ignored here stays ignored.
        val pulled = ((data["app"] as? JsonObject)?.get("ignored_accounts") as? JsonArray)
            ?.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }.orEmpty()
        if (pulled.isNotEmpty()) ignoredAccounts.replaceAll(ignoredAccounts.keys() + pulled)
    }

    internal companion object {
        // Exactly what the server keeps (protocol, Tables → preferences).
        val BOOLEANS = listOf("count_credit_as_expense", "count_lent_borrowed_in_net_worth", "unified_currency_mode", "dark_theme_enabled")
        val INTS = listOf("budget_cycle_start_day")
        val LONGS = listOf("selected_profile_id")
        val STRINGS = listOf("base_currency", "display_currency")

        /** Kept on the server for the site's look; a phone keeps its own. */
        val DEVICE_LOOK = setOf("dark_theme_enabled")
    }
}

/** Time, so tests can set it. */
internal interface SyncClock {
    fun nowMillis(): Long
    fun localNow(): LocalDateTime

    object System : SyncClock {
        override fun nowMillis() = java.lang.System.currentTimeMillis()
        override fun localNow(): LocalDateTime = LocalDateTime.now()
    }
}
