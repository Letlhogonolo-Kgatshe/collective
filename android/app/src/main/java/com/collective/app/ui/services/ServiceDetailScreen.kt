package com.collective.app.ui.services

import com.collective.app.ui.components.localizedError
import androidx.activity.compose.BackHandler
import com.collective.app.ui.theme.cardSurface
import com.collective.app.ui.theme.asText
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.RateReview
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.collective.app.R
import com.collective.app.data.model.Service
import com.collective.app.data.model.User
import com.collective.app.ui.components.BottomActionBar
import com.collective.app.ui.components.CategoryLabel
import com.collective.app.ui.components.CategoryPill
import com.collective.app.ui.components.DetailScaffold
import com.collective.app.ui.components.ErrorState
import com.collective.app.ui.components.FullScreenLoading
import com.collective.app.ui.components.InitialsAvatar
import com.collective.app.ui.components.PrimaryActionButton
import com.collective.app.ui.components.ReviewCard
import com.collective.app.ui.components.SectionHeader
import com.collective.app.ui.components.StatusPill
import com.collective.app.ui.components.categoryLabelRes
import com.collective.app.ui.theme.CollectiveMint
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** The three steps of booking a service, as in appointment apps. */
private enum class BookingStep { DETAILS, REVIEW, DONE }

/** Hourly slots a booking can start at. */
private val SLOT_TIMES: List<LocalTime> = (7..20).map { LocalTime.of(it, 0) }

/** How many days ahead the date strip offers. */
private const val BOOKABLE_DAYS = 14L

