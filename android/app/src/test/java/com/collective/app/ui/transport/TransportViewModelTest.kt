package com.collective.app.ui.transport

import com.collective.app.MainDispatcherRule
import com.collective.app.data.model.Booking
import com.collective.app.data.model.LatLng
import com.collective.app.data.model.LocationSuggestion
import com.collective.app.data.model.Ride
import com.collective.app.data.model.User
import com.collective.app.data.remote.dto.CreateRideRequest
import com.collective.app.data.repository.BookingRepository
import com.collective.app.data.repository.LocationRepository
import com.collective.app.data.repository.RideRepository
import com.collective.app.data.repository.RouteRepository
import com.collective.app.data.model.RoadRoute
import com.collective.app.data.repository.SettingsRepository
import com.collective.app.data.repository.UserRepository
import com.collective.app.util.GamifiedAction
import com.collective.app.util.Resource
import com.google.common.truth.Truth.assertThat
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** Covers TransportViewModel: Gamification on offering a ride, booking, and the Settings ride radius. */
class TransportViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var rideRepository: RideRepository
    private lateinit var bookingRepository: BookingRepository
    private lateinit var userRepository: UserRepository
    private lateinit var locationRepository: LocationRepository
    private lateinit var settingsRepository: SettingsRepository
    private lateinit var routeRepository: RouteRepository

    @Before
    fun setUp() {
        rideRepository = mockk()
        bookingRepository = mockk()
        userRepository = mockk(relaxed = true)
        locationRepository = mockk(relaxed = true)
        settingsRepository = mockk()
        routeRepository = mockk()
        every { userRepository.currentUserId } returns "driver-1"
        every { settingsRepository.rideRadiusKm } returns flowOf(SettingsRepository.DEFAULT_RIDE_RADIUS_KM)
    }

    private fun buildViewModel() =
        TransportViewModel(rideRepository, bookingRepository, userRepository, locationRepository, settingsRepository, routeRepository)

    @Test
    fun `offering a ride awards Ride Offered points against that ride`() = runTest {
        coEvery { rideRepository.refreshRides(false) } returns Resource.Success(emptyList())

        val viewModel = buildViewModel()
        advanceUntilIdle()

        val request = CreateRideRequest("Campus", "Mall", "2026-09-05", "17:00", 3, 30.0, false)
        coEvery { rideRepository.createRide(request) } returns
            Resource.Success(Ride(rideId = "new", driverId = "driver-1", price = 30.0))

        viewModel.offerRide(request)
        advanceUntilIdle()

        coVerify { userRepository.awardGamification(GamifiedAction.RIDE_OFFERED, "new") }
    }

    @Test
    fun `a failed ride offer does not award points`() = runTest {
        coEvery { rideRepository.refreshRides(false) } returns Resource.Success(emptyList())

        val viewModel = buildViewModel()
        advanceUntilIdle()

        val request = CreateRideRequest("Campus", "Mall", "2026-09-05", "17:00", 3, 30.0, false)
        coEvery { rideRepository.createRide(request) } returns Resource.Error("Failed to offer ride")

        viewModel.offerRide(request)
        advanceUntilIdle()

        coVerify(exactly = 0) { userRepository.awardGamification(any(), any()) }
    }

    @Test
    fun `requesting a seat pays no points until the driver completes the trip`() = runTest {
        coEvery { rideRepository.refreshRides(false) } returns Resource.Success(emptyList())
        val ride = Ride(rideId = "r1", driverId = "driver-2", price = 30.0, availableSeats = 2)
        coEvery { bookingRepository.createBooking(null, "r1", 30.0) } returns
            Resource.Success(Booking(bookingId = "b1", userId = "driver-1", rideId = "r1", price = 30.0))

        val viewModel = buildViewModel()
        advanceUntilIdle()

        viewModel.bookRide(ride)
        advanceUntilIdle()

        assertThat(viewModel.uiState.value.bookingFeedback?.succeeded).isTrue()
        assertThat(viewModel.uiState.value.bookingRideId).isNull()
        coVerify(exactly = 0) { userRepository.awardGamification(any(), any()) }
    }

    @Test
    fun `a full ride surfaces the error and awards no points`() = runTest {
        coEvery { rideRepository.refreshRides(false) } returns Resource.Success(emptyList())
        val ride = Ride(rideId = "r1", driverId = "driver-2", price = 30.0)
        coEvery { bookingRepository.createBooking(null, "r1", 30.0) } returns Resource.Error("This ride is full")

        val viewModel = buildViewModel()
        advanceUntilIdle()

        viewModel.bookRide(ride)
        advanceUntilIdle()

        assertThat(viewModel.uiState.value.errorMessage).isEqualTo("This ride is full")
        coVerify(exactly = 0) { userRepository.awardGamification(any(), any()) }
    }

    @Test
    fun `the ride radius from Settings decides which rides match a picked place`() = runTest {
        // About 6 km apart: outside a 5 km radius, inside a 10 km one.
        val newlands = LatLng(-33.9769, 18.4472)
        val ride = Ride(rideId = "r1", driverId = "driver-2", pickupLat = -33.9249, pickupLng = 18.4241)
        coEvery { rideRepository.refreshRides(false) } returns Resource.Success(listOf(ride))

        every { settingsRepository.rideRadiusKm } returns flowOf(5)
        val narrow = buildViewModel()
        advanceUntilIdle()
        narrow.onFromSuggestionSelected(LocationSuggestion("Newlands", newlands, ""))
        assertThat(narrow.uiState.value.visibleRides).isEmpty()

        every { settingsRepository.rideRadiusKm } returns flowOf(10)
        val wide = buildViewModel()
        advanceUntilIdle()
        wide.onFromSuggestionSelected(LocationSuggestion("Newlands", newlands, ""))
        assertThat(wide.uiState.value.visibleRides).containsExactly(ride)
    }

    @Test
    fun `picking both ends shows the road route, clearing one drops it`() = runTest {
        coEvery { rideRepository.refreshRides(false) } returns Resource.Success(emptyList())
        val from = LatLng(-33.9577, 18.4612)
        val to = LatLng(-33.9036, 18.4216)
        val road = RoadRoute(points = listOf(from, LatLng(-33.93, 18.44), to), distanceKm = 9.1, durationMin = 16)
        coEvery { routeRepository.route(from, to) } returns road

        val viewModel = buildViewModel()
        advanceUntilIdle()
        viewModel.onFromSuggestionSelected(LocationSuggestion("UCT", from, ""))
        advanceUntilIdle()
        assertThat(viewModel.uiState.value.route).isNull()

        viewModel.onToSuggestionSelected(LocationSuggestion("Waterfront", to, ""))
        advanceUntilIdle()
        assertThat(viewModel.uiState.value.route).isEqualTo(road)

        viewModel.clearTo()
        advanceUntilIdle()
        assertThat(viewModel.uiState.value.route).isNull()
    }

    @Test
    fun `only a verified driver may offer rides`() = runTest {
        coEvery { rideRepository.refreshRides(false) } returns Resource.Success(emptyList())
        coEvery { userRepository.getCurrentUser() } returns
            Resource.Success(User(userId = "driver-1", driverStatus = "verified", licenceExpiry = "2099-01-01"))
        val verified = buildViewModel()
        advanceUntilIdle()
        assertThat(verified.uiState.value.canOfferRides).isTrue()

        coEvery { userRepository.getCurrentUser() } returns
            Resource.Success(User(userId = "driver-1", driverStatus = "revoked", licenceExpiry = "2099-01-01"))
        val revoked = buildViewModel()
        advanceUntilIdle()
        assertThat(revoked.uiState.value.canOfferRides).isFalse()
    }
}
