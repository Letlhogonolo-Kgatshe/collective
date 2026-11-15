package com.collective.app.ui.services

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.collective.app.data.model.Service
import com.collective.app.data.remote.dto.CreateServiceRequest
import com.collective.app.data.repository.ServiceRepository
import com.collective.app.data.repository.UserRepository
import com.collective.app.util.Constants
import com.collective.app.util.GamifiedAction
import com.collective.app.util.Resource
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ServicesUiState(
    val isLoading: Boolean = true,
    val services: List<Service> = emptyList(),
    val selectedCategory: String = "all",
    val searchQuery: String = "",
    val errorMessage: String? = null,
)

/** Custom feature: Categorized search/filtering (chips + text search, both answered by Firestore - see ServiceRepository). */
@HiltViewModel
class ServicesViewModel @Inject constructor(
    private val serviceRepository: ServiceRepository,
    private val userRepository: UserRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ServicesUiState())
    val uiState: StateFlow<ServicesUiState> = _uiState.asStateFlow()

    val categories = Constants.SERVICE_CATEGORIES

    private var shownBefore = false
    private var loadJob: Job? = null

    init {
        loadServices()
    }

    /**
     * Called whenever the screen appears. init already covers the first
     * visit; a return visit (say, after listing a new service) reloads so the
     * list isn't stale.
     */
    fun onScreenShown() {
        if (shownBefore) loadServices() else shownBefore = true
    }

    fun onCategorySelected(category: String) {
        _uiState.update { it.copy(selectedCategory = category) }
        loadServices()
    }

    fun onSearchQueryChange(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        // Each search is a Firestore query, so wait for a pause in typing.
        loadServices(debounceMs = SEARCH_DEBOUNCE_MS)
    }

    fun loadServices(debounceMs: Long = 0) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            if (debounceMs > 0) delay(debounceMs)
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val state = _uiState.value
            val search = state.searchQuery.takeIf { it.isNotBlank() }

            when (val result = serviceRepository.refreshServices(state.selectedCategory, search)) {
                is Resource.Success -> _uiState.update { it.copy(isLoading = false, services = result.data) }
                is Resource.Error -> _uiState.update { it.copy(isLoading = false, errorMessage = result.message) }
                Resource.Loading -> Unit
            }
        }
    }

    suspend fun createService(request: CreateServiceRequest): Resource<Service> {
        val result = serviceRepository.createService(request)
        if (result is Resource.Success) {
            loadServices()
            // Custom feature: Gamification - points for listing a service, paid once for this listing.
            userRepository.awardGamification(GamifiedAction.SERVICE_CREATED, result.data.serviceId)
        }
        return result
    }

    /** The listing being edited (Edit service). */
    suspend fun getService(serviceId: String): Resource<Service> = serviceRepository.getServiceById(serviceId)

    /** Saves the owner's changes - no points, those are for listing it in the first place. */
    suspend fun updateService(serviceId: String, request: CreateServiceRequest): Resource<Service> {
        val result = serviceRepository.updateService(serviceId, request)
        if (result is Resource.Success) loadServices()
        return result
    }

    private companion object {
        const val SEARCH_DEBOUNCE_MS = 350L
    }
}
