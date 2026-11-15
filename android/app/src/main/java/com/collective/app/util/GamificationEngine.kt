package com.collective.app.util

import com.collective.app.data.model.User

/**
 * Custom feature #1: Gamification. Small, deterministic rules engine that
 * decides which badge (if any) a user newly qualifies for, given their
 * updated stats. Kept pure/stateless so it's trivially unit-testable
 * (see app/src/test/.../GamificationEngineTest.kt) - the repository layer
 * is responsible for persisting the resulting badge list.
 *
 * The thresholds here are repeated in badgesValid() in firestore.rules,
 * which checks them against the award counts stored on the profile - so a
 * client can't hand itself a badge it hasn't earned.
 */
object GamificationEngine {

    const val BADGE_FIRST_TRADE = "first_trade"
    const val BADGE_COMMUNITY_BUILDER = "community_builder"
    const val BADGE_ROAD_WARRIOR = "road_warrior"
    const val BADGE_FIVE_STAR = "five_star"

    /**
     * @param completedBookings total bookings/trades this user has completed (as either party)
     * @param ridesOffered total rides this user has offered as a driver
     * @param averageRating this user's current average rating (0-5)
     * @param existingBadges badges the user already holds, so we don't re-award them
     * @return the list of newly unlocked badge ids (empty if none)
     */
    fun evaluateNewBadges(
        completedBookings: Int,
        ridesOffered: Int,
        averageRating: Double,
        existingBadges: List<String>
    ): List<String> {
        val newlyUnlocked = mutableListOf<String>()

        if (completedBookings >= 1 && BADGE_FIRST_TRADE !in existingBadges) {
            newlyUnlocked += BADGE_FIRST_TRADE
        }
        if (completedBookings >= 10 && BADGE_COMMUNITY_BUILDER !in existingBadges) {
            newlyUnlocked += BADGE_COMMUNITY_BUILDER
        }
        if (ridesOffered >= 5 && BADGE_ROAD_WARRIOR !in existingBadges) {
            newlyUnlocked += BADGE_ROAD_WARRIOR
        }
        if (averageRating >= 4.8 && completedBookings >= 5 && BADGE_FIVE_STAR !in existingBadges) {
            newlyUnlocked += BADGE_FIVE_STAR
        }

        return newlyUnlocked
    }

    /**
     * The badges [user] newly earns once [action] has been counted - judged
     * on the stored award counts (which the security rules verify), not on
     * whatever happens to be loaded on screen.
     */
    fun badgesAfterAward(user: User, action: GamifiedAction): List<String> {
        val counts = user.awardCounts + (action.name to (user.awardCounts[action.name] ?: 0) + 1)
        val completedTrades = (counts[GamifiedAction.BOOKING_COMPLETED.name] ?: 0) +
            (counts[GamifiedAction.TRANSACTION_COMPLETED.name] ?: 0)
        return evaluateNewBadges(
            completedBookings = completedTrades,
            ridesOffered = counts[GamifiedAction.RIDE_OFFERED.name] ?: 0,
            // A legacy stored average has no count behind it, so the rules can't check it.
            averageRating = if (user.ratingCount > 0) user.rating else 0.0,
            existingBadges = user.badges,
        )
    }

    /** Points awarded for a given action - drives the profile's points total / progress bar. */
    fun pointsFor(action: GamifiedAction): Int = when (action) {
        GamifiedAction.BOOKING_COMPLETED -> Constants.POINTS_PER_COMPLETED_BOOKING
        GamifiedAction.SERVICE_CREATED -> Constants.POINTS_PER_SERVICE_CREATED
        GamifiedAction.RIDE_OFFERED -> Constants.POINTS_PER_RIDE_OFFERED
        GamifiedAction.TRANSACTION_COMPLETED -> Constants.POINTS_PER_COMPLETED_TRANSACTION
    }

    /** Ledger id for one payout - the security rules require exactly this shape. */
    fun awardId(action: GamifiedAction, sourceId: String): String = "${action.name}_$sourceId"
}

/**
 * Something that earns points, always tied to a real document (the
 * "source"): the service or ride created, or the booking completed. Points
 * come once per source - a deleted and re-created booking isn't a new trade
 * until it's completed again.
 */
enum class GamifiedAction {
    /** The booker's side of a completed booking. */
    BOOKING_COMPLETED,
    SERVICE_CREATED,
    RIDE_OFFERED,
    /** The provider/driver's side of a completed booking. */
    TRANSACTION_COMPLETED,
}
