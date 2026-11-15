package com.collective.app.data.remote.dto

/*
 * Form payloads the screens hand to the repositories. They stay in this
 * package so existing call sites and tests don't have to move, but nothing is
 * sent to a REST API any more - the repositories write these straight to
 * Firestore.
 */

data class UpdateUserRequest(
    val firstName: String? = null,
    val lastName: String? = null,
    val university: String? = null,
    val phoneNumber: String? = null,
    val skills: List<String>? = null,
    val transportRole: String? = null,
    val fcmTokens: List<String>? = null,
)

data class CreateServiceRequest(
    val title: String,
    val description: String,
    val category: String,
    val price: Double,
    val availability: String,
)

data class CreateRideRequest(
    val pickupLocation: String,
    val destination: String,
    val date: String,
    val time: String,
    val availableSeats: Int,
    val price: Double,
    val isCarpool: Boolean,
    val recurringDays: List<String> = emptyList(),
    val pickupLat: Double? = null,
    val pickupLng: Double? = null,
    val destinationLat: Double? = null,
    val destinationLng: Double? = null,
)
