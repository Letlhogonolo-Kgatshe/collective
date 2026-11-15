package com.collective.app.ui.profile

import com.collective.app.ui.components.localizedError
import android.Manifest
import android.os.Build
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.selection.toggleable
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LockReset
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import androidx.hilt.navigation.compose.hiltViewModel
import com.collective.app.BuildConfig
import com.collective.app.R
import com.collective.app.data.repository.NotificationType
import com.collective.app.data.repository.SettingsRepository
import com.collective.app.data.repository.ThemeMode
import com.collective.app.ui.components.DetailScaffold
import com.collective.app.ui.components.PhoneNumberField
import com.collective.app.security.Biometrics
import com.collective.app.security.findFragmentActivity
import com.collective.app.ui.security.rememberBiometricsAvailable
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.outlined.PersonRemove
import androidx.compose.material.icons.outlined.School
import androidx.compose.ui.platform.LocalContext
import com.collective.app.util.PhoneCheck
import com.collective.app.util.SaPhoneNumbers
import androidx.compose.material.icons.outlined.ContactEmergency
import androidx.compose.material.icons.outlined.DirectionsCar

private const val TAG = "SettingsScreen"

private data class LanguageOption(val tag: String, val labelRes: Int)

private val languageOptions = listOf(
    LanguageOption("en", R.string.settings_language_english),
    LanguageOption("tn", R.string.settings_language_setswana),
    LanguageOption("af", R.string.settings_language_afrikaans),
)

/** Title and explanation for each notification switch. */
private fun notificationLabels(type: NotificationType): Pair<Int, Int> = when (type) {
    NotificationType.BOOKING_REQUESTS -> R.string.settings_notify_requests to R.string.settings_notify_requests_hint
    NotificationType.BOOKING_UPDATES -> R.string.settings_notify_updates to R.string.settings_notify_updates_hint
    NotificationType.MESSAGES -> R.string.settings_notify_messages to R.string.settings_notify_messages_hint
    NotificationType.REVIEWS -> R.string.settings_notify_reviews to R.string.settings_notify_reviews_hint
}

private fun reminderLeadLabel(minutes: Int): Int = when (minutes) {
    0 -> R.string.settings_reminders_off
    30 -> R.string.settings_reminders_30
    120 -> R.string.settings_reminders_120
    else -> R.string.settings_reminders_60
}

