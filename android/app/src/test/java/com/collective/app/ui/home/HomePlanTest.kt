package com.collective.app.ui.home

import com.collective.app.data.model.Booking
import com.collective.app.data.model.Ride
import com.collective.app.data.model.Service
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/** Home's "Your plan": the week ahead from the user's accepted bookings. */
class HomePlanTest {

    // Monday 5 October 2026, 08:00.
    private val now = LocalDateTime.of(2026, 10, 5, 8, 0)

    private val carpool = Ride(
        rideId = "carpool",
        pickupLocation = "Rondebosch",
        destination = "CBD",
        time = "17:30",
        isCarpool = true,
        recurringDays = listOf("MON", "WED", "FRI"),
        driverName = "Naledi",
    )
    private val tutoring = Service(serviceId = "svc", title = "Calculus tutoring", providerName = "Thabo")

    private fun millis(at: LocalDateTime) = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    @Test
    fun `a carpool shows on each day it runs this week, soonest first`() {
        val plan = HomeViewModel.buildPlan(
            bookings = listOf(Booking(bookingId = "b1", rideId = "carpool", status = "Accepted")),
            services = emptyList(),
            rides = listOf(carpool),
            now = now,
        )
        assertThat(plan.map { it.at.dayOfMonth }).containsExactly(5, 7, 9).inOrder()
        assertThat(plan.first().title).isEqualTo("Rondebosch → CBD")
        assertThat(plan.first().withName).isEqualTo("Naledi")
    }

    @Test
    fun `a booked slot shows once, and only accepted bookings count`() {
        val slot = LocalDateTime.of(2026, 10, 6, 14, 0)
        val plan = HomeViewModel.buildPlan(
            bookings = listOf(
                Booking(bookingId = "b1", serviceId = "svc", status = "Accepted", scheduledFor = millis(slot)),
                Booking(bookingId = "b2", serviceId = "svc", status = "Pending", scheduledFor = millis(slot)),
            ),
            services = listOf(tutoring),
            rides = emptyList(),
            now = now,
        )
        assertThat(plan).hasSize(1)
        assertThat(plan.single().at).isEqualTo(slot)
        assertThat(plan.single().isRide).isFalse()
    }

    @Test
    fun `anything past or beyond the week is left out`() {
        val plan = HomeViewModel.buildPlan(
            bookings = listOf(
                Booking(bookingId = "old", serviceId = "svc", status = "Accepted", scheduledFor = millis(now.minusDays(1))),
                Booking(bookingId = "far", serviceId = "svc", status = "Accepted", scheduledFor = millis(now.plusDays(10))),
            ),
            services = listOf(tutoring),
            rides = emptyList(),
            now = now,
        )
        assertThat(plan).isEmpty()
    }
}
