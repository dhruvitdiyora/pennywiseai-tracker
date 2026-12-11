package com.pennywiseai.tracker.data.sync

import android.content.Context

/** What asking Android for a Google ID token came to. The token itself is never logged. */
sealed interface GoogleIdTokenResult {
    data class Token(val idToken: String) : GoogleIdTokenResult

    /** The person closed the account picker. */
    data object Cancelled : GoogleIdTokenResult

    /** No Google account on this phone (or none that can be used). */
    data object NoAccount : GoogleIdTokenResult

    /** Google refused the app (no Android OAuth client for this package and signing key). */
    data object NotConfigured : GoogleIdTokenResult

    data object Failed : GoogleIdTokenResult
}

/**
 * "Sign in with Google" for web sync. The standard flavor asks Credential Manager for an ID
 * token addressed to the website's web client id (from the site's `/api/sync/config`, never
 * built in); the F-Droid flavor has no Google code and reports [isAvailable] false.
 */
interface GoogleIdTokenSource {
    val isAvailable: Boolean

    /** [activityContext] must be an Activity: Credential Manager shows its sheet over it. */
    suspend fun idToken(activityContext: Context, webClientId: String): GoogleIdTokenResult
}
