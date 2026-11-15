package com.collective.app.ui.security

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.collective.app.R
import com.collective.app.security.Biometrics
import com.collective.app.security.findFragmentActivity
import com.collective.app.ui.components.BrandMark

/**
 * Covers the whole app while it's locked. The fingerprint/face prompt opens
 * by itself; "Use password instead" signs out, so the account is never
 * reachable without either biometrics or the password.
 */
@Composable
fun LockScreen(onUnlocked: () -> Unit, onUsePassword: () -> Unit) {
    val activity = LocalContext.current.findFragmentActivity()
    var error by remember { mutableStateOf<String?>(null) }
    val title = stringResource(R.string.login_biometric_prompt_title)
    val subtitle = stringResource(R.string.login_biometric_prompt_subtitle)
    val usePassword = stringResource(R.string.lock_use_password)

    fun ask() {
        val host = activity ?: return
        error = null
        Biometrics.prompt(
            activity = host,
            title = title,
            subtitle = subtitle,
            negativeText = usePassword,
            onSuccess = onUnlocked,
            onNegative = onUsePassword,
            onError = { error = it },
        )
    }

    LaunchedEffect(Unit) { ask() }

    // Logo and message in the middle, the buttons at the bottom within thumb
    // reach - padded clear of the status and navigation bars, so nothing sits
    // under them or gets cut off on small screens.
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(horizontal = 24.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                BrandMark(size = 88.dp)
                Spacer(modifier = Modifier.height(28.dp))
                Text(
                    stringResource(R.string.lock_title),
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.lock_message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = 320.dp),
                )
                error?.let {
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(it, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
                }
            }
            Button(
                onClick = ::ask,
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 54.dp),
            ) {
                Icon(Icons.Filled.Fingerprint, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.lock_unlock), style = MaterialTheme.typography.titleMedium)
            }
            Spacer(modifier = Modifier.height(8.dp))
            TextButton(onClick = onUsePassword, modifier = Modifier.heightIn(min = 48.dp)) { Text(usePassword) }
        }
    }
}

/** True if this phone can offer biometric unlock at all (a fingerprint or face is enrolled). */
@Composable
fun rememberBiometricsAvailable(): Boolean {
    val context = LocalContext.current
    return remember { Biometrics.isAvailable(context) }
}