/**
 * Everything the user can change, grouped the way they'd look for it:
 * their account (profile, password, blocked people, sign out), how the app
 * looks (theme, language), and how Transport searches. Every choice applies
 * immediately and is remembered:
 *   - theme and ride radius in DataStore (SettingsRepository);
 *   - language through AppCompatDelegate's per-app locales, backed by
 *     values-tn/ and values-af/ - the OS remembers it.
 */
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onEditProfile: () -> Unit,
    onBlockedUsers: () -> Unit,
    onSignedOut: () -> Unit,
    onDeleteAccount: () -> Unit,
    onShowIntro: () -> Unit,
    onDriverVerification: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val biometricLock by viewModel.biometricLock.collectAsState()
    val biometricSignIn by viewModel.biometricSignIn.collectAsState()
    // Fingerprint sign-in needs strong biometrics (a Keystore key can't be unlocked by weaker face unlock).
    val biometricsAvailable = remember { Biometrics.isStrongAvailable(context) }
    val biometricTitle = stringResource(R.string.login_fingerprint)
    val biometricConfirm = stringResource(R.string.settings_biometrics_confirm)
    val cancelText = stringResource(R.string.action_cancel)
    var askBiometricPassword by remember { mutableStateOf(false) }

    // Last step of turning fingerprint sign-in on: a fingerprint check that unlocks a new key.
    fun enrolBiometrics(password: String?) {
        val activity = context.findFragmentActivity() ?: return
        Biometrics.promptWithCipher(
            activity = activity,
            cipher = viewModel.enrolmentCipher(),
            title = biometricTitle,
            subtitle = biometricConfirm,
            negativeText = cancelText,
            onSuccess = { cipher -> viewModel.completeBiometricEnrolment(cipher, password) },
        )
    }

    if (askBiometricPassword) {
        BiometricPasswordDialog(
            onConfirm = { password, showError ->
                viewModel.checkPasswordForBiometrics(password) { error ->
                    if (error == null) {
                        askBiometricPassword = false
                        enrolBiometrics(password)
                    } else {
                        showError(error)
                    }
                }
            },
            onDismiss = { askBiometricPassword = false },
        )
    }
    val themeMode by viewModel.themeMode.collectAsState()
    val rideRadius by viewModel.rideRadiusKm.collectAsState()
    val account by viewModel.account.collectAsState()
    val rideFullAlerts by viewModel.rideFullAlerts.collectAsState()
    val notificationSwitches by viewModel.notificationSwitches.collectAsState()
    val reminderLead by viewModel.reminderLeadMinutes.collectAsState()
    val emergencyContact by viewModel.emergencyContact.collectAsState()
    var editingEmergencyContact by remember { mutableStateOf(false) }

    if (editingEmergencyContact) {
        EmergencyContactDialog(
            initialName = emergencyContact?.name.orEmpty(),
            initialPhone = emergencyContact?.phoneE164.orEmpty(),
            canRemove = emergencyContact != null,
            onSave = viewModel::saveEmergencyContact,
            onRemove = { viewModel.removeEmergencyContact(); editingEmergencyContact = false },
            onDismiss = { editingEmergencyContact = false },
        )
    }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val snackbarHostState = remember { SnackbarHostState() }
    var confirmSignOut by remember { mutableStateOf(false) }
    var selectedLanguage by remember {
        mutableStateOf(AppCompatDelegate.getApplicationLocales().takeIf { !it.isEmpty }?.get(0)?.language ?: "en")
    }
    val resetSentMessage = stringResource(R.string.settings_reset_sent, viewModel.email)

    LaunchedEffect(account.isSignedOut) {
        if (account.isSignedOut) onSignedOut()
    }
    val accountMessage = account.message?.let { localizedError(it) }
    LaunchedEffect(accountMessage) {
        accountMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeMessage()
        }
    }

    if (confirmSignOut) {
        AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            title = { Text(stringResource(R.string.settings_sign_out_confirm)) },
            confirmButton = {
                TextButton(onClick = { confirmSignOut = false; viewModel.signOut() }) {
                    Text(stringResource(R.string.action_logout), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmSignOut = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }

    DetailScaffold(
        title = stringResource(R.string.settings_title),
        onBack = onBack,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // ---- Account
            SettingsSection(title = stringResource(R.string.settings_section_account)) {
                SettingsLinkRow(
                    icon = Icons.Outlined.Person,
                    label = stringResource(R.string.profile_edit_title),
                    supporting = stringResource(R.string.settings_edit_profile_hint),
                    onClick = onEditProfile,
                )
                if (viewModel.canResetPassword) {
                    HorizontalDivider()
                    SettingsLinkRow(
                        icon = Icons.Outlined.LockReset,
                        label = stringResource(R.string.settings_reset_password),
                        supporting = viewModel.email,
                        onClick = { viewModel.sendPasswordReset(resetSentMessage) },
                        trailing = {
                            if (account.isSendingReset) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            }
                        },
                    )
                }
                HorizontalDivider()
                SettingsLinkRow(
                    icon = Icons.Outlined.Block,
                    label = stringResource(R.string.settings_blocked_users),
                    supporting = stringResource(R.string.settings_blocked_users_hint),
                    onClick = onBlockedUsers,
                )
                HorizontalDivider()
                // Fingerprint sign-in: turning it on confirms the password
                // (email accounts), then saves the sign-in behind a fingerprint
                // check - so it can never be on with biometrics that don't work.
                ListItem(
                    headlineContent = { Text(stringResource(R.string.settings_biometrics)) },
                    supportingContent = {
                        Text(
                            stringResource(
                                if (biometricsAvailable) R.string.settings_biometrics_hint else R.string.settings_biometrics_unavailable
                            )
                        )
                    },
                    leadingContent = { Icon(Icons.Filled.Fingerprint, contentDescription = null) },
                    trailingContent = { Switch(checked = biometricSignIn, onCheckedChange = null, enabled = biometricsAvailable) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.toggleable(
                        value = biometricSignIn,
                        enabled = biometricsAvailable,
                        role = Role.Switch,
                        onValueChange = { enable ->
                            when {
                                !enable -> viewModel.disableBiometricSignIn()
                                viewModel.biometricNeedsPassword -> askBiometricPassword = true
                                else -> enrolBiometrics(null)
                            }
                        },
                    ),
                )
                if (biometricSignIn) {
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.settings_reopen_lock)) },
                        supportingContent = { Text(stringResource(R.string.settings_reopen_lock_hint)) },
                        trailingContent = { Switch(checked = biometricLock, onCheckedChange = null) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.toggleable(
                            value = biometricLock,
                            role = Role.Switch,
                            onValueChange = viewModel::setBiometricLock,
                        ),
                    )
                }
            }

            // ---- Appearance
            SettingsSection(title = stringResource(R.string.settings_section_appearance)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(stringResource(R.string.settings_theme), style = MaterialTheme.typography.titleSmall)
                    Spacer(modifier = Modifier.height(8.dp))
                    val themes = listOf(
                        ThemeMode.SYSTEM to R.string.settings_theme_system,
                        ThemeMode.LIGHT to R.string.settings_theme_light,
                        ThemeMode.DARK to R.string.settings_theme_dark,
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        themes.forEachIndexed { index, (mode, labelRes) ->
                            SegmentedButton(
                                selected = themeMode == mode,
                                onClick = { viewModel.setThemeMode(mode) },
                                shape = SegmentedButtonDefaults.itemShape(index = index, count = themes.size),
                                icon = {},
                            ) { Text(stringResource(labelRes), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))
                    Text(stringResource(R.string.settings_language), style = MaterialTheme.typography.titleSmall)
                    Spacer(modifier = Modifier.height(4.dp))
                    // Whole rows are the touch target (56dp), not just the radio dot.
                    Column(modifier = Modifier.selectableGroup()) {
                        languageOptions.forEach { option ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 56.dp)
                                    .selectable(
                                        selected = selectedLanguage == option.tag,
                                        onClick = {
                                            if (selectedLanguage != option.tag) {
                                                // Recreates the activity in the new language (visible in the MainActivity lifecycle logs).
                                                Log.i(TAG, "Language changed: $selectedLanguage -> ${option.tag}")
                                                selectedLanguage = option.tag
                                                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(option.tag))
                                            }
                                        },
                                        role = Role.RadioButton,
                                    ),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(selected = selectedLanguage == option.tag, onClick = null)
                                Spacer(modifier = Modifier.width(16.dp))
                                Text(stringResource(option.labelRes), style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }
                }
            }

            // ---- Transport
            SettingsSection(title = stringResource(R.string.settings_section_transport)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(stringResource(R.string.settings_ride_radius), style = MaterialTheme.typography.titleSmall)
                    Text(
                        stringResource(R.string.settings_ride_radius_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    val options = SettingsRepository.RIDE_RADIUS_OPTIONS
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        options.forEachIndexed { index, km ->
                            SegmentedButton(
                                selected = rideRadius == km,
                                onClick = { viewModel.setRideRadius(km) },
                                shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                                icon = {},
                            ) { Text(stringResource(R.string.settings_km, km), maxLines = 1) }
                        }
                    }
                }
            }

            // ---- Safety
            SettingsSection(title = stringResource(R.string.settings_section_safety)) {
                SettingsLinkRow(
                    icon = Icons.Outlined.ContactEmergency,
                    label = stringResource(R.string.settings_emergency_contact),
                    supporting = emergencyContact?.let { contact ->
                        listOf(contact.name, (SaPhoneNumbers.check(contact.phoneE164) as? PhoneCheck.Valid)?.national)
                            .filter { !it.isNullOrBlank() }.joinToString(" · ")
                    } ?: stringResource(R.string.settings_emergency_contact_hint),
                    onClick = { editingEmergencyContact = true },
                )
                HorizontalDivider()
                SettingsLinkRow(
                    icon = Icons.Outlined.DirectionsCar,
                    label = stringResource(R.string.driver_title),
                    supporting = stringResource(R.string.driver_settings_hint),
                    onClick = onDriverVerification,
                )
            }

            // ---- Notifications
            SettingsSection(title = stringResource(R.string.settings_section_notifications)) {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.settings_ride_full_alerts)) },
                    supportingContent = { Text(stringResource(R.string.settings_ride_full_alerts_hint)) },
                    trailingContent = { Switch(checked = rideFullAlerts, onCheckedChange = null) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.toggleable(
                        value = rideFullAlerts,
                        role = Role.Switch,
                        onValueChange = { enabled ->
                            viewModel.setRideFullAlerts(enabled)
                            if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        },
                    ),
                )
                NotificationType.entries.forEach { type ->
                    val (title, hint) = notificationLabels(type)
                    HorizontalDivider()
                    ListItem(
                        headlineContent = { Text(stringResource(title)) },
                        supportingContent = { Text(stringResource(hint)) },
                        trailingContent = { Switch(checked = notificationSwitches[type] != false, onCheckedChange = null) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.toggleable(
                            value = notificationSwitches[type] != false,
                            role = Role.Switch,
                            onValueChange = { enabled ->
                                viewModel.setNotificationEnabled(type, enabled)
                                if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            },
                        ),
                    )
                }
                HorizontalDivider()
                // Departure reminders: these fire even when the app is closed (WorkManager).
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(stringResource(R.string.settings_reminders), style = MaterialTheme.typography.titleSmall)
                    Text(
                        stringResource(R.string.settings_reminders_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    val leads = SettingsRepository.REMINDER_LEAD_OPTIONS
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        leads.forEachIndexed { index, minutes ->
                            SegmentedButton(
                                selected = reminderLead == minutes,
                                onClick = {
                                    viewModel.setReminderLeadMinutes(minutes)
                                    if (minutes > 0 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                },
                                shape = SegmentedButtonDefaults.itemShape(index = index, count = leads.size),
                                icon = {},
                            ) { Text(stringResource(reminderLeadLabel(minutes)), maxLines = 1) }
                        }
                    }
                }
            }

            // ---- About
            SettingsSection(title = stringResource(R.string.settings_about)) {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.settings_version)) },
                    supportingContent = { Text(BuildConfig.VERSION_NAME) },
                    leadingContent = { Icon(Icons.Outlined.Info, contentDescription = null) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
                SettingsLinkRow(
                    icon = Icons.Outlined.School,
                    label = stringResource(R.string.settings_show_intro),
                    onClick = onShowIntro,
                )
            }

            // Account exits last and in red, away from everyday settings, so they're not tapped by accident.
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = { confirmSignOut = true },
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp),
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.action_logout))
            }
            OutlinedButton(
                onClick = onDeleteAccount,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.error),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp),
            ) {
                Icon(Icons.Outlined.PersonRemove, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.settings_delete_account))
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

