package com.collective.app.ui.messages

import androidx.compose.material.icons.outlined.ChatBubbleOutline
import com.collective.app.ui.components.EmptyState
import com.collective.app.ui.components.SkeletonList
import com.collective.app.ui.theme.asText
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.collective.app.R
import com.collective.app.data.model.Conversation
import com.collective.app.ui.components.ErrorState
import com.collective.app.ui.components.FullScreenLoading
import com.collective.app.ui.components.InitialsAvatar
import com.collective.app.ui.components.initialsFromName
import com.collective.app.ui.theme.CollectiveSky
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val AvatarSize = 52.dp
private val RowPaddingStart = 16.dp
private val AvatarGap = 14.dp

/**
 * The chat list, laid out like WhatsApp's: a filled search pill, All /
 * Unread chips, then one row per person - picture, name, the latest message
 * (with your ticks if it was yours), its time, and an unread count. Rows sit
 * on the screen's own background; a short divider that starts under the
 * text, not the picture, separates them.
 */
@Composable
fun MessagesScreen(
    onOpenChat: (userId: String, userName: String) -> Unit,
    viewModel: MessagesViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()

    // Refreshes on every entry, so a conversation you just replied in shows
    // its new last message when you navigate back here.
    LaunchedEffect(Unit) { viewModel.load() }

    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            text = stringResource(R.string.messages_title),
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp),
        )

        TextField(
            value = uiState.searchQuery,
            onValueChange = viewModel::onSearchQueryChange,
            placeholder = { Text(stringResource(R.string.messages_search_placeholder), maxLines = 1) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = if (uiState.searchQuery.isNotEmpty()) {
                {
                    IconButton(onClick = { viewModel.onSearchQueryChange("") }) {
                        Icon(Icons.Filled.Clear, contentDescription = stringResource(R.string.action_cancel))
                    }
                }
            } else {
                null
            },
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 12.dp),
        )

        val unreadChats = uiState.conversations.count { it.unreadCount > 0 }
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ChatFilterChip(
                label = stringResource(R.string.messages_filter_all),
                selected = !uiState.unreadOnly,
                onClick = { viewModel.setUnreadOnly(false) },
            )
            ChatFilterChip(
                label = if (unreadChats > 0) {
                    stringResource(R.string.messages_filter_unread_count, unreadChats)
                } else {
                    stringResource(R.string.messages_filter_unread)
                },
                selected = uiState.unreadOnly,
                onClick = { viewModel.setUnreadOnly(true) },
            )
        }

        val shown = viewModel.filteredConversations
        when {
            uiState.isLoading && uiState.conversations.isEmpty() -> SkeletonList(rows = 6, rowHeight = 72.dp)
            uiState.errorMessage != null && uiState.conversations.isEmpty() ->
                ErrorState(message = uiState.errorMessage.orEmpty(), onRetry = viewModel::load)
            uiState.conversations.isEmpty() -> EmptyState(
                icon = Icons.Outlined.ChatBubbleOutline,
                title = stringResource(R.string.messages_empty_title),
                message = stringResource(R.string.messages_empty),
            )
            shown.isEmpty() -> ErrorState(
                message = stringResource(
                    if (uiState.unreadOnly && uiState.searchQuery.isBlank()) R.string.messages_none_unread
                    else R.string.messages_no_matches
                ),
            )
            else -> LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
                itemsIndexed(shown, key = { _, conversation -> conversation.otherUserId }) { index, conversation ->
                    ConversationRow(
                        conversation = conversation,
                        onClick = { onOpenChat(conversation.otherUserId, conversation.otherUserName) },
                    )
                    // Short divider: from under the name to just before the edge, never across the picture.
                    if (index < shown.lastIndex) {
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier.padding(start = RowPaddingStart + AvatarSize + AvatarGap, end = 16.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatFilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, maxLines = 1) },
        shape = RoundedCornerShape(50),
        border = null,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
    )
}

@Composable
private fun ConversationRow(conversation: Conversation, onClick: () -> Unit) {
    val unread = conversation.unreadCount > 0
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = RowPaddingStart, end = 16.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        InitialsAvatar(initials = initialsFromName(conversation.otherUserName), size = AvatarSize.value.toInt())
        Spacer(modifier = Modifier.width(AvatarGap))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = conversation.otherUserName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (unread) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = shortTime(conversation.lastMessageTimestamp),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (unread) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (unread) FontWeight.Bold else null,
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Your own last message shows its ticks, as in WhatsApp.
                if (conversation.lastFromMe) {
                    Icon(
                        imageVector = if (conversation.lastRead) Icons.Filled.DoneAll else Icons.Filled.Done,
                        contentDescription = stringResource(if (conversation.lastRead) R.string.messages_read else R.string.messages_sent),
                        tint = if (conversation.lastRead) CollectiveSky.asText() else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                }
                Text(
                    text = conversation.lastMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (unread) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (unread) FontWeight.SemiBold else null,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (unread) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minWidth = 22.dp, minHeight = 22.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                            .padding(horizontal = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (conversation.unreadCount > 99) "99+" else conversation.unreadCount.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimary,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

/** "14:05" today, "Yesterday", the weekday this week, else "3 Sep" - as in WhatsApp's chat list. */
@Composable
private fun shortTime(epochMillis: Long): String {
    val dateTime = Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault())
    val day = dateTime.toLocalDate()
    val today = LocalDate.now()
    return when {
        day == today -> dateTime.format(DateTimeFormatter.ofPattern("HH:mm"))
        day == today.minusDays(1) -> stringResource(R.string.chat_yesterday)
        day.isAfter(today.minusDays(7)) -> dateTime.format(DateTimeFormatter.ofPattern("EEEE"))
        else -> dateTime.format(DateTimeFormatter.ofPattern("d MMM"))
    }
}
