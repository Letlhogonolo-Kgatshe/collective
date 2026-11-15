package com.collective.app.ui.profile

import com.collective.app.ui.components.SkeletonList
import com.collective.app.ui.components.localizedError
import com.collective.app.ui.theme.cardSurface
import android.text.format.DateUtils
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Sos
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.collective.app.R
import com.collective.app.data.model.Booking
import com.collective.app.data.repository.BookingRepository
import com.collective.app.ui.components.CollectiveFilterChip
import com.collective.app.ui.components.DetailScaffold
import com.collective.app.ui.components.ErrorState
import com.collective.app.ui.components.FullScreenLoading
import com.collective.app.ui.components.PriceTag
import com.collective.app.ui.components.StatusPill
import com.collective.app.ui.components.rideScheduleText
import com.collective.app.ui.safety.SosSheet
import com.collective.app.ui.safety.TripDetails
import com.collective.app.ui.safety.shareTrip
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Custom feature: Record-keeping. Transaction history, laid out like the
 * order lists in delivery apps: an Active tab for what still needs doing
 * (requests, accepted bookings, upcoming rides) and a Past tab where every
 * finished ride and service is grouped out of the way.
 */
@Composable
fun HistoryScreen(
    onBack: () -> Unit,
    viewModel: HistoryViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val emergencyContact by viewModel.emergencyContact.collectAsState()
    var pendingDelete by remember { mutableStateOf<Booking?>(null) }
    var sosTrip by remember { mutableStateOf<TripDetails?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    sosTrip?.let { trip ->
        SosSheet(
            trip = trip,
            emergencyContact = emergencyContact,
            location = viewModel.currentLocation(),
            onDismiss = { sosTrip = null },
        )
    }

    LaunchedEffect(Unit) { viewModel.load() }

    val pointsText = uiState.pointsEarned?.let { stringResource(R.string.history_points_earned, it) }
    LaunchedEffect(pointsText) {
        if (pointsText != null) {
            snackbarHostState.showSnackbar(pointsText)
            viewModel.consumePointsEarned()
        }
    }

    // Deleting is available to both parties (see firestore.rules) and can't
    // be undone, so it always asks first - whichever side taps it.
    pendingDelete?.let { booking ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.booking_delete_confirm_title)) },
            text = { Text(stringResource(R.string.booking_delete_confirm_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDelete = null
                        viewModel.cancelBooking(booking)
                    },
                ) { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }

    // Share trip / SOS for an accepted ride, on either side of the booking -
    // each button gets half the row, so they never overlap.
    @Composable
    fun SafetyButtons(row: BookingRow) {
        val ride = row.ride ?: return
        if (!row.isActiveRide && !row.showSos) return
        val trip = TripDetails(
            route = "${ride.pickupLocation} → ${ride.destination}",
            schedule = rideScheduleText(ride),
            otherPersonName = row.counterpartName ?: stringResource(R.string.messages_unknown_student),
            otherPersonPhone = row.counterpartPhone,
            iAmDriver = !row.isMine,
            vehicle = ride.vehicleDescription.takeIf { row.isMine },
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (row.isActiveRide) {
                OutlinedButton(
                    onClick = { shareTrip(context, trip, viewModel.currentLocation()) },
                    modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.trip_share), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (row.showSos) {
                Button(
                    onClick = { sosTrip = trip },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                ) {
                    Icon(Icons.Outlined.Sos, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.sos_button), maxLines = 1)
                }
            }
        }
    }

    // Accept / decline / complete - only the provider or driver moves a booking along (firestore.rules).
    @Composable
    fun ProviderActions(row: BookingRow) {
        if (row.isMine) return
        val enabled = uiState.busyBookingId == null
        when (row.booking.status) {
            BookingRepository.STATUS_PENDING -> Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = { viewModel.respondToBooking(row.booking, BookingRepository.STATUS_DECLINED) },
                    enabled = enabled,
                    modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                ) { Text(stringResource(R.string.booking_decline), maxLines = 1) }
                Button(
                    onClick = { viewModel.respondToBooking(row.booking, BookingRepository.STATUS_ACCEPTED) },
                    enabled = enabled,
                    modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                ) { Text(stringResource(R.string.booking_accept), maxLines = 1) }
            }
            BookingRepository.STATUS_ACCEPTED -> Button(
                onClick = { viewModel.respondToBooking(row.booking, BookingRepository.STATUS_COMPLETED) },
                enabled = enabled,
                modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
            ) { Text(stringResource(R.string.booking_mark_completed), maxLines = 1) }
        }
    }

    @Composable
    fun BookingItem(row: BookingRow) {
        OrderCard(
            row = row,
            isBusy = uiState.busyBookingId == row.booking.bookingId,
            onDelete = { pendingDelete = row.booking },
        ) {
            SafetyButtons(row)
            ProviderActions(row)
            when {
                row.canRate -> RateRow(enabled = uiState.busyBookingId == null) { stars, comment ->
                    viewModel.rateBooking(row, stars, comment)
                }
                row.isMine && row.myRating != null -> Text(
                    text = stringResource(R.string.history_you_rated, row.myRating),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary,
                )
                row.isMine && row.booking.status == BookingRepository.STATUS_PENDING -> Text(
                    text = stringResource(R.string.history_waiting_for_provider),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    fun LazyListScope.section(title: String, rows: List<BookingRow>, empty: String, keyPrefix: String) {
        item(key = "header-$keyPrefix") {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
            )
        }
        if (rows.isEmpty()) {
            item(key = "empty-$keyPrefix") { EmptyLine(empty) }
        } else {
            items(rows, key = { "$keyPrefix-${it.booking.bookingId}" }) { row -> BookingItem(row) }
        }
    }

    // Read here: the list builder below isn't composable, so it can't look strings up itself.
    val noneWithStatus = stringResource(R.string.history_none_with_status)
    val myBookingsTitle = stringResource(R.string.history_my_bookings)
    val myBookingsEmpty = stringResource(R.string.history_empty)
    val requestsTitle = stringResource(R.string.history_requests)
    val requestsEmpty = stringResource(R.string.history_requests_empty)
    val pastRidesTitle = stringResource(R.string.history_past_rides)
    val pastRidesEmpty = stringResource(R.string.history_past_rides_empty)
    val pastServicesTitle = stringResource(R.string.history_past_services)
    val pastServicesEmpty = stringResource(R.string.history_past_services_empty)

    DetailScaffold(
        title = stringResource(R.string.history_title),
        onBack = onBack,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            // Active | Past, underlined like an order list's tabs.
            TabRow(
                selectedTabIndex = uiState.tab.ordinal,
                containerColor = MaterialTheme.colorScheme.background,
            ) {
                HistoryTab.entries.forEach { tab ->
                    Tab(
                        selected = uiState.tab == tab,
                        onClick = { viewModel.onTabSelected(tab) },
                        text = {
                            Text(
                                stringResource(
                                    if (tab == HistoryTab.ACTIVE) R.string.history_tab_active else R.string.history_tab_past,
                                    uiState.tabCount(tab),
                                ),
                                maxLines = 1,
                            )
                        },
                    )
                }
            }
            when {
                uiState.isLoading && uiState.bookings.isEmpty() && uiState.incoming.isEmpty() -> SkeletonList(rows = 4, rowHeight = 130.dp)
                uiState.errorMessage != null && uiState.bookings.isEmpty() && uiState.incoming.isEmpty() ->
                    ErrorState(message = uiState.errorMessage.orEmpty(), onRetry = viewModel::load)
                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item(key = "summary") {
                        Text(
                            text = stringResource(R.string.history_total_saved, uiState.totalSpent),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (uiState.errorMessage != null) {
                            Text(
                                text = localizedError(uiState.errorMessage.orEmpty()),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        StatusFilterBar(
                            uiState = uiState,
                            onStatus = viewModel::onStatusFilter,
                            onToggleSort = viewModel::toggleSortOrder,
                        )
                    }
                    if (uiState.tab == HistoryTab.ACTIVE) {
                        section(
                            title = myBookingsTitle,
                            rows = uiState.visibleBookings,
                            empty = if (uiState.statusFilter == null) myBookingsEmpty else noneWithStatus,
                            keyPrefix = "mine",
                        )
                        section(
                            title = requestsTitle,
                            rows = uiState.visibleIncoming,
                            empty = if (uiState.statusFilter == null) requestsEmpty else noneWithStatus,
                            keyPrefix = "incoming",
                        )
                    } else {
                        // Every finished ride together, whichever side of it this user was on.
                        section(
                            title = pastRidesTitle,
                            rows = uiState.pastRides,
                            empty = pastRidesEmpty,
                            keyPrefix = "past-ride",
                        )
                        section(
                            title = pastServicesTitle,
                            rows = uiState.pastServices,
                            empty = pastServicesEmpty,
                            keyPrefix = "past-service",
                        )
                    }
                }
            }
        }
    }
}

/** Status chips with counts ("Pending (3)") for the current tab, plus a newest/oldest toggle. */
@Composable
private fun StatusFilterBar(uiState: HistoryUiState, onStatus: (String?) -> Unit, onToggleSort: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            (listOf<String?>(null) + uiState.statusesInTab).forEach { status ->
                val label = if (status == null) stringResource(R.string.services_category_all) else statusLabel(status)
                CollectiveFilterChip(
                    label = "$label (${uiState.countFor(status)})",
                    selected = uiState.statusFilter == status,
                    onClick = { onStatus(status) },
                )
            }
        }
        TextButton(onClick = onToggleSort) {
            Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text(stringResource(if (uiState.newestFirst) R.string.history_sort_newest else R.string.history_sort_oldest), maxLines = 1)
        }
    }
}

@Composable
private fun EmptyLine(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Five tappable stars - shown only on the booker's completed, not-yet-rated bookings. */
@Composable
private fun RateRow(enabled: Boolean, onRate: (stars: Int, comment: String) -> Unit) {
    var stars by remember { mutableStateOf(0) }
    var comment by remember { mutableStateOf("") }
    Column {
        Text(
            text = stringResource(R.string.services_rate_provider),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row {
            for (star in 1..5) {
                IconButton(onClick = { stars = star }, enabled = enabled, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = if (star <= stars) Icons.Filled.Star else Icons.Filled.StarBorder,
                        contentDescription = stringResource(R.string.history_rate_stars, star),
                        tint = MaterialTheme.colorScheme.secondary,
                    )
                }
            }
        }
        // Custom feature: written reviews - an optional comment with the stars.
        if (stars > 0) {
            OutlinedTextField(
                value = comment,
                onValueChange = { if (it.length <= 300) comment = it },
                placeholder = { Text(stringResource(R.string.review_comment_hint)) },
                minLines = 2,
                maxLines = 4,
                supportingText = { Text("${comment.length}/300") },
                modifier = Modifier.fillMaxWidth(),
            )
            Button(onClick = { onRate(stars, comment) }, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.review_submit))
            }
        }
    }
}

