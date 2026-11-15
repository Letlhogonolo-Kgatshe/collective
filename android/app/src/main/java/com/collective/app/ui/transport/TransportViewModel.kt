package com.collective.app.ui.transport

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.collective.app.data.model.LocationSuggestion
import com.collective.app.data.model.LatLng
import com.collective.app.data.model.Ride
import com.collective.app.data.remote.dto.CreateRideRequest
import com.collective.app.data.repository.BookingRepository
import com.collective.app.data.repository.LocationRepository
import com.collective.app.data.repository.RouteRepository
import com.collective.app.data.model.RoadRoute
import com.collective.app.util.DriverVerification
import com.collective.app.data.repository.RideRepository
import com.collective.app.data.repository.SettingsRepository
import com.collective.app.data.repository.UserRepository
import com.collective.app.util.GamifiedAction
import com.collective.app.util.Resource
import com.collective.app.util.RideSchedule
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val TAG = "TransportViewModel"

enum class TransportTab { ROUTE, CARPOOL }

/**
 * One-shot result of a booking attempt, surfaced as a snackbar. Carries an
 * id so two bookings in a row each produce their own message rather than the
 * second being swallowed as "no change".
 */
data class BookingFeedback(
    val id: Long,
    val succeeded: Boolean,
    val message: String? = null,
)

data class TransportUiState(
    val isLoading: Boolean = true,
    val tab: TransportTab = TransportTab.ROUTE,
    val rides: List<Ride> = emptyList(),
    val from: String = "",
    val to: String = "",
    val fromSuggestions: List<LocationSuggestion> = emptyList(),
    val toSuggestions: List<LocationSuggestion> = emptyList(),
    val fromLatLng: LatLng? = null,
    val toLatLng: LatLng? = null,
    /** The device's live location, or the Newlands/Varsity College fallback - always populated. */
    val currentLocation: LatLng = LocationRepository.FALLBACK_LOCATION,
    val errorMessage: String? = null,
    val bookingRideId: String? = null,
    val bookingFeedback: BookingFeedback? = null,
    val deletingRideId: String? = null,
    /** Settings -> Ride search radius. */
    val searchRadiusKm: Int = SettingsRepository.DEFAULT_RIDE_RADIUS_KM,
    /** The road route between the picked From and To (custom feature: OSRM routing). */
    val route: RoadRoute? = null,
    /** A ride card tapped in the sheet: its own route is drawn on the map. */
    val selectedRideId: String? = null,
    val selectedRideRoute: RoadRoute? = null,
    /** Whether this user may offer rides (verified by the admin); null until known. */
    val canOfferRides: Boolean? = null,
) {
    /**
     * The rides the list shows. A side with a resolved coordinate (picked
     * from the autocomplete dropdown) matches rides within [searchRadiusKm]
     * of it; a side that's still free text falls back to a substring match
     * so typing still narrows the list before a suggestion is chosen.
     * Rides are sorted nearest-pickup-first - from the picked From place, or
     * else from [currentLocation] - and one-off trips whose day has passed
     * sink to the bottom.
     */
    val visibleRides: List<Ride>
        get() {
            val origin = fromLatLng ?: currentLocation
            return rides
                .filter { ride ->
                    matches(from, fromLatLng, ride.pickupLocation, ride.pickupLat, ride.pickupLng) &&
                        matches(to, toLatLng, ride.destination, ride.destinationLat, ride.destinationLng)
                }
                .sortedBy { ride ->
                    val lat = ride.pickupLat
                    val lng = ride.pickupLng
                    if (lat != null && lng != null) origin.distanceKmTo(LatLng(lat, lng)) else Double.MAX_VALUE
                }
                .sortedBy { RideSchedule.isDeparted(it) }
        }

    private fun matches(
        query: String,
        queryLatLng: LatLng?,
        rideText: String,
        rideLat: Double?,
        rideLng: Double?,
    ): Boolean = when {
        query.isBlank() -> true
        queryLatLng != null && rideLat != null && rideLng != null ->
            queryLatLng.distanceKmTo(LatLng(rideLat, rideLng)) <= searchRadiusKm
        else -> rideText.contains(query.trim(), ignoreCase = true)
    }
}

