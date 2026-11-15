package com.collective.app.data.repository

import android.util.Log
import com.collective.app.data.model.Conversation
import com.collective.app.data.model.Message
import com.collective.app.data.remote.Collections
import com.collective.app.notifications.PushEvent
import com.collective.app.notifications.PushSender
import com.collective.app.data.remote.awaitOrQueue
import com.collective.app.data.remote.fields
import com.collective.app.data.remote.messageFrom
import com.collective.app.data.remote.toUserMessage
import com.collective.app.util.NetworkMonitor
import com.collective.app.util.Resource
import com.collective.app.util.summarizeConversations
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Direct messages between students. Each message is one document; a thread is
 * the union of "I sent to them" and "they sent to me", which are two plain
 * equality queries (the security rules only let a client read messages it's
 * a party to, so it can't query the collection any other way).
 */
@Singleton
class MessageRepository @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val userRepository: UserRepository,
    private val networkMonitor: NetworkMonitor,
    private val pushSender: PushSender,
) {
    private val messages get() = firestore.collection(Collections.MESSAGES)

    /** One row per person this user has talked to, for the Messages list. */
    suspend fun getConversations(): Resource<List<Conversation>> {
        val me = userRepository.currentUserId ?: return Resource.Error("Not signed in")
        return try {
            val all = coroutineScope {
                val sent = async { messages.whereEqualTo("senderId", me).limit(MAX_MESSAGES).get().await() }
                val received = async { messages.whereEqualTo("receiverId", me).limit(MAX_MESSAGES).get().await() }
                sent.await().toMessages(me) + received.await().toMessages(me)
            }
            val summaries = summarizeConversations(all, me)
            Log.d(TAG, "Built ${summaries.size} conversation(s) from ${all.size} message(s)")
            val people = userRepository.usersById(summaries.map { it.otherUserId })
            Resource.Success(
                summaries.map { summary ->
                    Conversation(
                        otherUserId = summary.otherUserId,
                        otherUserName = people[summary.otherUserId]?.fullName?.takeIf { it.isNotBlank() }
                            ?: UNKNOWN_NAME,
                        lastMessage = summary.lastMessage,
                        lastMessageTimestamp = summary.lastMessageTimestamp,
                        unreadCount = summary.unreadCount,
                        lastFromMe = summary.lastFromMe,
                        lastRead = summary.lastRead,
                    )
                }
            )
        } catch (e: Exception) {
            Resource.Error(e.toUserMessage("Failed to load conversations"))
        }
    }

    /**
     * The Messages list, live: re-emits whenever a message is sent, received,
     * read, edited or deleted, so the conversation with the newest message
     * jumps to the top without a reload. Names are looked up once per person.
     */
    fun observeConversations(): Flow<List<Conversation>> {
        val me = userRepository.currentUserId ?: return flowOf(emptyList())
        val names = mutableMapOf<String, String>()
        return callbackFlow {
            var sent = emptyList<Message>()
            var received = emptyList<Message>()
            val sentRegistration = messages.whereEqualTo("senderId", me).limit(MAX_MESSAGES)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) { close(error); return@addSnapshotListener }
                    sent = snapshot?.toMessages(me) ?: return@addSnapshotListener
                    trySend(sent + received)
                }
            val receivedRegistration = messages.whereEqualTo("receiverId", me).limit(MAX_MESSAGES)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) { close(error); return@addSnapshotListener }
                    received = snapshot?.toMessages(me) ?: return@addSnapshotListener
                    trySend(sent + received)
                }
            Log.d(TAG, "Conversation-list listeners attached")
            awaitClose {
                sentRegistration.remove()
                receivedRegistration.remove()
            }
        }.map { all ->
            val summaries = summarizeConversations(all, me)
            val missing = summaries.map { it.otherUserId }.filter { it !in names }
            if (missing.isNotEmpty()) {
                userRepository.usersById(missing).forEach { (id, user) ->
                    user.fullName.takeIf { it.isNotBlank() }?.let { names[id] = it }
                }
            }
            summaries.map { summary ->
                Conversation(
                    otherUserId = summary.otherUserId,
                    otherUserName = names[summary.otherUserId] ?: UNKNOWN_NAME,
                    lastMessage = summary.lastMessage,
                    lastMessageTimestamp = summary.lastMessageTimestamp,
                    unreadCount = summary.unreadCount,
                        lastFromMe = summary.lastFromMe,
                        lastRead = summary.lastRead,
                )
            }
        }
    }

    /** A one-off read of a thread, oldest message first. */
    suspend fun getThread(otherUserId: String): Resource<List<Message>> {
        val me = userRepository.currentUserId ?: return Resource.Error("Not signed in")
        return try {
            val thread = coroutineScope {
                val sent = async { between(me, otherUserId).get().await() }
                val received = async { between(otherUserId, me).get().await() }
                sent.await().toMessages(me) + received.await().toMessages(me)
            }
            Resource.Success(thread.distinctBy { it.messageId }.sortedBy { it.timestamp })
        } catch (e: Exception) {
            Resource.Error(e.toUserMessage("Failed to load messages"))
        }
    }

    /**
     * The live thread for the chat screen. Emits on every change on either
     * side - including this device's own sends, immediately and offline, with
     * [Message.isPending] set until Firestore has them.
     */
    fun observeThread(otherUserId: String): Flow<List<Message>> = callbackFlow {
        val me = userRepository.currentUserId
        if (me == null) {
            close(IllegalStateException("Not signed in"))
            return@callbackFlow
        }

        Log.d(TAG, "Chat listeners attached (thread with $otherUserId)")
        var sent = emptyList<Message>()
        var received = emptyList<Message>()
        fun publish() {
            trySend((sent + received).distinctBy { it.messageId }.sortedBy { it.timestamp })
        }

        val sentRegistration = between(me, otherUserId)
            .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                sent = snapshot?.toMessages(me) ?: return@addSnapshotListener
                publish()
            }
        val receivedRegistration = between(otherUserId, me)
            .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                received = snapshot?.toMessages(me) ?: return@addSnapshotListener
                publish()
            }

        awaitClose {
            Log.d(TAG, "Chat listeners removed (thread with $otherUserId)")
            sentRegistration.remove()
            receivedRegistration.remove()
        }
    }

    /** Marks everything [otherUserId] has sent this user as read. */
    suspend fun markThreadRead(otherUserId: String) {
        val me = userRepository.currentUserId ?: return
        runCatching {
            val unread = between(otherUserId, me).whereEqualTo("read", false).get().await()
            if (unread.isEmpty) return@runCatching
            val batch = firestore.batch()
            unread.documents.forEach { batch.update(it.reference, "read", true) }
            batch.commit().awaitOrQueue(networkMonitor)
            Log.d(TAG, "Marked ${unread.size()} message(s) from $otherUserId as read")
        }
    }

    /**
     * Works offline: the message appears in the thread at once (marked as
     * sending) and is delivered when connectivity returns.
     */
    suspend fun sendMessage(receiverId: String, message: String): Resource<Message> {
        val me = userRepository.currentUserId ?: return Resource.Error("Not signed in")
        val text = message.trim()
        when {
            text.isEmpty() -> return Resource.Error("Type a message first")
            text.length > MAX_LENGTH -> return Resource.Error("Messages can be at most $MAX_LENGTH characters")
            receiverId == me -> return Resource.Error("You can't message yourself")
        }
        return try {
            val ref = messages.document()
            val data = mapOf(
                "messageId" to ref.id,
                "senderId" to me,
                "receiverId" to receiverId,
                "message" to text,
                "timestamp" to FieldValue.serverTimestamp(),
                "read" to false,
            )
            ref.set(data).awaitOrQueue(networkMonitor)
            pushSender.send(PushEvent.MESSAGE, ref.id)
            val pending = !networkMonitor.isCurrentlyOnline()
            Log.i(TAG, "Message ${ref.id} sent to $receiverId (${text.length} chars, queuedOffline=$pending)")
            Resource.Success(messageFrom(ref.id, data, isPending = pending))
        } catch (e: Exception) {
            // The rules refuse messages where either person has blocked the other.
            if ((e as? FirebaseFirestoreException)?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                Log.w(TAG, "Message to $receiverId refused - one of the two has blocked the other")
                Resource.Error("You can't message this person")
            } else {
                Resource.Error(e.toUserMessage("Failed to send message"))
            }
        }
    }

    /** Replaces the text of one of this user's own messages; it's then shown as "edited". */
    suspend fun editMessage(messageId: String, newText: String): Resource<Unit> {
        val text = newText.trim()
        when {
            text.isEmpty() -> return Resource.Error("A message can't be empty")
            text.length > MAX_LENGTH -> return Resource.Error("Messages can be at most $MAX_LENGTH characters")
        }
        return try {
            messages.document(messageId)
                .update(mapOf("message" to text, "edited" to true, "editedAt" to FieldValue.serverTimestamp()))
                .awaitOrQueue(networkMonitor)
            Log.i(TAG, "Message $messageId edited (${text.length} chars)")
            Resource.Success(Unit)
        } catch (e: Exception) {
            Resource.Error(e.toUserMessage("Failed to edit message"))
        }
    }

    /** "Delete for everyone": removes one of this user's own messages for both people. */
    suspend fun deleteForEveryone(messageId: String): Resource<Unit> = try {
        messages.document(messageId).delete().awaitOrQueue(networkMonitor)
        Log.i(TAG, "Message $messageId deleted for everyone by its sender")
        Resource.Success(Unit)
    } catch (e: Exception) {
        Resource.Error(e.toUserMessage("Failed to delete message"))
    }

    /**
     * "Delete for me": hides a message - sent or received - from this user
     * only, by adding them to its hiddenFor list. The other person still sees it.
     */
    suspend fun deleteForMe(messageId: String): Resource<Unit> {
        val me = userRepository.currentUserId ?: return Resource.Error("Not signed in")
        return try {
            messages.document(messageId).update("hiddenFor", FieldValue.arrayUnion(me)).awaitOrQueue(networkMonitor)
            Log.i(TAG, "Message $messageId deleted for this user only")
            Resource.Success(Unit)
        } catch (e: Exception) {
            Resource.Error(e.toUserMessage("Failed to delete message"))
        }
    }

    private fun between(senderId: String, receiverId: String): Query =
        messages.whereEqualTo("senderId", senderId).whereEqualTo("receiverId", receiverId).limit(MAX_MESSAGES)

    /** Drops messages this user deleted for themselves ("Delete for me"). */
    private fun QuerySnapshot.toMessages(me: String): List<Message> =
        documents
            .map { messageFrom(it.id, it.fields(), isPending = it.metadata.hasPendingWrites()) }
            .filterNot { me in it.hiddenFor }

    private companion object {
        const val TAG = "MessageRepository"
        const val MAX_MESSAGES = 500L
        const val MAX_LENGTH = 2000
        const val UNKNOWN_NAME = "Collective student"
    }
}
