package com.collective.app.ui.messages

import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.collective.app.data.model.Message
import com.collective.app.data.remote.toUserMessage
import com.collective.app.data.repository.MessageRepository
import com.collective.app.data.repository.SafetyRepository
import com.collective.app.data.repository.UserRepository
import com.collective.app.util.Resource
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val TAG = "ChatViewModel"

/** What a report is about: the person, optionally pinned to one of their messages. */
data class ReportTarget(val messageId: String? = null, val messageText: String? = null)

/** One-shot snackbar notices. The screen maps each to a translated string. */
enum class ChatNotice { BLOCKED, UNBLOCKED, REPORT_SENT, MESSAGE_DELETED }

data class ChatUiState(
    val isLoading: Boolean = true,
    val otherUserName: String? = null,
    val messages: List<Message> = emptyList(),
    val draft: String = "",
    /** The thread couldn't be loaded at all - shown in place of the list, with a retry. */
    val loadError: String? = null,
    /** A send/edit/delete/block/report was rejected - shown briefly as a snackbar. */
    val sendError: String? = null,
    val notice: ChatNotice? = null,
    /** This user has blocked the other person: no composer, an Unblock banner instead. */
    val isBlocked: Boolean = false,
    /** Set while the composer is editing one of this user's messages rather than writing a new one. */
    val editingMessageId: String? = null,
    /** Non-null while the report dialog is open. */
    val reportTarget: ReportTarget? = null,
    val isSubmittingReport: Boolean = false,
)

