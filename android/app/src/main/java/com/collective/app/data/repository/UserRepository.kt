package com.collective.app.data.repository

import android.util.Log
import com.collective.app.data.model.Review
import com.collective.app.data.model.User
import com.collective.app.data.model.Vehicle
import com.collective.app.data.remote.epochMillis
import com.collective.app.util.DriverVerification
import com.collective.app.data.remote.Collections
import com.collective.app.notifications.PushEvent
import com.collective.app.notifications.PushSender
import com.collective.app.data.remote.awaitOrQueue
import com.collective.app.data.remote.dto.UpdateUserRequest
import com.collective.app.data.remote.fields
import com.collective.app.data.remote.toUserMessage
import com.collective.app.data.remote.userFrom
import com.collective.app.util.GamificationEngine
import com.collective.app.util.GamifiedAction
import com.collective.app.util.NetworkMonitor
import com.collective.app.util.Resource
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UserRepository @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val firebaseAuth: FirebaseAuth,
    private val networkMonitor: NetworkMonitor,
    private val pushSender: PushSender,
) {
    val currentUserId: String? get() = firebaseAuth.currentUser?.uid

    private fun profile(userId: String) = firestore.collection(Collections.USERS).document(userId)

    /** Answered from Firestore's on-device copy when offline, if this profile has been seen before. */
    suspend fun getUser(userId: String): Resource<User> = try {
        val snapshot = profile(userId).get().await()
        if (snapshot.exists()) Resource.Success(userFrom(snapshot.id, snapshot.fields()))
        else Resource.Error("User not found")
    } catch (e: Exception) {
        Resource.Error(e.toUserMessage("Failed to load profile"))
    }

    /** Several profiles at once - e.g. the providers behind a list of cards. */
    suspend fun usersById(ids: Collection<String>): Map<String, User> = coroutineScope {
        ids.filter { it.isNotBlank() }
            .distinct()
            .map { id -> async { (getUser(id) as? Resource.Success)?.data } }
            .awaitAll()
            .filterNotNull()
            .associateBy { it.userId }
    }

    /** Every registered student. The security rules restrict this to admins. */
    suspend fun getAllUsers(): Resource<List<User>> = try {
        val snapshot = firestore.collection(Collections.USERS).limit(MAX_USERS).get().await()
        Resource.Success(snapshot.documents.map { userFrom(it.id, it.fields()) })
    } catch (e: Exception) {
        Resource.Error(e.toUserMessage("Failed to load users"))
    }

    suspend fun getCurrentUser(): Resource<User> {
        val uid = currentUserId ?: return Resource.Error("Not signed in")
        return getUser(uid)
    }

    suspend fun updateProfile(userId: String, update: UpdateUserRequest): Resource<User> = try {
        val changes = buildMap<String, Any> {
            update.firstName?.let { put("firstName", it) }
            update.lastName?.let { put("lastName", it) }
            update.university?.let { put("university", it) }
            update.phoneNumber?.let { put("phoneNumber", it) }
            update.skills?.let { put("skills", it) }
            update.transportRole?.let { put("transportRole", it) }
            update.fcmTokens?.let { put("fcmTokens", it) }
            put("updatedAt", FieldValue.serverTimestamp())
        }
        profile(userId).update(changes).awaitOrQueue(networkMonitor)
        Log.i(TAG, "Profile updated (uid=$userId, fields=${changes.keys - "updatedAt"})")
        // Reads include this device's not-yet-uploaded writes, so this returns
        // the edited profile even offline.
        getUser(userId)
    } catch (e: Exception) {
        Resource.Error(e.toUserMessage("Failed to update profile"))
    }

    /**
     * Custom feature: Gamification. Pays out [action] for [sourceId] (the
     * service, ride or booking that earned it) at most once.
     *
     * The ledger entry users/{uid}/awards/{action_sourceId} and the profile's
     * points, award count and any new badges go up in one batch. The security
     * rules check the source document really is this user's, that the points
     * match the action, and that the entry is new - so points can't be
     * farmed by repeating a write. A batch (unlike a transaction) also queues
     * offline.
     */
    suspend fun awardGamification(action: GamifiedAction, sourceId: String): Resource<User> {
        val me = currentUserId ?: return Resource.Error("Not signed in")
        val awardId = GamificationEngine.awardId(action, sourceId)
        val awardRef = profile(me).collection(Collections.AWARDS).document(awardId)
        return try {
            // Offline with nothing cached this throws - carry on and let the
            // rules turn away a duplicate when the batch uploads.
            if (runCatching { awardRef.get().await().exists() }.getOrDefault(false)) {
                Log.d(TAG, "Award $awardId already claimed - skipping")
                return getUser(me)
            }
            val user = (getUser(me) as? Resource.Success)?.data ?: User(userId = me)
            val newBadges = GamificationEngine.badgesAfterAward(user, action)
            val points = GamificationEngine.pointsFor(action)

            val batch = firestore.batch()
            batch.set(
                awardRef,
                mapOf(
                    "action" to action.name,
                    "sourceId" to sourceId,
                    "points" to points,
                    "createdAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.update(
                profile(me),
                buildMap<String, Any> {
                    put("points", FieldValue.increment(points.toLong()))
                    put("awardCounts.${action.name}", FieldValue.increment(1L))
                    put("lastAwardId", awardId)
                    if (newBadges.isNotEmpty()) put("badges", FieldValue.arrayUnion(*newBadges.toTypedArray()))
                    put("updatedAt", FieldValue.serverTimestamp())
                },
            )
            batch.commit().awaitOrQueue(networkMonitor)
            Log.i(TAG, "Award $awardId saved: +$points points, new badges=${newBadges.ifEmpty { "none" }}")
            getUser(me)
        } catch (e: Exception) {
            Resource.Error(e.toUserMessage("Failed to save progress"))
        }
    }

    /** Ids of every award this user has already been paid, e.g. "BOOKING_COMPLETED_abc123". */
    suspend fun claimedAwardIds(): Set<String> {
        val me = currentUserId ?: return emptySet()
        return try {
            profile(me).collection(Collections.AWARDS).get().await().documents.map { it.id }.toSet()
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't load claimed awards: ${e.javaClass.simpleName}")
            emptySet()
        }
    }

    /**
     * Custom feature: Driver/provider ratings. The booker of a *completed*
     * booking rates its provider/driver, once: the ratings doc's id is the
     * booking id, and the rules only accept it for a completed booking of the
     * rater's, in the same batch as the profile's sum and count.
     */
    suspend fun rateBooking(bookingId: String, targetUserId: String, stars: Int, comment: String = ""): Resource<Unit> {
        val me = currentUserId ?: return Resource.Error("Not signed in")
        if (me == targetUserId) return Resource.Error("You can't rate yourself")
        if (stars !in 1..5) return Resource.Error("A rating must be between 1 and 5 stars")
        val review = comment.trim()
        if (review.length > MAX_REVIEW_LENGTH) return Resource.Error("Keep the review under $MAX_REVIEW_LENGTH characters")
        return try {
            val batch = firestore.batch()
            batch.set(
                firestore.collection(Collections.RATINGS).document(bookingId),
                buildMap<String, Any> {
                    put("bookingId", bookingId)
                    put("raterId", me)
                    put("targetId", targetUserId)
                    put("stars", stars)
                    if (review.isNotEmpty()) put("comment", review)
                    put("createdAt", FieldValue.serverTimestamp())
                },
            )
            batch.update(
                profile(targetUserId),
                mapOf(
                    "ratingSum" to FieldValue.increment(stars.toLong()),
                    "ratingCount" to FieldValue.increment(1L),
                    "lastRatingId" to bookingId,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.commit().awaitOrQueue(networkMonitor)
            pushSender.send(PushEvent.REVIEW, bookingId)
            Log.i(TAG, "Booking $bookingId rated $stars star(s) for user $targetUserId")
            Resource.Success(Unit)
        } catch (e: Exception) {
            Resource.Error(e.toUserMessage("Failed to submit rating"))
        }
    }

    /** Stars this user has given, by booking id - so already-rated bookings show their rating instead of the stars. */
    suspend fun myRatingsByBooking(): Map<String, Int> {
        val me = currentUserId ?: return emptyMap()
        return try {
            firestore.collection(Collections.RATINGS).whereEqualTo("raterId", me).get().await()
                .documents.associate { it.id to (it.getLong("stars")?.toInt() ?: 0) }
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't load this user's ratings: ${e.javaClass.simpleName}")
            emptyMap()
        }
    }

    /**
     * Custom feature: written reviews. Everything said about [userId], newest
     * first, with each reviewer's first name only.
     */
    suspend fun reviewsFor(userId: String): Resource<List<Review>> = try {
        val docs = firestore.collection(Collections.RATINGS).whereEqualTo("targetId", userId)
            .limit(MAX_REVIEWS).get().await().documents
        val raters = usersById(docs.mapNotNull { it.getString("raterId") })
        val reviews = docs.map { doc ->
            Review(
                bookingId = doc.id,
                stars = doc.getLong("stars")?.toInt() ?: 0,
                comment = doc.getString("comment").orEmpty(),
                reviewerFirstName = raters[doc.getString("raterId")]?.firstName?.takeIf { it.isNotBlank() },
                createdAt = doc.fields().epochMillis("createdAt"),
            )
        }.sortedByDescending { it.createdAt ?: Long.MAX_VALUE }
        Resource.Success(reviews)
    } catch (e: Exception) {
        Resource.Error(e.toUserMessage("Failed to load reviews"))
    }

    /** Driver verification step 1: the driver's car and licence date, waiting for the in-person check. */
    suspend fun applyAsVerifiedDriver(vehicle: Vehicle, licenceExpiry: String): Resource<Unit> {
        val me = currentUserId ?: return Resource.Error("Not signed in")
        return try {
            profile(me).update(
                mapOf(
                    "vehicle" to mapOf(
                        "make" to vehicle.make.trim(),
                        "model" to vehicle.model.trim(),
                        "colour" to vehicle.colour.trim(),
                        "plate" to vehicle.plate,
                    ),
                    "licenceExpiry" to licenceExpiry,
                    "driverStatus" to DriverVerification.PENDING,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).awaitOrQueue(networkMonitor)
            Log.i(TAG, "Driver verification requested")
            Resource.Success(Unit)
        } catch (e: Exception) {
            Resource.Error(e.toUserMessage("Failed to send your details"))
        }
    }

    /** Stops being (or applying to be) a verified driver. */
    suspend fun withdrawDriverVerification(): Resource<Unit> {
        val me = currentUserId ?: return Resource.Error("Not signed in")
        return try {
            profile(me).update(mapOf("driverStatus" to DriverVerification.NONE, "updatedAt" to FieldValue.serverTimestamp()))
                .awaitOrQueue(networkMonitor)
            Log.i(TAG, "Driver verification withdrawn")
            Resource.Success(Unit)
        } catch (e: Exception) {
            Resource.Error(e.toUserMessage("Failed to update"))
        }
    }

    /** Admin only (the rules refuse anyone else): approve, or reject with a reason. */
    suspend fun reviewDriver(userId: String, approve: Boolean, reason: String = ""): Resource<Unit> = try {
        profile(userId).update(
            mapOf(
                "driverStatus" to if (approve) DriverVerification.VERIFIED else DriverVerification.REJECTED,
                "driverRejectReason" to if (approve) "" else reason.trim().take(200),
                "driverReviewedAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
        ).awaitOrQueue(networkMonitor)
        Log.i(TAG, "Driver $userId ${if (approve) "verified" else "rejected"} by the admin")
        Resource.Success(Unit)
    } catch (e: Exception) {
        Resource.Error(e.toUserMessage("Failed to update the driver"))
    }

    /** The admin takes a verified driver's badge away (a complaint, a lapsed licence). They can apply again. */
    suspend fun revokeDriver(userId: String, reason: String): Resource<Unit> = try {
        profile(userId).update(
            mapOf(
                "driverStatus" to DriverVerification.REVOKED,
                "driverRejectReason" to reason.trim().take(200),
                "driverReviewedAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
        ).awaitOrQueue(networkMonitor)
        Log.i(TAG, "Driver $userId had their verification revoked by the admin")
        Resource.Success(Unit)
    } catch (e: Exception) {
        Resource.Error(e.toUserMessage("Failed to revoke the driver"))
    }

    private companion object {
        const val TAG = "UserRepository"
        const val MAX_REVIEW_LENGTH = 300
        const val MAX_REVIEWS = 50L
        const val MAX_USERS = 100L
    }
}
