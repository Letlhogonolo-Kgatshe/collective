package com.collective.app.ui.services

import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.collective.app.data.model.Review
import com.collective.app.data.model.Service
import com.collective.app.data.model.User
import com.collective.app.data.repository.BookingRepository
import com.collective.app.data.repository.ServiceRepository
import com.collective.app.data.repository.UserRepository
import com.collective.app.util.Resource
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val TAG = "ServiceDetailViewModel"

data class ServiceDetailUiState(
    val isLoading: Boolean = true,
    val service: Service? = null,
    val provider: User? = null,
    val isBooking: Boolean = false,
    val bookingSuccess: Boolean = false,
    /** The request just sent - shown on the confirmation step. */
    val bookedId: String? = null,
    val bookedSlot: Long? = null,
    val bookedNote: String = "",
    val isDeleting: Boolean = false,
    val deleted: Boolean = false,
    val errorMessage: String? = null,
    /** The provider's latest written reviews (custom feature: reviews). */
    val reviews: List<Review> = emptyList(),
)

@HiltViewModel
class ServiceDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val serviceRepository: ServiceRepository,
    private val userRepository: UserRepository,
    private val bookingRepository: BookingRepository,
) : ViewModel() {

    private val serviceId: String = checkNotNull(savedStateHandle["serviceId"])

    private val _uiState = MutableStateFlow(ServiceDetailUiState())
    val uiState: StateFlow<ServiceDetailUiState> = _uiState.asStateFlow()

    /** Lets the screen recognise the user's own listing (no booking, messaging or rating yourself). */
    val currentUserId: String? get() = userRepository.currentUserId

    init {
        load()
    }

    /** Public so the error state can offer a retry. */
    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            when (val result = serviceRepository.getServiceById(serviceId)) {
                is Resource.Success -> {
                    _uiState.update { it.copy(isLoading = false, service = result.data) }
                    loadProvider(result.data.userId)
                }
                is Resource.Error -> _uiState.update { it.copy(isLoading = false, errorMessage = result.message) }
                Resource.Loading -> Unit
            }
        }
    }

    private fun loadProvider(userId: String) {
        viewModelScope.launch {
            val result = userRepository.getUser(userId)
            if (result is Resource.Success) {
                _uiState.update { it.copy(provider = result.data) }
            }
            val reviews = userRepository.reviewsFor(userId)
            if (reviews is Resource.Success) {
                _uiState.update { it.copy(reviews = reviews.data) }
            }
        }
    }

    /** [scheduledFor] is the time slot asked for (epoch millis); [note] is optional, e.g. "Chapter 4 please". */
    fun bookService(scheduledFor: Long, note: String) {
        val service = _uiState.value.service ?: return
        viewModelScope.launch {
            Log.d(TAG, "Booking requested for service ${service.serviceId} with a time slot")
            _uiState.update { it.copy(isBooking = true, errorMessage = null) }
            // No points yet: they're paid when the provider marks the booking
            // completed (see HistoryViewModel), so booking and cancelling
            // repeatedly earns nothing.
            when (val result = bookingRepository.createBooking(
                    serviceId = service.serviceId,
                    rideId = null,
                    price = service.price,
                    scheduledFor = scheduledFor,
                    note = note,
                )) {
                is Resource.Success -> _uiState.update {
                    it.copy(
                        isBooking = false,
                        bookingSuccess = true,
                        bookedId = result.data.bookingId,
                        bookedSlot = scheduledFor,
                        bookedNote = note.trim(),
                    )
                }
                is Resource.Error -> _uiState.update { it.copy(isBooking = false, errorMessage = result.message) }
                Resource.Loading -> Unit
            }
        }
    }

    /** Deletes this listing - only ever callable by its own owner (the screen hides the action otherwise). */
    fun deleteService() {
        val service = _uiState.value.service ?: return
        if (service.userId != userRepository.currentUserId) return
        viewModelScope.launch {
            Log.d(TAG, "Delete requested for service ${service.serviceId}")
            _uiState.update { it.copy(isDeleting = true, errorMessage = null) }
            when (val result = serviceRepository.deleteService(service.serviceId)) {
                is Resource.Success -> _uiState.update { it.copy(isDeleting = false, deleted = true) }
                is Resource.Error -> _uiState.update { it.copy(isDeleting = false, errorMessage = result.message) }
                Resource.Loading -> Unit
            }
        }
    }
}
