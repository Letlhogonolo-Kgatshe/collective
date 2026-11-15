package com.collective.app.ui.components

import com.collective.app.ui.theme.cardSurface
import com.collective.app.ui.theme.asText
import com.collective.app.ui.theme.ReadTickOnBrand
import androidx.annotation.StringRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.LocalTaxi
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.collective.app.R
import com.collective.app.data.model.Ride
import com.collective.app.data.model.Service
import com.collective.app.ui.theme.AvatarColors
import com.collective.app.ui.theme.CollectiveMint
import com.collective.app.ui.theme.CollectiveSky
import com.collective.app.util.RideSchedule
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import kotlin.math.abs

/**
 * Circular initials avatar on one of the solid brand colours. The colour is
 * picked from the initials, so each student keeps the same colours on every
 * screen without needing a profile photo.
 */
@Composable
fun InitialsAvatar(initials: String, modifier: Modifier = Modifier, size: Int = 40) {
    val text = initials.ifBlank { "?" }
    Box(
        modifier = modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(AvatarColors[abs(text.hashCode()) % AvatarColors.size]),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = Color.White,
            style = if (size >= 56) MaterialTheme.typography.titleLarge else MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
        )
    }
}

/** Small rounded label, e.g. a skill or badge. Not clickable, unlike a chip. */
@Composable
fun CategoryPill(label: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = modifier,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
        )
    }
}

/**
 * Service card (design doc Screen 2), laid out like an appointment app's
 * listing: a square tile with the provider's initials, what's on offer and
 * who offers it, their rating, when they're available, the price - and a
 * full-width "View service" button. The button is the one way in: a tappable
 * card around a button that does the same thing is two stops for TalkBack and
 * an ambiguous target.
 */
