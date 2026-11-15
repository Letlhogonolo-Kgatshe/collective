package com.collective.app.data.remote

import android.util.Log
import com.collective.app.util.NetworkMonitor
import com.google.android.gms.tasks.Task
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

/** Field map with not-yet-resolved server timestamps estimated rather than null. */
fun DocumentSnapshot.fields(): Map<String, Any?> =
    getData(DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: emptyMap()

/** Newest-first ordering happens on the device, which keeps every query index-free. */
fun DocumentSnapshot.createdAtMillis(): Long = fields().epochMillis("createdAt") ?: 0L

/**
 * Firestore applies a write to its on-device copy immediately and uploads it
 * whenever it can, but the returned Task only completes once the *server*
 * acknowledges it. Awaiting that offline would leave the screen spinning until
 * connectivity came back.
 *
 * So: online, wait briefly, which lets a security-rule rejection reach the
 * user as an error. Offline, return at once - the change is already visible
 * locally and Firestore uploads it on reconnect.
 */
suspend fun Task<*>.awaitOrQueue(networkMonitor: NetworkMonitor) {
    if (!networkMonitor.isCurrentlyOnline()) {
        Log.i(TAG, "Offline - write kept on this device; Firestore uploads it when the connection returns")
        return
    }
    // A flag rather than the result: a write's Task completes with null, which
    // is indistinguishable from withTimeoutOrNull timing out.
    var acknowledged = false
    withTimeoutOrNull(SERVER_ACK_TIMEOUT_MS) {
        await()
        acknowledged = true
    }
    if (!acknowledged) {
        Log.w(TAG, "Server hasn't acknowledged the write after ${SERVER_ACK_TIMEOUT_MS}ms - continuing; Firestore keeps retrying")
    }
}

private const val TAG = "FirestoreSupport"
private const val SERVER_ACK_TIMEOUT_MS = 10_000L

/** Messages the data layer hands to the screens. The UI translates them (ui/components/ErrorText.kt). */
object UserMessages {
    const val NOT_ALLOWED = "You're not allowed to do that. If this keeps happening, sign out and sign in again."
    const val OFFLINE = "You're offline, and this hasn't been saved on this device yet."
    const val NOT_FOUND = "That item no longer exists."
}

/**
 * Readable text for the Firestore failures a user can actually run into. Every
 * repository funnels its errors through here, so this is also where failures
 * are logged - one line per failure, with the Firestore error code. The
 * technical detail (rules not published, a missing index...) goes to the log,
 * never to the screen.
 */
fun Throwable.toUserMessage(fallback: String): String {
    val code = (this as? FirebaseFirestoreException)?.code
    Log.w(TAG, "$fallback [${code ?: javaClass.simpleName}]: $message")
    if (code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
        Log.w(TAG, "Permission denied - if the project was just set up, publish firestore.rules in the Firebase console")
    }
    return when (code) {
        FirebaseFirestoreException.Code.PERMISSION_DENIED -> UserMessages.NOT_ALLOWED
        FirebaseFirestoreException.Code.UNAVAILABLE -> UserMessages.OFFLINE
        FirebaseFirestoreException.Code.NOT_FOUND -> UserMessages.NOT_FOUND
        else -> fallback
    }
}
