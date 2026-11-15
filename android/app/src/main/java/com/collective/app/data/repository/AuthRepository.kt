package com.collective.app.data.repository

import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import com.collective.app.data.model.User
import com.collective.app.data.remote.Collections
import com.collective.app.data.remote.awaitOrQueue
import com.collective.app.data.remote.fields
import com.collective.app.data.remote.toUserMessage
import com.collective.app.data.remote.userFrom
import com.collective.app.security.BiometricCredentialStore
import com.collective.app.util.NetworkMonitor
import com.collective.app.util.PhoneCheck
import com.collective.app.util.SaPhoneNumbers
import com.collective.app.util.Resource
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.FirebaseNetworkException
import com.collective.app.data.remote.UserMessages
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.collective.app.notifications.PushTokens
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Owns everything sign-in related. Firebase Auth is the identity provider
 * (email/password + Google SSO); the matching profile lives in the Firestore
 * `users` collection, read and created here directly.
 *
 * Sign-in outcomes are logged under the tag "AuthRepository" (uids only -
 * never emails, passwords or tokens).
 */
@Singleton
class AuthRepository @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val firebaseAuth: FirebaseAuth,
    private val firestore: FirebaseFirestore,
    private val networkMonitor: NetworkMonitor,
    private val biometricCredentials: BiometricCredentialStore,
    private val pushTokens: PushTokens,
) {

    val currentFirebaseUser: FirebaseUser? get() = firebaseAuth.currentUser
    val isSignedIn: Boolean get() = firebaseAuth.currentUser != null

    /** Emits the Firebase auth state (null = signed out) for reactive nav (Login vs Home start destination). */
    fun observeAuthState(): Flow<FirebaseUser?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { auth -> trySend(auth.currentUser) }
        firebaseAuth.addAuthStateListener(listener)
        awaitClose { firebaseAuth.removeAuthStateListener(listener) }
    }

    suspend fun signInWithEmail(email: String, password: String): Resource<User> = try {
        firebaseAuth.signInWithEmailAndPassword(email, password).await()
        Log.i(TAG, "Email sign-in succeeded (uid=${firebaseAuth.currentUser?.uid})")
        loadOrCreateProfile()
    } catch (e: FirebaseAuthInvalidCredentialsException) {
        Log.w(TAG, "Email sign-in failed: wrong email or password")
        Resource.Error(WRONG_CREDENTIALS)
    } catch (e: FirebaseNetworkException) {
        Log.w(TAG, "Email sign-in failed: no connection")
        Resource.Error(UserMessages.OFFLINE)
    } catch (e: Exception) {
        // Firebase's own message is technical English - logged, not shown.
        Log.w(TAG, "Email sign-in failed: ${e.javaClass.simpleName}: ${e.message}")
        Resource.Error(SIGN_IN_FAILED)
    }

    suspend fun registerWithEmail(
        email: String,
        password: String,
        firstName: String,
        lastName: String,
        university: String,
        phoneNumber: String,
    ): Resource<User> {
        return try {
            val firebaseUser = firebaseAuth.createUserWithEmailAndPassword(email, password).await().user
                ?: return Resource.Error("Registration failed")
            val profile = newProfile(firebaseUser.uid, email, firstName, lastName, university, phoneNumber)
            Log.i(TAG, "Firebase account created (uid=${firebaseUser.uid}); writing its profile")
            profileRef(firebaseUser.uid).set(profile).awaitOrQueue(networkMonitor)
            Resource.Success(userFrom(firebaseUser.uid, profile))
        } catch (e: FirebaseAuthUserCollisionException) {
            Log.w(TAG, "Registration failed: email already registered")
            Resource.Error(EMAIL_IN_USE)
        } catch (e: FirebaseAuthWeakPasswordException) {
            Log.w(TAG, "Registration failed: weak password")
            Resource.Error(WEAK_PASSWORD)
        } catch (e: FirebaseAuthInvalidCredentialsException) {
            Log.w(TAG, "Registration failed: malformed email")
            Resource.Error(INVALID_EMAIL)
        } catch (e: Exception) {
            Log.w(TAG, "Registration failed: ${e.javaClass.simpleName}")
            Resource.Error(e.toUserMessage("Registration failed"))
        }
    }

    /** SSO: exchanges a Google ID token (from Credential Manager - see ui/auth/GoogleCredentialSignIn.kt) for a Firebase session. */
    suspend fun signInWithGoogle(googleIdToken: String): Resource<User> = try {
        val credential = GoogleAuthProvider.getCredential(googleIdToken, null)
        firebaseAuth.signInWithCredential(credential).await()
        Log.i(TAG, "Google SSO sign-in succeeded (uid=${firebaseAuth.currentUser?.uid})")
        loadOrCreateProfile()
    } catch (e: FirebaseNetworkException) {
        Log.w(TAG, "Google SSO sign-in failed: no connection")
        Resource.Error(UserMessages.OFFLINE)
    } catch (e: Exception) {
        Log.w(TAG, "Google SSO sign-in failed: ${e.javaClass.simpleName}: ${e.message}")
        Resource.Error(SIGN_IN_FAILED)
    }

    /**
     * After any successful Firebase sign-in: load the user's profile, creating
     * it for a first-time Google user.
     *
     * A profile is only created when the *server* says there isn't one. A
     * "missing" answer from the offline cache just means this device hasn't
     * seen the profile yet, and creating one then would overwrite the real
     * profile when the write uploads.
     */
    private suspend fun loadOrCreateProfile(): Resource<User> {
        val firebaseUser = firebaseAuth.currentUser ?: return Resource.Error("Sign-in failed")
        val uid = firebaseUser.uid
        return try {
            val snapshot = profileRef(uid).get().await()
            when {
                snapshot.exists() -> {
                    Log.d(TAG, "Loaded existing profile (uid=$uid)")
                    Resource.Success(userFrom(snapshot.id, snapshot.fields()))
                }
                snapshot.metadata.isFromCache -> {
                    Log.i(TAG, "Profile not on this device yet and offline - continuing with a stand-in (uid=$uid)")
                    Resource.Success(offlineStandIn(firebaseUser))
                }
                else -> {
                    Log.i(TAG, "No profile on the server for uid=$uid - first sign-in, creating one")
                    val names = firebaseUser.displayName.orEmpty().split(" ", limit = 2)
                    val profile = newProfile(
                        uid = uid,
                        email = firebaseUser.email.orEmpty(),
                        firstName = names.getOrElse(0) { "" },
                        lastName = names.getOrElse(1) { "" },
                        university = "",
                        // Kept only if it's a valid SA cellphone number (the rules refuse anything else).
                        phoneNumber = firebaseUser.phoneNumber
                            ?.let { (SaPhoneNumbers.check(it) as? PhoneCheck.Valid)?.e164 }
                            .orEmpty(),
                    )
                    profileRef(uid).set(profile).awaitOrQueue(networkMonitor)
                    Resource.Success(userFrom(uid, profile))
                }
            }
        } catch (e: FirebaseFirestoreException) {
            if (e.code == FirebaseFirestoreException.Code.UNAVAILABLE) {
                // Credentials were fine; the profile just isn't on this device
                // yet. Carry on - screens load it once there's a connection.
                Resource.Success(offlineStandIn(firebaseUser))
            } else {
                // Don't leave a half-signed-in session behind (the nav graph
                // would skip Login) when the profile can't be read at all.
                Log.w(TAG, "Profile couldn't be read (${e.code}) - signing out so Login shows again")
                firebaseAuth.signOut()
                Resource.Error(e.toUserMessage("Could not load your Collective profile"))
            }
        }
    }

    private fun offlineStandIn(firebaseUser: FirebaseUser) =
        User(userId = firebaseUser.uid, email = firebaseUser.email.orEmpty())

    private fun profileRef(uid: String) = firestore.collection(Collections.USERS).document(uid)

    /** Field-for-field what the old /auth/register endpoint wrote, with ratings as a sum + count. */
    private fun newProfile(
        uid: String,
        email: String,
        firstName: String,
        lastName: String,
        university: String,
        phoneNumber: String,
    ): Map<String, Any> = mapOf(
        "userId" to uid,
        "firstName" to firstName.trim(),
        "lastName" to lastName.trim(),
        "university" to university.trim(),
        "email" to email.trim(),
        "phoneNumber" to phoneNumber.trim(),
        "rating" to 0.0,
        "ratingSum" to 0.0,
        "ratingCount" to 0,
        "points" to 0,
        "badges" to emptyList<String>(),
        "transportRole" to "passenger",
        "skills" to emptyList<String>(),
        "fcmTokens" to emptyList<String>(),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
    )

    /** Checks [password] against the signed-in account (used before saving it for fingerprint sign-in). */
    suspend fun verifyPassword(password: String): Resource<Unit> {
        val user = firebaseAuth.currentUser ?: return Resource.Error("Not signed in")
        val email = user.email ?: return Resource.Error("This account has no email address")
        return try {
            user.reauthenticate(EmailAuthProvider.getCredential(email, password)).await()
            Resource.Success(Unit)
        } catch (e: FirebaseAuthInvalidCredentialsException) {
            Resource.Error("That password isn't right")
        } catch (e: Exception) {
            Resource.Error(e.toUserMessage("Couldn't check your password"))
        }
    }

    val currentDisplayName: String get() = firebaseAuth.currentUser?.displayName.orEmpty()

    /** True for accounts that sign in with an email + password (not Google-only). */
    val hasPasswordSignIn: Boolean
        get() = firebaseAuth.currentUser?.providerData?.any { it.providerId == EmailAuthProvider.PROVIDER_ID } == true

    val currentEmail: String? get() = firebaseAuth.currentUser?.email

    /**
     * Forgot password: Firebase emails a reset link. Firebase doesn't say
     * whether an account exists for the address (so the screen can't be used
     * to probe for accounts), so success just means "sent if it exists".
     */
    suspend fun sendPasswordReset(email: String): Resource<Unit> {
        val address = email.trim()
        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(address).matches()) {
            return Resource.Error("Enter a valid email address")
        }
        return try {
            firebaseAuth.sendPasswordResetEmail(address).await()
            Log.i(TAG, "Password reset email requested")
            Resource.Success(Unit)
        } catch (e: FirebaseAuthInvalidUserException) {
            // Older projects without email-enumeration protection report a
            // missing account; answer exactly as for an existing one.
            Log.i(TAG, "Password reset requested for an address with no account")
            Resource.Success(Unit)
        } catch (e: FirebaseAuthInvalidCredentialsException) {
            Resource.Error("Enter a valid email address")
        } catch (e: Exception) {
            Log.w(TAG, "Password reset failed: ${e.javaClass.simpleName}")
            Resource.Error(e.toUserMessage("Couldn't send the reset email"))
        }
    }

    suspend fun signOut() {
        Log.i(TAG, "Signing out (uid=${firebaseAuth.currentUser?.uid})")
        // Stop this phone getting the account's push notifications.
        pushTokens.unregister()
        firebaseAuth.signOut()
        // Forget the Google account picked last time, so the next Google
        // sign-in asks which account to use instead of reusing it silently -
        // unless fingerprint sign-in is set up for that Google account, which
        // relies on signing straight back in to it.
        if (biometricCredentials.account()?.isGoogle != true) {
            runCatching { CredentialManager.create(appContext).clearCredentialState(ClearCredentialStateRequest()) }
                .onFailure { Log.w(TAG, "Couldn't clear the saved Google credential: ${it.javaClass.simpleName}") }
        }
    }

    companion object {
        private const val TAG = "AuthRepository"
        const val WRONG_CREDENTIALS = "Wrong email or password"
        const val SIGN_IN_FAILED = "Sign-in failed"
        const val EMAIL_IN_USE = "That email is already registered - sign in instead"
        const val WEAK_PASSWORD = "Choose a stronger password"
        const val INVALID_EMAIL = "Enter a valid email address"
    }
}
