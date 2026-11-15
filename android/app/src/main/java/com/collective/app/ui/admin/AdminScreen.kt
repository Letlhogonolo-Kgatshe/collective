package com.collective.app.ui.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.collective.app.R
import com.collective.app.data.model.User
import com.collective.app.data.repository.UserReport
import com.collective.app.ui.components.DetailScaffold
import com.collective.app.ui.messages.reportReasonLabel
import java.text.DateFormat
import java.util.Date
import com.collective.app.ui.components.ErrorState
import com.collective.app.ui.components.FullScreenLoading
import com.collective.app.ui.components.InitialsAvatar

@Composable
fun AdminScreen(
    onBack: () -> Unit,
    viewModel: AdminViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    // 0 = users, 1 = reports, 2 = drivers waiting for their in-person check.
    var tab by rememberSaveable { mutableStateOf(0) }
    var rejecting by remember { mutableStateOf<User?>(null) }
    var revoking by remember { mutableStateOf<User?>(null) }

    revoking?.let { driver ->
        ReasonDialog(
            title = stringResource(R.string.admin_driver_revoke_title, driver.fullName),
            confirmLabel = stringResource(R.string.admin_driver_revoke),
            onConfirm = { reason -> revoking = null; viewModel.revokeDriver(driver.userId, reason) },
            onDismiss = { revoking = null },
        )
    }

    rejecting?.let { driver ->
        RejectDriverDialog(
            name = driver.fullName,
            onReject = { reason -> rejecting = null; viewModel.reviewDriver(driver.userId, approve = false, reason = reason) },
            onDismiss = { rejecting = null },
        )
    }

    DetailScaffold(
        title = stringResource(R.string.admin_title),
        onBack = onBack,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
        ) {
            Text(
                text = stringResource(
                    R.string.admin_summary,
                    uiState.users.size,
                    uiState.services.size,
                    uiState.rides.size,
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            TabRow(
                selectedTabIndex = tab,
                containerColor = MaterialTheme.colorScheme.background,
                modifier = Modifier.padding(top = 8.dp),
            ) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text(stringResource(R.string.admin_tab_users)) })
                Tab(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    text = { Text(stringResource(R.string.admin_tab_reports, uiState.reports.size)) },
                )
                Tab(
                    selected = tab == 2,
                    onClick = { tab = 2 },
                    text = { Text(stringResource(R.string.admin_tab_drivers, viewModel.pendingDrivers.size)) },
                )
            }

            if (tab == 2) {
                val pending = viewModel.pendingDrivers
                val verified = viewModel.verifiedDrivers
                LazyColumn(
                    contentPadding = PaddingValues(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item { Text(stringResource(R.string.admin_drivers_waiting), style = MaterialTheme.typography.titleMedium) }
                    if (pending.isEmpty()) {
                        item { AdminEmptyLine(stringResource(R.string.admin_drivers_empty)) }
                    }
                    items(pending, key = { "pending-${it.userId}" }) { driver ->
                        DriverApplicationCard(
                            driver = driver,
                            isBusy = uiState.reviewingDriverId == driver.userId,
                            onApprove = { viewModel.reviewDriver(driver.userId, approve = true) },
                            onReject = { rejecting = driver },
                        )
                    }
                    // Verified drivers can lose the badge again - and with it, offering rides.
                    item {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(stringResource(R.string.admin_drivers_verified, verified.size), style = MaterialTheme.typography.titleMedium)
                    }
                    if (verified.isEmpty()) {
                        item { AdminEmptyLine(stringResource(R.string.admin_drivers_verified_empty)) }
                    }
                    items(verified, key = { "verified-${it.userId}" }) { driver ->
                        VerifiedDriverCard(
                            driver = driver,
                            isBusy = uiState.reviewingDriverId == driver.userId,
                            onRevoke = { revoking = driver },
                        )
                    }
                }
                return@Column
            }

            if (tab == 1) {
                if (uiState.reports.isEmpty()) {
                    ErrorState(message = stringResource(R.string.admin_reports_empty))
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(uiState.reports, key = { it.reportId }) { report ->
                            ReportCard(
                                report = report,
                                reportedName = viewModel.nameOf(report.reportedUserId),
                                reporterName = viewModel.nameOf(report.reporterId),
                                isDismissing = uiState.dismissingReportId == report.reportId,
                                onDismiss = { viewModel.dismissReport(report.reportId) },
                            )
                        }
                    }
                }
                return@Column
            }

            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = viewModel::onSearchQueryChange,
                placeholder = { Text(stringResource(R.string.admin_search_placeholder), maxLines = 1) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
            )

            when {
                uiState.isLoading && uiState.users.isEmpty() -> FullScreenLoading()
                uiState.errorMessage != null && uiState.users.isEmpty() ->
                    ErrorState(message = uiState.errorMessage.orEmpty(), onRetry = viewModel::load)
                else -> LazyColumn(
                    contentPadding = PaddingValues(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(viewModel.filteredUsers, key = { it.userId }) { user ->
                        AdminUserCard(
                            user = user,
                            serviceCount = viewModel.servicesFor(user.userId),
                            rideCount = viewModel.ridesFor(user.userId),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminUserCard(user: User, serviceCount: Int, rideCount: Int) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                InitialsAvatar(initials = user.initials)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = user.fullName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = user.email,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = "%.1f★".format(user.rating),
                    style = MaterialTheme.typography.titleMedium,
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            AdminField(label = stringResource(R.string.admin_field_user_id), value = user.userId)
            AdminField(label = stringResource(R.string.register_university), value = user.university.ifBlank { "-" })
            AdminField(
                label = stringResource(R.string.register_phone),
                value = user.phoneNumber.ifBlank { "-" },
            )
            AdminField(
                label = stringResource(R.string.profile_transport_role),
                value = user.transportRole,
            )
            AdminField(
                label = stringResource(R.string.admin_field_points),
                value = "${user.points} · ${user.ratingCount} rating(s)",
            )
            AdminField(
                label = stringResource(R.string.admin_field_listings),
                value = "$serviceCount service(s) · $rideCount ride(s)",
            )
            AdminField(
                label = stringResource(R.string.profile_skills),
                value = user.skills.joinToString(", ").ifBlank { "-" },
            )
            AdminField(
                label = stringResource(R.string.profile_badges),
                value = user.badges.joinToString(", ").ifBlank { "-" },
            )
            AdminField(
                label = stringResource(R.string.admin_field_devices),
                value = user.fcmTokens.size.toString(),
            )
        }
    }
}

@Composable
private fun ReportCard(
    report: UserReport,
    reportedName: String,
    reporterName: String,
    isDismissing: Boolean,
    onDismiss: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = reportedName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.errorContainer) {
                    Text(
                        text = stringResource(reportReasonLabel(report.reason)),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            AdminField(label = stringResource(R.string.admin_report_by), value = reporterName)
            report.createdAt?.let {
                AdminField(
                    label = stringResource(R.string.admin_report_when),
                    value = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(it)),
                )
            }
            if (report.details.isNotBlank()) {
                AdminField(label = stringResource(R.string.admin_report_details), value = report.details)
            }
            report.messageText?.let {
                AdminField(label = stringResource(R.string.admin_report_message), value = "“$it”")
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                if (isDismissing) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.admin_report_dismiss)) }
                }
            }
        }
    }
}

