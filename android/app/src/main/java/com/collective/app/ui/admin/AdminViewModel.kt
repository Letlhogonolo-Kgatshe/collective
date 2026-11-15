package com.collective.app.ui.admin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.collective.app.data.model.Ride
import com.collective.app.data.model.Service
import com.collective.app.data.model.User
import com.collective.app.data.repository.RideRepository
import com.collective.app.data.repository.SafetyRepository
import com.collective.app.data.repository.ServiceRepository
import com.collective.app.data.repository.UserReport
import com.collective.app.data.repository.UserRepository
import com.collective.app.util.DriverVerification
import com.collective.app.util.Resource
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AdminUiState(
    val isLoading: Boolean = true,
    val users: List<User> = emptyList(),
    val services: List<Service> = emptyList(),
    val rides: List<Ride> = emptyList(),
    val searchQuery: String = "",
    val errorMessage: String? = null,
    val reports: List<UserReport> = emptyList(),
    val dismissingReportId: String? = null,
    val reviewingDriverId: String? = null,
)

/**
 * Admin view, for demo/marking and moderation: every registered student with
 * their full profile and the counts of services and rides they've listed,
 * plus the reports students have filed. Listing every user and reading
 * reports are allowed only for the admin emails in firestore.rules.
 */
@HiltViewModel
class AdminViewModel @Inject constructor(
    private val userRepository: UserRepository,
    private val serviceRepository: ServiceRepository,
    private val rideRepository: RideRepository,
    private val safetyRepository: SafetyRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AdminUiState())
    val uiState: StateFlow<AdminUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun onSearchQueryChange(value: String) {
        _uiState.update { it.copy(searchQuery = value) }
    }

    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }

            when (val usersResult = userRepository.getAllUsers()) {
                is Resource.Success -> {
                    val services = (serviceRepository.refreshServices(null, null) as? Resource.Success)?.data ?: emptyList()
                    val rides = (rideRepository.refreshRides(null) as? Resource.Success)?.data ?: emptyList()
                    val reports = (safetyRepository.getReports() as? Resource.Success)?.data ?: emptyList()
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            users = usersResult.data.filterNot { user -> user.deleted }.sortedBy { user -> user.fullName.lowercase() },
                            services = services,
                            rides = rides,
                            reports = reports,
                        )
                    }
                }
                is Resource.Error -> _uiState.update { it.copy(isLoading = false, errorMessage = usersResult.message) }
                Resource.Loading -> Unit
            }
        }
    }

    val filteredUsers: List<User>
        get() {
            val query = _uiState.value.searchQuery.trim().lowercase()
            if (query.isBlank()) return _uiState.value.users
            return _uiState.value.users.filter { user ->
                user.fullName.lowercase().contains(query) ||
                    user.email.lowercase().contains(query) ||
                    user.university.lowercase().contains(query)
            }
        }

    fun servicesFor(userId: String): Int = _uiState.value.services.count { it.userId == userId }

    fun ridesFor(userId: String): Int = _uiState.value.rides.count { it.driverId == userId }

    fun nameOf(userId: String): String =
        _uiState.value.users.firstOrNull { it.userId == userId }?.fullName?.takeIf { it.isNotBlank() } ?: userId

    /** Drivers who asked to be verified and are waiting for the in-person document check. */
    val pendingDrivers: List<User>
        get() = _uiState.value.users.filter { it.driverStatus == DriverVerification.PENDING }

    fun reviewDriver(userId: String, approve: Boolean, reason: String = "") {
        viewModelScope.launch {
            _uiState.update { it.copy(reviewingDriverId = userId) }
            when (val result = userRepository.reviewDriver(userId, approve, reason)) {
                is Resource.Success -> _uiState.update { state ->
                    state.copy(
                        reviewingDriverId = null,
                        users = state.users.map { u ->
                            if (u.userId == userId) {
                                u.copy(driverStatus = if (approve) DriverVerification.VERIFIED else DriverVerification.REJECTED)
                            } else {
                                u
                            }
                        },
                    )
                }
                is Resource.Error -> _uiState.update { it.copy(reviewingDriverId = null, errorMessage = result.message) }
                Resource.Loading -> Unit
            }
        }
    }

    /** Drivers currently verified - the admin can revoke any of them. */
    val verifiedDrivers: List<User>
        get() = _uiState.value.users.filter { it.driverStatus == DriverVerification.VERIFIED }

    fun revokeDriver(userId: String, reason: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(reviewingDriverId = userId) }
            when (val result = userRepository.revokeDriver(userId, reason)) {
                is Resource.Success -> _uiState.update { state ->
                    state.copy(
                        reviewingDriverId = null,
                        users = state.users.map { u ->
                            if (u.userId == userId) u.copy(driverStatus = DriverVerification.REVOKED, driverRejectReason = reason.trim()) else u
                        },
                    )
                }
                is Resource.Error -> _uiState.update { it.copy(reviewingDriverId = null, errorMessage = result.message) }
                Resource.Loading -> Unit
            }
        }
    }

    /** Clears a report once it's been looked at. */
    fun dismissReport(reportId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(dismissingReportId = reportId) }
            when (val result = safetyRepository.dismissReport(reportId)) {
                is Resource.Success -> _uiState.update { state ->
                    state.copy(dismissingReportId = null, reports = state.reports.filterNot { it.reportId == reportId })
                }
                is Resource.Error -> _uiState.update { it.copy(dismissingReportId = null, errorMessage = result.message) }
                Resource.Loading -> Unit
            }
        }
    }
}
