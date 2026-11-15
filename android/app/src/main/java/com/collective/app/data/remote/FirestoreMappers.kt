package com.collective.app.data.remote

import com.collective.app.data.model.Booking
import com.collective.app.data.model.Message
import com.collective.app.data.model.Ride
import com.collective.app.data.model.Service
import com.collective.app.data.model.User
import com.collective.app.data.model.Vehicle
import com.google.firebase.Timestamp
import java.util.Date

/** Firestore collection names. */
object Collections {
    const val USERS = "users"
    const val SERVICES = "services"
    const val RIDES = "rides"
    const val BOOKINGS = "bookings"
    const val MESSAGES = "messages"
    const val RATINGS = "ratings"
    const val REPORTS = "reports"

    /** Subcollections of users/{uid}. */
    const val AWARDS = "awards"
    const val BLOCKED = "blocked"
}

/*
 * Document -> model conversion. These take the plain field map
 * (DocumentSnapshot.getData) rather than a DocumentSnapshot, so they're pure
 * and unit-testable without Firebase. Every field is read defensively:
 * documents here were written by three different clients over the project's
 * life (the seed script, the old REST API, and now the app), so a missing or
 * differently-typed field falls back to a default instead of crashing.
 */

fun userFrom(id: String, data: Map<String, Any?>): User {
    val ratingCount = data.int("ratingCount")
    return User(
        userId = data.string("userId").ifBlank { id },
        firstName = data.string("firstName"),
        lastName = data.string("lastName"),
        university = data.string("university"),
        email = data.string("email"),
        phoneNumber = data.string("phoneNumber"),
        rating = averageRating(data.doubleOrNull("ratingSum"), ratingCount, data.double("rating")),
        ratingCount = ratingCount,
        points = data.int("points"),
        badges = data.stringList("badges"),
        transportRole = data.string("transportRole").ifBlank { "passenger" },
        skills = data.stringList("skills"),
        fcmTokens = data.stringList("fcmTokens"),
        awardCounts = (data["awardCounts"] as? Map<*, *>)
            ?.mapNotNull { (key, value) ->
                val name = key as? String ?: return@mapNotNull null
                val count = (value as? Number)?.toInt() ?: return@mapNotNull null
                name to count
            }
            ?.toMap()
            .orEmpty(),
        deleted = data["deleted"] as? Boolean ?: false,
        driverStatus = data.string("driverStatus").ifBlank { "none" },
        vehicle = (data["vehicle"] as? Map<*, *>)?.let { v ->
            Vehicle(
                make = v["make"] as? String ?: "",
                model = v["model"] as? String ?: "",
                colour = v["colour"] as? String ?: "",
                plate = v["plate"] as? String ?: "",
            )
        },
        licenceExpiry = data.string("licenceExpiry"),
        driverRejectReason = data.string("driverRejectReason"),
    )
}

/**
 * Ratings are stored as a running sum and count, which the app can bump
 * atomically (and offline) with FieldValue.increment - a stored average
 * would need a read-modify-write transaction, and those can't run offline.
 * Profiles written before ratingSum existed keep their stored average.
 */
fun averageRating(ratingSum: Double?, ratingCount: Int, legacyAverage: Double): Double =
    if (ratingSum != null && ratingCount > 0) ratingSum / ratingCount else legacyAverage

fun serviceFrom(id: String, data: Map<String, Any?>) = Service(
    serviceId = data.string("serviceId").ifBlank { id },
    userId = data.string("userId"),
    title = data.string("title"),
    description = data.string("description"),
    category = data.string("category").ifBlank { "other" },
    price = data.double("price"),
    availability = data.string("availability"),
)

fun rideFrom(id: String, data: Map<String, Any?>) = Ride(
    rideId = data.string("rideId").ifBlank { id },
    driverId = data.string("driverId"),
    pickupLocation = data.string("pickupLocation"),
    destination = data.string("destination"),
    date = data.string("date"),
    time = data.string("time"),
    availableSeats = data.int("availableSeats"),
    price = data.double("price"),
    isCarpool = data["isCarpool"] as? Boolean ?: false,
    recurringDays = data.stringList("recurringDays"),
    pickupLat = data.doubleOrNull("pickupLat"),
    pickupLng = data.doubleOrNull("pickupLng"),
    destinationLat = data.doubleOrNull("destinationLat"),
    destinationLng = data.doubleOrNull("destinationLng"),
)

fun bookingFrom(id: String, data: Map<String, Any?>) = Booking(
    bookingId = data.string("bookingId").ifBlank { id },
    userId = data.string("userId"),
    providerId = data.stringOrNull("providerId"),
    serviceId = data.stringOrNull("serviceId"),
    rideId = data.stringOrNull("rideId"),
    status = data.string("status").ifBlank { "Pending" },
    price = data.double("price"),
    createdAt = data.epochMillis("createdAt"),
    scheduledFor = data.epochMillis("scheduledFor"),
    note = data.stringOrNull("note"),
)

/**
 * [isPending] is true while a message exists only on this device - written
 * offline, or not yet acknowledged by Firestore.
 */
fun messageFrom(id: String, data: Map<String, Any?>, isPending: Boolean = false) = Message(
    messageId = data.string("messageId").ifBlank { id },
    senderId = data.string("senderId"),
    receiverId = data.string("receiverId"),
    message = data.string("message"),
    timestamp = data.epochMillis("timestamp") ?: System.currentTimeMillis(),
    read = data["read"] as? Boolean ?: false,
    edited = data["edited"] as? Boolean ?: false,
    hiddenFor = data.stringList("hiddenFor"),
    isPending = isPending,
)

internal fun Map<String, Any?>.epochMillis(key: String): Long? = when (val value = this[key]) {
    is Timestamp -> value.toDate().time
    is Date -> value.time
    is Number -> value.toLong()
    else -> null
}

private fun Map<String, Any?>.string(key: String): String = this[key] as? String ?: ""

private fun Map<String, Any?>.stringOrNull(key: String): String? =
    (this[key] as? String)?.takeIf { it.isNotBlank() }

private fun Map<String, Any?>.double(key: String): Double = (this[key] as? Number)?.toDouble() ?: 0.0

private fun Map<String, Any?>.doubleOrNull(key: String): Double? = (this[key] as? Number)?.toDouble()

private fun Map<String, Any?>.int(key: String): Int = (this[key] as? Number)?.toInt() ?: 0

private fun Map<String, Any?>.stringList(key: String): List<String> =
    (this[key] as? List<*>)?.filterIsInstance<String>() ?: emptyList()