@Composable
private fun AdminField(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.4f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(0.6f),
        )
    }
}

/** A driver waiting for the in-person check: what to compare against their documents. */
@Composable
private fun DriverApplicationCard(driver: User, isBusy: Boolean, onApprove: () -> Unit, onReject: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Text(driver.fullName.ifBlank { driver.email }, style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(6.dp))
            AdminField(label = stringResource(R.string.admin_driver_car), value = driver.vehicle?.description.orEmpty().ifBlank { "-" })
            AdminField(label = stringResource(R.string.driver_licence_expiry), value = driver.licenceExpiry.ifBlank { "-" })
            AdminField(label = stringResource(R.string.register_phone), value = driver.phoneNumber.ifBlank { "-" })
            Text(
                stringResource(R.string.admin_driver_check),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 6.dp),
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                if (isBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    OutlinedButton(onClick = onReject) { Text(stringResource(R.string.booking_decline)) }
                    Button(onClick = onApprove) { Text(stringResource(R.string.admin_driver_approve)) }
                }
            }
        }
    }
}

@Composable
private fun RejectDriverDialog(name: String, onReject: (String) -> Unit, onDismiss: () -> Unit) {
    ReasonDialog(
        title = stringResource(R.string.admin_driver_reject_title, name),
        confirmLabel = stringResource(R.string.booking_decline),
        onConfirm = onReject,
        onDismiss = onDismiss,
    )
}

/** Asks why - shown to the driver on their verification screen. */
@Composable
private fun ReasonDialog(title: String, confirmLabel: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var reason by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = reason,
                onValueChange = { if (it.length <= 200) reason = it },
                label = { Text(stringResource(R.string.admin_driver_reject_reason)) },
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(reason) }, enabled = reason.isNotBlank()) {
                Text(confirmLabel, color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** A verified driver: their car and licence date, and a way to take the badge away. */
@Composable
private fun VerifiedDriverCard(driver: User, isBusy: Boolean, onRevoke: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Text(driver.fullName.ifBlank { driver.email }, style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(6.dp))
            AdminField(label = stringResource(R.string.admin_driver_car), value = driver.vehicle?.description.orEmpty().ifBlank { "-" })
            AdminField(label = stringResource(R.string.driver_licence_expiry), value = driver.licenceExpiry.ifBlank { "-" })
            Row(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
                if (isBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    OutlinedButton(
                        onClick = onRevoke,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                    ) { Text(stringResource(R.string.admin_driver_revoke)) }
                }
            }
        }
    }
}

@Composable
private fun AdminEmptyLine(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
