package com.collective.app.ui.auth

import android.content.Context
import android.util.Log
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.collective.app.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException

private const val TAG = "GoogleCredentialSignIn"

sealed interface GoogleSignInResult {
    data class Token(val idToken: String) : GoogleSignInResult
    data object Cancelled : GoogleSignInResult
    data class Failed(val message: String) : GoogleSignInResult
}

/**
 * SSO step 1: asks Credential Manager - Android's current sign-in API, which
 * replaces the deprecated GoogleSignIn client - for a Google ID token.
 * "Sign in with Google" always shows the account picker, which suits an
 * explicit "Continue with Google" button. The token then goes to
 * AuthRepository.signInWithGoogle, which exchanges it for a Firebase session.
 *
 * [context] must be an Activity: Credential Manager draws its sheet over it.
 *
 * Reference: https://developer.android.com/identity/sign-in/credential-manager-siwg
 */
suspend fun requestGoogleIdToken(context: Context): GoogleSignInResult =
    getGoogleIdToken(context, GetSignInWithGoogleOption.Builder(context.getString(R.string.default_web_client_id)).build())

/**
 * Fingerprint sign-in for a Google account: signs back in to [email] - the
 * account already used with Collective - without the account picker when
 * possible. Refuses a token for any other account.
 */
suspend fun requestGoogleIdTokenFor(context: Context, email: String): GoogleSignInResult {
    val option = GetGoogleIdOption.Builder()
        .setServerClientId(context.getString(R.string.default_web_client_id))
        .setFilterByAuthorizedAccounts(true)
        .setAutoSelectEnabled(true)
        .build()
    return getGoogleIdToken(context, option, expectedEmail = email)
}

private suspend fun getGoogleIdToken(
    context: Context,
    option: androidx.credentials.CredentialOption,
    expectedEmail: String? = null,
): GoogleSignInResult {
    val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
    return try {
        val credential = CredentialManager.create(context).getCredential(context, request).credential
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val google = GoogleIdTokenCredential.createFrom(credential.data)
            if (expectedEmail != null && !google.id.equals(expectedEmail, ignoreCase = true)) {
                Log.w(TAG, "Google returned a different account than the one set up for fingerprint sign-in")
                return GoogleSignInResult.Failed("Choose $expectedEmail - the account set up for fingerprint sign-in")
            }
            Log.d(TAG, "Credential Manager returned a Google ID token")
            GoogleSignInResult.Token(google.idToken)
        } else {
            Log.w(TAG, "Unexpected credential type: ${credential.type}")
            GoogleSignInResult.Failed("Google sign-in returned an unexpected credential")
        }
    } catch (e: GetCredentialCancellationException) {
        GoogleSignInResult.Cancelled
    } catch (e: NoCredentialException) {
        GoogleSignInResult.Failed("No Google account is available on this device")
    } catch (e: GoogleIdTokenParsingException) {
        Log.w(TAG, "Couldn't read the Google ID token", e)
        GoogleSignInResult.Failed("Google sign-in failed - please try again")
    } catch (e: GetCredentialException) {
        Log.w(TAG, "Credential Manager error: ${e.type}")
        GoogleSignInResult.Failed(e.message ?: "Google sign-in failed")
    }
}
