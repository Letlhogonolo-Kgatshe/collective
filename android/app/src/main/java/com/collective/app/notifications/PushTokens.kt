package com.collective.app.notifications

import android.util.Log
import com.collective.app.data.remote.Collections
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps this phone's Firebase Cloud Messaging token on the signed-in user's
 * profile (users/{uid}.fcmTokens), which is where the backend looks when it
 * sends them a push. Added on sign-in and whenever FCM issues a new token,
 * removed on sign-out so the next person on this phone doesn't get them.
 * Reference: https://firebase.google.com/docs/cloud-messaging/manage-tokens
 */
@Singleton
class PushTokens @Inject constructor(
    private val firebaseAuth: FirebaseAuth,
    private val firestore: FirebaseFirestore,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var registeredFor: String? = null

    fun start() {
        firebaseAuth.addAuthStateListener { auth ->
            val uid = auth.currentUser?.uid
            if (uid == null) {
                registeredFor = null
            } else if (uid != registeredFor) {
                registeredFor = uid
                scope.launch {
                    val token = runCatching { FirebaseMessaging.getInstance().token.await() }
                        .onFailure { Log.w(TAG, "No push token yet: ${it.javaClass.simpleName}") }
                        .getOrNull() ?: return@launch
                    save(uid, token)
                }
            }
        }
    }

    /** FCM rotated this phone's token (CollectiveMessagingService.onNewToken). */
    fun onNewToken(token: String) {
        val uid = firebaseAuth.currentUser?.uid ?: return
        scope.launch { save(uid, token) }
    }

    /** Called just before signing out, while the profile can still be written. */
    suspend fun unregister() {
        val uid = firebaseAuth.currentUser?.uid ?: return
        registeredFor = null
        withTimeoutOrNull(UNREGISTER_TIMEOUT_MS) {
            runCatching {
                val token = FirebaseMessaging.getInstance().token.await()
                profile(uid).update("fcmTokens", FieldValue.arrayRemove(token)).await()
                FirebaseMessaging.getInstance().deleteToken().await()
                Log.i(TAG, "Push token removed from the profile")
            }.onFailure { Log.w(TAG, "Couldn't remove the push token: ${it.javaClass.simpleName}") }
        }
    }

    /**
     * A brand-new account's profile is written just after sign-in, so the
     * first attempt can find no profile yet - it tries again a little later.
     */
    private suspend fun save(uid: String, token: String) {
        for (attempt in 1..SAVE_ATTEMPTS) {
            if (firebaseAuth.currentUser?.uid != uid) return
            val saved = runCatching {
                profile(uid).update(
                    mapOf("fcmTokens" to FieldValue.arrayUnion(token), "updatedAt" to FieldValue.serverTimestamp())
                ).await()
            }
            if (saved.isSuccess) {
                Log.i(TAG, "Push token saved to the profile")
                return
            }
            Log.w(TAG, "Push token not saved (attempt $attempt): ${saved.exceptionOrNull()?.javaClass?.simpleName}")
            delay(RETRY_DELAY_MS * attempt)
        }
    }

    private fun profile(uid: String) = firestore.collection(Collections.USERS).document(uid)

    private companion object {
        const val TAG = "PushTokens"
        const val SAVE_ATTEMPTS = 3
        const val RETRY_DELAY_MS = 5_000L
        const val UNREGISTER_TIMEOUT_MS = 4_000L
    }
}