@Composable
private fun statusLabel(status: String): String = when (status) {
    BookingRepository.STATUS_PENDING -> stringResource(R.string.booking_status_pending)
    BookingRepository.STATUS_ACCEPTED -> stringResource(R.string.booking_status_accepted)
    BookingRepository.STATUS_DECLINED -> stringResource(R.string.booking_status_declined)
    BookingRepository.STATUS_COMPLETED -> stringResource(R.string.booking_status_completed)
    else -> status
}

/** "2 hours ago" - when the booking was made. */
private fun timeAgo(epochMillis: Long?): String? =
    epochMillis?.let {
        DateUtils.getRelativeTimeSpanString(it, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString()
    }

/**
 * One booking, like an order card: what it is and who with on the left, its
 * status pill on the right; then when, the price and delete on one line; and
 * any buttons in full-width rows of their own underneath, so they can't
 * squeeze or overlap each other.
 */
@Composable
private fun OrderCard(
    row: BookingRow,
    isBusy: Boolean,
    onDelete: () -> Unit,
    actions: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = cardSurface()),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = row.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val who = row.counterpartName?.let {
                        stringResource(if (row.isMine) R.string.history_with else R.string.history_from, it)
                    }
                    listOfNotNull(who, row.details.takeIf { it.isNotBlank() }).forEach { line ->
                        Text(
                            text = line,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                StatusPill(status = row.booking.status, label = statusLabel(row.booking.status))
            }

            row.ride?.let { ride ->
                Text(
                    text = rideScheduleText(ride),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            row.booking.scheduledFor?.let { slot ->
                Text(
                    text = stringResource(
                        R.string.history_slot,
                        Instant.ofEpochMilli(slot).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("EEE d MMM, HH:mm")),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            row.booking.note?.let { note ->
                Text(
                    text = "“$note”",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Outlined.Schedule,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = timeAgo(row.booking.createdAt) ?: stringResource(R.string.history_just_now),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                PriceTag(price = row.booking.price)
                if (isBusy) {
                    Spacer(modifier = Modifier.width(12.dp))
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    // Available regardless of status, to either party - the
                    // booker cancelling, or the provider/driver clearing a
                    // declined/completed request off their own list.
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = stringResource(R.string.action_delete),
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }

            actions()
        }
    }
}