@HiltViewModel
class TransportViewModel @Inject constructor(
    private val rideRepository: RideRepository,
    private val bookingRepository: BookingRepository,
    private val userRepository: UserRepository,
    private val locationRepository: LocationRepository,
    private val settingsRepository: SettingsRepository,
    private val routeRepository: RouteRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(TransportUiState())
    val uiState: StateFlow<TransportUiState> = _uiState.asStateFlow()

    val currentUserId: String? get() = userRepository.currentUserId

    private var shownBefore = false
    private var fromSearchJob: Job? = null
    private var toSearchJob: Job? = null

    init {
        loadRides()
        refreshCurrentLocation()
        refreshDriverStatus()
        viewModelScope.launch {
            settingsRepository.rideRadiusKm.collect { km -> _uiState.update { it.copy(searchRadiusKm = km) } }
        }
    }

    /**
     * Re-reads the device's last-known location (falling back to Newlands/
     * Varsity College). Safe to call before permission is granted - it just
     * keeps the fallback until a real fix is available.
     */
    fun refreshCurrentLocation() {
        _uiState.update { it.copy(currentLocation = locationRepository.getCurrentOrFallbackLocation()) }
    }

    /** Offer Ride is for verified drivers only - checked on entry so the form can say so up front. */
    fun refreshDriverStatus() {
        viewModelScope.launch {
            val user = (userRepository.getCurrentUser() as? Resource.Success)?.data
            _uiState.update { it.copy(canOfferRides = user != null && DriverVerification.isVerified(user)) }
        }
    }

    private var routeJob: Job? = null

    /** Fetches the road route once both ends are picked; clears it when either is. */
    private fun updateRoute() {
        routeJob?.cancel()
        val from = _uiState.value.fromLatLng
        val to = _uiState.value.toLatLng
        if (from == null || to == null) {
            _uiState.update { it.copy(route = null) }
            return
        }
        routeJob = viewModelScope.launch {
            val route = routeRepository.route(from, to)
            _uiState.update { it.copy(route = route) }
        }
    }

    private var rideRouteJob: Job? = null

    /** Tapping a ride shows its route on the map; tapping it again hides it. */
    fun selectRide(ride: Ride) {
        rideRouteJob?.cancel()
        if (_uiState.value.selectedRideId == ride.rideId) {
            _uiState.update { it.copy(selectedRideId = null, selectedRideRoute = null) }
            return
        }
        _uiState.update { it.copy(selectedRideId = ride.rideId, selectedRideRoute = null) }
        val from = ride.pickupLat?.let { lat -> ride.pickupLng?.let { LatLng(lat, it) } } ?: return
        val to = ride.destinationLat?.let { lat -> ride.destinationLng?.let { LatLng(lat, it) } } ?: return
        rideRouteJob = viewModelScope.launch {
            val route = routeRepository.route(from, to)
            _uiState.update { if (it.selectedRideId == ride.rideId) it.copy(selectedRideRoute = route) else it }
        }
    }

    /**
     * Called whenever the screen appears. init already covers the first
     * visit; a return visit (say, after offering a ride) reloads so the list
     * isn't stale.
     */
    fun onScreenShown() {
        if (shownBefore) loadRides() else shownBefore = true
    }

    fun onTabSelected(tab: TransportTab) {
        _uiState.update { it.copy(tab = tab) }
        loadRides()
    }

    fun onFromChange(value: String) {
        _uiState.update { it.copy(from = value, fromLatLng = null) }
        updateRoute()
        fromSearchJob?.cancel()
        fromSearchJob = viewModelScope.launch {
            delay(500)
            val suggestions = locationRepository.searchLocations(value)
            _uiState.update { it.copy(fromSuggestions = suggestions) }
        }
    }

    fun onToChange(value: String) {
        _uiState.update { it.copy(to = value, toLatLng = null) }
        updateRoute()
        toSearchJob?.cancel()
        toSearchJob = viewModelScope.launch {
            delay(500)
            val suggestions = locationRepository.searchLocations(value)
            _uiState.update { it.copy(toSuggestions = suggestions) }
        }
    }

    fun onFromSuggestionSelected(suggestion: LocationSuggestion) {
        fromSearchJob?.cancel()
        _uiState.update {
            it.copy(
                from = suggestion.name,
                fromLatLng = suggestion.latLng,
                fromSuggestions = emptyList()
            )
        }
        updateRoute()
    }

    fun onToSuggestionSelected(suggestion: LocationSuggestion) {
        toSearchJob?.cancel()
        _uiState.update {
            it.copy(
                to = suggestion.name,
                toLatLng = suggestion.latLng,
                toSuggestions = emptyList()
            )
        }
        updateRoute()
    }

    /** Closes the From dropdown without picking a suggestion (e.g. the user tapped elsewhere). */
    fun dismissFromSuggestions() {
        fromSearchJob?.cancel()
        _uiState.update { it.copy(fromSuggestions = emptyList()) }
    }

    fun clearFrom() {
        fromSearchJob?.cancel()
        _uiState.update { it.copy(from = "", fromLatLng = null, fromSuggestions = emptyList()) }
        updateRoute()
    }

    fun clearTo() {
        toSearchJob?.cancel()
        _uiState.update { it.copy(to = "", toLatLng = null, toSuggestions = emptyList()) }
        updateRoute()
    }

    /** "From: my location" - searches from where the phone is (or the Newlands fallback). */
    fun useCurrentLocationAsFrom(label: String) {
        refreshCurrentLocation()
        fromSearchJob?.cancel()
        _uiState.update {
            it.copy(from = label, fromLatLng = it.currentLocation, fromSuggestions = emptyList())
        }
        updateRoute()
        Log.d(TAG, "From set to the current location")
    }

    /** Closes the To dropdown without picking a suggestion (e.g. the user tapped elsewhere). */
    fun dismissToSuggestions() {
        toSearchJob?.cancel()
        _uiState.update { it.copy(toSuggestions = emptyList()) }
    }

    fun loadRides() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            // Each tab shows only its own kind: one-off trips on Route, regular commutes on Carpool.
            val carpoolOnly = _uiState.value.tab == TransportTab.CARPOOL
            when (val result = rideRepository.refreshRides(carpoolOnly)) {
                is Resource.Success -> _uiState.update { it.copy(isLoading = false, rides = result.data) }
                is Resource.Error -> _uiState.update { it.copy(isLoading = false, errorMessage = result.message) }
                Resource.Loading -> Unit
            }
        }
    }

    fun bookRide(ride: Ride) {
        // Ignore repeat taps while a booking is already in flight, so a
        // double-tap can't create two bookings for the same seat.
        if (_uiState.value.bookingRideId != null) return

        viewModelScope.launch {
            Log.d(TAG, "Seat requested on ride ${ride.rideId}")
            _uiState.update { it.copy(bookingRideId = ride.rideId) }
            val result = bookingRepository.createBooking(serviceId = null, rideId = ride.rideId, price = ride.price)
            _uiState.update {
                it.copy(
                    bookingRideId = null,
                    errorMessage = (result as? Resource.Error)?.message,
                    bookingFeedback = BookingFeedback(
                        id = System.currentTimeMillis(),
                        succeeded = result is Resource.Success,
                        message = (result as? Resource.Error)?.message,
                    ),
                )
            }
            // No points for requesting a seat - they come when the driver marks
            // the trip completed (see HistoryViewModel).
            if (result is Resource.Success) loadRides()
        }
    }

    /** Clears a booking result once its snackbar has been shown. */
    fun consumeBookingFeedback() {
        _uiState.update { it.copy(bookingFeedback = null) }
    }

    /** Takes down a ride this user offered. Only ever callable by its own driver - the screen hides the action otherwise. */
    fun deleteRide(rideId: String) {
        if (_uiState.value.deletingRideId != null) return
        val ride = _uiState.value.rides.find { it.rideId == rideId }
        if (ride != null && ride.driverId != userRepository.currentUserId) return

        viewModelScope.launch {
            Log.d(TAG, "Delete requested for ride $rideId")
            _uiState.update { it.copy(deletingRideId = rideId, errorMessage = null) }
            when (val result = rideRepository.deleteRide(rideId)) {
                is Resource.Success -> _uiState.update {
                    it.copy(deletingRideId = null, rides = it.rides.filterNot { r -> r.rideId == rideId })
                }
                is Resource.Error -> _uiState.update { it.copy(deletingRideId = null, errorMessage = result.message) }
                Resource.Loading -> Unit
            }
        }
    }

    suspend fun offerRide(request: CreateRideRequest): Resource<Ride> {
        val result = rideRepository.createRide(request)
        if (result is Resource.Success) {
            loadRides()
            // Custom feature: Gamification - points for offering a ride, paid
            // once for this ride (Road Warrior unlocks at the fifth).
            userRepository.awardGamification(GamifiedAction.RIDE_OFFERED, result.data.rideId)
        }
        return result
    }
}
