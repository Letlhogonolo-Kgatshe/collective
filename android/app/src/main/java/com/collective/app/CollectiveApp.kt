package com.collective.app

import android.app.Application
import android.os.Build
import android.preference.PreferenceManager
import android.util.Log
import com.collective.app.notifications.ActivityNotifier
import com.collective.app.notifications.NotificationChannels
import com.collective.app.notifications.PushTokens
import com.collective.app.notifications.RideFullMonitor
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import org.osmdroid.config.Configuration

/**
 * Application entry point. Annotated with @HiltAndroidApp so Hilt
 * generates the dependency graph used throughout the app (see the di/
 * package for the individual modules).
 */
@HiltAndroidApp
class CollectiveApp : Application() {

    @Inject lateinit var rideFullMonitor: RideFullMonitor
    @Inject lateinit var activityNotifier: ActivityNotifier
    @Inject lateinit var pushTokens: PushTokens

    override fun onCreate() {
        super.onCreate()
        Log.i(TAG, "Collective starting (Android API ${Build.VERSION.SDK_INT}, ${BuildConfig.BUILD_TYPE} build)")

        Configuration.getInstance().load(this, PreferenceManager.getDefaultSharedPreferences(this))

        // One channel per kind of alert (Android 8+ needs them before anything can be shown).
        NotificationChannels.createAll(this)
        // Drivers hear when their ride fills up (see notifications/RideFullMonitor.kt).
        rideFullMonitor.start()
        // Requests, answers, messages, reviews and departure reminders (notifications/ActivityNotifier.kt).
        activityNotifier.start()
        // Keeps this phone's push token on the signed-in profile (notifications/PushTokens.kt).
        pushTokens.start()
    }

    private companion object {
        const val TAG = "CollectiveApp"
    }
}
