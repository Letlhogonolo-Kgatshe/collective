package com.collective.app.ui.profile

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.collective.app.data.repository.AuthRepository
import com.collective.app.data.repository.EmergencyContact
import com.collective.app.data.repository.UserRepository
import com.collective.app.security.AppLock
import com.collective.app.security.BiometricAccount
import com.collective.app.security.BiometricCredentialStore
import javax.crypto.Cipher
import com.collective.app.util.PhoneCheck
import com.collective.app.util.SaPhoneNumbers
import com.collective.app.data.repository.NotificationType
import com.collective.app.data.repository.SettingsRepository
import com.collective.app.data.repository.ThemeMode
import com.collective.app.util.Resource
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val TAG = "SettingsViewModel"

data class AccountActionsState(
    val isSendingReset: Boolean = false,
    /** One-shot snackbar text. */
    val message: String? = null,
    val isSignedOut: Boolean = false,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val authRepository: AuthRepository,
    private val appLock: AppLock,
    private val biometricCredentials: BiometricCredentialStore,
    private val userRepository: UserRepository,
) : ViewModel() {

    val themeMode: StateFlow<ThemeMode> = settingsRepository.themeMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ThemeMode.SYSTEM)

    val rideRadiusKm: StateFlow<Int> = settingsRepository.rideRadiusKm
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsRepository.DEFAULT_RIDE_RADIUS_KM)

    val rideFullAlerts: StateFlow<Boolean> = settingsRepository.rideFullAlerts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    /** One switch per kind of alert (Settings -> Notifications). */
    val notificationSwitches: StateFlow<Map<NotificationType, Boolean>> = combine(
        NotificationType.entries.map { type -> settingsRepository.notificationEnabled(type).map { type to it } }
    ) { pairs -> pairs.toMap() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NotificationType.entries.associateWith { true })

    val reminderLeadMinutes: StateFlow<Int> = settingsRepository.reminderLeadMinutes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsRepository.DEFAULT_REMINDER_LEAD_MINUTES)

    fun setNotificationEnabled(type: NotificationType, enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setNotificationEnabled(type, enabled) }
    }

    fun setReminderLeadMinutes(minutes: Int) {
        viewModelScope.launch { settingsRepository.setReminderLeadMinutes(minutes) }
    }

    val emergencyContact: StateFlow<EmergencyContact?> = settingsRepository.emergencyContact
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Returns an error message, or null once saved. The number must be a valid SA cellphone. */
    fun saveEmergencyContact(name: String, phone: String): String? {
        val check = SaPhoneNumbers.check(phone)
        if (check is PhoneCheck.Invalid) return SaPhoneNumbers.errorMessage(check.reason)
        viewModelScope.launch {
            settingsRepository.setEmergencyContact(EmergencyContact(name.trim(), (check as PhoneCheck.Valid).e164))
        }
        return null
    }

    fun removeEmergencyContact() {
        viewModelScope.launch { settingsRepository.setEmergencyContact(null) }
    }

    // ---- Fingerprint / face sign-in

    private val _biometricSignIn = MutableStateFlow(biometricCredentials.isEnrolled)
    /** On = set up on this phone (turning it off deletes the saved sign-in). */
    val biometricSignIn: StateFlow<Boolean> = _biometricSignIn.asStateFlow()

    /** Email accounts confirm their password before it's saved; Google accounts don't need to. */
    val biometricNeedsPassword: Boolean get() = authRepository.hasPasswordSignIn

    /** Step 1 (email accounts): check the password is right before saving it. */
    fun checkPasswordForBiometrics(password: String, onResult: (error: String?) -> Unit) {
        viewModelScope.launch {
            when (val result = authRepository.verifyPassword(password)) {
                is Resource.Success -> onResult(null)
                is Resource.Error -> onResult(result.message)
                Resource.Loading -> Unit
            }
        }
    }

    /** Step 2: a fresh key-backed Cipher for the fingerprint prompt to unlock. */
    fun enrolmentCipher(): Cipher = biometricCredentials.cipherForEnrolment()

    /** Step 3: the fingerprint check passed - save the sign-in, encrypted with the unlocked [cipher]. */
    fun completeBiometricEnrolment(cipher: Cipher, password: String?) {
        viewModelScope.launch {
            val email = authRepository.currentEmail.orEmpty()
            val name = (userRepository.getCurrentUser() as? Resource.Success)?.data?.fullName.orEmpty()
            val account = BiometricAccount(
                email = email,
                displayName = name,
                provider = if (password != null) BiometricAccount.PROVIDER_PASSWORD else BiometricAccount.PROVIDER_GOOGLE,
            )
            biometricCredentials.save(cipher, account, secret = password ?: email)
            _biometricSignIn.value = true
        }
    }

    fun disableBiometricSignIn() {
        viewModelScope.launch {
            biometricCredentials.clear()
            settingsRepository.setBiometricLock(false)
            appLock.clear()
            _biometricSignIn.value = false
        }
    }

    /** "Also lock when the app reopens" - an extra on top of fingerprint sign-in. */
    val biometricLock: StateFlow<Boolean> = settingsRepository.biometricLock
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun setBiometricLock(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setBiometricLock(enabled)
            if (!enabled) appLock.clear()
        }
    }

    fun setRideFullAlerts(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setRideFullAlerts(enabled) }
    }

    private val _account = MutableStateFlow(AccountActionsState())
    val account: StateFlow<AccountActionsState> = _account.asStateFlow()

    /** Google-only accounts have no password to reset. */
    val canResetPassword: Boolean get() = authRepository.hasPasswordSignIn
    val email: String get() = authRepository.currentEmail.orEmpty()

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsRepository.setThemeMode(mode) }
    }

    fun setRideRadius(km: Int) {
        viewModelScope.launch { settingsRepository.setRideRadiusKm(km) }
    }

    fun sendPasswordReset(sentMessage: String) {
        val address = authRepository.currentEmail ?: return
        if (_account.value.isSendingReset) return
        viewModelScope.launch {
            Log.d(TAG, "Password reset requested from Settings")
            _account.update { it.copy(isSendingReset = true) }
            val result = authRepository.sendPasswordReset(address)
            _account.update {
                it.copy(
                    isSendingReset = false,
                    message = if (result is Resource.Error) result.message else sentMessage,
                )
            }
        }
    }

    fun consumeMessage() {
        _account.update { it.copy(message = null) }
    }

    fun signOut() {
        viewModelScope.launch {
            Log.i(TAG, "Sign-out requested from Settings")
            authRepository.signOut()
            appLock.clear()
            _account.update { it.copy(isSignedOut = true) }
        }
    }
}
