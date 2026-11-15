package com.collective.app.notifications

import android.Manifest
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
import com.collective.app.data.remote.Collections
import com.collective.app.data.repository.SettingsRepository
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/** Which rides should alert: the ones full now that weren't full last time. */
object RideFullAlerts {
    /** [known] is null on the very first look - that only records a baseline. */
    fun newlyFull(known: Set<String>?, nowFull: Set<String>): Set<String> =
        if (known == null) emptySet() else nowFull - known
}

/**
 * "Your ride is full": tells a driver when the last seat on a ride they
 * offered has been taken.
 *
 * While the app is running (foreground or background), a Firestore listener
 * watches the signed-in user's own rides. When one goes from having seats to
 * none, it posts a notification. The set of rides already full is kept in
 * DataStore, so each ride alerts once per time it fills - not again on every
 * app start - and a ride that frees a seat and fills again alerts again.
 */
@Singleton
class RideFullMonitor @Inject constructor(
    @ApplicationContext private val context: Context,
    private val firestore: FirebaseFirestore,
    private val firebaseAuth: FirebaseAuth,
    private val settingsRepository: SettingsRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val mutex = Mutex()
    private var registration: ListenerRegistration? = null
    private var watchedUid: String? = null

    fun start() {
        firebaseAuth.addAuthStateListener { auth -> watch(auth.currentUser?.uid) }
    }

    private fun watch(uid: String?) {
        if (uid == watchedUid) return
        registration?.remove()
        registration = null
        watchedUid = uid
        if (uid == null) return
        Log.d(TAG, "Watching this user's rides for full ones")
        registration = firestore.collection(Collections.RIDES)
            .whereEqualTo("driverId", uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w(TAG, "Ride listener stopped: ${error.code}")
                    return@addSnapshotListener
                }
                val docs = snapshot?.documents ?: return@addSnapshotListener
                scope.launch { onRides(uid, docs) }
            }
    }

    private suspend fun onRides(uid: String, rides: List<DocumentSnapshot>) = mutex.withLock {
        val full = rides.filter { (it.getLong("availableSeats") ?: 0) <= 0 }.associateBy { it.id }
        val known = settingsRepository.knownFullRides(uid)
        val newlyFull = RideFullAlerts.newlyFull(known, full.keys)
        if (newlyFull.isNotEmpty() && settingsRepository.rideFullAlerts.first()) {
            newlyFull.forEach { id -> full[id]?.let(::notifyFull) }
        }
        // Rides with seats again drop out of the set, so filling up again alerts again.
        settingsRepository.setKnownFullRides(uid, full.keys)
    }

    private fun notifyFull(ride: DocumentSnapshot) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            Log.i(TAG, "Ride ${ride.id} is full, but notifications aren't allowed")
            return
        }
        val route = "${ride.getString("pickupLocation").orEmpty()} → ${ride.getString("destination").orEmpty()}"
        val openApp = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, context.getString(R.string.notification_channel_id))
            .setSmallIcon(R.drawable.ic_notification_ride)
            .setContentTitle(context.getString(R.string.notif_ride_full_title))
            .setContentText(context.getString(R.string.notif_ride_full_body, route))
            .setStyle(NotificationCompat.BigTextStyle().bigText(context.getString(R.string.notif_ride_full_body, route)))
            .setContentIntent(openApp)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(ride.id.hashCode(), notification)
            Log.i(TAG, "Ride ${ride.id} is full - driver notified")
        } catch (e: SecurityException) {
            Log.w(TAG, "Couldn't post the ride-full notification: ${e.message}")
        }
    }

    private companion object {
        const val TAG = "RideFullMonitor"
    }
}
