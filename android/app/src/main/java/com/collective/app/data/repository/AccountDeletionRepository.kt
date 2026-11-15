package com.collective.app.data.repository

import android.util.Log
import com.collective.app.data.remote.Collections
import com.collective.app.data.remote.bookingFrom
import com.collective.app.data.remote.fields
import com.collective.app.data.remote.toUserMessage
import com.collective.app.security.BiometricCredentialStore
import com.collective.app.util.NetworkMonitor
import com.collective.app.util.Resource
import com.google.firebase.auth.AuthCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Settings -> Delete account (required by Google Play; a right under POPIA).
 *
 * Runs entirely from the app (no Cloud Functions on the free plan), in this
 * order, so a failure part-way leaves the account still usable:
 *  1. re-check who you are (Firebase only deletes after a recent sign-in);
 *  2. delete your services and ride offers;
 *  3. delete every booking you're part of - an accepted seat on someone
 *     else's ride is handed back first;
 *  4. delete the messages you sent and your block list;
 *  5. wipe the personal details on your profile, leaving an anonymous
 *     "deleted" record - so ratings and points can't be reset by deleting
 *     and re-registering, and other people's chats don't break;
 *  6. delete the Firebase sign-in account itself.
 * Messages other people sent you stay in *their* chats, no longer linked to
 * a name.
 */
@Singleton
class AccountDeletionRepository @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val firebaseAuth: FirebaseAuth,
    private val bookingRepository: BookingRepository,
    private val authRepository: AuthRepository,
    private val networkMonitor: NetworkMonitor,
    private val biometricCredentials: BiometricCredentialStore,
) {
    suspend fun deleteAccount(credential: AuthCredential): Resource<Unit> {
        val user = firebaseAuth.currentUser ?: return Resource.Error("Not signed in")
        if (!networkMonitor.isCurrentlyOnline()) {
            return Resource.Error("You need to be online to delete your account")
        }
        val uid = user.uid
        return try {
            user.reauthenticate(credential).await()
            Log.i(TAG, "Account deletion started (uid=$uid)")

            deleteAll(firestore.collection(Collections.SERVICES).whereEqualTo("userId", uid).get().await().documents.map { it.reference })
            deleteAll(firestore.collection(Collections.RIDES).whereEqualTo("driverId", uid).get().await().documents.map { it.reference })

            val bookings = firestore.collection(Collections.BOOKINGS)
            val myBookings = (
                bookings.whereEqualTo("userId", uid).get().await().documents +
                    bookings.whereEqualTo("providerId", uid).get().await().documents
                ).distinctBy { it.id }
            myBookings.forEach { doc ->
                val result = bookingRepository.cancelBooking(bookingFrom(doc.id, doc.fields()))
                if (result is Resource.Error) throw IllegalStateException(result.message)
            }

            deleteAll(firestore.collection(Collections.MESSAGES).whereEqualTo("senderId", uid).get().await().documents.map { it.reference })
            val profile = firestore.collection(Collections.USERS).document(uid)
            deleteAll(profile.collection(Collections.BLOCKED).get().await().documents.map { it.reference })

            profile.update(
                mapOf(
                    "firstName" to "",
                    "lastName" to "",
                    "university" to "",
                    "phoneNumber" to "",
                    "email" to "",
                    "skills" to emptyList<String>(),
                    "fcmTokens" to emptyList<String>(),
                    "deleted" to true,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            user.delete().await()
            Log.i(TAG, "Account deleted (uid=$uid): ${myBookings.size} booking(s) removed, profile anonymised")
            biometricCredentials.clear()
            authRepository.signOut()
            Resource.Success(Unit)
        } catch (e: FirebaseAuthInvalidCredentialsException) {
            Log.w(TAG, "Account deletion stopped: identity check failed")
            Resource.Error("That password isn't right")
        } catch (e: FirebaseAuthInvalidUserException) {
            Log.w(TAG, "Account deletion stopped: signed in with a different account")
            Resource.Error("Confirm with the same account you're signed in with")
        } catch (e: Exception) {
            Log.w(TAG, "Account deletion failed: ${e.javaClass.simpleName}")
            Resource.Error(e.toUserMessage("Couldn't finish deleting your account - please try again"))
        }
    }

    /** Batched deletes, at most 450 per batch (Firestore allows 500 writes). */
    private suspend fun deleteAll(refs: List<DocumentReference>) {
        refs.chunked(450).forEach { chunk ->
            val batch = firestore.batch()
            chunk.forEach(batch::delete)
            batch.commit().await()
        }
    }

    private companion object {
        const val TAG = "AccountDeletion"
    }
}
