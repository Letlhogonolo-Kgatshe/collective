package com.collective.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.collective.app.data.model.Booking
import com.collective.app.data.model.Ride
import com.collective.app.data.model.Service
import com.collective.app.data.model.User
import com.collective.app.data.repository.BookingRepository
import com.collective.app.data.repository.MessageRepository
import com.collective.app.data.repository.RideRepository
import com.collective.app.data.repository.ServiceRepository
import com.collective.app.data.repository.UserRepository
import com.collective.app.util.ReminderTimes
import com.collective.app.util.Resource
import com.collective.app.util.RideSchedule
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import javax.inject.Inject

/** Something this user has signed up for, on a given day: a seat on a ride or a booked service slot. */
data class PlanItem(
    val title: String,
    val at: LocalDateTime,
    val isRide: Boolean,
    /** Driver or provider. */
    val withName: String?,
)

data class HomeUiState(
    val isLoading: Boolean = true,
    val currentUser: User? = null,
    val nearbyServices: List<Service> = emptyList(),
    val availableRides: List<Ride> = emptyList(),
    /** Accepted bookings over the next week, soonest first - a carpool appears on each day it runs. */
    val plan: List<PlanItem> = emptyList(),
    /** Requests on this user's own services and rides, waiting for an answer. */
    val requestsWaiting: Int = 0,
    /** This user's own bookings still waiting for the provider. */
    val myPending: Int = 0,
    val errorMessage: String? = null,
) {
    fun planOn(day: LocalDate): List<PlanItem> = plan.filter { it.at.toLocalDate() == day }
}

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val userRepository: UserRepository,
    private val serviceRepository: ServiceRepository,
    private val rideRepository: RideRepository,
    private val messageRepository: MessageRepository,
    private val bookingRepository: BookingRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    @Suppress("UNCHECKED_CAST")
    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }

            val userResult = userRepository.getCurrentUser()
            val servicesResult = serviceRepository.refreshServices(category = null, search = null)
            val ridesResult = rideRepository.refreshRides(carpoolOnly = null)

            // Each falls back to its cached copy, so an unreachable API still
            // leaves the greeting and both lists populated.
            val user = when (userResult) {
                is Resource.Success -> userResult.data
                is Resource.Error -> userResult.cachedData as? User
                Resource.Loading -> null
            }
            val services = when (servicesResult) {
                is Resource.Success -> servicesResult.data
                is Resource.Error -> (servicesResult.cachedData as? List<Service>) ?: emptyList()
                Resource.Loading -> emptyList()
            }
            val rides = when (ridesResult) {
                is Resource.Success -> ridesResult.data
                is Resource.Error -> (ridesResult.cachedData as? List<Ride>) ?: emptyList()
                Resource.Loading -> emptyList()
            }

            val mine = (bookingRepository.getMyBookings() as? Resource.Success)?.data ?: emptyList()
            val incoming = (bookingRepository.getIncomingBookings() as? Resource.Success)?.data ?: emptyList()

            _uiState.update {
                HomeUiState(
                    isLoading = false,
                    currentUser = user,
                    nearbyServices = services.take(6),
                    availableRides = rides.filterNot { ride -> RideSchedule.isDeparted(ride) }.take(4),
                    plan = buildPlan(mine, services, rides, LocalDateTime.now()),
                    requestsWaiting = incoming.count { b -> b.status == BookingRepository.STATUS_PENDING },
                    myPending = mine.count { b -> b.status == BookingRepository.STATUS_PENDING },
                    errorMessage = if (user == null) (userResult as? Resource.Error)?.message else null,
                )
            }

            warmOfflineCaches()
        }
    }

    /**
     * Home is the first screen after sign-in, so it also fills the caches for
     * screens the user hasn't opened yet. Otherwise only screens actually
     * visited while online would have anything to show offline - the Messages
     * page would be empty the first time the connection dropped.
     *
     * Runs after the Home content is on screen, so it never delays it.
     */
    private fun warmOfflineCaches() {
        viewModelScope.launch {
            messageRepository.getConversations()
        }
    }

    companion object {
        private const val PLAN_DAYS = 7L

        /**
         * The week ahead from this user's accepted bookings: each service slot
         * once, each one-off trip on its day, and a carpool on every day it runs.
         */
        fun buildPlan(
            bookings: List<Booking>,
            services: List<Service>,
            rides: List<Ride>,
            now: LocalDateTime,
        ): List<PlanItem> {
            val servicesById = services.associateBy { it.serviceId }
            val ridesById = rides.associateBy { it.rideId }
            val lastDay = now.toLocalDate().plusDays(PLAN_DAYS - 1)
            return bookings.filter { it.status == BookingRepository.STATUS_ACCEPTED }.flatMap { booking ->
                val ride = booking.rideId?.let { ridesById[it] }
                val service = booking.serviceId?.let { servicesById[it] }
                when {
                    ride != null -> {
                        val title = "${ride.pickupLocation} → ${ride.destination}"
                        val time = ReminderTimes.parseTime(ride.time) ?: return@flatMap emptyList()
                        (0 until PLAN_DAYS).map { now.toLocalDate().plusDays(it) }
                            .filter { day -> RideSchedule.runsOn(ride, day) }
                            .map { day -> PlanItem(title, LocalDateTime.of(day, time), isRide = true, withName = ride.driverName) }
                    }
                    service != null && booking.scheduledFor != null -> {
                        val at = Instant.ofEpochMilli(booking.scheduledFor).atZone(ZoneId.systemDefault()).toLocalDateTime()
                        listOf(PlanItem(service.title, at, isRide = false, withName = service.providerName))
                    }
                    else -> emptyList()
                }
            }
                .filter { !it.at.isBefore(now.minusHours(1)) && !it.at.toLocalDate().isAfter(lastDay) }
                .sortedBy { it.at }
        }
    }
}
