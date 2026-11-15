package com.collective.app.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.collective.app.data.remote.dto.UpdateUserRequest
import com.collective.app.data.repository.UserRepository
import com.collective.app.util.PhoneCheck
import com.collective.app.util.Resource
import com.collective.app.util.SaPhoneNumbers
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class EditProfileUiState(
    val isLoading: Boolean = true,
    val firstName: String = "",
    val lastName: String = "",
    val university: String = "",
    val phoneNumber: String = "",
    val skillsInput: String = "",
    val isSaving: Boolean = false,
    val saved: Boolean = false,
    val errorMessage: String? = null,
)

@HiltViewModel
class EditProfileViewModel @Inject constructor(
    private val userRepository: UserRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(EditProfileUiState())
    val uiState: StateFlow<EditProfileUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            when (val result = userRepository.getCurrentUser()) {
                is Resource.Success -> _uiState.value = EditProfileUiState(
                    isLoading = false,
                    firstName = result.data.firstName,
                    lastName = result.data.lastName,
                    university = result.data.university,
                    phoneNumber = result.data.phoneNumber,
                    skillsInput = result.data.skills.joinToString(", "),
                )
                is Resource.Error -> _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = result.message)
                Resource.Loading -> Unit
            }
        }
    }

    fun onFieldChange(update: EditProfileUiState.() -> EditProfileUiState) {
        _uiState.value = _uiState.value.update()
    }

    fun save() {
        val userId = userRepository.currentUserId ?: return
        val state = _uiState.value
        // Optional here (a Google sign-up may not have shared one), but if
        // given it must be a real SA cellphone number - stored as +27….
        val phone = if (state.phoneNumber.isBlank()) null else SaPhoneNumbers.check(state.phoneNumber)
        if (phone is PhoneCheck.Invalid) {
            _uiState.value = state.copy(errorMessage = SaPhoneNumbers.errorMessage(phone.reason))
            return
        }
        viewModelScope.launch {
            _uiState.value = state.copy(isSaving = true, errorMessage = null)
            val skills = state.skillsInput.split(",").map { it.trim() }.filter { it.isNotBlank() }
            val result = userRepository.updateProfile(
                userId,
                UpdateUserRequest(
                    firstName = state.firstName.trim(),
                    lastName = state.lastName.trim(),
                    university = state.university.trim(),
                    phoneNumber = (phone as? PhoneCheck.Valid)?.e164 ?: "",
                    skills = skills,
                )
            )
            when (result) {
                is Resource.Success -> _uiState.value = _uiState.value.copy(isSaving = false, saved = true)
                is Resource.Error -> _uiState.value = _uiState.value.copy(isSaving = false, errorMessage = result.message)
                Resource.Loading -> Unit
            }
        }
    }
}
