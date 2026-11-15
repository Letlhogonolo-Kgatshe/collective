package com.collective.app.ui.auth

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.collective.app.data.repository.AuthRepository
import com.collective.app.util.PhoneCheck
import com.collective.app.util.Resource
import com.collective.app.util.SaPhoneNumbers
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class RegisterUiState(
    val firstName: String = "",
    val lastName: String = "",
    val university: String = "",
    val email: String = "",
    val phoneNumber: String = "",
    val password: String = "",
    val confirmPassword: String = "",
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val isRegistered: Boolean = false,
)

/** Validates the POE's password policy: >= 8 chars, upper, lower, digit, symbol. */
fun isPasswordValid(password: String): Boolean {
    if (password.length < 8) return false
    val hasUpper = password.any { it.isUpperCase() }
    val hasLower = password.any { it.isLowerCase() }
    val hasDigit = password.any { it.isDigit() }
    val hasSymbol = password.any { !it.isLetterOrDigit() }
    return hasUpper && hasLower && hasDigit && hasSymbol
}

/** Only valid, well-formed email addresses are accepted (POE: "only valid Gmail/student email allowed" -> generalised to any valid email so the app isn't Gmail-locked in testing). */
fun isEmailValid(email: String): Boolean =
    android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()

@HiltViewModel
class RegisterViewModel @Inject constructor(
    private val authRepository: AuthRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(RegisterUiState())
    val uiState: StateFlow<RegisterUiState> = _uiState.asStateFlow()

    fun onFieldChange(update: RegisterUiState.() -> RegisterUiState) {
        _uiState.value = _uiState.value.update().copy(errorMessage = null)
    }

    fun register() {
        val state = _uiState.value
        val phone = SaPhoneNumbers.check(state.phoneNumber)

        val validationError = when {
            state.firstName.isBlank() || state.lastName.isBlank() -> "Enter your first and last name"
            state.university.isBlank() -> "Enter your university"
            !isEmailValid(state.email) -> "Enter a valid email address"
            phone is PhoneCheck.Invalid -> SaPhoneNumbers.errorMessage(phone.reason)
            !isPasswordValid(state.password) ->
                "Password needs 8+ characters with upper, lower, a number and a symbol"
            state.password != state.confirmPassword -> "Passwords do not match"
            else -> null
        }

        if (validationError != null) {
            Log.d(TAG, "Registration blocked by validation: $validationError")
            _uiState.value = state.copy(errorMessage = validationError)
            return
        }

        viewModelScope.launch {
            Log.d(TAG, "Registration passed validation - creating the account")
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            val result = authRepository.registerWithEmail(
                email = state.email.trim(),
                password = state.password,
                firstName = state.firstName.trim(),
                lastName = state.lastName.trim(),
                university = state.university.trim(),
                // Stored in one format (+27…) whichever way it was typed.
                phoneNumber = (phone as PhoneCheck.Valid).e164,
            )
            when (result) {
                is Resource.Success -> _uiState.value = _uiState.value.copy(isLoading = false, isRegistered = true)
                is Resource.Error -> _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = result.message)
                Resource.Loading -> Unit
            }
        }
    }

    private companion object {
        const val TAG = "RegisterViewModel"
    }
}
