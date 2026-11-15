package com.collective.app.ui.profile

import com.collective.app.ui.components.localizedError
import com.collective.app.ui.theme.asText
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.collective.app.R
import com.collective.app.data.model.User
import com.collective.app.data.model.Vehicle
import com.collective.app.data.repository.UserRepository
import com.collective.app.ui.components.BottomActionBar
import com.collective.app.ui.components.DetailScaffold
import com.collective.app.ui.components.FullScreenLoading
import com.collective.app.ui.components.PrimaryActionButton
import com.collective.app.ui.components.VerifiedDriverBadge
import com.collective.app.ui.theme.CollectiveEmber
import com.collective.app.util.DriverVerification
import com.collective.app.util.Resource
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import javax.inject.Inject

data class DriverVerificationUiState(
    val isLoading: Boolean = true,
    val user: User? = null,
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
)

@HiltViewModel
class DriverVerificationViewModel @Inject constructor(
    private val userRepository: UserRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(DriverVerificationUiState())
    val uiState: StateFlow<DriverVerificationUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            val user = (userRepository.getCurrentUser() as? Resource.Success)?.data
            _uiState.update { it.copy(isLoading = false, user = user) }
        }
    }

    fun submit(make: String, model: String, colour: String, plate: String, expiry: LocalDate?) {
        val error = DriverVerification.validate(make, model, colour, plate, expiry)
        if (error != null) {
            _uiState.update { it.copy(errorMessage = error) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }
            val result = userRepository.applyAsVerifiedDriver(
                Vehicle(make, model, colour, DriverVerification.normalizePlate(plate)),
                expiry.toString(),
            )
            _uiState.update { it.copy(isSaving = false, errorMessage = (result as? Resource.Error)?.message) }
            if (result is Resource.Success) load()
        }
    }

    fun withdraw() {
        viewModelScope.launch {
            userRepository.withdrawDriverVerification()
            load()
        }
    }
}

/**
 * Settings -> Safety -> Verified driver. The driver fills in their car and
 * licence expiry, then takes their documents to campus; the admin checks them
 * in person and approves in the app. Nothing is uploaded.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DriverVerificationScreen(
    onBack: () -> Unit,
    viewModel: DriverVerificationViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val user = uiState.user
    val vehicle = user?.vehicle

    var make by remember(vehicle) { mutableStateOf(vehicle?.make.orEmpty()) }
    var model by remember(vehicle) { mutableStateOf(vehicle?.model.orEmpty()) }
    var colour by remember(vehicle) { mutableStateOf(vehicle?.colour.orEmpty()) }
    var plate by remember(vehicle) { mutableStateOf(vehicle?.plate.orEmpty()) }
    var expiry by remember(user) {
        mutableStateOf(user?.licenceExpiry?.let { runCatching { LocalDate.parse(it) }.getOrNull() })
    }
    var showDatePicker by remember { mutableStateOf(false) }
    val todayUtc = remember { LocalDate.now().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }
    val dateState = rememberDatePickerState(
        selectableDates = remember {
            object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis >= todayUtc
            }
        },
    )

    DetailScaffold(
        title = stringResource(R.string.driver_title),
        onBack = onBack,
        bottomBar = {
            BottomActionBar {
                PrimaryActionButton(
                    text = stringResource(
                        if (user?.driverStatus == DriverVerification.NONE || user?.driverStatus == null) R.string.driver_submit
                        else R.string.driver_update
                    ),
                    loading = uiState.isSaving,
                    onClick = { viewModel.submit(make, model, colour, plate, expiry) },
                    modifier = Modifier.weight(1f),
                )
            }
        },
    ) { padding ->
        if (uiState.isLoading) {
            FullScreenLoading(Modifier.padding(padding))
            return@DetailScaffold
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            StatusCard(user, onWithdraw = viewModel::withdraw)

            Text(stringResource(R.string.driver_car_heading), style = MaterialTheme.typography.titleMedium)
            val words = KeyboardOptions(capitalization = KeyboardCapitalization.Words)
            OutlinedTextField(make, { make = it }, label = { Text(stringResource(R.string.driver_make)) }, singleLine = true, keyboardOptions = words, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(model, { model = it }, label = { Text(stringResource(R.string.driver_model)) }, singleLine = true, keyboardOptions = words, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(colour, { colour = it }, label = { Text(stringResource(R.string.driver_colour)) }, singleLine = true, keyboardOptions = words, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(
                plate,
                { plate = it.uppercase().take(14) },
                label = { Text(stringResource(R.string.driver_plate)) },
                placeholder = { Text("CA 123-456") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                modifier = Modifier.fillMaxWidth(),
            )
            Box(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = expiry?.toString().orEmpty(),
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(stringResource(R.string.driver_licence_expiry)) },
                    trailingIcon = { Icon(Icons.Filled.DateRange, contentDescription = null) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Box(modifier = Modifier.matchParentSize().clickable { showDatePicker = true })
            }
            uiState.errorMessage?.let { Text(localizedError(it), color = MaterialTheme.colorScheme.error) }
            Text(
                stringResource(R.string.driver_privacy_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (showDatePicker) {
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    dateState.selectedDateMillis?.let { expiry = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                    showDatePicker = false
                }) { Text(stringResource(R.string.action_ok)) }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text(stringResource(R.string.action_cancel)) } },
        ) { DatePicker(state = dateState) }
    }
}

/** Where the application stands, and what to do next. */
@Composable
private fun StatusCard(user: User?, onWithdraw: () -> Unit) {
    val status = user?.driverStatus ?: DriverVerification.NONE
    val verified = user != null && DriverVerification.isVerified(user)
    val (title, body, color) = when {
        verified -> Triple(R.string.driver_status_verified, R.string.driver_status_verified_body, MaterialTheme.colorScheme.tertiary)
        status == DriverVerification.VERIFIED -> Triple(R.string.driver_status_expired, R.string.driver_status_expired_body, MaterialTheme.colorScheme.error)
        status == DriverVerification.PENDING -> Triple(R.string.driver_status_pending, R.string.driver_status_pending_body, CollectiveEmber.asText())
        status == DriverVerification.REJECTED -> Triple(R.string.driver_status_rejected, R.string.driver_status_rejected_body, MaterialTheme.colorScheme.error)
        status == DriverVerification.REVOKED -> Triple(R.string.driver_status_revoked, R.string.driver_status_revoked_body, MaterialTheme.colorScheme.error)
        else -> Triple(R.string.driver_status_none, R.string.driver_status_none_body, MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Card(colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.12f))) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Row {
                Icon(Icons.Outlined.Badge, contentDescription = null, tint = color)
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(title), style = MaterialTheme.typography.titleMedium, color = color)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(stringResource(body), style = MaterialTheme.typography.bodyMedium)
            if ((status == DriverVerification.REJECTED || status == DriverVerification.REVOKED) && !user?.driverRejectReason.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(stringResource(R.string.driver_reject_reason, user?.driverRejectReason.orEmpty()), style = MaterialTheme.typography.bodySmall)
            }
            if (verified) {
                Spacer(modifier = Modifier.height(6.dp))
                VerifiedDriverBadge()
            }
            if (status != DriverVerification.NONE) {
                TextButton(onClick = onWithdraw, contentPadding = PaddingValues(0.dp)) {
                    Text(stringResource(R.string.driver_withdraw), color = Color.Unspecified)
                }
            }
        }
    }
}
