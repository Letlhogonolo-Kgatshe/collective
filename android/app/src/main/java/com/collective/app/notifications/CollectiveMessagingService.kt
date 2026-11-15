package com.collective.app.notifications

import android.util.Log
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

/**
 * Receives Firebase Cloud Messaging pushes - including when the app is fully
 * closed, as FCM starts the app's process to deliver them.
 * Reference: https://firebase.google.com/docs/cloud-messaging/android/receive
 */
@AndroidEntryPoint
class CollectiveMessagingService : FirebaseMessagingService() {

    @Inject lateinit var pushNotifications: PushNotifications
    @Inject lateinit var pushTokens: PushTokens

    override fun onNewToken(token: String) {
        Log.i(TAG, "New push token issued")
        pushTokens.onNewToken(token)
    }

    // Runs on a background thread, and FCM allows it a few seconds - long
    // enough to read the notification settings and post the alert.
    override fun onMessageReceived(message: RemoteMessage) {
        Log.i(TAG, "Push received (${message.data["type"]})")
        runBlocking {
            withTimeoutOrNull(HANDLE_TIMEOUT_MS) { pushNotifications.show(message.data) }
                ?: Log.w(TAG, "Push took too long to handle")
        }
    }

    private companion object {
        const val TAG = "CollectiveMessaging"
        const val HANDLE_TIMEOUT_MS = 8_000L
    }
}