/**
 * Listing detail, laid out like an appointment app's profile page: who
 * offers it with their rating and reviews, what it is, then a date strip and
 * time slots to pick from. "Book" leads to a review-and-confirm step, and
 * then a confirmation with the request's details - the provider still
 * accepts or declines it from their requests.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ServiceDetailScreen(
    onBack: () -> Unit,
    onMessageProvider: (userId: String, userName: String) -> Unit,
    onViewBookings: () -> Unit,
    onGoHome: () -> Unit,
    onOpenReviews: (userId: String, name: String) -> Unit,
    onEdit: (serviceId: String) -> Unit,
    viewModel: ServiceDetailViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var step by rememberSaveable { mutableStateOf(BookingStep.DETAILS) }
    var dayEpoch by rememberSaveable { mutableStateOf<Long?>(null) }
    var slotHour by rememberSaveable { mutableStateOf<Int?>(null) }
    var note by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(uiState.deleted) {
        if (uiState.deleted) onBack()
    }
    // The phone's Back gesture steps back from Review to the details, like the arrow does,
    // instead of closing the page and losing the chosen date, time and note.
    BackHandler(enabled = step == BookingStep.REVIEW) { step = BookingStep.DETAILS }
    LaunchedEffect(uiState.bookingSuccess) {
        if (uiState.bookingSuccess) step = BookingStep.DONE
    }

    val service = uiState.service
    val provider = uiState.provider
    val isOwnListing = service != null && service.userId == viewModel.currentUserId
    val slot: LocalDateTime? = dayEpoch?.let { day -> slotHour?.let { LocalDateTime.of(LocalDate.ofEpochDay(day), LocalTime.of(it, 0)) } }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.services_delete_confirm_title)) },
            text = { Text(stringResource(R.string.services_delete_confirm_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        viewModel.deleteService()
                    },
                ) { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }

    DetailScaffold(
        title = when (step) {
            BookingStep.DETAILS -> stringResource(R.string.service_detail_title)
            BookingStep.REVIEW -> stringResource(R.string.service_review_title)
            BookingStep.DONE -> ""
        },
        onBack = {
            when (step) {
                BookingStep.REVIEW -> step = BookingStep.DETAILS
                else -> onBack()
            }
        },
        actions = {
            if (isOwnListing && step == BookingStep.DETAILS && service != null) {
                // The owner can change their listing at any time.
                IconButton(onClick = { onEdit(service.serviceId) }) {
                    Icon(Icons.Outlined.Edit, contentDescription = stringResource(R.string.action_edit))
                }
                IconButton(onClick = { showDeleteConfirm = true }, enabled = !uiState.isDeleting) {
                    if (uiState.isDeleting) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = stringResource(R.string.action_delete))
                    }
                }
            }
        },
        bottomBar = {
            if (service != null && step != BookingStep.DONE) {
                BottomActionBar {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.service_fee),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "R%.0f".format(service.price),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    when {
                        isOwnListing -> Text(
                            text = stringResource(R.string.services_own_listing),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        step == BookingStep.DETAILS -> {
                            FilledTonalIconButton(
                                onClick = { provider?.let { onMessageProvider(it.userId, it.fullName) } },
                                enabled = provider != null,
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(Icons.Outlined.ChatBubbleOutline, contentDescription = stringResource(R.string.action_message))
                            }
                            PrimaryActionButton(
                                text = stringResource(if (slot == null) R.string.service_pick_time else R.string.service_book),
                                loading = false,
                                enabled = slot != null,
                                onClick = { step = BookingStep.REVIEW },
                            )
                        }
                        else -> PrimaryActionButton(
                            text = stringResource(R.string.service_confirm_booking),
                            loading = uiState.isBooking,
                            enabled = slot != null,
                            onClick = {
                                slot?.let {
                                    viewModel.bookService(it.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), note)
                                }
                            },
                        )
                    }
                }
            }
        },
    ) { padding ->
        when {
            uiState.isLoading && service == null -> FullScreenLoading(modifier = Modifier.padding(padding))
            service == null -> ErrorState(
                message = uiState.errorMessage ?: stringResource(R.string.error_generic),
                onRetry = viewModel::load,
                modifier = Modifier.padding(padding),
            )
            else -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                when (step) {
                    BookingStep.DETAILS -> DetailsStep(
                        service = service,
                        provider = provider,
                        isOwnListing = isOwnListing,
                        reviewsShown = uiState.reviews.take(3),
                        hasReviews = uiState.reviews.isNotEmpty(),
                        dayEpoch = dayEpoch,
                        slotHour = slotHour,
                        note = note,
                        onDay = { dayEpoch = it; slotHour = null },
                        onHour = { slotHour = it },
                        onNote = { if (it.length <= 300) note = it },
                        onOpenReviews = onOpenReviews,
                    )
                    BookingStep.REVIEW -> ReviewStep(
                        service = service,
                        provider = provider,
                        slot = slot,
                        note = note,
                        onChange = { step = BookingStep.DETAILS },
                    )
                    BookingStep.DONE -> DoneStep(
                        service = service,
                        provider = provider,
                        bookingId = uiState.bookedId,
                        slot = uiState.bookedSlot?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDateTime() },
                        onViewBookings = onViewBookings,
                        onGoHome = onGoHome,
                    )
                }
                if (uiState.errorMessage != null && step != BookingStep.DONE) {
                    Text(text = localizedError(uiState.errorMessage.orEmpty()), color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

// ---- Step 1: the profile, and picking a time

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailsStep(
    service: Service,
    provider: User?,
    isOwnListing: Boolean,
    reviewsShown: List<com.collective.app.data.model.Review>,
    hasReviews: Boolean,
    dayEpoch: Long?,
    slotHour: Int?,
    note: String,
    onDay: (Long) -> Unit,
    onHour: (Int) -> Unit,
    onNote: (String) -> Unit,
    onOpenReviews: (userId: String, name: String) -> Unit,
) {
    ProviderHeader(service = service, provider = provider)

    // Short numbers go in tiles, like an appointment app's stats. Availability is a
    // phrase ("Weekday evenings"), so it gets its own full line instead of being cut off.
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        StatTile(
            icon = Icons.Filled.Star,
            value = if ((provider?.ratingCount ?: 0) > 0) "%.1f".format(provider?.rating ?: 0.0) else "–",
            label = stringResource(R.string.service_stat_rating),
            modifier = Modifier.weight(1f),
        )
        StatTile(
            icon = Icons.Outlined.RateReview,
            value = (provider?.ratingCount ?: 0).toString(),
            label = stringResource(R.string.service_stat_reviews),
            modifier = Modifier.weight(1f),
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.service_about), style = MaterialTheme.typography.titleMedium)
        Text(service.description, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (service.availability.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Outlined.Schedule,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    stringResource(R.string.service_available_when, service.availability),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }

    if (provider?.skills?.isNotEmpty() == true) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.services_detail_skills), style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                provider.skills.take(8).forEach { skill -> CategoryPill(label = skill) }
            }
        }
    }

    if (!isOwnListing) {
        // Date strip and time slots instead of a dialog - everything visible at once.
        val today = LocalDate.now()
        val shownMonth = LocalDate.ofEpochDay(dayEpoch ?: today.toEpochDay())
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.service_select_date), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text(
                    shownMonth.format(DateTimeFormatter.ofPattern("MMMM yyyy")),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items((0L until BOOKABLE_DAYS).map { today.plusDays(it) }) { day ->
                    DateChip(day = day, selected = day.toEpochDay() == dayEpoch, onClick = { onDay(day.toEpochDay()) })
                }
            }
            if (dayEpoch != null) {
                Text(stringResource(R.string.service_select_time), style = MaterialTheme.typography.titleMedium)
                val now = LocalDateTime.now()
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SLOT_TIMES.forEach { time ->
                        val past = LocalDateTime.of(LocalDate.ofEpochDay(dayEpoch), time).isBefore(now)
                        FilterChip(
                            selected = slotHour == time.hour,
                            onClick = { onHour(time.hour) },
                            enabled = !past,
                            label = { Text(time.format(DateTimeFormatter.ofPattern("HH:mm"))) },
                        )
                    }
                }
            }
            OutlinedTextField(
                value = note,
                onValueChange = onNote,
                label = { Text(stringResource(R.string.booking_slot_note)) },
                minLines = 2,
                maxLines = 4,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                stringResource(R.string.services_rate_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    // Custom feature: written reviews - the latest few, with a link to all of them.
    if (provider != null) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionHeader(
                title = stringResource(R.string.services_detail_reviews) + " (${provider.ratingCount})",
                actionLabel = stringResource(R.string.home_see_all).takeIf { hasReviews },
                onActionClick = { onOpenReviews(provider.userId, provider.fullName) },
            )
            if (reviewsShown.isEmpty()) {
                Text(
                    stringResource(R.string.reviews_none_yet),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                reviewsShown.forEach { ReviewCard(it) }
            }
        }
    }
}

/** Avatar tile, title, who offers it, category and rating - the top of the profile. */
@Composable
private fun ProviderHeader(service: Service, provider: User?) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = cardSurface()),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            InitialsAvatar(initials = provider?.initials ?: "?", size = 64)
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(service.title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    provider?.fullName ?: stringResource(R.string.loading),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                provider?.university?.takeIf { it.isNotBlank() }?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(modifier = Modifier.height(4.dp))
                CategoryLabel(category = service.category, label = stringResource(categoryLabelRes(service.category)))
            }
        }
    }
}

