package com.collective.app.ui.auth

import com.collective.app.ui.components.localizedError
import com.collective.app.ui.theme.cardSurface
import com.collective.app.ui.theme.asText
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.collective.app.R
import com.collective.app.security.Biometrics
import com.collective.app.security.findFragmentActivity
import com.collective.app.ui.components.HeroHeader
import androidx.compose.material.icons.filled.Fingerprint
import com.collective.app.ui.components.Wordmark
import com.collective.app.ui.theme.CollectiveMint
import kotlinx.coroutines.launch

@Composable
fun LoginScreen(
    onLoginSuccess: () -> Unit,
    onNavigateToRegister: () -> Unit,
    viewModel: LoginViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var passwordVisible by remember { mutableStateOf(false) }

    val fingerprintTitle = stringResource(R.string.login_fingerprint)
    val cancelText = stringResource(R.string.action_cancel)
    LaunchedEffect(Unit) { viewModel.refreshBiometricAccount() }

    // Fingerprint sign-in for a Google account: after the fingerprint check, sign back in to that account.
    val pendingGoogleEmail = uiState.pendingGoogleEmail
    LaunchedEffect(pendingGoogleEmail) {
        if (pendingGoogleEmail != null) {
            viewModel.onFingerprintGoogleResult(requestGoogleIdTokenFor(context, pendingGoogleEmail))
        }
    }

    LaunchedEffect(uiState.isSignedIn) {
        if (uiState.isSignedIn) onLoginSuccess()
    }

    uiState.passwordReset?.let { reset ->
        PasswordResetDialog(
            state = reset,
            onEmailChange = viewModel::onResetEmailChange,
            onSend = viewModel::sendPasswordReset,
            onDismiss = viewModel::dismissPasswordReset,
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            // Keeps the fields and buttons above the keyboard, so nothing is cut off.
            .imePadding()
            .verticalScroll(rememberScrollState()),
    ) {
        HeroHeader {
            Spacer(modifier = Modifier.height(8.dp))
            Wordmark(onBrandColor = true, markSize = 44.dp)
            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text = stringResource(R.string.login_title),
                style = MaterialTheme.typography.displaySmall,
                color = Color.White,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.login_subtitle),
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White.copy(alpha = 0.85f),
            )
            Spacer(modifier = Modifier.height(8.dp))
        }

        Column(modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 16.dp)) {
            OutlinedTextField(
                value = uiState.email,
                onValueChange = viewModel::onEmailChange,
                label = { Text(stringResource(R.string.login_email_label)) },
                leadingIcon = { Icon(Icons.Filled.Email, contentDescription = null) },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = uiState.password,
                onValueChange = viewModel::onPasswordChange,
                label = { Text(stringResource(R.string.login_password_label)) },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null) },
                trailingIcon = {
                    IconButton(onClick = { passwordVisible = !passwordVisible }) {
                        Icon(
                            imageVector = if (passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription = null,
                        )
                    }
                },
                visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(),
            )

            TextButton(
                onClick = viewModel::openPasswordReset,
                modifier = Modifier.align(Alignment.End),
            ) {
                Text(stringResource(R.string.login_forgot_password))
            }

            if (uiState.errorMessage != null) {
                Text(
                    text = localizedError(uiState.errorMessage.orEmpty()),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(modifier = Modifier.height(8.dp))
            }

            // Three ways in, laid out like Bird's sign-in: the main button
            // full width, then Google and fingerprint side by side under it.
            Button(
                onClick = viewModel::signIn,
                enabled = !uiState.isLoading,
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 54.dp),
            ) {
                if (uiState.isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Icon(Icons.Filled.Email, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.login_button), style = MaterialTheme.typography.titleMedium)
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
            OrDivider()
            Spacer(modifier = Modifier.height(16.dp))

            val account = uiState.biometricAccount
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SignInOptionButton(
                    label = stringResource(R.string.login_option_google),
                    enabled = !uiState.isLoading,
                    onClick = {
                        viewModel.onGoogleSignInStarted()
                        scope.launch { viewModel.onGoogleSignInResult(requestGoogleIdToken(context)) }
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Image(painterResource(R.drawable.ic_google), contentDescription = null, modifier = Modifier.size(20.dp))
                }
                // Only once fingerprint sign-in has been set up on this phone (Settings -> Account).
                if (account != null) {
                    SignInOptionButton(
                        label = stringResource(R.string.login_option_fingerprint),
                        enabled = !uiState.isLoading,
                        onClick = {
                            val activity = context.findFragmentActivity() ?: return@SignInOptionButton
                            val cipher = viewModel.fingerprintCipher() ?: return@SignInOptionButton
                            Biometrics.promptWithCipher(
                                activity = activity,
                                cipher = cipher,
                                title = fingerprintTitle,
                                subtitle = account.email,
                                negativeText = cancelText,
                                onSuccess = viewModel::onFingerprintUnlocked,
                            )
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            Icons.Filled.Fingerprint,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
            if (account != null) {
                Text(
                    text = stringResource(R.string.login_fingerprint_as, account.displayName.ifBlank { account.email }),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .align(Alignment.CenterHorizontally),
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.login_no_account), style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = onNavigateToRegister) {
                    Text(stringResource(R.string.login_register_link))
                }
            }
        }
    }
}

/** White pill with an icon and label - Google and fingerprint sit side by side in two of these. */
@Composable
private fun SignInOptionButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: @Composable () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(50),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = cardSurface(),
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
        modifier = modifier.heightIn(min = 54.dp),
    ) {
        icon()
        Spacer(modifier = Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** "—— or ——" between the sign-in options. */
@Composable
private fun OrDivider() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        HorizontalDivider(modifier = Modifier.weight(1f))
        Text(
            text = stringResource(R.string.login_or),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp),
        )
        HorizontalDivider(modifier = Modifier.weight(1f))
    }
}

/** Forgot password: sends Firebase's reset link to the address entered. */
@Composable
private fun PasswordResetDialog(
    state: PasswordResetState,
    onEmailChange: (String) -> Unit,
    onSend: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.reset_title)) },
        text = {
            Column {
                if (state.sent) {
                    Text(
                        text = stringResource(R.string.reset_sent, state.email.trim()),
                        color = CollectiveMint.asText(),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                } else {
                    Text(stringResource(R.string.reset_message), style = MaterialTheme.typography.bodyMedium)
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = state.email,
                        onValueChange = onEmailChange,
                        label = { Text(stringResource(R.string.register_email)) },
                        singleLine = true,
                        isError = state.errorMessage != null,
                        supportingText = state.errorMessage?.let { message -> { Text(localizedError(message)) } },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            if (state.sent) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_ok)) }
            } else {
                TextButton(onClick = onSend, enabled = !state.isSending && state.email.isNotBlank()) {
                    if (state.isSending) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Text(stringResource(R.string.reset_send))
                    }
                }
            }
        },
        dismissButton = {
            if (!state.sent) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
            }
        },
    )
}
