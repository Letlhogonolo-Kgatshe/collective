package com.collective.app.data.repository

import android.util.Log
import com.collective.app.data.remote.Collections
import com.collective.app.data.remote.awaitOrQueue
import com.collective.app.data.remote.epochMillis
import com.collective.app.data.remote.fields
import com.collective.app.data.remote.toUserMessage
import com.collective.app.util.NetworkMonitor
import com.collective.app.util.Resource
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/** One report as the admin sees it. */
data class UserReport(
    val reportId: String,
    val reporterId: String,
    val reportedUserId: String,
    val reason: String,
    val details: String,
    val messageText: String?,
    val createdAt: Long?,
)

/**
 * Blocking and reporting other students.
 *
 * A block is users/{me}/blocked/{them}; firestore.rules refuse any message
 * between two people where either has blocked the other. Reports go to the
 * `reports` collection, which only the admin account can read.
 */
@Singleton
class SafetyRepository @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val userRepository: UserRepository,
    private val networkMonitor: NetworkMonitor,
) {
    private fun blockedList(uid: String) =
        firestore.collection(Collections.USERS).document(uid).collection(Collections.BLOCKED)

    suspend fun blockedUserIds(): Set<String> {
        val me = userRepository.currentUserId ?: return emptySet()
        return try {
            blockedList(me).get().await().documents.map { it.id }.toSet()
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't load blocked users: ${e.javaClass.simpleName}")
            emptySet()
        }
    }

    suspend fun isBlocked(otherUserId: String): Boolean = otherUserId in blockedUserIds()

    suspend fun blockUser(otherUserId: String): Resource<Unit> {
        val me = userRepository.currentUserId ?: return Resource.Error("Not signed in")
        if (otherUserId == me) return Resource.Error("You can't block yourself")
        return try {
            blockedList(me).document(otherUserId)
                .set(mapOf("blockedId" to otherUserId, "createdAt" to FieldValue.serverTimestamp()))
                .awaitOrQueue(networkMonitor)
            Log.i(TAG, "Blocked user $otherUserId")
            Resource.Success(Unit)
        } catch (e: Exception) {
            Resource.Error(e.toUserMessage("Failed to block user"))
        }
    }

    suspend fun unblockUser(otherUserId: String): Resource<Unit> {
        val me = userRepository.currentUserId ?: return Resource.Error("Not signed in")
        return try {
            blockedList(me).document(otherUserId).delete().awaitOrQueue(networkMonitor)
            Log.i(TAG, "Unblocked user $otherUserId")
            Resource.Success(Unit)
        } catch (e: Exception) {
            Resource.Error(e.toUserMessage("Failed to unblock user"))
        }
    }

    /** [reason] is one of [REPORT_REASONS]; [messageId]/[messageText] pin the report to one message. */
    suspend fun reportUser(
        reportedUserId: String,
        reason: String,
        details: String,
        messageId: String? = null,
        messageText: String? = null,
    ): Resource<Unit> {
        val me = userRepository.currentUserId ?: return Resource.Error("Not signed in")
        if (reportedUserId == me) return Resource.Error("You can't report yourself")
        if (reason !in REPORT_REASONS) return Resource.Error("Choose a reason")
        return try {
            val data = buildMap<String, Any> {
                put("reporterId", me)
                put("reportedUserId", reportedUserId)
                put("reason", reason)
                put("details", details.trim().take(MAX_DETAILS))
                messageId?.let { put("messageId", it) }
                messageText?.let { put("messageText", it.take(MAX_MESSAGE_TEXT)) }
                put("createdAt", FieldValue.serverTimestamp())
            }
            firestore.collection(Collections.REPORTS).document().set(data).awaitOrQueue(networkMonitor)
            Log.i(TAG, "Reported user $reportedUserId (reason=$reason, message=${messageId ?: "none"})")
            Resource.Success(Unit)
        } catch (e: Exception) {
            Resource.Error(e.toUserMessage("Failed to send report"))
        }
    }

    /** Admin only (the rules refuse anyone else). Newest first. */
    suspend fun getReports(): Resource<List<UserReport>> = try {
        val reports = firestore.collection(Collections.REPORTS).limit(MAX_REPORTS).get().await().documents
            .map { doc ->
                val data = doc.fields()
                UserReport(
                    reportId = doc.id,
                    reporterId = data["reporterId"] as? String ?: "",
                    reportedUserId = data["reportedUserId"] as? String ?: "",
                    reason = data["reason"] as? String ?: "other",
                    details = data["details"] as? String ?: "",
                    messageText = data["messageText"] as? String,
                    createdAt = data.epochMillis("createdAt"),
                )
            }
            .sortedByDescending { it.createdAt ?: 0 }
        Resource.Success(reports)
    } catch (e: Exception) {
        Resource.Error(e.toUserMessage("Failed to load reports"))
    }

    /** Admin only: clears a report once it's been dealt with. */
    suspend fun dismissReport(reportId: String): Resource<Unit> = try {
        firestore.collection(Collections.REPORTS).document(reportId).delete().awaitOrQueue(networkMonitor)
        Log.i(TAG, "Report $reportId dismissed")
        Resource.Success(Unit)
    } catch (e: Exception) {
        Resource.Error(e.toUserMessage("Failed to dismiss report"))
    }

    companion object {
        private const val TAG = "SafetyRepository"
        private const val MAX_DETAILS = 500
        private const val MAX_MESSAGE_TEXT = 500
        private const val MAX_REPORTS = 100L

        /** Must match the reasons accepted by the reports rule in firestore.rules. */
        val REPORT_REASONS = listOf("spam", "harassment", "scam", "inappropriate", "other")
    }
}
