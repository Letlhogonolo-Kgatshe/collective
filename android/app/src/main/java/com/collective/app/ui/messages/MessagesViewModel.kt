package com.collective.app.ui.messages

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.collective.app.data.model.Conversation
import com.collective.app.data.remote.toUserMessage
import com.collective.app.data.repository.MessageRepository
import com.collective.app.data.repository.SafetyRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class MessagesUiState(
    val isLoading: Boolean = true,
    val conversations: List<Conversation> = emptyList(),
    val searchQuery: String = "",
    /** The Unread chip: only conversations with something unread. */
    val unreadOnly: Boolean = false,
    val errorMessage: String? = null,
)

/**
 * The Messages list, kept live by Firestore listeners: a new message moves
 * its conversation to the top (newest first) with its unread count, without
 * leaving and re-entering the screen.
 */
@HiltViewModel
class MessagesViewModel @Inject constructor(
    private val messageRepository: MessageRepository,
    private val safetyRepository: SafetyRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(MessagesUiState())
    val uiState: StateFlow<MessagesUiState> = _uiState.asStateFlow()

    private var listJob: Job? = null
    private var blocked: Set<String> = emptySet()

    fun setUnreadOnly(unreadOnly: Boolean) {
        _uiState.update { it.copy(unreadOnly = unreadOnly) }
    }

    fun onSearchQueryChange(value: String) {
        _uiState.update { it.copy(searchQuery = value) }
    }

    /**
     * Starts (or restarts, e.g. after a retry or returning from Settings ->
     * Blocked people) the live list. Called each time the screen appears.
     */
    fun load() {
        listJob?.cancel()
        listJob = viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null) }
            // Blocked people drop out of the list; Settings -> Blocked people brings them back.
            blocked = safetyRepository.blockedUserIds()
            messageRepository.observeConversations()
                .catch { e ->
                    _uiState.update { it.copy(isLoading = false, errorMessage = e.toUserMessage("Failed to load conversations")) }
                }
                .collect { conversations ->
                    _uiState.update { state ->
                        state.copy(
                            isLoading = false,
                            errorMessage = null,
                            conversations = conversations
                                .filterNot { it.otherUserId in blocked }
                                .sortedByDescending { it.lastMessageTimestamp },
                        )
                    }
                }
        }
    }

    val filteredConversations: List<Conversation>
        get() {
            val query = _uiState.value.searchQuery.trim().lowercase()
            val shown = _uiState.value.conversations.filter { !_uiState.value.unreadOnly || it.unreadCount > 0 }
            if (query.isBlank()) return shown
            return shown.filter {
                it.otherUserName.lowercase().contains(query) || it.lastMessage.lowercase().contains(query)
            }
        }
}
