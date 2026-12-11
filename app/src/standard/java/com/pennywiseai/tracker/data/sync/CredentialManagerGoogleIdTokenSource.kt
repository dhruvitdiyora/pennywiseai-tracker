package com.pennywiseai.tracker.data.sync

import android.content.Context
import android.util.Log
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import kotlinx.coroutines.CancellationException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Google's ID token through Android Credential Manager ("Sign in with Google" button flow).
 * `serverClientId` is the website's web client id, so the token's audience is the website,
 * which checks it. Google matches the app by its Android OAuth client (package name and
 * signing SHA-1, registered by whoever runs the website); no client id is in the app.
 */
@Singleton
class CredentialManagerGoogleIdTokenSource @Inject constructor() : GoogleIdTokenSource {
    override val isAvailable = true

    override suspend fun idToken(activityContext: Context, webClientId: String): GoogleIdTokenResult {
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(GetSignInWithGoogleOption.Builder(serverClientId = webClientId).build())
            .build()
        return try {
            val credential = CredentialManager.create(activityContext).getCredential(activityContext, request).credential
            if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                GoogleIdTokenResult.Token(GoogleIdTokenCredential.createFrom(credential.data).idToken)
            } else {
                GoogleIdTokenResult.Failed
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: GetCredentialCancellationException) {
            GoogleIdTokenResult.Cancelled
        } catch (e: NoCredentialException) {
            GoogleIdTokenResult.NoAccount
        } catch (e: GoogleIdTokenParsingException) {
            GoogleIdTokenResult.Failed
        } catch (e: GetCredentialException) {
            // Only the exception's type: its message can carry account details.
            Log.w(TAG, "Google sign-in failed: ${e.type}")
            if (e.type.contains("DEVELOPER", ignoreCase = true) || e.type.contains("CONFIGURATION", ignoreCase = true)) {
                GoogleIdTokenResult.NotConfigured
            } else {
                GoogleIdTokenResult.Failed
            }
        }
    }

    private companion object {
        const val TAG = "WebSyncGoogle"
    }
}
