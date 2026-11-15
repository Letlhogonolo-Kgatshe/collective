package com.collective.app.util

import com.collective.app.data.model.Message
import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** Covers summarizeConversations, which builds the Messages list from raw messages. */
class ConversationsTest {

    private fun message(id: String, from: String, to: String, at: Long, read: Boolean = false) =
        Message(messageId = id, senderId = from, receiverId = to, message = "text $id", timestamp = at, read = read)

    @Test
    fun `groups sent and received messages by the other person, newest first`() {
        val summaries = summarizeConversations(
            listOf(
                message("1", from = "me", to = "a", at = 1),
                message("2", from = "a", to = "me", at = 2),
                message("3", from = "b", to = "me", at = 3),
            ),
            me = "me",
        )

        assertThat(summaries.map { it.otherUserId }).containsExactly("b", "a").inOrder()
        assertThat(summaries.single { it.otherUserId == "a" }.lastMessage).isEqualTo("text 2")
    }

    @Test
    fun `counts only unread messages this user received`() {
        val summaries = summarizeConversations(
            listOf(
                message("1", from = "a", to = "me", at = 1, read = false),
                message("2", from = "a", to = "me", at = 2, read = true),
                message("3", from = "me", to = "a", at = 3, read = false),
            ),
            me = "me",
        )

        assertThat(summaries.single().unreadCount).isEqualTo(1)
    }

    @Test
    fun `drops messages to oneself and duplicate documents`() {
        val summaries = summarizeConversations(
            listOf(
                message("1", from = "me", to = "me", at = 1),
                message("2", from = "a", to = "me", at = 2),
                message("2", from = "a", to = "me", at = 2),
            ),
            me = "me",
        )

        assertThat(summaries).hasSize(1)
        assertThat(summaries.single().unreadCount).isEqualTo(1)
    }

    @Test
    fun `knows whether the last message was mine, and whether it was read`() {
        val summaries = summarizeConversations(
            listOf(
                message("1", from = "a", to = "me", at = 1),
                message("2", from = "me", to = "a", at = 2, read = true),
                message("3", from = "me", to = "b", at = 3),
                message("4", from = "c", to = "me", at = 4),
            ),
            me = "me",
        ).associateBy { it.otherUserId }

        assertThat(summaries.getValue("a").lastFromMe).isTrue()
        assertThat(summaries.getValue("a").lastRead).isTrue()
        assertThat(summaries.getValue("b").lastFromMe).isTrue()
        assertThat(summaries.getValue("b").lastRead).isFalse()
        assertThat(summaries.getValue("c").lastFromMe).isFalse()
    }
}
