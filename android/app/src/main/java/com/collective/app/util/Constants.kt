package com.collective.app.util

object Constants {
    const val DATABASE_NAME = "collective_local.db"

    // Service categories (must match backend/src/models/types.ts ServiceCategory)
    val SERVICE_CATEGORIES = listOf("all", "academic", "tech", "creative", "errands", "other")

    // Gamification points (see util/GamificationEngine.kt). Must match
    // awardPoints() in firestore.rules, which rejects any other amount.
    const val POINTS_PER_COMPLETED_BOOKING = 10
    const val POINTS_PER_SERVICE_CREATED = 15
    const val POINTS_PER_RIDE_OFFERED = 15
    const val POINTS_PER_COMPLETED_TRANSACTION = 25
}
