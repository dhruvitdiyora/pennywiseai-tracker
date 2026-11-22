package com.pennywiseai.tracker.data.preferences

/**
 * The F-Droid "Support development" nudge. This fork has no Pro, so the cached Pro
 * state, the website license and the statement-import limit upstream keeps here are
 * gone. Backed by the single user_preferences DataStore through [UserPreferencesRepository].
 */
interface BillingPreferences {
    /** Decides and records the support nudge in one edit: true at most once per cooldown. */
    suspend fun claimSupportNudge(): Boolean
}
