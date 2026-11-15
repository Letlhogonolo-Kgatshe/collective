package com.collective.app.data.model

/** Mirrors the `messages` Firestore collection. */
data class Message(
    val messageId: String = "",
    val senderId: String = "",
    val receiverId: String = "",
    val message: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val read: Boolean = false,
    val edited: Boolean = false,
    /** People who chose "Delete for me" - the message stays for everyone else. */
    val hiddenFor: List<String> = emptyList(),
    /** Only on this device so far (sent offline, or not yet acknowledged). Never stored. */
    val isPending: Boolean = false,
)

/** A conversation summary for the Messages list screen (one row per other user). */
data class Conversation(
    val otherUserId: String,
    val otherUserName: String,
    val lastMessage: String,
    val lastMessageTimestamp: Long,
    val unreadCount: Int = 0,
    val lastFromMe: Boolean = false,
    val lastRead: Boolean = false,
)
