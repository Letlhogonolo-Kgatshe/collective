package com.collective.app.data.repository

import android.util.Log
import com.collective.app.data.model.Booking
import com.collective.app.data.remote.Collections
import com.collective.app.notifications.PushEvent
import com.collective.app.notifications.PushSender
import com.collective.app.data.remote.awaitOrQueue
import com.collective.app.data.remote.bookingFrom
import com.collective.app.data.remote.createdAtMillis
import com.collective.app.data.remote.fields
import com.collective.app.data.remote.toUserMessage
import com.collective.app.util.NetworkMonitor
import com.collective.app.util.Resource
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import java.util.Date
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.QuerySnapshot
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Custom feature: Record-keeping. Bookings double as this user's transaction history (see HistoryViewModel).
 *
 * Lifecycle (enforced by firestore.rules): the booker creates a booking as
 * Pending; only the provider/driver moves it to Accepted or Declined, then
 * Accepted to Completed. Accepting a ride booking takes one of the ride's
 * seats, and cancelling an accepted one gives it back.
 */
@Singleton
class BookingRepository @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val userRepository: UserRepository,
    private val networkMonitor: NetworkMonitor,
    private val pushSender: PushSender,
) {
    private val bookings get() = firestore.collection(Collections.BOOKINGS)
    private fun ride(rideId: String) = firestore.collection(Collections.RIDES).document(rideId)

    private class RideFullException : Exception("This ride is full")

    /**
     * Works offline: the booking is saved on the device, shows up in history
     * straight away, and uploads when connectivity returns.
     */
    suspend fun createBooking(
        serviceId: String?,
        rideId: String?,
        price: Double,
        scheduledFor: Long? = null,
        note: String? = null,
    ): Resource<Booking> {
        val me = userRepository.currentUserId ?: return Resource.Error("Not signed in")
        if (serviceId == null && rideId == null) return Resource.Error("Nothing to book")
        return try {
            val listing = listing(serviceId, rideId)
                ?: return Resource.Error("That listing is no longer available")
            if (listing.ownerId == me) {
                Log.w(TAG, "Refused: user tried to book their own listing (service=$serviceId ride=$rideId)")
                return Resource.Error(
                    if (serviceId != null) "You can't book your own service" else "You can't book a seat on your own ride"
                )
            }
            if (scheduledFor != null && scheduledFor < System.currentTimeMillis()) {
                return Resource.Error("Pick a time that hasn't passed yet")
            }
            val trimmedNote = note?.trim()?.take(MAX_NOTE_LENGTH)?.ifBlank { null }
            if (listing.seatsLeft != null && listing.seatsLeft <= 0) {
                Log.w(TAG, "Refused: ride $rideId has no seats left")
                return Resource.Error("This ride is full")
            }
            val ref = bookings.document()
            val data = buildMap<String, Any?> {
                put("bookingId", ref.id)
                put("userId", me)
                put("providerId", listing.ownerId)
                put("serviceId", serviceId)
                put("rideId", rideId)
                put("status", "Pending")
                put("price", price)
                // Only written when there is one: the rules expect a note to be text and a slot a timestamp.
                scheduledFor?.let { put("scheduledFor", Timestamp(Date(it))) }
                trimmedNote?.let { put("note", it) }
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            ref.set(data).awaitOrQueue(networkMonitor)
            pushSender.send(PushEvent.BOOKING_REQUEST, ref.id)
            Log.i(TAG, "Booking ${ref.id} created: status=Pending service=$serviceId ride=$rideId provider=${listing.ownerId}")
            Resource.Success(bookingFrom(ref.id, data))
        } catch (e: Exception) {
            Resource.Error(e.toUserMessage("Booking failed"))
        }
    }

    private data class Listing(val ownerId: String, val seatsLeft: Long?)

    /** Who the booking is waiting on (the service's provider or the ride's driver), plus a ride's seats left. */
    private suspend fun listing(serviceId: String?, rideId: String?): Listing? = when {
        serviceId != null ->
            firestore.collection(Collections.SERVICES).document(serviceId).get().await()
                .getString("userId")?.let { Listing(it, seatsLeft = null) }
        rideId != null -> {
            val snapshot = ride(rideId).get().await()
            snapshot.getString("driverId")?.let { Listing(it, snapshot.getLong("availableSeats") ?: 0) }
        }
        else -> null
    }

    suspend fun getMyBookings(): Resource<List<Booking>> {
        val me = userRepository.currentUserId ?: return Resource.Error("Not signed in")
        return try {
            val mine = bookings.whereEqualTo("userId", me).limit(MAX_RESULTS).get().await().newestFirst()
            Log.d(TAG, "Loaded ${mine.size} booking(s) made by this user")
            Resource.Success(mine)
        } catch (e: Exception) {
            Resource.Error(e.toUserMessage("Failed to load bookings"))
        }
    }

    /** Bookings made against this user's own services/rides - the ones they accept or decline. */
    suspend fun getIncomingBookings(): Resource<List<Booking>> {
        val me = userRepository.currentUserId ?: return Resource.Error("Not signed in")
        return try {
            val incoming = bookings.whereEqualTo("providerId", me).limit(MAX_RESULTS).get().await()
                .newestFirst()
                .filter { it.userId != me }
            Log.d(TAG, "Loaded ${incoming.size} incoming booking request(s)")
            Resource.Success(incoming)
        } catch (e: Exception) {
            Resource.Error(e.toUserMessage("Failed to load booking requests"))
        }
    }

    private fun QuerySnapshot.newestFirst(): List<Booking> =
        documents
            .map { it.createdAtMillis() to bookingFrom(it.id, it.fields()) }
            .sortedByDescending { it.first }
            .map { it.second }

    /**
     * Deletes a booking - either party may. An *accepted* ride booking is
     * holding a seat, so the seat goes back to the ride in the same batch.
     */
    suspend fun cancelBooking(booking: Booking): Resource<Unit> = try {
        val ref = bookings.document(booking.bookingId)
        val rideId = booking.rideId
        val holdsSeat = booking.status == STATUS_ACCEPTED && rideId != null &&
            runCatching { ride(rideId).get().await().exists() }.getOrDefault(false)
        if (holdsSeat && rideId != null) {
            val batch = firestore.batch()
            batch.delete(ref)
            batch.update(
                ride(rideId),
                mapOf(
                    "availableSeats" to FieldValue.increment(1L),
                    "lastReleasedBookingId" to booking.bookingId,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.commit().awaitOrQueue(networkMonitor)
            Log.i(TAG, "Booking ${booking.bookingId} deleted; seat returned to ride $rideId")
        } else {
            ref.delete().awaitOrQueue(networkMonitor)
            Log.i(TAG, "Booking ${booking.bookingId} deleted")
        }
        Resource.Success(Unit)
    } catch (e: Exception) {
        Resource.Error(e.toUserMessage("Failed to cancel booking"))
    }

    /**
     * Moves a booking along. Only the provider/driver may, and only forwards
     * (Pending -> Accepted/Declined, Accepted -> Completed). Accepting a ride
     * booking is a transaction that also takes a seat - and fails if the ride
     * filled up in the meantime.
     */
    suspend fun updateStatus(booking: Booking, status: String): Resource<Booking> {
        val me = userRepository.currentUserId ?: return Resource.Error("Not signed in")
        if (booking.providerId != me) {
            Log.w(TAG, "Refused: only the provider can change booking ${booking.bookingId}")
            return Resource.Error("Only the provider or driver can update this booking")
        }
        if (!isValidTransition(booking.status, status)) {
            return Resource.Error("A ${booking.status.lowercase()} booking can't be marked ${status.lowercase()}")
        }
        return try {
            val ref = bookings.document(booking.bookingId)
            val rideId = booking.rideId
            if (status == STATUS_ACCEPTED && rideId != null) {
                firestore.runTransaction { transaction ->
                    val seats = transaction.get(ride(rideId)).getLong("availableSeats") ?: 0
                    if (seats <= 0) throw RideFullException()
                    transaction.update(ride(rideId), "availableSeats", seats - 1, "updatedAt", FieldValue.serverTimestamp())
                    transaction.update(ref, "status", status, "updatedAt", FieldValue.serverTimestamp())
                }.await()
                Log.i(TAG, "Booking ${booking.bookingId} accepted; one seat taken on ride $rideId")
            } else {
                ref.update(mapOf("status" to status, "updatedAt" to FieldValue.serverTimestamp()))
                    .awaitOrQueue(networkMonitor)
                Log.i(TAG, "Booking ${booking.bookingId} status changed to $status")
            }
            if (status == STATUS_ACCEPTED || status == STATUS_DECLINED) {
                pushSender.send(PushEvent.BOOKING_UPDATE, booking.bookingId)
            }
            Resource.Success(booking.copy(status = status))
        } catch (e: Exception) {
            if (e is RideFullException || e.cause is RideFullException) {
                Log.w(TAG, "Couldn't accept booking ${booking.bookingId}: ride ${booking.rideId} is full")
                Resource.Error("This ride is full - decline the request or free up a seat")
            } else {
                Resource.Error(e.toUserMessage("Failed to update booking"))
            }
        }
    }

    companion object {
        private const val TAG = "BookingRepository"
        private const val MAX_RESULTS = 100L
        private const val MAX_NOTE_LENGTH = 300
        const val STATUS_PENDING = "Pending"
        const val STATUS_ACCEPTED = "Accepted"
        const val STATUS_DECLINED = "Declined"
        const val STATUS_COMPLETED = "Completed"

        /** Mirrors validTransition() in firestore.rules. */
        fun isValidTransition(from: String, to: String): Boolean =
            (from == STATUS_PENDING && (to == STATUS_ACCEPTED || to == STATUS_DECLINED)) ||
                (from == STATUS_ACCEPTED && to == STATUS_COMPLETED)
    }
}
