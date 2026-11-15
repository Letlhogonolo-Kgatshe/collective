package com.collective.app.ui.profile

import com.collective.app.ui.components.localizedError
import androidx.activity.compose.BackHandler
import com.collective.app.ui.theme.cardSurface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.collective.app.R
import com.collective.app.data.repository.AccountDeletionRepository
import com.collective.app.data.repository.AuthRepository
import com.collective.app.data.repository.UserRepository
import com.collective.app.security.AppLock
import com.collective.app.ui.auth.GoogleSignInResult
import com.collective.app.ui.auth.requestGoogleIdToken
import com.collective.app.ui.components.BrandMark
import com.collective.app.ui.components.DetailScaffold
import com.collective.app.util.Resource
import com.google.firebase.auth.AuthCredential
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.GoogleAuthProvider
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DeleteAccountUiState(
    /** What the user is about to lose - shown before they continue. */
    val points: Int = 0,
    val badgeCount: Int = 0,
    val reviewCount: Int = 0,
    val isDeleting: Boolean = false,
    val errorMessage: String? = null,
    val deleted: Boolean = false,
)

@HiltViewModel
class DeleteAccountViewModel @Inject constructor(
    private val accountDeletionRepository: AccountDeletionRepository,
    private val authRepository: AuthRepository,
    private val appLock: AppLock,
    private val userRepository: UserRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(DeleteAccountUiState())
    val uiState: StateFlow<DeleteAccountUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            (userRepository.getCurrentUser() as? Resource.Success)?.data?.let { user ->
                _uiState.update {
                    it.copy(points = user.points, badgeCount = user.badges.size, reviewCount = user.ratingCount)
                }
            }
        }
    }

    /** Password accounts confirm with their password; Google-only accounts with Google. */
    val usesPassword: Boolean get() = authRepository.hasPasswordSignIn
    private val email: String get() = authRepository.currentEmail.orEmpty()

    fun deleteWithPassword(password: String) {
        if (password.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Enter your password") }
            return
        }
        delete(EmailAuthProvider.getCredential(email, password))
    }

    fun deleteWithGoogle(result: GoogleSignInResult) {
        when (result) {
            is GoogleSignInResult.Token -> delete(GoogleAuthProvider.getCredential(result.idToken, null))
            is GoogleSignInResult.Failed -> _uiState.update { it.copy(isDeleting = false, errorMessage = result.message) }
            GoogleSignInResult.Cancelled -> _uiState.update { it.copy(isDeleting = false) }
        }
    }

    fun onGoogleStarted() {
        _uiState.update { it.copy(isDeleting = true, errorMessage = null) }
    }

    private fun delete(credential: AuthCredential) {
        viewModelScope.launch {
            _uiState.update { it.copy(isDeleting = true, errorMessage = null) }
            when (val result = accountDeletionRepository.deleteAccount(credential)) {
                is Resource.Success -> {
                    appLock.clear()
                    _uiState.update { it.copy(isDeleting = false, deleted = true) }
                }
                is Resource.Error -> _uiState.update { it.copy(isDeleting = false, errorMessage = result.message) }
                Resource.Loading -> Unit
            }
        }
    }
}

/**
 * Settings -> Delete account, in two steps. First a calm page that says what
 * goes - with the points, badges and reviews this user would lose - where
 * "No, go back" is the big button and "Yes, continue" the quiet one. Only
 * then the password (or Google) and DELETE typed out, so it can't happen by
 * accident.
 */
@Composable
fun DeleteAccountScreen(
    onBack: () -> Unit,
    onDeleted: () -> Unit,
    viewModel: DeleteAccountViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }
    var confirmText by remember { mutableStateOf("") }
    var continued by rememberSaveable { mutableStateOf(false) }
    val confirmWord = stringResource(R.string.delete_account_confirm_word)
    val confirmed = confirmText.trim().equals(confirmWord, ignoreCase = true)

    LaunchedEffect(uiState.deleted) {
        if (uiState.deleted) onDeleted()
    }
    // Back from the confirmation step returns to the first step, matching the arrow.
    BackHandler(enabled = continued) { continued = false }

    DetailScaffold(
        title = stringResource(R.string.settings_delete_account),
        onBack = { if (continued) continued = false else onBack() },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            FarewellIllustration()
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                stringResource(R.string.delete_account_heading),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                stringResource(R.string.delete_account_intro),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 32.dp),
            )
            Spacer(modifier = Modifier.height(24.dp))

            // The sheet: what's lost and the choice - then, once continued, the final confirmation.
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = cardSurface(),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (!continued) {
                        Text(
                            stringResource(R.string.delete_account_you_have, uiState.points, uiState.badgeCount, uiState.reviewCount),
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            stringResource(R.string.delete_account_what_goes),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Button(
                            onClick = onBack,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .fillMaxWidth(0.8f)
                                .heightIn(min = 52.dp),
                        ) { Text(stringResource(R.string.delete_account_go_back), style = MaterialTheme.typography.titleMedium) }
                        TextButton(onClick = { continued = true }) {
                            Text(stringResource(R.string.delete_account_continue), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } else {
                        Text(
                            stringResource(R.string.delete_account_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                        Text(
                            stringResource(R.string.delete_account_what_stays),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        if (viewModel.usesPassword) {
                            OutlinedTextField(
                                value = password,
                                onValueChange = { password = it },
                                label = { Text(stringResource(R.string.login_password_label)) },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        OutlinedTextField(
                            value = confirmText,
                            onValueChange = { confirmText = it },
                            label = { Text(stringResource(R.string.delete_account_type_to_confirm, confirmWord)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        uiState.errorMessage?.let { Text(localizedError(it), color = MaterialTheme.colorScheme.error) }
                        Button(
                            onClick = {
                                if (viewModel.usesPassword) {
                                    viewModel.deleteWithPassword(password)
                                } else {
                                    viewModel.onGoogleStarted()
                                    scope.launch { viewModel.deleteWithGoogle(requestGoogleIdToken(context)) }
                                }
                            },
                            enabled = confirmed && !uiState.isDeleting,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp),
                        ) {
                            if (uiState.isDeleting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onError,
                                )
                            } else {
                                Text(
                                    stringResource(
                                        if (viewModel.usesPassword) R.string.delete_account_button else R.string.delete_account_button_google
                                    ),
                                )
                            }
                        }
                        TextButton(onClick = onBack) { Text(stringResource(R.string.delete_account_go_back)) }
                    }
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

/**
 * The soft header picture: the Collective hands under a pale, misty sky -
 * drawn in code, so it needs no image file and follows light and dark mode.
 */
@Composable
private fun FarewellIllustration() {
    val mist = MaterialTheme.colorScheme.surfaceContainerHigh
    val hill = MaterialTheme.colorScheme.surfaceContainerHighest
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(200.dp)
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Two soft hills and a few pale clouds.
            drawCircle(color = hill, radius = size.width * 0.55f, center = Offset(size.width * 0.15f, size.height * 1.25f))
            drawCircle(color = mist, radius = size.width * 0.5f, center = Offset(size.width * 0.9f, size.height * 1.3f))
            listOf(0.22f to 0.25f, 0.75f to 0.2f, 0.55f to 0.38f).forEach { (x, y) ->
                drawCircle(color = mist, radius = size.height * 0.09f, center = Offset(size.width * x, size.height * y))
                drawCircle(color = mist, radius = size.height * 0.07f, center = Offset(size.width * x + size.height * 0.1f, size.height * y))
            }
        }
        BrandMark(size = 96.dp, modifier = Modifier.alpha(0.9f))
    }
}
