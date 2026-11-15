package com.collective.app.data.remote

import com.google.common.truth.Truth.assertThat
import com.google.firebase.Timestamp
import org.junit.Test
import java.util.Date

/** Covers the document -> model mappers: ratings, defaults for missing fields, and timestamp handling. */
class FirestoreMappersTest {

    @Test
    fun `userFrom averages the rating sum over the count`() {
        val user = userFrom("u1", mapOf("firstName" to "Naledi", "ratingSum" to 9L, "ratingCount" to 2L))

        assertThat(user.userId).isEqualTo("u1")
        assertThat(user.firstName).isEqualTo("Naledi")
        assertThat(user.rating).isWithin(1e-9).of(4.5)
        assertThat(user.ratingCount).isEqualTo(2)
    }

    @Test
    fun `userFrom keeps the stored average for profiles written before ratingSum`() {
        val user = userFrom("u1", mapOf("rating" to 4.2, "ratingCount" to 3L))

        assertThat(user.rating).isWithin(1e-9).of(4.2)
    }

    @Test
    fun `an unrated profile has a zero rating, not NaN`() {
        assertThat(averageRating(ratingSum = 0.0, ratingCount = 0, legacyAverage = 0.0)).isEqualTo(0.0)
    }

    @Test
    fun `missing fields fall back to defaults instead of crashing`() {
        val user = userFrom("u1", emptyMap())
        val service = serviceFrom("s1", emptyMap())

        assertThat(user.transportRole).isEqualTo("passenger")
        assertThat(user.badges).isEmpty()
        assertThat(service.serviceId).isEqualTo("s1")
        assertThat(service.category).isEqualTo("other")
        assertThat(service.price).isEqualTo(0.0)
    }

    @Test
    fun `numbers are read whatever their stored type`() {
        val ride = rideFrom(
            "r1",
            mapOf("availableSeats" to 3L, "price" to 30L, "isCarpool" to true, "driverId" to "d1"),
        )

        assertThat(ride.availableSeats).isEqualTo(3)
        assertThat(ride.price).isEqualTo(30.0)
        assertThat(ride.isCarpool).isTrue()
        assertThat(ride.driverId).isEqualTo("d1")
    }

    @Test
    fun `bookingFrom treats blank ids as absent`() {
        val booking = bookingFrom(
            "b1",
            mapOf("serviceId" to "", "rideId" to "r1", "providerId" to "p1", "price" to 30L),
        )

        assertThat(booking.serviceId).isNull()
        assertThat(booking.rideId).isEqualTo("r1")
        assertThat(booking.providerId).isEqualTo("p1")
        assertThat(booking.status).isEqualTo("Pending")
        assertThat(booking.price).isEqualTo(30.0)
    }

    @Test
    fun `messageFrom carries the pending flag and reads the timestamp`() {
        val message = messageFrom(
            "m1",
            mapOf("senderId" to "a", "receiverId" to "b", "message" to "hi", "timestamp" to Timestamp(Date(5_000))),
            isPending = true,
        )

        assertThat(message.isPending).isTrue()
        assertThat(message.timestamp).isEqualTo(5_000)
        assertThat(message.read).isFalse()
        assertThat(message.edited).isFalse()
    }

    @Test
    fun `messageFrom reads the edited flag`() {
        val message = messageFrom("m1", mapOf("message" to "fixed typo", "edited" to true))
        assertThat(message.edited).isTrue()
    }

    @Test
    fun `userFrom reads award counts and skips malformed entries`() {
        val user = userFrom(
            "u1",
            mapOf("awardCounts" to mapOf("RIDE_OFFERED" to 3L, "SERVICE_CREATED" to 1.0, "BROKEN" to "x")),
        )
        assertThat(user.awardCounts).containsExactly("RIDE_OFFERED", 3, "SERVICE_CREATED", 1)
    }

    @Test
    fun `epochMillis reads Timestamps, Dates and numbers`() {
        val data = mapOf(
            "timestamp" to Timestamp(Date(1_000)),
            "date" to Date(2_000),
            "number" to 3_000L,
            "text" to "not a time",
        )

        assertThat(data.epochMillis("timestamp")).isEqualTo(1_000)
        assertThat(data.epochMillis("date")).isEqualTo(2_000)
        assertThat(data.epochMillis("number")).isEqualTo(3_000)
        assertThat(data.epochMillis("text")).isNull()
        assertThat(data.epochMillis("missing")).isNull()
    }
}
