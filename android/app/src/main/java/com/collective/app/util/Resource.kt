package com.collective.app.util

/**
 * Generic wrapper for anything a Repository hands back to a ViewModel:
 * a Firestore call in flight, a success with data, or an error with a
 * user-facing message. Screens observe this via StateFlow<Resource<T>> and
 * render Loading/Content/Error states accordingly (see the *ViewModel.kt
 * files under ui/).
 */
sealed class Resource<out T> {
    data object Loading : Resource<Nothing>()
    data class Success<T>(val data: T) : Resource<T>()
    data class Error(val message: String, val cachedData: Any? = null) : Resource<Nothing>()
}

/** Offline-friendly variant: success can carry data answered from Firestore's on-device cache. */
data class UiState<T>(
    val isLoading: Boolean = false,
    val data: T? = null,
    val errorMessage: String? = null,
    val isFromCache: Boolean = false,
)
