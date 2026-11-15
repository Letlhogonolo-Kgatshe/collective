package com.collective.app.ui.profile

import com.collective.app.data.model.Booking
import com.collective.app.data.model.Ride
import com.collective.app.util.RideSchedule
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.LocalDate

/** Transaction history: status filter, date ordering, and when Share trip / SOS show. */
class HistoryFilterTest {

    private fun row(id: String, status: String, createdAt: Long?, ride: Ride? = null) =
        BookingRow(Booking(bookingId = id, status = status, createdAt = createdAt), "t", "", null, ride = ride)

    private val state = HistoryUiState(
        isLoading = false,
        bookings = listOf(
            row("old", "Completed", 1_000),
            row("new", "Pending", 3_000),
            row("mid", "Declined", 2_000),
        ),
        incoming = listOf(row("in", "Pending", 2_500)),
    )

    private val past = state.copy(tab = HistoryTab.PAST)

    @Test
    fun `newest first by default, oldest first when toggled`() {
        assertThat(past.visibleBookings.map { it.booking.bookingId }).containsExactly("mid", "old").inOrder()
        assertThat(past.copy(newestFirst = false).visibleBookings.map { it.booking.bookingId })
            .containsExactly("old", "mid").inOrder()
    }

    @Test
    fun `finished bookings move to the Past tab`() {
        assertThat(state.visibleBookings.map { it.booking.bookingId }).containsExactly("new")
        assertThat(past.visibleBookings.map { it.booking.bookingId }).containsExactly("mid", "old")
        assertThat(state.tabCount(HistoryTab.ACTIVE)).isEqualTo(2)
        assertThat(state.tabCount(HistoryTab.PAST)).isEqualTo(2)
    }

    @Test
    fun `an accepted trip whose day has passed is past, and grouped with past rides`() {
        val yesterday = Ride(rideId = "r", date = LocalDate.now().minusDays(1).toString())
        val withOldTrip = past.copy(incoming = listOf(row("trip", "Accepted", 4_000, yesterday).let { it.copy(booking = it.booking.copy(rideId = "r"), isMine = false) }))
        assertThat(withOldTrip.pastRides.map { it.booking.bookingId }).containsExactly("trip")
        assertThat(withOldTrip.pastServices.map { it.booking.bookingId }).containsExactly("mid", "old")
    }

    @Test
    fun `only the booker can rate`() {
        val mine = row("a", "Completed", 1).copy(booking = Booking(bookingId = "a", status = "Completed", providerId = "p"))
        assertThat(mine.canRate).isTrue()
        assertThat(mine.copy(isMine = false).canRate).isFalse()
    }

    @Test
    fun `a status chip filters both lists`() {
        val pending = state.copy(statusFilter = "Pending")
        assertThat(pending.visibleBookings.map { it.booking.bookingId }).containsExactly("new")
        assertThat(pending.visibleIncoming.map { it.booking.bookingId }).containsExactly("in")
    }

    @Test
    fun `chip counts cover both lists on the current tab`() {
        assertThat(state.countFor(null)).isEqualTo(2)
        assertThat(state.countFor("Pending")).isEqualTo(2)
        assertThat(state.countFor("Completed")).isEqualTo(0)
        assertThat(past.countFor("Completed")).isEqualTo(1)
    }

    @Test
    fun `a booking not yet saved on the server counts as the newest`() {
        val withUnsaved = state.copy(bookings = state.bookings + row("just-made", "Pending", null))
        assertThat(withUnsaved.visibleBookings.first().booking.bookingId).isEqualTo("just-made")
    }

    @Test
    fun `SOS shows on the day of an accepted ride only`() {
        val today = LocalDate.now()
        val todayRide = Ride(rideId = "r", date = today.toString())
        val tomorrowRide = Ride(rideId = "r2", date = today.plusDays(1).toString())
        assertThat(row("a", "Accepted", 1, todayRide).showSos).isTrue()
        assertThat(row("b", "Accepted", 1, tomorrowRide).showSos).isFalse()
        assertThat(row("c", "Pending", 1, todayRide).showSos).isFalse()
        // Share trip is for any accepted ride that hasn't departed.
        assertThat(row("d", "Accepted", 1, tomorrowRide).isActiveRide).isTrue()
    }

    @Test
    fun `a carpool runs on its weekdays`() {
        val monday = LocalDate.of(2026, 10, 5)
        val carpool = Ride(isCarpool = true, recurringDays = listOf("MON", "WED"))
        assertThat(RideSchedule.runsOn(carpool, monday)).isTrue()
        assertThat(RideSchedule.runsOn(carpool, monday.plusDays(1))).isFalse()
    }
}
