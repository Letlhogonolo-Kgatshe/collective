package com.collective.app.ui.navigation

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.collective.app.data.repository.AuthRepository
import com.collective.app.data.repository.SettingsRepository
import kotlinx.coroutines.flow.first
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class StartDestination { LOADING, ONBOARDING, LOGIN, HOME }

/** Decides the app's start destination once on launch: first run -> intro, signed out -> Login, else -> Home. */
@HiltViewModel
class AuthGateViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val settingsRepository: SettingsRepository,
) : ViewModel() {

    private val _startDestination = MutableStateFlow(StartDestination.LOADING)
    val startDestination: StateFlow<StartDestination> = _startDestination.asStateFlow()

    /** Someone is signed in right now - a notification's screen may only open then. */
    val isSignedIn: Boolean get() = authRepository.isSignedIn

    init {
        viewModelScope.launch {
            _startDestination.value = when {
                authRepository.isSignedIn -> {
                    // Already using the app (e.g. updated from an older version): no intro.
                    settingsRepository.setOnboardingDone(true)
                    StartDestination.HOME
                }
                !settingsRepository.onboardingDone.first() -> StartDestination.ONBOARDING
                else -> StartDestination.LOGIN
            }
            Log.i(TAG, "Start destination resolved: ${_startDestination.value}")
        }
    }

    private companion object {
        const val TAG = "AuthGate"
    }
}
