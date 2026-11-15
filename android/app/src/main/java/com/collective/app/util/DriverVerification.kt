package com.collective.app.util

import com.collective.app.data.model.User
import java.time.LocalDate
import java.time.format.DateTimeParseException

/**
 * Verified drivers, checked in person (no document uploads, so no file
 * storage is needed): the driver enters their car and licence expiry in the
 * app, brings their driver's licence and the car's licence disc to the campus
 * admin office, and the admin approves them in the app. firestore.rules lets
 * drivers only request ("pending") or withdraw ("none"); only the admin can
 * set "verified" or "rejected", and later "revoked".
 */
object DriverVerification {
    const val NONE = "none"
    const val PENDING = "pending"
    const val VERIFIED = "verified"
    const val REJECTED = "rejected"
    /** Was verified, until the admin took it away. Applying again goes back to [PENDING]. */
    const val REVOKED = "revoked"

    private val PLATE_CHARS = Regex("^[A-Z0-9 -]+$")

    /** The badge shows only while verified *and* the licence hasn't expired. */
    fun isVerified(user: User, today: LocalDate = LocalDate.now()): Boolean =
        user.driverStatus == VERIFIED && !isExpired(user.licenceExpiry, today)

    fun isExpired(licenceExpiry: String, today: LocalDate = LocalDate.now()): Boolean = try {
        LocalDate.parse(licenceExpiry).isBefore(today)
    } catch (e: DateTimeParseException) {
        true
    }

    /** "ca 123-456 " -> "CA 123-456" */
    fun normalizePlate(input: String): String = input.trim().uppercase().replace(Regex("\\s+"), " ")

    /**
     * South African plates vary by province and include personalised ones
     * ("CA 123-456", "ABC 123 GP", "THABO WP"), so this checks shape only:
     * letters, digits, spaces and hyphens, 2 to 10 characters besides spaces/hyphens.
     */
    fun isValidPlate(plate: String): Boolean {
        val normalized = normalizePlate(plate)
        val core = normalized.count { it.isLetterOrDigit() }
        return PLATE_CHARS.matches(normalized) && core in 2..10
    }

    /** First problem with the application form, or null if it can be submitted. */
    fun validate(
        make: String,
        model: String,
        colour: String,
        plate: String,
        licenceExpiry: LocalDate?,
        today: LocalDate = LocalDate.now(),
    ): String? = when {
        make.isBlank() || model.isBlank() || colour.isBlank() -> "Enter the car's make, model and colour"
        !isValidPlate(plate) -> "Enter the registration plate as it appears on the car, e.g. CA 123-456"
        licenceExpiry == null -> "Pick your driver's licence expiry date"
        licenceExpiry.isBefore(today) -> "Your driver's licence has expired"
        else -> null
    }
}

/** Service time slots: a provider can't accept two bookings within an hour of each other. */
object BookingSlots {
    const val MIN_GAP_MS = 60 * 60 * 1000L

    /** True if [slot] is within an hour of any of [taken]. */
    fun clashes(slot: Long, taken: List<Long>): Boolean = taken.any { kotlin.math.abs(it - slot) < MIN_GAP_MS }
}