@Composable
private fun StatTile(icon: ImageVector, value: String, label: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(vertical = 12.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(value, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

@Composable
private fun DateChip(day: LocalDate, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else cardSurface(),
        border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.width(56.dp),
    ) {
        Column(modifier = Modifier.padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
            Text(day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()), style = MaterialTheme.typography.labelMedium, color = color)
            Text(day.dayOfMonth.toString(), style = MaterialTheme.typography.titleLarge, color = color)
        }
    }
}

// ---- Step 2: review and confirm

@Composable
private fun ReviewStep(service: Service, provider: User?, slot: LocalDateTime?, note: String, onChange: () -> Unit) {
    Text(
        stringResource(R.string.service_review_subtitle),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    ReviewSection(title = stringResource(R.string.service_review_provider), actionLabel = stringResource(R.string.service_change), onAction = onChange) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            InitialsAvatar(initials = provider?.initials ?: "?", size = 48)
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(provider?.fullName.orEmpty(), style = MaterialTheme.typography.titleMedium)
                Text(service.title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
    ReviewSection(title = stringResource(R.string.service_review_details), actionLabel = stringResource(R.string.action_edit), onAction = onChange) {
        DetailLine(Icons.Outlined.CalendarMonth, stringResource(R.string.transport_field_date), slot?.format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy")).orEmpty())
        DetailLine(Icons.Outlined.Schedule, stringResource(R.string.transport_field_time), slot?.format(DateTimeFormatter.ofPattern("HH:mm")).orEmpty())
        if (note.isNotBlank()) DetailLine(Icons.Outlined.ChatBubbleOutline, stringResource(R.string.booking_slot_note), note.trim())
    }
    ReviewSection(title = stringResource(R.string.service_review_payment)) {
        PaymentLine(stringResource(R.string.service_fee), "R%.0f".format(service.price))
        PaymentLine(stringResource(R.string.service_booking_fee), "R0")
        HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
        PaymentLine(stringResource(R.string.service_total), "R%.0f".format(service.price), bold = true)
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Outlined.VerifiedUser, contentDescription = null, tint = CollectiveMint.asText(), modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            stringResource(R.string.service_pay_in_person),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ReviewSection(
    title: String,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = cardSurface()),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                if (actionLabel != null) {
                    TextButton(onClick = onAction, contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(actionLabel)
                    }
                }
            }
            content()
        }
    }
}

@Composable
private fun DetailLine(icon: ImageVector, label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp)) }
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun PaymentLine(label: String, value: String, bold: Boolean = false) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(value, style = if (bold) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium, fontWeight = if (bold) FontWeight.Bold else null)
    }
}

