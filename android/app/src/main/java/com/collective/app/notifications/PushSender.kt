package com.collective.app.notifications

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.collective.app.BuildConfig
import com.google.firebase.auth.FirebaseAuth
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** What the user just did that someone else should hear about (the backend's /api/notify types). */
enum class PushEvent(val wire: String) {
    BOOKING_REQUEST("booking_request"),
    BOOKING_UPDATE("booking_update"),
    MESSAGE("message"),
    REVIEW("review"),
}

/**
 * Asks the backend to push-notify the other person about something this user
 * just wrote. Runs as WorkManager work with a network constraint, so it waits
 * out offline mode and retries - an offline booking or message is announced
 * once it has synced.
 * Reference: https://developer.android.com/develop/background-work/background-tasks/persistent/getting-started
 */
@Singleton
class PushSender @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun send(event: PushEvent, documentId: String) {
        if (BuildConfig.API_BASE_URL.isBlank()) {
            Log.d(TAG, "Push sending is off (no COLLECTIVE_API_URL)")
            return
        }
        val request = OneTimeWorkRequestBuilder<PushNotifyWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_SECONDS, TimeUnit.SECONDS)
            .setInputData(workDataOf(PushNotifyWorker.KEY_TYPE to event.wire, PushNotifyWorker.KEY_ID to documentId))
            .build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork("push_${event.wire}_$documentId", ExistingWorkPolicy.KEEP, request)
        Log.i(TAG, "Push queued: ${event.wire} $documentId")
    }

    private companion object {
        const val TAG = "PushSender"
        const val BACKOFF_SECONDS = 30L
    }
}

class PushNotifyWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val type = inputData.getString(KEY_TYPE) ?: return Result.failure()
        val id = inputData.getString(KEY_ID) ?: return Result.failure()
        if (runAttemptCount >= MAX_ATTEMPTS) {
            Log.w(TAG, "Giving up on push $type $id after $runAttemptCount attempts")
            return Result.failure()
        }
        val user = FirebaseAuth.getInstance().currentUser ?: return Result.failure()
        val idToken = runCatching { user.getIdToken(false).await().token }.getOrNull() ?: return Result.retry()

        val body = JSONObject().put("type", type).put("id", id).toString().toRequestBody(JSON)
        val request = Request.Builder()
            .url(BuildConfig.API_BASE_URL.trimEnd('/') + "/api/notify")
            .header("Authorization", "Bearer $idToken")
            .post(body)
            .build()

        return try {
            withContext(Dispatchers.IO) {
                client.newCall(request).execute().use { response ->
                    when (response.code) {
                        200 -> Result.success().also { Log.i(TAG, "Push $type $id delivered to the backend") }
                        // 404: the document hasn't synced yet. 429/5xx: busy or waking up.
                        404, 429, in 500..599 -> Result.retry().also { Log.i(TAG, "Push $type $id: ${response.code}, retrying") }
                        else -> Result.failure().also { Log.w(TAG, "Push $type $id refused: ${response.code}") }
                    }
                }
            }
        } catch (e: IOException) {
            Log.i(TAG, "Push $type $id: backend unreachable (${e.javaClass.simpleName}), retrying")
            Result.retry()
        }
    }

    companion object {
        const val KEY_TYPE = "type"
        const val KEY_ID = "id"
        private const val TAG = "PushNotifyWorker"
        private const val MAX_ATTEMPTS = 6
        private val JSON = "application/json; charset=utf-8".toMediaType()

        // Generous timeouts: the free Render instance can take ~50 s to wake up.
        private val client = OkHttpClient.Builder()
            .connectTimeout(60, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build()
    }
}
