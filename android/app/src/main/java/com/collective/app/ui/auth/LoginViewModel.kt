package com.collective.app.ui.auth

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.collective.app.data.repository.AuthRepository
import com.collective.app.security.BiometricAccount
import com.collective.app.security.BiometricCredentialStore
import com.collective.app.security.BiometricKeyInvalidatedException
import javax.crypto.Cipher
import com.collective.app.util.Resource
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The "Forgot password?" dialog. */
data class PasswordResetState(
    val email: String = "",
    val isSending: Boolean = false,
    val errorMessage: String? = null,
    val sent: Boolean = false,
)

data class LoginUiState(
    val email: String = "",
    val password: String = "",
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val isSignedIn: Boolean = false,
    /** Non-null while the reset dialog is open. */
    val passwordReset: PasswordResetState? = null,
    /** Set when fingerprint sign-in is ready on this phone: the 3rd sign-in option. */
    val biometricAccount: BiometricAccount? = null,
    /** A fingerprint check passed for a Google account: the screen fetches its Google token next. */
    val pendingGoogleEmail: String? = null,
)

@HiltViewModel
class LoginViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val biometricCredentials: BiometricCredentialStore,
) : ViewModel() {

    private val _uiState = MutableStateFlow(LoginUiState())
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

    init {
        refreshBiometricAccount()
    }

    /** Shows "Sign in with fingerprint" only when it's switched on and set up on this phone. */
    fun refreshBiometricAccount() {
        // Turning it off in Settings deletes the saved sign-in, so "set up" == "on".
        _uiState.update { it.copy(biometricAccount = biometricCredentials.account()) }
    }

    /**
     * Step 1 of fingerprint sign-in: the key-unlocking Cipher to hand to the
     * fingerprint prompt. Null if the key is gone (new fingerprints or face
     * were enrolled), in which case the option disappears with an explanation.
     */
    fun fingerprintCipher(): Cipher? = try {
        biometricCredentials.cipherForSignIn()
    } catch (e: BiometricKeyInvalidatedException) {
        _uiState.update { it.copy(biometricAccount = null, errorMessage = KEY_RESET_MESSAGE) }
        null
    }

    /** Step 2: the fingerprint check passed and unlocked [cipher]. */
    fun onFingerprintUnlocked(cipher: Cipher) {
        val account = _uiState.value.biometricAccount ?: return
        val secret = try {
            biometricCredentials.readSecret(cipher)
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't read the saved sign-in: ${e.javaClass.simpleName}")
            biometricCredentials.clear()
            _uiState.update { it.copy(biometricAccount = null, errorMessage = KEY_RESET_MESSAGE) }
            return
        }
        Log.i(TAG, "Fingerprint check passed - signing in")
        if (account.isGoogle) {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, pendingGoogleEmail = account.email) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            when (val result = authRepository.signInWithEmail(account.email, secret)) {
                is Resource.Success -> _uiState.update { it.copy(isLoading = false, isSignedIn = true) }
                is Resource.Error -> {
                    if (result.message == AuthRepository.WRONG_CREDENTIALS) {
                        // The password was changed since it was saved: forget the old one.
                        biometricCredentials.clear()
                        _uiState.update { it.copy(isLoading = false, biometricAccount = null, errorMessage = PASSWORD_CHANGED_MESSAGE) }
                    } else {
                        _uiState.update { it.copy(isLoading = false, errorMessage = result.message) }
                    }
                }
                Resource.Loading -> Unit
            }
        }
    }

    /** Step 3 (Google accounts): the screen has fetched the token for the saved account. */
    fun onFingerprintGoogleResult(result: GoogleSignInResult) {
        _uiState.update { it.copy(pendingGoogleEmail = null) }
        onGoogleSignInResult(result)
    }

    fun onEmailChange(value: String) {
        _uiState.update { it.copy(email = value, errorMessage = null) }
    }

    fun onPasswordChange(value: String) {
        _uiState.update { it.copy(password = value, errorMessage = null) }
    }

    fun signIn() {
        val state = _uiState.value
        if (state.email.isBlank() || state.password.isBlank()) {
            Log.d(TAG, "Sign-in blocked by validation: email or password is empty")
            _uiState.update { it.copy(errorMessage = "Enter your email and password") }
            return
        }

        viewModelScope.launch {
            Log.d(TAG, "Email sign-in requested")
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            when (val result = authRepository.signInWithEmail(state.email.trim(), state.password)) {
                is Resource.Success -> _uiState.update { it.copy(isLoading = false, isSignedIn = true) }
                is Resource.Error -> _uiState.update { it.copy(isLoading = false, errorMessage = result.message) }
                Resource.Loading -> Unit
            }
        }
    }

    /** Called as the Credential Manager sheet opens, so the buttons can't be tapped twice. */
    fun onGoogleSignInStarted() {
        Log.d(TAG, "Google SSO: asking Credential Manager for a Google ID token")
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
    }

    fun onGoogleSignInResult(result: GoogleSignInResult) {
        when (result) {
            is GoogleSignInResult.Token -> signInWithGoogle(result.idToken)
            GoogleSignInResult.Cancelled -> {
                Log.d(TAG, "Google SSO cancelled by the user")
                _uiState.update { it.copy(isLoading = false) }
            }
            is GoogleSignInResult.Failed -> {
                Log.w(TAG, "Google SSO did not complete: ${result.message}")
                _uiState.update { it.copy(isLoading = false, errorMessage = result.message) }
            }
        }
    }

    private fun signInWithGoogle(idToken: String) {
        viewModelScope.launch {
            Log.d(TAG, "Google SSO: ID token received, exchanging it with Firebase")
            when (val result = authRepository.signInWithGoogle(idToken)) {
                is Resource.Success -> _uiState.update { it.copy(isLoading = false, isSignedIn = true) }
                is Resource.Error -> _uiState.update { it.copy(isLoading = false, errorMessage = result.message) }
                Resource.Loading -> Unit
            }
        }
    }

    fun openPasswordReset() {
        _uiState.update { it.copy(passwordReset = PasswordResetState(email = it.email.trim())) }
    }

    fun onResetEmailChange(value: String) {
        _uiState.update { state ->
            state.copy(passwordReset = state.passwordReset?.copy(email = value, errorMessage = null))
        }
    }

    fun dismissPasswordReset() {
        _uiState.update { it.copy(passwordReset = null) }
    }

    fun sendPasswordReset() {
        val reset = _uiState.value.passwordReset ?: return
        if (reset.isSending) return
        viewModelScope.launch {
            _uiState.update { it.copy(passwordReset = reset.copy(isSending = true, errorMessage = null)) }
            val result = authRepository.sendPasswordReset(reset.email)
            _uiState.update { state ->
                val current = state.passwordReset ?: return@update state
                state.copy(
                    passwordReset = when (result) {
                        is Resource.Success -> current.copy(isSending = false, sent = true)
                        is Resource.Error -> current.copy(isSending = false, errorMessage = result.message)
                        Resource.Loading -> current
                    },
                )
            }
        }
    }

    companion object {
        private const val TAG = "LoginViewModel"
        const val KEY_RESET_MESSAGE =
            "Fingerprint sign-in was reset because this phone's fingerprints or face changed. Sign in with your password, then turn it on again in Settings."
        const val PASSWORD_CHANGED_MESSAGE =
            "Your password has changed. Sign in with the new one, then turn fingerprint sign-in on again in Settings."
    }
}
