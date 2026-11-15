package com.collective.app.data.model

/** Mirrors the `bookings` Firestore collection. */
data class Booking(
    val bookingId: String = "",
    val userId: String = "",
    /**
     * Owner of the booked service or ride. Stored on the booking so each
     * party can query their side of it directly under the security rules.
     */
    val providerId: String? = null,
    val serviceId: String? = null,
    val rideId: String? = null,
    val status: String = "Pending", // Pending | Accepted | Declined | Completed
    val price: Double = 0.0,
    /** When it was booked (epoch millis); null for a booking not yet acknowledged by the server. */
    val createdAt: Long? = null,
    /** Services: the time slot asked for (epoch millis), and an optional note to the provider. */
    val scheduledFor: Long? = null,
    val note: String? = null,
)
