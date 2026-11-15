package com.collective.app.ui.home

import com.collective.app.ui.components.SkeletonList
import com.collective.app.ui.theme.homeBlockColors
import com.collective.app.ui.theme.asText
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.collective.app.R
import com.collective.app.ui.components.FullScreenLoading
import com.collective.app.ui.components.InitialsAvatar
import com.collective.app.ui.components.SectionHeader
import com.collective.app.ui.components.ServiceCard
import com.collective.app.ui.theme.CollectiveEmber
import com.collective.app.ui.theme.CollectiveMint
import com.collective.app.ui.theme.CollectiveSky
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

// The "Your plan" block colours come from the theme (homeBlockColors): pastel on light,
// deep tones of the same hues on dark, so they don't glare against the night background.

/**
 * Home, built from differently shaped blocks (like a planner app): a big
 * "Signed up" card with the next thing this user is going to, a week strip
 * to look at any day of the coming week, then a tall Bookings block, a
 * Transport block and a pill of quick actions - and nearby services below.
 */
@Composable
fun HomeScreen(
    onOpenServices: () -> Unit,
    onOpenTransport: () -> Unit,
    onOpenServiceDetail: (String) -> Unit,
    onOfferService: () -> Unit,
    onOfferRide: () -> Unit,
    onOpenHistory: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val today = LocalDate.now()
    var selectedDay by rememberSaveable { mutableStateOf(today.toEpochDay()) }

    if (uiState.isLoading && uiState.currentUser == null) {
        SkeletonList(rows = 4, rowHeight = 120.dp)
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(modifier = Modifier.height(16.dp))
        // Greeting: who, what day, points, and search.
        Row(verticalAlignment = Alignment.CenterVertically) {
            InitialsAvatar(initials = uiState.currentUser?.initials.orEmpty(), size = 48)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.home_greeting, uiState.currentUser?.firstName.orEmpty()),
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.home_today, today.format(DateTimeFormatter.ofPattern("d MMMM"))),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            // Custom feature: Gamification - points always in view.
            uiState.currentUser?.let { user ->
                Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.secondaryContainer) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.Bolt, contentDescription = null, tint = CollectiveEmber.asText(), modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(2.dp))
                        Text(
                            text = user.points.toString(),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            OutlinedIconButton(
                onClick = onOpenServices,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Icon(Icons.Filled.Search, contentDescription = stringResource(R.string.home_search_placeholder))
            }
        }

        Spacer(modifier = Modifier.height(20.dp))
        SignedUpCard(
            next = uiState.plan.firstOrNull(),
            onFindSomething = onOpenServices,
            onOpen = onOpenHistory,
        )

        // The coming week; a dot marks days with something booked.
        Spacer(modifier = Modifier.height(20.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items((0L until 7L).map { today.plusDays(it) }) { day ->
                DayPill(
                    day = day,
                    selected = day.toEpochDay() == selectedDay,
                    planCount = uiState.planOn(day).size,
                    onClick = { selectedDay = day.toEpochDay() },
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))
        SectionHeader(
            title = stringResource(R.string.home_your_plan),
            actionLabel = stringResource(R.string.home_see_all),
            onActionClick = onOpenHistory,
        )
        val dayPlan = uiState.planOn(LocalDate.ofEpochDay(selectedDay))
        if (dayPlan.isEmpty()) {
            Text(
                text = stringResource(
                    R.string.home_nothing_on,
                    LocalDate.ofEpochDay(selectedDay).dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault()),
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 4.dp),
            )
        } else {
            dayPlan.forEach { item -> PlanRow(item) }
        }

        // Bento: a tall Bookings block beside a Transport block and a pill of quick actions.
        Spacer(modifier = Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.height(IntrinsicSize.Min)) {
            BookingsBlock(
                requestsWaiting = uiState.requestsWaiting,
                myPending = uiState.myPending,
                onClick = onOpenHistory,
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TransportBlock(
                    ridesAvailable = uiState.availableRides.size,
                    nextRide = uiState.availableRides.firstOrNull()?.let { "${it.pickupLocation} → ${it.destination}" },
                    onClick = onOpenTransport,
                )
                QuickActionsPill(
                    actions = listOf(
                        Triple(Icons.Filled.Storefront, stringResource(R.string.home_action_offer_service), onOfferService),
                        Triple(Icons.Filled.DirectionsCar, stringResource(R.string.action_offer_ride), onOfferRide),
                        Triple(Icons.Outlined.ReceiptLong, stringResource(R.string.history_title), onOpenHistory),
                    ),
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
        SectionHeader(
            title = stringResource(R.string.home_nearby_services),
            actionLabel = stringResource(R.string.home_see_all),
            onActionClick = onOpenServices,
        )
        uiState.nearbyServices.forEach { service ->
            ServiceCard(
                service = service,
                onClick = { onOpenServiceDetail(service.serviceId) },
                modifier = Modifier.padding(vertical = 4.dp),
            )
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}

/** The big brand-violet card: the next thing this user signed up for, or a nudge to find one. */
@Composable
private fun SignedUpCard(next: PlanItem?, onFindSomething: () -> Unit, onOpen: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(MaterialTheme.colorScheme.primary)
            .clickable(onClick = if (next != null) onOpen else onFindSomething),
    ) {
        // Playful solid circles in the corner, in the brand's three accent colours.
        Canvas(modifier = Modifier.matchParentSize()) {
            drawCircle(CollectiveEmber, radius = size.height * 0.34f, center = Offset(size.width * 0.92f, size.height * 0.18f))
            drawCircle(CollectiveMint, radius = size.height * 0.24f, center = Offset(size.width * 0.78f, size.height * 0.05f))
            drawCircle(CollectiveSky, radius = size.height * 0.18f, center = Offset(size.width * 0.98f, size.height * 0.55f))
        }
        Column(modifier = Modifier.padding(20.dp).fillMaxWidth(0.78f)) {
            Surface(shape = RoundedCornerShape(50), color = Color.White.copy(alpha = 0.2f)) {
                Text(
                    stringResource(R.string.home_signed_up),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = next?.title ?: stringResource(R.string.home_nothing_booked),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = next?.let { item ->
                    listOfNotNull(
                        item.at.format(DateTimeFormatter.ofPattern("EEE d MMM · HH:mm")),
                        item.withName?.let { stringResource(R.string.history_with, it) },
                    ).joinToString(" · ")
                } ?: stringResource(R.string.home_find_something),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.85f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * One day in the week strip: a tall pill, filled when selected, with a dot if
 * anything is booked. TalkBack hears the whole thing as one sentence -
 * "Wednesday 7, 2 bookings" - since the dot alone is only colour.
 */
@Composable
private fun DayPill(day: LocalDate, selected: Boolean, planCount: Int, onClick: () -> Unit) {
    val hasPlans = planCount > 0
    val dayName = day.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
    val description = if (hasPlans) {
        pluralStringResource(R.plurals.home_day_bookings, planCount, dayName, day.dayOfMonth, planCount)
    } else {
        stringResource(R.string.home_day_nothing, dayName, day.dayOfMonth)
    }
    val container = if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent
    val content = if (selected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurface
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = container,
        border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.width(48.dp).semantics {
            contentDescription = description
            this.selected = selected
        },
    ) {
        Column(
            modifier = Modifier
                .clearAndSetSemantics {}
                .padding(vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(if (hasPlans) (if (selected) content else MaterialTheme.colorScheme.primary) else Color.Transparent),
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                style = MaterialTheme.typography.labelMedium,
                color = content,
                maxLines = 1,
            )
            Text(day.dayOfMonth.toString(), style = MaterialTheme.typography.titleMedium, color = content)
        }
    }
}

@Composable
private fun PlanRow(item: PlanItem) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (item.isRide) Icons.Filled.DirectionsCar else Icons.Outlined.EventAvailable,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            item.withName?.let {
                Text(
                    stringResource(R.string.history_with, it),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
        Text(
            item.at.format(DateTimeFormatter.ofPattern("HH:mm")),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

/** Tall block: requests waiting on this user, and their own bookings waiting on someone else. */
@Composable
private fun BookingsBlock(requestsWaiting: Int, myPending: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .heightIn(min = 196.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(homeBlockColors().bookings)
            .clickable(onClick = onClick)
            .padding(16.dp),
    ) {
        BlockLabel(stringResource(R.string.home_block_bookings))
        Spacer(modifier = Modifier.height(10.dp))
        Text(requestsWaiting.toString(), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.ExtraBold, color = homeBlockColors().content)
        Text(stringResource(R.string.home_requests_waiting), style = MaterialTheme.typography.bodyMedium, color = homeBlockColors().content)
        Spacer(modifier = Modifier.weight(1f))
        Text(
            stringResource(R.string.home_my_pending, myPending),
            style = MaterialTheme.typography.labelMedium,
            color = homeBlockColors().content.copy(alpha = 0.75f),
        )
        Spacer(modifier = Modifier.height(6.dp))
        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = homeBlockColors().content)
    }
}

/** Square-ish block: rides on offer now. */
@Composable
private fun TransportBlock(ridesAvailable: Int, nextRide: String?, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(homeBlockColors().transport)
            .clickable(onClick = onClick)
            .padding(16.dp),
    ) {
        BlockLabel(stringResource(R.string.home_block_transport))
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            stringResource(R.string.home_rides_available, ridesAvailable),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = homeBlockColors().content,
        )
        nextRide?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = homeBlockColors().content.copy(alpha = 0.8f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** The pill of round quick-action buttons. */
@Composable
private fun QuickActionsPill(actions: List<Triple<ImageVector, String, () -> Unit>>) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(50))
            .background(homeBlockColors().actions)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        actions.forEach { (icon, label, onClick) ->
            FilledIconButton(
                onClick = onClick,
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = homeBlockColors().chip, contentColor = homeBlockColors().content),
            ) { Icon(icon, contentDescription = label) }
        }
    }
}

@Composable
private fun BlockLabel(text: String) {
    Surface(shape = RoundedCornerShape(50), color = homeBlockColors().chip) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = homeBlockColors().content,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
        )
    }
}
