package com.pennywiseai.tracker.data.sync

import android.content.Context
import javax.inject.Inject
import javax.inject.Singleton

/** F-Droid: no Google sign-in (no Play services). Email and password or a pairing code instead. */
@Singleton
class UnavailableGoogleIdTokenSource @Inject constructor() : GoogleIdTokenSource {
    override val isAvailable = false

    override suspend fun idToken(activityContext: Context, webClientId: String): GoogleIdTokenResult = GoogleIdTokenResult.Failed
}
