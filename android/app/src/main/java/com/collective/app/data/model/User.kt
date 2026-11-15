package com.collective.app.data.model

/** Mirrors the `users` Firestore collection / backend UserProfile type. */
data class User(
    val userId: String = "",
    val firstName: String = "",
    val lastName: String = "",
    val university: String = "",
    val email: String = "",
    val phoneNumber: String = "",
    val rating: Double = 0.0,
    val ratingCount: Int = 0,
    val points: Int = 0,
    val badges: List<String> = emptyList(),
    val transportRole: String = "passenger", // "driver" | "passenger" | "both"
    val skills: List<String> = emptyList(),
    val fcmTokens: List<String> = emptyList(),
    /** How many times each GamifiedAction has paid out - the counts badges are judged on. */
    val awardCounts: Map<String, Int> = emptyMap(),
    /** The account was deleted; only an anonymous record remains. */
    val deleted: Boolean = false,
    /** Driver verification (checked in person by the admin): none, pending, verified or rejected. */
    val driverStatus: String = "none",
    val vehicle: Vehicle? = null,
    /** Driver's licence expiry, yyyy-MM-dd - the badge lapses after it. */
    val licenceExpiry: String = "",
    val driverRejectReason: String = "",
) {
    val fullName: String get() = "$firstName $lastName".trim()
    val initials: String get() = listOfNotNull(
        firstName.firstOrNull()?.uppercaseChar(),
        lastName.firstOrNull()?.uppercaseChar()
    ).joinToString("")
}

/** The car a driver uses - shown on ride cards so passengers can recognise it at pickup. */
data class Vehicle(
    val make: String = "",
    val model: String = "",
    val colour: String = "",
    val plate: String = "",
) {
    /** "White VW Polo · CA 123-456" */
    val description: String
        get() = listOf(colour, make, model).filter { it.isNotBlank() }.joinToString(" ") +
            if (plate.isNotBlank()) " · $plate" else ""
}
