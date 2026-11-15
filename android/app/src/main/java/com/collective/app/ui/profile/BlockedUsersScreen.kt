package com.collective.app.ui.profile

import com.collective.app.ui.components.localizedError
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.collective.app.R
import com.collective.app.data.model.User
import com.collective.app.data.repository.SafetyRepository
import com.collective.app.data.repository.UserRepository
import com.collective.app.ui.components.DetailScaffold
import com.collective.app.ui.components.ErrorState
import com.collective.app.ui.components.FullScreenLoading
import com.collective.app.ui.components.InitialsAvatar
import com.collective.app.util.Resource
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class BlockedUsersUiState(
    val isLoading: Boolean = true,
    val users: List<User> = emptyList(),
    val busyUserId: String? = null,
    val errorMessage: String? = null,
)

@HiltViewModel
class BlockedUsersViewModel @Inject constructor(
    private val safetyRepository: SafetyRepository,
    private val userRepository: UserRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(BlockedUsersUiState())
    val uiState: StateFlow<BlockedUsersUiState> = _uiState.asStateFlow()

    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val ids = safetyRepository.blockedUserIds()
            val profiles = userRepository.usersById(ids)
            _uiState.update {
                it.copy(
                    isLoading = false,
                    // A profile that can't be loaded still gets a row, so it can be unblocked.
                    users = ids.map { id -> profiles[id] ?: User(userId = id) }.sortedBy { u -> u.fullName.lowercase() },
                )
            }
        }
    }

    fun unblock(userId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(busyUserId = userId, errorMessage = null) }
            when (val result = safetyRepository.unblockUser(userId)) {
                is Resource.Success -> _uiState.update { state ->
                    state.copy(busyUserId = null, users = state.users.filterNot { it.userId == userId })
                }
                is Resource.Error -> _uiState.update { it.copy(busyUserId = null, errorMessage = result.message) }
                Resource.Loading -> Unit
            }
        }
    }
}

/** Settings -> Blocked people: everyone this user has blocked, each with an Unblock button. */
@Composable
fun BlockedUsersScreen(
    onBack: () -> Unit,
    viewModel: BlockedUsersViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    LaunchedEffect(Unit) { viewModel.load() }

    DetailScaffold(title = stringResource(R.string.settings_blocked_users), onBack = onBack) { padding ->
        val modifier = Modifier
            .fillMaxSize()
            .padding(padding)
        when {
            uiState.isLoading && uiState.users.isEmpty() -> FullScreenLoading(modifier)
            uiState.users.isEmpty() -> ErrorState(message = stringResource(R.string.blocked_empty), modifier = modifier)
            else -> LazyColumn(
                modifier = modifier,
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (uiState.errorMessage != null) {
                    item { Text(localizedError(uiState.errorMessage.orEmpty()), color = MaterialTheme.colorScheme.error) }
                }
                items(uiState.users, key = { it.userId }) { user ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            InitialsAvatar(initials = user.initials)
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = user.fullName.ifBlank { stringResource(R.string.messages_unknown_student) },
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (uiState.busyUserId == user.userId) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            } else {
                                OutlinedButton(onClick = { viewModel.unblock(user.userId) }) {
                                    Text(stringResource(R.string.chat_unblock))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
