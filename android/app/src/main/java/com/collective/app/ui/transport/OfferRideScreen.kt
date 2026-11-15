package com.collective.app.ui.transport

import com.collective.app.ui.components.localizedError
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupProperties
import androidx.hilt.navigation.compose.hiltViewModel
import com.collective.app.R
import com.collective.app.data.model.LocationSuggestion
import com.collective.app.data.remote.dto.CreateRideRequest
import com.collective.app.ui.components.BottomActionBar
import com.collective.app.ui.components.DetailScaffold
import com.collective.app.ui.components.LocationSuggestionItem
import com.collective.app.ui.components.PrimaryActionButton
import com.collective.app.ui.components.dayLabelRes
import com.collective.app.util.Resource
import com.collective.app.util.RideSchedule
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun OfferRideScreen(
    onBack: () -> Unit,
    onRideOffered: () -> Unit,
    onGetVerified: () -> Unit,
    viewModel: TransportViewModel = hiltViewModel(),
) {
    val scope = rememberCoroutineScope()
    val uiState by viewModel.uiState.collectAsState()

    var pickup by remember { mutableStateOf("") }
    var pickupLatLng by remember { mutableStateOf<com.collective.app.data.model.LatLng?>(null) }
    
    var destination by remember { mutableStateOf("") }
    var destinationLatLng by remember { mutableStateOf<com.collective.app.data.model.LatLng?>(null) }
    
    var date by remember { mutableStateOf("") }
    var time by remember { mutableStateOf("") }
    var seats by remember { mutableStateOf("") }
    var price by remember { mutableStateOf("") }
    // One-off trip (a date) or regular carpool (weekdays) - see util/RideSchedule.kt.
    var isCarpool by remember { mutableStateOf(false) }
    var carpoolDays by remember { mutableStateOf(RideSchedule.WEEKDAYS.toSet()) }
    var isSubmitting by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    // Hoisted: stringResource cannot be called from the onClick lambda.
    // Ask for notification permission here, where it makes sense: a driver
    // offering a ride is told when it fills up (notifications/RideFullMonitor.kt).
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val context = LocalContext.current
    // Checked again on every visit - e.g. back from Driver verification.
    LaunchedEffect(Unit) { viewModel.refreshDriverStatus() }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val fillAllFieldsMessage = stringResource(R.string.error_fill_all_fields)
    val pickDaysMessage = stringResource(R.string.transport_pick_days_error)

    // Date and time are picked, never typed, so the values are always stored
    // in the same formats (YYYY-MM-DD and HH:mm). Past days can't be picked.
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    val todayUtcMillis = remember { LocalDate.now().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }
    val futureDatesOnly = remember {
        object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis >= todayUtcMillis
        }
    }
    val datePickerState = rememberDatePickerState(selectableDates = futureDatesOnly)
    val timePickerState = rememberTimePickerState(is24Hour = true)

    val submit: () -> Unit = submit@{
        val seatCount = seats.toIntOrNull()?.takeIf { it >= 1 }
        val priceValue = price.toDoubleOrNull()
        if (pickup.isBlank() || destination.isBlank() || (!isCarpool && date.isBlank()) || time.isBlank() ||
            seatCount == null || priceValue == null
        ) {
            errorMessage = fillAllFieldsMessage
            return@submit
        }
        if (isCarpool && carpoolDays.isEmpty()) {
            errorMessage = pickDaysMessage
            return@submit
        }
        isSubmitting = true
        errorMessage = null
        scope.launch {
            val result = viewModel.offerRide(
                CreateRideRequest(
                    pickupLocation = pickup.trim(),
                    destination = destination.trim(),
                    // A carpool's date is the day it starts running.
                    date = if (isCarpool) LocalDate.now().toString() else date,
                    time = time,
                    availableSeats = seatCount,
                    price = priceValue,
                    isCarpool = isCarpool,
                    recurringDays = if (isCarpool) RideSchedule.normalizeDays(carpoolDays) else emptyList(),
                    pickupLat = pickupLatLng?.latitude,
                    pickupLng = pickupLatLng?.longitude,
                    destinationLat = destinationLatLng?.latitude,
                    destinationLng = destinationLatLng?.longitude,
                )
            )
            isSubmitting = false
            when (result) {
                is Resource.Success -> onRideOffered()
                is Resource.Error -> errorMessage = result.message
                Resource.Loading -> Unit
            }
        }
    }

    DetailScaffold(
        title = stringResource(R.string.transport_offer_ride_title),
        onBack = onBack,
        bottomBar = {
            BottomActionBar {
                PrimaryActionButton(
                    text = stringResource(R.string.action_save),
                    loading = isSubmitting,
                    // Only verified drivers can offer rides (firestore.rules refuses anyone else).
                    enabled = uiState.canOfferRides == true,
                    onClick = submit,
                    modifier = Modifier.weight(1f),
                )
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
        ) {
            if (uiState.canOfferRides == false) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            stringResource(R.string.offer_ride_not_verified_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        Text(
                            stringResource(R.string.offer_ride_not_verified_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        Button(onClick = onGetVerified) { Text(stringResource(R.string.offer_ride_get_verified)) }
                    }
                }
            }
            // What kind of ride: decides which tab it appears on and whether it has a date or weekdays.
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = !isCarpool,
                    onClick = { isCarpool = false },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                ) { Text(stringResource(R.string.transport_type_trip), maxLines = 1) }
                SegmentedButton(
                    selected = isCarpool,
                    onClick = { isCarpool = true },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                ) { Text(stringResource(R.string.transport_type_carpool), maxLines = 1) }
            }
            Text(
                text = stringResource(if (isCarpool) R.string.transport_carpool_hint else R.string.transport_route_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp, bottom = 12.dp),
            )

            Box(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = pickup,
                    onValueChange = { 
                        pickup = it
                        viewModel.onFromChange(it) // Reuse search logic
                    },
                    label = { Text(stringResource(R.string.transport_field_pickup)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth(),
                )
                DropdownMenu(
                    expanded = uiState.fromSuggestions.isNotEmpty() && pickup.isNotBlank(),
                    onDismissRequest = viewModel::dismissFromSuggestions,
                    properties = PopupProperties(focusable = false),
                    modifier = Modifier.fillMaxWidth(0.9f)
                ) {
                    uiState.fromSuggestions.forEach { suggestion ->
                        LocationSuggestionItem(
                            suggestion = suggestion,
                            onClick = {
                                pickup = suggestion.name
                                pickupLatLng = suggestion.latLng
                                viewModel.onFromSuggestionSelected(suggestion)
                            }
                        )
                    }
                }
            }
            
            Spacer(modifier = Modifier.height(12.dp))
            
            Box(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = destination,
                    onValueChange = { 
                        destination = it 
                        viewModel.onToChange(it) // Reuse search logic
                    },
                    label = { Text(stringResource(R.string.transport_field_destination)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth(),
                )
                DropdownMenu(
                    expanded = uiState.toSuggestions.isNotEmpty() && destination.isNotBlank(),
                    onDismissRequest = viewModel::dismissToSuggestions,
                    properties = PopupProperties(focusable = false),
                    modifier = Modifier.fillMaxWidth(0.9f)
                ) {
                    uiState.toSuggestions.forEach { suggestion ->
                        LocationSuggestionItem(
                            suggestion = suggestion,
                            onClick = {
                                destination = suggestion.name
                                destinationLatLng = suggestion.latLng
                                viewModel.onToSuggestionSelected(suggestion)
                            }
                        )
                    }
                }
            }
            
            Spacer(modifier = Modifier.height(12.dp))
            if (isCarpool) {
                Text(stringResource(R.string.transport_days), style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    RideSchedule.WEEK.forEach { day ->
                        FilterChip(
                            selected = day in carpoolDays,
                            onClick = { carpoolDays = if (day in carpoolDays) carpoolDays - day else carpoolDays + day },
                            label = { Text(stringResource(dayLabelRes(day))) },
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (!isCarpool) {
                    PickerField(
                        value = date,
                        label = stringResource(R.string.transport_field_date),
                        placeholder = "YYYY-MM-DD",
                        icon = Icons.Filled.DateRange,
                        onClick = { showDatePicker = true },
                        modifier = Modifier.weight(1f),
                    )
                }
                PickerField(
                    value = time,
                    label = stringResource(R.string.transport_field_time),
                    placeholder = "HH:mm",
                    icon = Icons.Filled.Schedule,
                    onClick = { showTimePicker = true },
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = seats,
                    onValueChange = { value -> if (value.all { it.isDigit() }) seats = value },
                    label = { Text(stringResource(R.string.transport_field_seats), maxLines = 1) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = price,
                    onValueChange = { value -> if (value.all { it.isDigit() || it == '.' }) price = value },
                    label = { Text(stringResource(R.string.transport_field_price), maxLines = 1) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                )
            }

            if (errorMessage != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(text = localizedError(errorMessage.orEmpty()), color = MaterialTheme.colorScheme.error)
            }
        }
    }

    if (showDatePicker) {
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            // The picker reports UTC midnight, so read it back in
                            // UTC to avoid landing on the previous day.
                            date = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().toString()
                        }
                        showDatePicker = false
                    },
                ) { Text(stringResource(R.string.action_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showTimePicker) {
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        time = "%02d:%02d".format(timePickerState.hour, timePickerState.minute)
                        showTimePicker = false
                    },
                ) { Text(stringResource(R.string.action_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
            text = { TimePicker(state = timePickerState) },
        )
    }
}

/**
 * A tap-to-open field for the date/time pickers. A read-only
 * OutlinedTextField still swallows taps, so the click is handled by a
 * transparent overlay sitting on top of it.
 */
@Composable
private fun PickerField(
    value: String,
    label: String,
    placeholder: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier) {
        OutlinedTextField(
            value = value,
            onValueChange = {},
            readOnly = true,
            label = { Text(label, maxLines = 1) },
            placeholder = { Text(placeholder) },
            trailingIcon = { Icon(icon, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .clickable(onClick = onClick),
        )
    }
}
