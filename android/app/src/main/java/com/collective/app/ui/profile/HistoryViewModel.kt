package com.collective.app.ui.profile

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.collective.app.data.model.Booking
import com.collective.app.data.model.Ride
import com.collective.app.data.model.LatLng
import com.collective.app.data.repository.BookingRepository
import com.collective.app.data.repository.EmergencyContact
import com.collective.app.data.repository.LocationRepository
import com.collective.app.data.repository.SettingsRepository
import com.collective.app.data.repository.RideRepository
import com.collective.app.data.repository.ServiceRepository
import com.collective.app.data.repository.UserRepository
import com.collective.app.util.BookingSlots
import com.collective.app.util.GamificationEngine
import com.collective.app.util.GamifiedAction
import com.collective.app.util.Resource
import com.collective.app.util.RideSchedule
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val TAG = "HistoryViewModel"
internal const val SLOT_CLASH_MESSAGE = "You already accepted a booking within an hour of this time - decline it or change the other one first"

/**
 * A booking joined with whatever it points at, so the list can actually say
 * *what* was booked instead of just "Ride booking".
 */
data class BookingRow(
    val booking: Booking,
    val title: String,
    val details: String,
    val counterpartName: String?,
    /** Stars this user gave the booking, once rated. */
    val myRating: Int? = null,
    /** The ride this booking is for (null for services, or a ride since deleted). */
    val ride: Ride? = null,
    /** The other person's number - for Share trip. */
    val counterpartPhone: String? = null,
    /** True for a booking this user made; false for a request on their own service or ride. */
    val isMine: Boolean = true,
) {
    val isRide: Boolean get() = booking.rideId != null

    /** An accepted seat on a ride that still exists: Share trip applies. */
    val isActiveRide: Boolean
        get() = ride != null && booking.status == BookingRepository.STATUS_ACCEPTED && !RideSchedule.isDeparted(ride)

    /** The SOS button shows on the day of an accepted ride. */
    val showSos: Boolean
        get() = ride != null && booking.status == BookingRepository.STATUS_ACCEPTED && RideSchedule.runsOn(ride)

    /**
     * Over and done with: completed or declined, or a one-off trip whose day
     * has passed. These live under the Past tab, out of the way of what still
     * needs doing.
     */
    val isPast: Boolean
        get() = booking.status == BookingRepository.STATUS_COMPLETED ||
            booking.status == BookingRepository.STATUS_DECLINED ||
            (ride != null && RideSchedule.isDeparted(ride))

    /** Only the booker of a completed booking can rate it, and only once. */
    val canRate: Boolean
        get() = isMine && booking.status == BookingRepository.STATUS_COMPLETED && myRating == null && booking.providerId != null
}

/** Transaction history's two tabs: what's still going on, and what's finished. */
enum class HistoryTab { ACTIVE, PAST }

data class HistoryUiState(
    val isLoading: Boolean = true,
    val bookings: List<BookingRow> = emptyList(),
    val incoming: List<BookingRow> = emptyList(),
    val totalSpent: Double = 0.0,
    val busyBookingId: String? = null,
    val errorMessage: String? = null,
    /** One-shot: points just earned, shown as a snackbar. */
    val pointsEarned: Int? = null,
    /** Status chip: null = all, else Pending / Accepted / Declined / Completed. */
    val statusFilter: String? = null,
    val newestFirst: Boolean = true,
    val tab: HistoryTab = HistoryTab.ACTIVE,
) {
    val visibleBookings: List<BookingRow> get() = filterAndSort(bookings)
    val visibleIncoming: List<BookingRow> get() = filterAndSort(incoming)

    /** Past tab: every finished ride, either side, grouped together. */
    val pastRides: List<BookingRow> get() = filterAndSort(bookings + incoming).filter { it.isRide }

    /** Past tab: every finished service booking, either side. */
    val pastServices: List<BookingRow> get() = filterAndSort(bookings + incoming).filterNot { it.isRide }

    /** The statuses a chip can filter by on the current tab. */
    val statusesInTab: List<String>
        get() = if (tab == HistoryTab.ACTIVE) {
            listOf(BookingRepository.STATUS_PENDING, BookingRepository.STATUS_ACCEPTED)
        } else {
            listOf(BookingRepository.STATUS_COMPLETED, BookingRepository.STATUS_DECLINED, BookingRepository.STATUS_ACCEPTED)
        }

    /** How many bookings (both lists) on this tab have [status] - shown on each chip; null = all. */
    fun countFor(status: String?): Int =
        (bookings + incoming).count { inTab(it) && (status == null || it.booking.status == status) }

    /** How many bookings (both lists) a tab holds - shown on the tab itself. */
    fun tabCount(tab: HistoryTab): Int = (bookings + incoming).count { it.isPast == (tab == HistoryTab.PAST) }

    private fun inTab(row: BookingRow): Boolean = row.isPast == (tab == HistoryTab.PAST)

    private fun filterAndSort(rows: List<BookingRow>): List<BookingRow> {
        val filtered = rows.filter { inTab(it) && (statusFilter == null || it.booking.status == statusFilter) }
        // Not yet acknowledged by the server = just made = newest.
        val byDate = filtered.sortedBy { it.booking.createdAt ?: Long.MAX_VALUE }
        return if (newestFirst) byDate.reversed() else byDate
    }
}

