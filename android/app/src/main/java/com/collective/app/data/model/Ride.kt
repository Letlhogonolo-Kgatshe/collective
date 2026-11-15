package com.collective.app.data.model

/** Mirrors the `rides` Firestore collection / backend Ride type. */
data class Ride(
    val rideId: String = "",
    val driverId: String = "",
    val pickupLocation: String = "",
    val destination: String = "",
    val date: String = "",
    val time: String = "",
    val availableSeats: Int = 0,
    val price: Double = 0.0,
    val isCarpool: Boolean = false,
    /** Carpools only: the weekdays it runs, as "MON".."SUN". A one-off trip uses [date] instead. */
    val recurringDays: List<String> = emptyList(),
    val pickupLat: Double? = null,
    val pickupLng: Double? = null,
    val destinationLat: Double? = null,
    val destinationLng: Double? = null,
    val driverName: String? = null,
    val driverRating: Double? = null,
    /** Joined from the driver's profile: verified in person, and still within their licence date. */
    val driverVerified: Boolean = false,
    val vehicleDescription: String? = null,
)