@HiltViewModel
class ChatViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val messageRepository: MessageRepository,
    private val userRepository: UserRepository,
    private val safetyRepository: SafetyRepository,
) : ViewModel() {

    val otherUserId: String = checkNotNull(savedStateHandle["userId"])
    val myUserId: String? get() = userRepository.currentUserId

    private val _uiState = MutableStateFlow(ChatUiState())
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    private var threadJob: Job? = null

    init {
        load()
        viewModelScope.launch {
            val other = (userRepository.getUser(otherUserId) as? Resource.Success)?.data
            _uiState.update { it.copy(otherUserName = other?.fullName?.takeIf { name -> name.isNotBlank() }) }
        }
        viewModelScope.launch {
            val blocked = safetyRepository.isBlocked(otherUserId)
            _uiState.update { it.copy(isBlocked = blocked) }
        }
    }

    fun onDraftChange(value: String) {
        _uiState.update { it.copy(draft = value) }
    }

    /**
     * Subscribes to the live thread. New messages from either side - and this
     * device's own sends, edits and deletes, even offline - arrive through
     * here, so the screen never reloads or patches the list by hand. Public
     * so the error state can retry.
     */
    fun load() {
        threadJob?.cancel()
        _uiState.update { it.copy(isLoading = true, loadError = null) }
        threadJob = viewModelScope.launch {
            messageRepository.observeThread(otherUserId)
                .catch { e ->
                    _uiState.update { it.copy(isLoading = false, loadError = e.toUserMessage("Failed to load messages")) }
                }
                .collect { messages ->
                    _uiState.update { it.copy(isLoading = false, messages = messages, loadError = null) }
                    if (messages.any { it.receiverId == myUserId && !it.read }) {
                        messageRepository.markThreadRead(otherUserId)
                    }
                }
        }
    }

    /** Sends the draft - or, while editing, saves it as the edited message's new text. */
    fun sendMessage() {
        val text = _uiState.value.draft.trim()
        if (text.isBlank()) return
        val editingId = _uiState.value.editingMessageId

        // Saving an edit without changing anything just closes edit mode - it
        // mustn't write, or the message would be marked "Edited" for nothing.
        val original = editingId?.let { id -> _uiState.value.messages.firstOrNull { it.messageId == id } }
        if (original != null && original.message.trim() == text) {
            Log.d(TAG, "Edit saved with no changes - nothing to update")
            _uiState.update { it.copy(draft = "", editingMessageId = null) }
            return
        }

        _uiState.update { it.copy(draft = "", editingMessageId = null, sendError = null) }
        viewModelScope.launch {
            val result = if (editingId != null) {
                messageRepository.editMessage(editingId, text)
            } else {
                messageRepository.sendMessage(otherUserId, text)
            }
            if (result is Resource.Error) {
                // Give the text back (and stay in edit mode) so it isn't lost.
                _uiState.update {
                    it.copy(sendError = result.message, draft = it.draft.ifEmpty { text }, editingMessageId = editingId)
                }
            }
        }
    }

    /**
     * Only your own message, and only while it's the latest in the
     * conversation - once the other person has replied, editing it could
     * change the meaning of what they answered.
     */
    fun canEdit(message: Message): Boolean =
        message.senderId == myUserId && _uiState.value.messages.lastOrNull()?.messageId == message.messageId

    fun startEditing(message: Message) {
        if (!canEdit(message)) return
        Log.d(TAG, "Editing message ${message.messageId}")
        _uiState.update { it.copy(editingMessageId = message.messageId, draft = message.message) }
    }

    fun cancelEditing() {
        _uiState.update { it.copy(editingMessageId = null, draft = "") }
    }

    /** [forEveryone] removes it for both people (own messages only); otherwise it's hidden just for this user. */
    fun deleteMessage(message: Message, forEveryone: Boolean) {
        if (forEveryone && message.senderId != myUserId) return
        viewModelScope.launch {
            val result = if (forEveryone) {
                messageRepository.deleteForEveryone(message.messageId)
            } else {
                messageRepository.deleteForMe(message.messageId)
            }
            when (result) {
                is Resource.Success -> _uiState.update {
                    it.copy(
                        notice = ChatNotice.MESSAGE_DELETED,
                        editingMessageId = it.editingMessageId.takeIf { id -> id != message.messageId },
                    )
                }
                is Resource.Error -> _uiState.update { it.copy(sendError = result.message) }
                Resource.Loading -> Unit
            }
        }
    }

    fun block() {
        viewModelScope.launch {
            when (val result = safetyRepository.blockUser(otherUserId)) {
                is Resource.Success -> _uiState.update {
                    it.copy(isBlocked = true, editingMessageId = null, draft = "", notice = ChatNotice.BLOCKED)
                }
                is Resource.Error -> _uiState.update { it.copy(sendError = result.message) }
                Resource.Loading -> Unit
            }
        }
    }

    fun unblock() {
        viewModelScope.launch {
            when (val result = safetyRepository.unblockUser(otherUserId)) {
                is Resource.Success -> _uiState.update { it.copy(isBlocked = false, notice = ChatNotice.UNBLOCKED) }
                is Resource.Error -> _uiState.update { it.copy(sendError = result.message) }
                Resource.Loading -> Unit
            }
        }
    }

    /** Opens the report dialog - for the person, or for one of their messages. */
    fun openReport(message: Message? = null) {
        _uiState.update {
            it.copy(reportTarget = ReportTarget(messageId = message?.messageId, messageText = message?.message))
        }
    }

    fun dismissReport() {
        _uiState.update { it.copy(reportTarget = null) }
    }

    fun submitReport(reason: String, details: String) {
        val target = _uiState.value.reportTarget ?: return
        if (_uiState.value.isSubmittingReport) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingReport = true) }
            val result = safetyRepository.reportUser(
                reportedUserId = otherUserId,
                reason = reason,
                details = details,
                messageId = target.messageId,
                messageText = target.messageText,
            )
            _uiState.update {
                when (result) {
                    is Resource.Success -> it.copy(isSubmittingReport = false, reportTarget = null, notice = ChatNotice.REPORT_SENT)
                    is Resource.Error -> it.copy(isSubmittingReport = false, sendError = result.message)
                    Resource.Loading -> it
                }
            }
        }
    }

    fun consumeSendError() {
        _uiState.update { it.copy(sendError = null) }
    }

    fun consumeNotice() {
        _uiState.update { it.copy(notice = null) }
    }
}
