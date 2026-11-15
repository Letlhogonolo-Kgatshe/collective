package com.collective.app.ui.profile

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.collective.app.data.model.User
import com.collective.app.data.remote.dto.UpdateUserRequest
import com.collective.app.data.repository.RideRepository
import com.collective.app.data.repository.ServiceRepository
import com.collective.app.data.repository.UserRepository
import com.collective.app.util.Resource
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val TAG = "ProfileViewModel"

data class ProfileUiState(
    val isLoading: Boolean = true,
    val user: User? = null,
    val servicesCount: Int = 0,
    val ridesCount: Int = 0,
    val errorMessage: String? = null,
)

@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val userRepository: UserRepository,
    private val serviceRepository: ServiceRepository,
    private val rideRepository: RideRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ProfileUiState())
    val uiState: StateFlow<ProfileUiState> = _uiState.asStateFlow()

    // No init { load() }: ProfileScreen loads on every visit, so edits made in
    // Settings -> Edit profile show when the user comes back.

    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            when (val result = userRepository.getCurrentUser()) {
                is Resource.Success -> {
                    val userId = result.data.userId
                    val services = async { serviceRepository.countByOwner(userId) }
                    val rides = async { rideRepository.countByDriver(userId) }
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            user = result.data,
                            servicesCount = services.await(),
                            ridesCount = rides.await(),
                        )
                    }
                }
                is Resource.Error -> _uiState.update {
                    it.copy(isLoading = false, errorMessage = if (it.user == null) result.message else null)
                }
                Resource.Loading -> Unit
            }
        }
    }

    fun updateTransportRole(role: String) {
        val userId = userRepository.currentUserId ?: return
        viewModelScope.launch {
            Log.d(TAG, "Transport role changed to \"$role\"")
            val result = userRepository.updateProfile(userId, UpdateUserRequest(transportRole = role))
            if (result is Resource.Success) _uiState.update { it.copy(user = result.data) }
        }
    }

}
