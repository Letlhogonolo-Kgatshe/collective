package com.collective.app.data.repository

import android.util.Log
import com.collective.app.data.model.Ride
import com.collective.app.data.remote.Collections
import com.collective.app.data.remote.awaitOrQueue
import com.collective.app.data.remote.createdAtMillis
import com.collective.app.data.remote.dto.CreateRideRequest
import com.collective.app.data.remote.fields
import com.collective.app.data.remote.rideFrom
import com.collective.app.data.remote.toUserMessage
import com.collective.app.util.DriverVerification
import com.collective.app.util.NetworkMonitor
import com.collective.app.util.Resource
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/** Rides offered by student drivers. Reads fall back to Firestore's on-device copy when offline. */
@Singleton
class RideRepository @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val userRepository: UserRepository,
    private val networkMonitor: NetworkMonitor,
) {
    private val rides get() = firestore.collection(Collections.RIDES)

    /** [carpoolOnly]: null for every ride, true/false to filter on the carpool flag. */
    suspend fun refreshRides(carpoolOnly: Boolean?): Resource<List<Ride>> = try {
        var query: Query = rides
        carpoolOnly?.let { query = query.whereEqualTo("isCarpool", it) }
        val list = query.limit(MAX_RESULTS).get().await().documents
            .map { it.createdAtMillis() to rideFrom(it.id, it.fields()) }
            .sortedByDescending { it.first }
            .map { it.second }
        Log.d(TAG, "Loaded ${list.size} ride(s) (carpoolOnly=$carpoolOnly)")
        Resource.Success(withDrivers(list))
    } catch (e: Exception) {
        Resource.Error(e.toUserMessage("Failed to load rides"))
    }

    suspend fun getRideById(id: String): Resource<Ride> = try {
        val snapshot = rides.document(id).get().await()
        if (snapshot.exists()) Resource.Success(withDrivers(listOf(rideFrom(snapshot.id, snapshot.fields()))).first())
        else Resource.Error("Ride not found")
    } catch (e: Exception) {
        Resource.Error(e.toUserMessage("Failed to load ride"))
    }

    /** How many rides [userId] has offered - for the profile stats. */
    suspend fun countByDriver(userId: String): Int = try {
        rides.whereEqualTo("driverId", userId).limit(MAX_RESULTS).get().await().size()
    } catch (e: Exception) {
        0
    }

    /** Works offline: the ride is visible at once and uploads when connectivity returns. */
    suspend fun createRide(request: CreateRideRequest): Resource<Ride> {
        val me = userRepository.currentUserId ?: return Resource.Error("Not signed in")
        if (request.availableSeats < 1) return Resource.Error("Offer at least one seat")
        if (request.price < 0) return Resource.Error("Price can't be negative")
        // Only drivers the admin has checked in person may offer rides (firestore.rules enforces it too).
        val driver = (userRepository.getUser(me) as? Resource.Success)?.data
        if (driver == null || !DriverVerification.isVerified(driver)) {
            Log.w(TAG, "Refused: ride offered by a driver who isn't verified")
            return Resource.Error(NOT_VERIFIED_MESSAGE)
        }
        return try {
            val ref = rides.document()
            val data = mapOf(
                "rideId" to ref.id,
                "driverId" to me,
                "pickupLocation" to request.pickupLocation.trim(),
                "destination" to request.destination.trim(),
                "date" to request.date,
                "time" to request.time,
                "availableSeats" to request.availableSeats,
                "price" to request.price,
                "isCarpool" to request.isCarpool,
                "recurringDays" to if (request.isCarpool) request.recurringDays else emptyList(),
                "pickupLat" to request.pickupLat,
                "pickupLng" to request.pickupLng,
                "destinationLat" to request.destinationLat,
                "destinationLng" to request.destinationLng,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            ref.set(data).awaitOrQueue(networkMonitor)
            Log.i(TAG, "Ride ${ref.id} offered: ${request.pickupLocation} -> ${request.destination}, ${request.availableSeats} seat(s)")
            Resource.Success(rideFrom(ref.id, data))
        } catch (e: Exception) {
            Resource.Error(e.toUserMessage("Failed to offer ride"))
        }
    }

    suspend fun deleteRide(id: String): Resource<Unit> = try {
        rides.document(id).delete().awaitOrQueue(networkMonitor)
        Log.i(TAG, "Ride $id deleted by its driver")
        Resource.Success(Unit)
    } catch (e: Exception) {
        Resource.Error(e.toUserMessage("Failed to remove ride"))
    }

    private suspend fun withDrivers(list: List<Ride>): List<Ride> {
        val drivers = userRepository.usersById(list.map { it.driverId })
        return list.map { ride ->
            val driver = drivers[ride.driverId] ?: return@map ride
            ride.copy(
                driverName = driver.fullName.takeIf { it.isNotBlank() },
                driverRating = driver.rating,
                // Badge and car only for drivers the admin has verified in person.
                driverVerified = DriverVerification.isVerified(driver),
                vehicleDescription = driver.vehicle?.description?.takeIf { DriverVerification.isVerified(driver) },
            )
        }
    }

    companion object {
        private const val TAG = "RideRepository"
        private const val MAX_RESULTS = 100L
        const val NOT_VERIFIED_MESSAGE =
            "Only verified drivers can offer rides. Get verified in Settings > Driver verification."
    }
}