/**
 * Custom feature: Record-keeping. Every booking the signed-in user has made
 * doubles as their transaction history - and it's where trades are settled:
 * providers accept, decline and complete requests, bookers rate completed
 * ones, and both sides are paid their points once a booking is completed.
 */
@HiltViewModel
class HistoryViewModel @Inject constructor(
    private val bookingRepository: BookingRepository,
    private val serviceRepository: ServiceRepository,
    private val rideRepository: RideRepository,
    private val userRepository: UserRepository,
    settingsRepository: SettingsRepository,
    private val locationRepository: LocationRepository,
) : ViewModel() {

    /** For the SOS sheet. Kept on the phone only. */
    val emergencyContact: StateFlow<EmergencyContact?> = settingsRepository.emergencyContact
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Last known position for Share trip / SOS messages; null without location permission. */
    fun currentLocation(): LatLng? = locationRepository.getLastKnownLocation()

    private val _uiState = MutableStateFlow(HistoryUiState())
    val uiState: StateFlow<HistoryUiState> = _uiState.asStateFlow()

    // No init { load() } - HistoryScreen loads on entry instead, so returning
    // here after accepting or cancelling elsewhere shows current statuses.

    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }

            val mine = when (val result = bookingRepository.getMyBookings()) {
                is Resource.Success -> result.data
                is Resource.Error -> {
                    _uiState.update { it.copy(isLoading = false, errorMessage = result.message) }
                    return@launch
                }
                Resource.Loading -> return@launch
            }
            val incoming = (bookingRepository.getIncomingBookings() as? Resource.Success)?.data ?: emptyList()
            val myRatings = userRepository.myRatingsByBooking()

            // Fetched once and joined in memory rather than per-booking, so a
            // long history doesn't turn into dozens of round trips.
            val services = (serviceRepository.refreshServices(null, null) as? Resource.Success)?.data ?: emptyList()
            val rides = (rideRepository.refreshRides(null) as? Resource.Success)?.data ?: emptyList()
            val servicesById = services.associateBy { it.serviceId }
            val ridesById = rides.associateBy { it.rideId }

            val people = userRepository.usersById(
                (mine.mapNotNull { it.providerId } + incoming.map { it.userId }).toSet()
            )

            suspend fun toRow(booking: Booking, counterpartIsProvider: Boolean): BookingRow {
                val service = booking.serviceId?.let { servicesById[it] }
                val ride = booking.rideId?.let { ridesById[it] }
                val title = service?.title
                    ?: ride?.let { "${it.pickupLocation} → ${it.destination}" }
                    ?: if (booking.serviceId != null) "Service booking" else "Ride booking"
                val details = service?.availability
                    ?: ride?.let { "${it.availableSeats} seat(s) left" }
                    ?: ""
                val counterpartId =
                    if (counterpartIsProvider) booking.providerId ?: service?.userId ?: ride?.driverId
                    else booking.userId
                return BookingRow(
                    booking = booking,
                    title = title,
                    details = details,
                    counterpartName = people[counterpartId]?.fullName?.takeIf { it.isNotBlank() },
                    myRating = if (counterpartIsProvider) myRatings[booking.bookingId] else null,
                    ride = ride,
                    counterpartPhone = people[counterpartId]?.phoneNumber?.takeIf { it.isNotBlank() },
                    isMine = counterpartIsProvider,
                )
            }

            _uiState.update {
                it.copy(
                    isLoading = false,
                    bookings = mine.map { booking -> toRow(booking, counterpartIsProvider = true) },
                    incoming = incoming.map { booking -> toRow(booking, counterpartIsProvider = false) },
                    totalSpent = mine.filter { booking -> booking.status == BookingRepository.STATUS_COMPLETED }.sumOf { b -> b.price },
                )
            }

            claimCompletedBookingAwards(mine, incoming)
        }
    }

    /**
     * Pays out points for completed bookings not yet rewarded - the booker's
     * side shows up here the next time they open their history after the
     * provider completes it. Each booking pays each side once (the award id
     * is the booking id), however often this runs.
     */
    private suspend fun claimCompletedBookingAwards(mine: List<Booking>, incoming: List<Booking>) {
        val claimed = userRepository.claimedAwardIds()
        val due = mine.filter { it.status == BookingRepository.STATUS_COMPLETED }
            .map { GamifiedAction.BOOKING_COMPLETED to it.bookingId } +
            incoming.filter { it.status == BookingRepository.STATUS_COMPLETED }
                .map { GamifiedAction.TRANSACTION_COMPLETED to it.bookingId }
        var earned = 0
        due.filter { (action, id) -> GamificationEngine.awardId(action, id) !in claimed }
            .forEach { (action, id) ->
                if (userRepository.awardGamification(action, id) is Resource.Success) {
                    earned += GamificationEngine.pointsFor(action)
                }
            }
        if (earned > 0) {
            Log.i(TAG, "Claimed $earned point(s) for completed bookings")
            _uiState.update { it.copy(pointsEarned = earned) }
        }
    }

    /** Status chip tapped: tapping the selected one again shows everything. */
    fun onStatusFilter(status: String?) {
        _uiState.update { it.copy(statusFilter = if (it.statusFilter == status) null else status) }
    }

    /** Switching tab clears the status chip - the other tab has different statuses. */
    fun onTabSelected(tab: HistoryTab) {
        _uiState.update { it.copy(tab = tab, statusFilter = null) }
    }

    fun toggleSortOrder() {
        _uiState.update { it.copy(newestFirst = !it.newestFirst) }
    }

    fun consumePointsEarned() {
        _uiState.update { it.copy(pointsEarned = null) }
    }

    /**
     * Deletes a booking outright - callable by either party (see
     * firestore.rules): the booker cancelling their own request, or the
     * provider/driver clearing one off their incoming list. An accepted ride
     * booking gives its seat back.
     */
    fun cancelBooking(booking: Booking) {
        viewModelScope.launch {
            _uiState.update { it.copy(busyBookingId = booking.bookingId, errorMessage = null) }
            when (val result = bookingRepository.cancelBooking(booking)) {
                is Resource.Success -> {
                    _uiState.update { state ->
                        state.copy(
                            busyBookingId = null,
                            bookings = state.bookings.filterNot { it.booking.bookingId == booking.bookingId },
                            incoming = state.incoming.filterNot { it.booking.bookingId == booking.bookingId },
                        )
                    }
                    load()
                }
                is Resource.Error -> _uiState.update { it.copy(busyBookingId = null, errorMessage = result.message) }
                Resource.Loading -> Unit
            }
        }
    }

    /** Accept/decline/complete a request on one of this user's own services or rides. */
    fun respondToBooking(booking: Booking, status: String) {
        // A provider can't accept two service slots within an hour of each other.
        val slot = booking.scheduledFor
        if (status == BookingRepository.STATUS_ACCEPTED && slot != null) {
            val taken = _uiState.value.incoming
                .filter { it.booking.bookingId != booking.bookingId && it.booking.status == BookingRepository.STATUS_ACCEPTED }
                .mapNotNull { it.booking.scheduledFor }
            if (BookingSlots.clashes(slot, taken)) {
                _uiState.update { it.copy(errorMessage = SLOT_CLASH_MESSAGE) }
                return
            }
        }
        viewModelScope.launch {
            _uiState.update { it.copy(busyBookingId = booking.bookingId, errorMessage = null) }
            when (val result = bookingRepository.updateStatus(booking, status)) {
                is Resource.Success -> {
                    _uiState.update { it.copy(busyBookingId = null) }
                    // load() pays the provider's points for a completion.
                    load()
                }
                is Resource.Error -> _uiState.update { it.copy(busyBookingId = null, errorMessage = result.message) }
                Resource.Loading -> Unit
            }
        }
    }

    /** Custom feature: Driver/provider ratings - the booker rates a completed booking, once. */
    fun rateBooking(row: BookingRow, stars: Int, comment: String = "") {
        val providerId = row.booking.providerId ?: return
        if (!row.canRate) return
        viewModelScope.launch {
            _uiState.update { it.copy(busyBookingId = row.booking.bookingId, errorMessage = null) }
            when (val result = userRepository.rateBooking(row.booking.bookingId, providerId, stars, comment)) {
                is Resource.Success -> _uiState.update { state ->
                    state.copy(
                        busyBookingId = null,
                        bookings = state.bookings.map {
                            if (it.booking.bookingId == row.booking.bookingId) it.copy(myRating = stars) else it
                        },
                    )
                }
                is Resource.Error -> _uiState.update { it.copy(busyBookingId = null, errorMessage = result.message) }
                Resource.Loading -> Unit
            }
        }
    }
}
