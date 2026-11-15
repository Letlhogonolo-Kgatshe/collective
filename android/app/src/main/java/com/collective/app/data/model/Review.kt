package com.collective.app.data.model

/** One written review (a rating of a completed booking), as shown on a provider's or driver's reviews. */
data class Review(
    val bookingId: String,
    val stars: Int,
    val comment: String,
    /** First name only - enough to make it personal without exposing the reviewer. */
    val reviewerFirstName: String?,
    val createdAt: Long?,
)
