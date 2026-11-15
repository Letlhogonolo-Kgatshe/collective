package com.collective.app.ui.messages

import com.collective.app.ui.components.localizedError
import androidx.compose.ui.graphics.luminance
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Flag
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
import androidx.hilt.navigation.compose.hiltViewModel
import com.collective.app.R
import com.collective.app.data.model.Message
import com.collective.app.data.repository.SafetyRepository
import com.collective.app.ui.components.BottomActionBar
import com.collective.app.ui.components.DetailScaffold
import com.collective.app.ui.components.ErrorState
import com.collective.app.ui.components.FullScreenLoading
import com.collective.app.ui.components.MessageBubble

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    userName: String,
    onBack: () -> Unit,
    viewModel: ChatViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val listState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }
    var menuOpen by remember { mutableStateOf(false) }
    var actionsFor by remember { mutableStateOf<Message?>(null) }
    var pendingDelete by remember { mutableStateOf<Message?>(null) }
    var confirmBlock by remember { mutableStateOf(false) }
    val title = uiState.otherUserName ?: userName.ifBlank { stringResource(R.string.messages_title) }

    // Keep the newest message in view, like every messaging app.
    LaunchedEffect(uiState.messages.size) {
        // The last row, not the last message index - day chips sit in the list too.
        if (uiState.messages.isNotEmpty()) {
            val lastRow = uiState.messages.size + uiState.messages.map { dayOf(it.timestamp) }.distinct().size - 1
            if (lastRow >= 0) listState.animateScrollToItem(lastRow)
        }
    }

    // Translated here - the effect below can't look strings up itself.
    val sendError = uiState.sendError?.let { localizedError(it) }
    LaunchedEffect(sendError) {
        if (sendError != null) {
            snackbarHostState.showSnackbar(sendError)
            viewModel.consumeSendError()
        }
    }
    val noticeText = uiState.notice?.let { notice ->
        stringResource(
            when (notice) {
                ChatNotice.BLOCKED -> R.string.chat_blocked_notice
                ChatNotice.UNBLOCKED -> R.string.chat_unblocked_notice
                ChatNotice.REPORT_SENT -> R.string.report_sent
                ChatNotice.MESSAGE_DELETED -> R.string.chat_deleted_notice
            }
        )
    }
    LaunchedEffect(noticeText) {
        if (noticeText != null) {
            snackbarHostState.showSnackbar(noticeText)
            viewModel.consumeNotice()
        }
    }

    // Long-press actions: your own message can be edited or deleted; someone else's reported.
    actionsFor?.let { message ->
        val isMine = message.senderId == viewModel.myUserId
        ModalBottomSheet(onDismissRequest = { actionsFor = null }) {
            Text(
                text = message.message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            // Edit only on your latest message, while nobody has replied to it.
            if (viewModel.canEdit(message)) {
                SheetAction(Icons.Outlined.Edit, stringResource(R.string.chat_edit)) {
                    actionsFor = null
                    viewModel.startEditing(message)
                }
            }
            SheetAction(Icons.Outlined.DeleteOutline, stringResource(R.string.action_delete), MaterialTheme.colorScheme.error) {
                actionsFor = null
                pendingDelete = message
            }
            if (!isMine) {
                SheetAction(Icons.Outlined.Flag, stringResource(R.string.chat_report_message), MaterialTheme.colorScheme.error) {
                    actionsFor = null
                    viewModel.openReport(message)
                }
            }
            Spacer(modifier = Modifier.navigationBarsPadding().height(16.dp))
        }
    }

    // Like WhatsApp: your own message can go for everyone or just for you;
    // someone else's can only be removed from your own view.
    pendingDelete?.let { message ->
        val isMine = message.senderId == viewModel.myUserId
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.chat_delete_confirm_title)) },
            text = {
                Text(
                    stringResource(
                        if (isMine) R.string.chat_delete_choice_message else R.string.chat_delete_for_me_message
                    )
                )
            },
            confirmButton = {
                Column(horizontalAlignment = Alignment.End) {
                    if (isMine) {
                        TextButton(onClick = { pendingDelete = null; viewModel.deleteMessage(message, forEveryone = true) }) {
                            Text(stringResource(R.string.chat_delete_for_everyone), color = MaterialTheme.colorScheme.error)
                        }
                    }
                    TextButton(onClick = { pendingDelete = null; viewModel.deleteMessage(message, forEveryone = false) }) {
                        Text(stringResource(R.string.chat_delete_for_me), color = MaterialTheme.colorScheme.error)
                    }
                    TextButton(onClick = { pendingDelete = null }) { Text(stringResource(R.string.action_cancel)) }
                }
            },
        )
    }

    if (confirmBlock) {
        AlertDialog(
            onDismissRequest = { confirmBlock = false },
            title = { Text(stringResource(R.string.chat_block_confirm_title, title)) },
            text = { Text(stringResource(R.string.chat_block_confirm_message)) },
            confirmButton = {
                TextButton(onClick = { confirmBlock = false; viewModel.block() }) {
                    Text(stringResource(R.string.chat_block), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmBlock = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }

    uiState.reportTarget?.let { target ->
        ReportDialog(
            aboutMessage = target.messageText,
            isSubmitting = uiState.isSubmittingReport,
            onSubmit = viewModel::submitReport,
            onDismiss = viewModel::dismissReport,
        )
    }

    DetailScaffold(
        title = title,
        onBack = onBack,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        actions = {
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.chat_more))
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(if (uiState.isBlocked) R.string.chat_unblock else R.string.chat_block)) },
                        leadingIcon = { Icon(Icons.Outlined.Block, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            if (uiState.isBlocked) viewModel.unblock() else confirmBlock = true
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.chat_report_user)) },
                        leadingIcon = { Icon(Icons.Outlined.Flag, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            viewModel.openReport()
                        },
                    )
                }
            }
        },
        bottomBar = {
            if (uiState.isBlocked) {
                // Blocked: no composer, just the way back.
                BottomActionBar {
                    Text(
                        text = stringResource(R.string.chat_blocked_banner),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedButton(onClick = viewModel::unblock) { Text(stringResource(R.string.chat_unblock)) }
                }
            } else {
                Column {
                    if (uiState.editingMessageId != null) {
                        Surface(color = MaterialTheme.colorScheme.primaryContainer) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.chat_editing),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(onClick = viewModel::cancelEditing) {
                                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_cancel))
                                }
                            }
                        }
                    }
                    // The composer is the bottom bar, so it sits on the keyboard - a
                    // WhatsApp-style pill and round send button on the chat's own
                    // background, rather than a separate bar.
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .imePadding()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(26.dp),
                            color = if (MaterialTheme.colorScheme.background.luminance() < 0.5f) {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLowest
                            },
                            shadowElevation = 1.dp,
                            modifier = Modifier.weight(1f),
                        ) {
                            TextField(
                                value = uiState.draft,
                                onValueChange = viewModel::onDraftChange,
                                placeholder = { Text(stringResource(R.string.messages_input_placeholder)) },
                                maxLines = 4,
                                colors = TextFieldDefaults.colors(
                                    focusedContainerColor = Color.Transparent,
                                    unfocusedContainerColor = Color.Transparent,
                                    focusedIndicatorColor = Color.Transparent,
                                    unfocusedIndicatorColor = Color.Transparent,
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        FilledIconButton(
                            onClick = viewModel::sendMessage,
                            enabled = uiState.draft.isNotBlank(),
                            modifier = Modifier.size(52.dp),
                        ) {
                            if (uiState.editingMessageId != null) {
                                Icon(Icons.Filled.Check, contentDescription = stringResource(R.string.action_save))
                            } else {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = stringResource(R.string.action_send))
                            }
                        }
                    }
                }
            }
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            when {
                uiState.isLoading && uiState.messages.isEmpty() -> FullScreenLoading()
                uiState.loadError != null && uiState.messages.isEmpty() ->
                    ErrorState(message = uiState.loadError.orEmpty(), onRetry = viewModel::load)
                uiState.messages.isEmpty() ->
                    ErrorState(message = stringResource(R.string.messages_start_conversation))
                else -> LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    val messages = uiState.messages
                    messages.forEachIndexed { index, message ->
                        val previous = messages.getOrNull(index - 1)
                        val day = dayOf(message.timestamp)
                        // A day chip ("Today", "Yesterday", "Mon 5 Oct") wherever the date changes.
                        if (previous == null || dayOf(previous.timestamp) != day) {
                            item(key = "day-$day") { DayChip(day) }
                        }
                        val firstInGroup = previous == null || previous.senderId != message.senderId ||
                            dayOf(previous.timestamp) != day
                        item(key = message.messageId) {
                            val isMine = message.senderId == viewModel.myUserId
                            MessageBubble(
                                text = message.message,
                                isMine = isMine,
                                time = timeOf(message.timestamp),
                                isPending = isMine && message.isPending,
                                isEdited = message.edited,
                                isRead = message.read,
                                isFirstInGroup = firstInGroup,
                                // A run from one person sits close together; a new speaker gets more room.
                                modifier = Modifier.padding(top = if (firstInGroup) 8.dp else 2.dp),
                                onLongClick = { actionsFor = message },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** The day a message was sent, in this phone's time zone. */
private fun dayOf(epochMillis: Long): LocalDate =
    Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).toLocalDate()

private fun timeOf(epochMillis: Long): String =
    Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm"))

/** The small rounded date label between days, as in WhatsApp. */
@Composable
private fun DayChip(day: LocalDate) {
    val today = LocalDate.now()
    val label = when (day) {
        today -> stringResource(R.string.chat_today)
        today.minusDays(1) -> stringResource(R.string.chat_yesterday)
        else -> day.format(DateTimeFormatter.ofPattern(if (day.year == today.year) "EEE d MMM" else "d MMM yyyy"))
    }
    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shadowElevation = 1.dp,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun SheetAction(
    icon: ImageVector,
    label: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit,
) {
    ListItem(
        headlineContent = { Text(label, color = tint) },
        leadingContent = { Icon(icon, contentDescription = null, tint = tint) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.selectable(selected = false, onClick = onClick, role = Role.Button),
    )
}

/** Report a person (or one of their messages) to the admin: a reason plus optional details. */
@Composable
private fun ReportDialog(
    aboutMessage: String?,
    isSubmitting: Boolean,
    onSubmit: (reason: String, details: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var reason by remember { mutableStateOf<String?>(null) }
    var details by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.report_title)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (aboutMessage != null) {
                    Text(
                        text = "“$aboutMessage”",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }
                Column(modifier = Modifier.selectableGroup()) {
                    SafetyRepository.REPORT_REASONS.forEach { option ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .selectable(selected = reason == option, onClick = { reason = option }, role = Role.RadioButton),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = reason == option, onClick = null)
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(stringResource(reportReasonLabel(option)))
                        }
                    }
                }
                OutlinedTextField(
                    value = details,
                    onValueChange = { if (it.length <= 500) details = it },
                    placeholder = { Text(stringResource(R.string.report_details_hint)) },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { reason?.let { onSubmit(it, details) } },
                enabled = reason != null && !isSubmitting,
            ) {
                if (isSubmitting) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                else Text(stringResource(R.string.report_send), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

fun reportReasonLabel(reason: String): Int = when (reason) {
    "spam" -> R.string.report_reason_spam
    "harassment" -> R.string.report_reason_harassment
    "scam" -> R.string.report_reason_scam
    "inappropriate" -> R.string.report_reason_inappropriate
    else -> R.string.report_reason_other
}