/** Confirms the password before it's saved (encrypted) for fingerprint sign-in. */
@Composable
private fun BiometricPasswordDialog(
    onConfirm: (password: String, showError: (String) -> Unit) -> Unit,
    onDismiss: () -> Unit,
) {
    var password by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_biometrics)) },
        text = {
            Column {
                Text(stringResource(R.string.settings_biometrics_password_explain), style = MaterialTheme.typography.bodySmall)
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it; error = null },
                    label = { Text(stringResource(R.string.login_password_label)) },
                    singleLine = true,
                    isError = error != null,
                    supportingText = error?.let { message -> { Text(message) } },
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(password) { error = it } }, enabled = password.isNotBlank()) {
                Text(stringResource(R.string.action_continue))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** Name + SA cellphone of the person the SOS button texts. Stored on this phone only. */
@Composable
private fun EmergencyContactDialog(
    initialName: String,
    initialPhone: String,
    canRemove: Boolean,
    onSave: (name: String, phone: String) -> String?,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    var phone by remember { mutableStateOf(initialPhone) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_emergency_contact)) },
        text = {
            Column {
                Text(stringResource(R.string.settings_emergency_contact_explain), style = MaterialTheme.typography.bodySmall)
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.settings_emergency_contact_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(8.dp))
                PhoneNumberField(value = phone, onValueChange = { phone = it; error = null }, modifier = Modifier.fillMaxWidth())
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                error = onSave(name, phone)
                if (error == null) onDismiss()
            }) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = {
            Row {
                if (canRemove) {
                    TextButton(onClick = onRemove) {
                        Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
            }
        },
    )
}

@Composable
private fun SettingsSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 8.dp, top = 12.dp, bottom = 6.dp),
        )
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            content = content,
        )
    }
}

@Composable
private fun SettingsLinkRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    supporting: String? = null,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    trailing: @Composable () -> Unit = {
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
    },
) {
    ListItem(
        headlineContent = { Text(label, color = tint) },
        supportingContent = supporting?.let { { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis) } },
        leadingContent = { Icon(icon, contentDescription = null, tint = tint) },
        trailingContent = trailing,
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClick = onClick),
    )
}