// ---- Step 3: sent

@Composable
private fun DoneStep(
    service: Service,
    provider: User?,
    bookingId: String?,
    slot: LocalDateTime?,
    onViewBookings: () -> Unit,
    onGoHome: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(modifier = Modifier.height(24.dp))
        Box(
            modifier = Modifier.size(96.dp).clip(CircleShape).background(CollectiveMint),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(52.dp)) }
        Spacer(modifier = Modifier.height(20.dp))
        Text(stringResource(R.string.service_done_title), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            stringResource(R.string.service_done_body, provider?.firstName ?: provider?.fullName.orEmpty()),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 12.dp),
        )
        Spacer(modifier = Modifier.height(20.dp))
        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = cardSurface()),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusPill(status = "Pending", label = stringResource(R.string.booking_status_pending))
                    Spacer(modifier = Modifier.weight(1f))
                    bookingId?.let {
                        Text(
                            stringResource(R.string.service_booking_ref, it.take(6).uppercase()),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    InitialsAvatar(initials = provider?.initials ?: "?", size = 44)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(provider?.fullName.orEmpty(), style = MaterialTheme.typography.titleMedium)
                        Text(service.title, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DoneFact(Icons.Outlined.CalendarMonth, slot?.format(DateTimeFormatter.ofPattern("d MMM yyyy")).orEmpty(), Modifier.weight(1f))
                    DoneFact(Icons.Outlined.Schedule, slot?.format(DateTimeFormatter.ofPattern("HH:mm")).orEmpty(), Modifier.weight(1f))
                    DoneFact(Icons.Outlined.Payments, "R%.0f".format(service.price), Modifier.weight(1f))
                }
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
        Button(
            onClick = onViewBookings,
            shape = RoundedCornerShape(50),
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        ) { Text(stringResource(R.string.service_view_bookings)) }
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(
            onClick = onGoHome,
            shape = RoundedCornerShape(50),
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        ) { Text(stringResource(R.string.service_go_home)) }
    }
}

@Composable
private fun DoneFact(icon: ImageVector, text: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text(text, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
