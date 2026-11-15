package com.collective.app.notifications

import android.content.Context
import android.util.Log
import com.collective.app.R
import com.collective.app.data.repository.NotificationType
import com.collective.app.data.repository.SettingsRepository
import com.collective.app.ui.navigation.Screen
import com.google.firebase.auth.FirebaseAuth
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Shows a Firebase Cloud Messaging push (sent by the backend's /api/notify).
 *
 * The pushes are data-only, so the text is built here in the user's own
 * language and the Settings -> Notifications switches still apply. Each alert
 * uses the same notification id and SeenTracker key as ActivityNotifier, so
 * a push and the in-app listener never show the same event twice.
 */
@Singleton
class PushNotifications @Inject constructor(
    @ApplicationContext private val context: Context,
    private val firebaseAuth: FirebaseAuth,
    private val settingsRepository: SettingsRepository,
) {
    suspend fun show(data: Map<String, String>) {
        val me = firebaseAuth.currentUser?.uid
        // A push for an account that has since signed out of this phone.
        if (me == null || data["recipient"] != me) {
            Log.i(TAG, "Push ignored - meant for another account")
            return
        }
        val id = data["id"].orEmpty()
        if (id.isBlank()) return
        when (data["type"]) {
            "booking_request" -> bookingRequest(me, id, data)
            "booking_update" -> bookingUpdate(me, id, data)
            "message" -> message(me, id, data)
            "review" -> review(me, id, data)
            else -> Log.w(TAG, "Push of unknown type ${data["type"]} ignored")
        }
    }

    private suspend fun bookingRequest(me: String, bookingId: String, data: Map<String, String>) {
        if (!firstTime(me, SeenTracker.REQUESTS, bookingId, NotificationType.BOOKING_REQUESTS)) return
        val who = data.name()
        val what = data["title"].orEmpty().ifBlank { context.getString(R.string.notif_a_service) }
        val slot = data["slot"]?.toLongOrNull()?.let {
            Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).format(SLOT)
        }
        NotificationChannels.post(
            context = context,
            channel = NotificationChannels.BOOKINGS,
            id = ("request$bookingId").hashCode(),
            title = context.getString(R.string.notif_request_title),
            body = if (slot != null) context.getString(R.string.notif_request_body_slot, who, what, slot)
            else context.getString(R.string.notif_request_body, who, what),
            openRoute = Screen.History.route,
        )
    }

    private suspend fun bookingUpdate(me: String, bookingId: String, data: Map<String, String>) {
        val status = data["status"]
        if (status != "Accepted" && status != "Declined") return
        val key = SeenTracker.updateKey(bookingId, status)
        if (!firstTime(me, SeenTracker.UPDATES, key, NotificationType.BOOKING_UPDATES)) return
        val accepted = status == "Accepted"
        val what = data["title"].orEmpty().ifBlank { context.getString(R.string.notif_a_service) }
        NotificationChannels.post(
            context = context,
            channel = NotificationChannels.BOOKINGS,
            id = ("update$bookingId").hashCode(),
            title = context.getString(if (accepted) R.string.notif_accepted_title else R.string.notif_declined_title),
            body = context.getString(if (accepted) R.string.notif_accepted_body else R.string.notif_declined_body, data.name(), what),
            openRoute = Screen.History.route,
        )
    }

    private suspend fun message(me: String, messageId: String, data: Map<String, String>) {
        val senderId = data["senderId"].orEmpty()
        if (senderId.isBlank() || senderId == ActiveChat.otherUserId) return
        if (!firstTime(me, SeenTracker.MESSAGES, messageId, NotificationType.MESSAGES)) return
        val name = data.name()
        NotificationChannels.post(
            context = context,
            channel = NotificationChannels.MESSAGES,
            id = ("chat$senderId").hashCode(),
            title = name,
            body = data["text"].orEmpty(),
            openRoute = Screen.Chat.createRoute(senderId, name),
        )
    }

    private suspend fun review(me: String, reviewId: String, data: Map<String, String>) {
        if (!firstTime(me, SeenTracker.REVIEWS, reviewId, NotificationType.REVIEWS)) return
        val stars = data["stars"]?.toIntOrNull() ?: 0
        val comment = data["comment"].orEmpty().trim()
        NotificationChannels.post(
            context = context,
            channel = NotificationChannels.REVIEWS,
            id = ("review$reviewId").hashCode(),
            title = context.getString(R.string.notif_review_title),
            body = if (comment.isNotEmpty()) context.getString(R.string.notif_review_body, stars, comment)
            else context.getString(R.string.notif_review_body_stars, stars),
            openRoute = Screen.Reviews.createRoute(me, data["targetName"].orEmpty()),
        )
    }

    /** True when this alert is switched on and hasn't been shown yet - it is then recorded, so the in-app listener skips it. */
    private suspend fun firstTime(me: String, channel: String, key: String, type: NotificationType): Boolean {
        if (!settingsRepository.notificationEnabled(type).first()) return false
        val (show, remember) = SeenTracker.claimForPush(settingsRepository.seenKeys(me, channel), key)
        remember?.let { settingsRepository.setSeenKeys(me, channel, it) }
        return show
    }

    private fun Map<String, String>.name(): String =
        this["name"].orEmpty().ifBlank { context.getString(R.string.messages_unknown_student) }

    private companion object {
        const val TAG = "PushNotifications"
        val SLOT: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d MMM, HH:mm")
    }
}