@Composable
fun ServiceCard(service: Service, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = cardSurface()),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                val initials = service.providerName?.let(::initialsFromName).orEmpty()
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(AvatarColors[abs(initials.ifBlank { "?" }.hashCode()) % AvatarColors.size]),
                    contentAlignment = Alignment.Center,
                ) {
                    if (initials.isNotBlank()) {
                        Text(initials, color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    } else {
                        CategoryTile(category = service.category, size = 56.dp)
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = service.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    service.providerName?.let { name ->
                        Text(
                            text = name,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    service.providerRating?.takeIf { it > 0 }?.let {
                        Spacer(modifier = Modifier.height(2.dp))
                        RatingBadge(rating = it)
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                PriceTag(price = service.price)
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CategoryLabel(category = service.category, label = stringResource(categoryLabelRes(service.category)))
                if (service.availability.isNotBlank()) {
                    Surface(shape = RoundedCornerShape(50), color = CollectiveMint.copy(alpha = 0.14f)) {
                        Text(
                            text = service.availability,
                            style = MaterialTheme.typography.labelMedium,
                            color = CollectiveMint.asText(),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            FilledTonalButton(
                onClick = onClick,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.service_view)) }
        }
    }
}

/** "R150" in the brand's heavy weight. */
@Composable
fun PriceTag(price: Double, modifier: Modifier = Modifier) {
    Text(
        text = "R%.0f".format(price),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.ExtraBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier,
    )
}

/**
 * Ride card - shared between the Route and Carpool lists (Screen 3). The
 * action button sits on its own row so a longer translated label never
 * squeezes the route text.
 *
 * [isOwnRide] swaps the Book/Join button for a delete icon - a driver has
 * nothing to book on their own offer, but does need a way to take it down.
 * A ride with no seats left shows "Full" and can't be booked.
 */
@Composable
fun RideCard(
    ride: Ride,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    isBusy: Boolean = false,
    enabled: Boolean = true,
    isOwnRide: Boolean = false,
    onDelete: () -> Unit = {},
) {
    val isFull = ride.availableSeats <= 0
    val isDeparted = RideSchedule.isDeparted(ride)
    val blockedLabel = when {
        isDeparted -> stringResource(R.string.transport_departed)
        isFull -> stringResource(R.string.transport_full)
        else -> null
    }
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (ride.isCarpool) Icons.Filled.DirectionsCar else Icons.Filled.LocalTaxi,
                        contentDescription = null,
                        tint = Color.White,
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = ride.driverName ?: stringResource(R.string.profile_role_driver),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (ride.driverVerified) VerifiedDriverBadge()
                    ride.vehicleDescription?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = "${ride.pickupLocation} → ${ride.destination}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                PriceTag(price = ride.price)
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = rideScheduleText(ride) + " · " +
                            (blockedLabel ?: stringResource(R.string.transport_seats_left, ride.availableSeats)),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (blockedLabel != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    ride.driverRating?.takeIf { it > 0 }?.let {
                        Spacer(modifier = Modifier.height(2.dp))
                        RatingBadge(rating = it)
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                if (isOwnRide) {
                    IconButton(onClick = onDelete, enabled = !isBusy) {
                        if (isBusy) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = stringResource(R.string.action_delete),
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                } else {
                    Button(
                        onClick = onAction,
                        enabled = enabled && !isBusy && blockedLabel == null,
                        modifier = Modifier.heightIn(min = 40.dp),
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Text(
                                text = blockedLabel ?: actionLabel,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Chat bubble for the Chat screen (Screen 4), laid out like WhatsApp's: the
 * first message in a run from one person gets a tail on its top corner, the
 * rest of the run sit close under it without one. The time - with "Edited"
 * and, on your own messages, the ticks - sits inside the bubble at the
 * bottom right. A light shadow lifts each bubble off the screen's own
 * background. Your messages are on solid brand violet; a message that
 * hasn't reached Firestore yet is faded with a clock instead of ticks.
 * Long-press opens the message's actions.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MessageBubble(
    text: String,
    isMine: Boolean,
    time: String,
    modifier: Modifier = Modifier,
    isPending: Boolean = false,
    isEdited: Boolean = false,
    /** The other person has seen it (only meaningful for your own messages). */
    isRead: Boolean = false,
    /** First of a run of messages from the same person: it gets the tail. */
    isFirstInGroup: Boolean = true,
    onLongClick: (() -> Unit)? = null,
) {
    val tail = if (isFirstInGroup) 4.dp else 18.dp
    val shape = RoundedCornerShape(
        topStart = if (isMine) 18.dp else tail,
        topEnd = if (isMine) tail else 18.dp,
        bottomStart = 18.dp,
        bottomEnd = 18.dp,
    )
    // Their bubbles: white on the light theme, a lighter shade than the background on the dark one.
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val container = when {
        isMine -> MaterialTheme.colorScheme.primary
        isDark -> MaterialTheme.colorScheme.surfaceContainerHigh
        else -> MaterialTheme.colorScheme.surfaceContainerLowest
    }
    val content = if (isMine) Color.White else MaterialTheme.colorScheme.onSurface
    // Full white: on the dark theme's violet even 90% white drops to about 4.2:1. The
    // smaller size is what sets the time apart from the message text.
    val meta = if (isMine) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start,
    ) {
        Surface(
            shape = shape,
            color = container,
            shadowElevation = 1.dp,
            // No clip here - it would cut the shadow off. The Surface clips its own content.
            modifier = Modifier
                .widthIn(max = 300.dp)
                .alpha(if (isPending) 0.75f else 1f),
        ) {
            Column(
                modifier = Modifier
                    .then(
                        if (onLongClick != null) Modifier.combinedClickable(onClick = {}, onLongClick = onLongClick)
                        else Modifier
                    )
                    .padding(start = 12.dp, end = 10.dp, top = 7.dp, bottom = 5.dp),
            ) {
                Text(text = text, color = content, style = MaterialTheme.typography.bodyMedium)
                Row(
                    modifier = Modifier.align(Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (isEdited) {
                        Text(
                            text = stringResource(R.string.messages_edited),
                            style = MaterialTheme.typography.labelSmall,
                            color = meta,
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                    Text(text = time, style = MaterialTheme.typography.labelSmall, color = meta)
                    if (isMine) {
                        Spacer(modifier = Modifier.width(3.dp))
                        // WhatsApp-style receipt: a clock while sending, one tick once
                        // Firestore has it, two bright ticks once it's been read.
                        Icon(
                            imageVector = when {
                                isPending -> Icons.Outlined.Schedule
                                isRead -> Icons.Filled.DoneAll
                                else -> Icons.Filled.Done
                            },
                            contentDescription = stringResource(
                                when {
                                    isPending -> R.string.messages_sending
                                    isRead -> R.string.messages_read
                                    else -> R.string.messages_sent
                                }
                            ),
                            // On the violet bubble a pale cyan keeps the read ticks visible (3:1+) in both themes.
                            tint = if (isRead && !isPending) ReadTickOnBrand else meta,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * When a ride runs: "Every weekday · 07:30" for a carpool, "Fri 10 Oct · 17:00"
 * for a one-off trip.
 */
@Composable
fun rideScheduleText(ride: Ride): String {
    if (ride.isCarpool) {
        val days = RideSchedule.normalizeDays(ride.recurringDays)
        val dayText = when {
            days.isEmpty() || days == RideSchedule.WEEKDAYS -> stringResource(R.string.transport_every_weekday)
            days == RideSchedule.WEEK -> stringResource(R.string.transport_every_day)
            // map (inline) rather than joinToString's lambda, which can't call stringResource.
            else -> stringResource(R.string.transport_every, days.map { stringResource(dayLabelRes(it)) }.joinToString(", "))
        }
        return "$dayText · ${ride.time}"
    }
    val date = try {
        LocalDate.parse(ride.date).format(DateTimeFormatter.ofPattern("EEE d MMM"))
    } catch (e: DateTimeParseException) {
        ride.date
    }
    return "$date · ${ride.time}"
}

/** Short translated weekday name for a stored day code ("MON"). */
@StringRes
fun dayLabelRes(day: String): Int = when (day) {
    "MON" -> R.string.day_mon
    "TUE" -> R.string.day_tue
    "WED" -> R.string.day_wed
    "THU" -> R.string.day_thu
    "FRI" -> R.string.day_fri
    "SAT" -> R.string.day_sat
    else -> R.string.day_sun
}

fun initialsFromName(name: String): String =
    name.trim().split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }
