package com.collective.app.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.collective.app.R
import com.collective.app.ui.components.CategoryPill
import com.collective.app.ui.components.ErrorState
import com.collective.app.ui.components.FullScreenLoading
import com.collective.app.ui.components.InitialsAvatar
import com.collective.app.ui.components.RatingBadge
import com.collective.app.ui.components.SectionHeader
import com.collective.app.ui.theme.CollectiveEmber
import com.collective.app.util.AdminAccess
import com.collective.app.util.DriverVerification
import com.collective.app.ui.components.VerifiedDriverBadge
import androidx.compose.material.icons.outlined.RateReview

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(
    onOpenSettings: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenAdmin: () -> Unit,
    onOpenReviews: (userId: String, name: String) -> Unit,
    viewModel: ProfileViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()

    // Profile changes made in Settings -> Edit profile show up on return.
    LaunchedEffect(Unit) { viewModel.load() }

    if (uiState.isLoading && uiState.user == null) {
        FullScreenLoading()
        return
    }

    val user = uiState.user
    if (user == null) {
        ErrorState(
            message = uiState.errorMessage ?: stringResource(R.string.error_generic),
            onRetry = viewModel::load,
        )
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            InitialsAvatar(initials = user.initials, size = 64)
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = user.fullName,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (user.university.isNotBlank()) {
                    Text(
                        text = user.university,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                RatingBadge(rating = user.rating, reviewCount = user.ratingCount)
                if (DriverVerification.isVerified(user)) VerifiedDriverBadge()
            }
        }

        // Real counts: this row used to show the badge count as "Services"
        // and the points total as "Rides".
        Spacer(modifier = Modifier.height(20.dp))
        Card(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp),
            ) {
                ProfileStat(
                    label = stringResource(R.string.profile_stat_services),
                    value = uiState.servicesCount.toString(),
                    modifier = Modifier.weight(1f),
                )
                ProfileStat(
                    label = stringResource(R.string.profile_stat_rides),
                    value = uiState.ridesCount.toString(),
                    modifier = Modifier.weight(1f),
                )
                ProfileStat(
                    label = stringResource(R.string.profile_stat_reviews),
                    value = user.ratingCount.toString(),
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Custom feature: Gamification (points + badges)
        Spacer(modifier = Modifier.height(16.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.large)
                .background(MaterialTheme.colorScheme.primary)
                .padding(18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Bolt, contentDescription = null, tint = CollectiveEmber)
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.profile_points, user.points),
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = stringResource(R.string.profile_level, user.points / 100 + 1),
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White.copy(alpha = 0.85f),
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { (user.points % 100) / 100f },
                color = CollectiveEmber,
                trackColor = Color.White.copy(alpha = 0.25f),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(50)),
            )
            if (user.badges.isNotEmpty()) {
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = stringResource(R.string.profile_badges).uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.85f),
                )
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    user.badges.forEach { badge ->
                        Surface(shape = RoundedCornerShape(50), color = Color.White.copy(alpha = 0.18f)) {
                            Text(
                                text = badgeLabel(badge),
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }
        }

        if (user.skills.isNotEmpty()) {
            Spacer(modifier = Modifier.height(16.dp))
            SectionHeader(title = stringResource(R.string.profile_skills))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                user.skills.take(12).forEach { skill -> CategoryPill(label = skill) }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        SectionHeader(title = stringResource(R.string.profile_transport_role))
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            listOf("passenger" to R.string.profile_role_passenger, "driver" to R.string.profile_role_driver, "both" to R.string.profile_role_both)
                .forEachIndexed { index, (role, labelRes) ->
                    SegmentedButton(
                        selected = user.transportRole == role,
                        onClick = { viewModel.updateTransportRole(role) },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = 3),
                        // No selection checkmark: it eats horizontal space and
                        // clips the longer Afrikaans/Setswana role labels.
                        icon = {},
                    ) {
                        Text(
                            text = stringResource(labelRes),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
        }

        Spacer(modifier = Modifier.height(16.dp))
        Card(modifier = Modifier.fillMaxWidth()) {
            MenuRow(icon = Icons.Outlined.History, label = stringResource(R.string.history_title), onClick = onOpenHistory)
            HorizontalDivider()
            MenuRow(
                icon = Icons.Outlined.RateReview,
                label = stringResource(R.string.profile_my_reviews),
                onClick = { onOpenReviews(user.userId, user.fullName) },
            )
            HorizontalDivider()
            MenuRow(icon = Icons.Outlined.Settings, label = stringResource(R.string.settings_title), onClick = onOpenSettings)
            if (AdminAccess.isAdmin(user.email)) {
                HorizontalDivider()
                MenuRow(icon = Icons.Outlined.Group, label = stringResource(R.string.admin_title), onClick = onOpenAdmin)
            }
        }

        // Edit profile lives in Settings -> Account; Sign out and Delete account are the red buttons at the bottom of Settings.
        Spacer(modifier = Modifier.height(80.dp))
    }
}

@Composable
private fun ProfileStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = value, style = MaterialTheme.typography.titleLarge)
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Settings-style row: icon, label, chevron - a full-width 56dp touch target. */
@Composable
private fun MenuRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(label) },
        leadingContent = { Icon(icon, contentDescription = null) },
        trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@Composable
private fun badgeLabel(badgeId: String): String = when (badgeId) {
    "first_trade" -> stringResource(R.string.badge_first_trade)
    "community_builder" -> stringResource(R.string.badge_community_builder)
    "road_warrior" -> stringResource(R.string.badge_road_warrior)
    "five_star" -> stringResource(R.string.badge_five_star)
    else -> badgeId
}
