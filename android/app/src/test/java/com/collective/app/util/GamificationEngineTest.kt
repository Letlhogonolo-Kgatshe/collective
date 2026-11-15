package com.collective.app.util

import com.collective.app.data.model.User
import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * Custom feature #1 (Gamification) - pure-logic unit tests for the badge
 * rules engine. No mocking needed since GamificationEngine is a stateless
 * object, per its own class doc.
 */
class GamificationEngineTest {

    @Test
    fun `first booking unlocks the First Trade badge`() {
        val badges = GamificationEngine.evaluateNewBadges(
            completedBookings = 1,
            ridesOffered = 0,
            averageRating = 0.0,
            existingBadges = emptyList(),
        )
        assertThat(badges).contains(GamificationEngine.BADGE_FIRST_TRADE)
    }

    @Test
    fun `zero bookings unlocks no badges`() {
        val badges = GamificationEngine.evaluateNewBadges(
            completedBookings = 0,
            ridesOffered = 0,
            averageRating = 0.0,
            existingBadges = emptyList(),
        )
        assertThat(badges).isEmpty()
    }

    @Test
    fun `already-held badges are never re-awarded`() {
        val badges = GamificationEngine.evaluateNewBadges(
            completedBookings = 1,
            ridesOffered = 0,
            averageRating = 0.0,
            existingBadges = listOf(GamificationEngine.BADGE_FIRST_TRADE),
        )
        assertThat(badges).doesNotContain(GamificationEngine.BADGE_FIRST_TRADE)
    }

    @Test
    fun `ten completed bookings unlocks Community Builder in addition to First Trade`() {
        val badges = GamificationEngine.evaluateNewBadges(
            completedBookings = 10,
            ridesOffered = 0,
            averageRating = 0.0,
            existingBadges = emptyList(),
        )
        assertThat(badges).containsExactly(
            GamificationEngine.BADGE_FIRST_TRADE,
            GamificationEngine.BADGE_COMMUNITY_BUILDER,
        )
    }

    @Test
    fun `five rides offered unlocks Road Warrior`() {
        val badges = GamificationEngine.evaluateNewBadges(
            completedBookings = 0,
            ridesOffered = 5,
            averageRating = 0.0,
            existingBadges = emptyList(),
        )
        assertThat(badges).contains(GamificationEngine.BADGE_ROAD_WARRIOR)
    }

    @Test
    fun `four rides offered does not unlock Road Warrior yet`() {
        val badges = GamificationEngine.evaluateNewBadges(
            completedBookings = 0,
            ridesOffered = 4,
            averageRating = 0.0,
            existingBadges = emptyList(),
        )
        assertThat(badges).doesNotContain(GamificationEngine.BADGE_ROAD_WARRIOR)
    }

    @Test
    fun `high rating with enough bookings unlocks Five Star`() {
        val badges = GamificationEngine.evaluateNewBadges(
            completedBookings = 5,
            ridesOffered = 0,
            averageRating = 4.9,
            existingBadges = emptyList(),
        )
        assertThat(badges).contains(GamificationEngine.BADGE_FIVE_STAR)
    }

    @Test
    fun `high rating without enough bookings does not unlock Five Star`() {
        val badges = GamificationEngine.evaluateNewBadges(
            completedBookings = 2,
            ridesOffered = 0,
            averageRating = 5.0,
            existingBadges = emptyList(),
        )
        assertThat(badges).doesNotContain(GamificationEngine.BADGE_FIVE_STAR)
    }

    @Test
    fun `pointsFor returns the constant configured for each action`() {
        assertThat(GamificationEngine.pointsFor(GamifiedAction.BOOKING_COMPLETED)).isEqualTo(Constants.POINTS_PER_COMPLETED_BOOKING)
        assertThat(GamificationEngine.pointsFor(GamifiedAction.SERVICE_CREATED)).isEqualTo(Constants.POINTS_PER_SERVICE_CREATED)
        assertThat(GamificationEngine.pointsFor(GamifiedAction.RIDE_OFFERED)).isEqualTo(Constants.POINTS_PER_RIDE_OFFERED)
        assertThat(GamificationEngine.pointsFor(GamifiedAction.TRANSACTION_COMPLETED)).isEqualTo(Constants.POINTS_PER_COMPLETED_TRANSACTION)
    }

    @Test
    fun `no single award is worth more than the 25 points the security rules allow`() {
        GamifiedAction.entries.forEach { action ->
            assertThat(GamificationEngine.pointsFor(action)).isAtMost(25)
        }
    }

    @Test
    fun `awardId is the action plus the source document, so each source pays once`() {
        assertThat(GamificationEngine.awardId(GamifiedAction.RIDE_OFFERED, "ride42")).isEqualTo("RIDE_OFFERED_ride42")
    }

    @Test
    fun `fifth ride offered unlocks Road Warrior from the stored award count`() {
        val user = User(awardCounts = mapOf(GamifiedAction.RIDE_OFFERED.name to 4))
        assertThat(GamificationEngine.badgesAfterAward(user, GamifiedAction.RIDE_OFFERED))
            .containsExactly(GamificationEngine.BADGE_ROAD_WARRIOR)
    }

    @Test
    fun `first completed booking on either side unlocks First Trade`() {
        assertThat(GamificationEngine.badgesAfterAward(User(), GamifiedAction.BOOKING_COMPLETED))
            .containsExactly(GamificationEngine.BADGE_FIRST_TRADE)
        assertThat(GamificationEngine.badgesAfterAward(User(), GamifiedAction.TRANSACTION_COMPLETED))
            .containsExactly(GamificationEngine.BADGE_FIRST_TRADE)
    }

    @Test
    fun `listing a service never unlocks a trade badge`() {
        assertThat(GamificationEngine.badgesAfterAward(User(), GamifiedAction.SERVICE_CREATED)).isEmpty()
    }

    @Test
    fun `a legacy average with no ratings behind it does not count towards Five Star`() {
        val user = User(
            rating = 5.0,
            ratingCount = 0,
            awardCounts = mapOf(GamifiedAction.BOOKING_COMPLETED.name to 4),
            badges = listOf(GamificationEngine.BADGE_FIRST_TRADE),
        )
        assertThat(GamificationEngine.badgesAfterAward(user, GamifiedAction.BOOKING_COMPLETED)).isEmpty()
    }
}
