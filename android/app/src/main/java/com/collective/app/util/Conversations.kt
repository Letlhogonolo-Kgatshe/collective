package com.collective.app.util

import com.collective.app.data.model.Message

/** One Messages-list row, before the other person's display name is looked up. */
data class ConversationSummary(
    val otherUserId: String,
    val lastMessage: String,
    val lastMessageTimestamp: Long,
    val unreadCount: Int,
    /** The last message is this user's own - the list shows its ticks. */
    val lastFromMe: Boolean = false,
    /** ...and the other person has read it. */
    val lastRead: Boolean = false,
)

/**
 * Groups a user's sent and received messages into one row per person they've
 * talked to, newest conversation first. Messages to oneself are dropped: they
 * aren't a conversation, and the security rules no longer allow new ones.
 */
fun summarizeConversations(messages: List<Message>, me: String): List<ConversationSummary> =
    messages
        .distinctBy { it.messageId }
        .filter { it.senderId != it.receiverId }
        .groupBy { if (it.senderId == me) it.receiverId else it.senderId }
        .map { (otherUserId, thread) ->
            val latest = thread.maxBy { it.timestamp }
            ConversationSummary(
                otherUserId = otherUserId,
                lastMessage = latest.message,
                lastMessageTimestamp = latest.timestamp,
                unreadCount = thread.count { it.receiverId == me && !it.read },
                lastFromMe = latest.senderId == me,
                lastRead = latest.read,
            )
        }
        .sortedByDescending { it.lastMessageTimestamp }
