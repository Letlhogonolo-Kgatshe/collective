package com.collective.app.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.collective.app.MainActivity
import com.collective.app.R

/**
 * One Android notification channel per kind of alert, so each can also be
 * muted or tuned in the phone's own notification settings - not only with
 * the in-app switches.
 *
 * Reference: https://developer.android.com/develop/ui/views/notifications/channels
 */
object NotificationChannels {
    const val BOOKINGS = "collective_bookings"
    const val MESSAGES = "collective_messages"
    const val REVIEWS = "collective_reviews"
    const val REMINDERS = "collective_reminders"

    /** Extra on the tap intent: the screen to open (a navigation route). */
    const val EXTRA_OPEN_ROUTE = "com.collective.app.OPEN_ROUTE"

    private const val TAG = "NotificationChannels"

    fun createAll(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        listOf(
            NotificationChannel(
                context.getString(R.string.notification_channel_id),
                context.getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ),
            NotificationChannel(BOOKINGS, context.getString(R.string.channel_bookings), NotificationManager.IMPORTANCE_HIGH),
            NotificationChannel(MESSAGES, context.getString(R.string.channel_messages), NotificationManager.IMPORTANCE_HIGH),
            NotificationChannel(REVIEWS, context.getString(R.string.channel_reviews), NotificationManager.IMPORTANCE_DEFAULT),
            NotificationChannel(REMINDERS, context.getString(R.string.channel_reminders), NotificationManager.IMPORTANCE_HIGH),
        ).forEach(manager::createNotificationChannel)
        Log.d(TAG, "Notification channels created")
    }

    fun canPost(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Posts one notification; tapping it opens the app on [openRoute] (or wherever it was). */
    fun post(
        context: Context,
        channel: String,
        id: Int,
        title: String,
        body: String,
        openRoute: String? = null,
    ) {
        if (!canPost(context)) {
            Log.i(TAG, "Notification skipped - not allowed on this phone ($channel)")
            return
        }
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        if (openRoute != null) intent.putExtra(EXTRA_OPEN_ROUTE, openRoute)
        val tap = PendingIntent.getActivity(
            context,
            id,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification_ride)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(tap)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (e: SecurityException) {
            Log.w(TAG, "Couldn't post a notification: ${e.message}")
        }
    }
}
