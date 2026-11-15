package com.collective.app.notifications

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.collective.app.ui.navigation.Screen
import com.collective.app.util.ReminderTimes
import com.google.firebase.firestore.FirebaseFirestore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * One reminder: "Your lift to V&A Waterfront leaves in 1 hour". [id] is
 * "booking_<id>" for a passenger's seat or a service slot, and
 * "ride_<rideId>" for the driver (one reminder per trip, however many
 * passengers). A carpool also carries its days and time, so the next day's
 * reminder can be set from the worker even if the app is never opened.
 */
data class DepartureReminder(
    val id: String,
    val title: String,
    val body: String,
    val departureAt: LocalDateTime,
    val leadMinutes: Int,
    /** Firestore document that must still exist (and, for a booking, still be Accepted) when it fires. */
    val checkPath: String,
    val carpoolDays: List<String> = emptyList(),
    val carpoolTime: String = "",
)

/**
 * Departure reminders through WorkManager, so they fire even when the app is
 * closed (WorkManager also keeps them across a phone restart). Scheduled by
 * ActivityNotifier whenever a booking is accepted; cancelled when it's
 * declined, deleted or completed, or on sign-out.
 *
 * Reference: https://developer.android.com/develop/background-work/background-tasks/persistent/getting-started
 */
@Singleton
class ReminderScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val workManager get() = WorkManager.getInstance(context)

    fun schedule(reminder: DepartureReminder) {
        val fireAt = reminder.departureAt.minusMinutes(reminder.leadMinutes.toLong())
            .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val delay = (fireAt - System.currentTimeMillis()).coerceAtLeast(0)
        val request = OneTimeWorkRequestBuilder<DepartureReminderWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setInputData(toData(reminder))
            .addTag(TAG_ALL)
            .addTag(TAG_ID_PREFIX + reminder.id)
            .build()
        workManager.enqueueUniqueWork(uniqueName(reminder.id), ExistingWorkPolicy.REPLACE, request)
        Log.i(TAG, "Reminder ${reminder.id} set for ${reminder.leadMinutes} min before ${reminder.departureAt}")
    }

    fun cancel(id: String) {
        workManager.cancelUniqueWork(uniqueName(id))
        Log.i(TAG, "Reminder $id cancelled")
    }

    fun cancelAll() {
        workManager.cancelAllWorkByTag(TAG_ALL)
        Log.i(TAG, "All departure reminders cancelled")
    }

    /** Ids of the reminders currently waiting - including ones set before the app was last closed. */
    suspend fun scheduledIds(): Set<String> = withContext(Dispatchers.IO) {
        try {
            workManager.getWorkInfosByTagFlow(TAG_ALL).first()
                .filter { !it.state.isFinished }
                .flatMap { info -> info.tags.filter { it.startsWith(TAG_ID_PREFIX) }.map { it.removePrefix(TAG_ID_PREFIX) } }
                .toSet()
        } catch (e: Exception) {
            emptySet()
        }
    }

    companion object {
        private const val TAG = "ReminderScheduler"
        const val TAG_ALL = "departure_reminder"
        private const val TAG_ID_PREFIX = "reminder:"

        fun uniqueName(id: String) = "departure_reminder_$id"

        fun toData(reminder: DepartureReminder): Data = workDataOf(
            KEY_ID to reminder.id,
            KEY_TITLE to reminder.title,
            KEY_BODY to reminder.body,
            KEY_DEPARTURE to reminder.departureAt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
            KEY_LEAD to reminder.leadMinutes,
            KEY_CHECK_PATH to reminder.checkPath,
            KEY_DAYS to reminder.carpoolDays.toTypedArray(),
            KEY_TIME to reminder.carpoolTime,
        )

        internal const val KEY_ID = "id"
        internal const val KEY_TITLE = "title"
        internal const val KEY_BODY = "body"
        internal const val KEY_DEPARTURE = "departure"
        internal const val KEY_LEAD = "lead"
        internal const val KEY_CHECK_PATH = "check"
        internal const val KEY_DAYS = "days"
        internal const val KEY_TIME = "time"
    }
}

/**
 * Fires a reminder. First it checks the booking still stands (it may have
 * been cancelled while the app was closed); if Firestore can't be reached it
 * reminds anyway - better a reminder for a cancelled trip than none for a real one.
 */
class DepartureReminderWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val id = inputData.getString(ReminderScheduler.KEY_ID) ?: return Result.success()
        val checkPath = inputData.getString(ReminderScheduler.KEY_CHECK_PATH).orEmpty()
        if (!stillOn(checkPath)) {
            Log.i(TAG, "Reminder $id skipped - the booking or ride is no longer on")
            return Result.success()
        }
        NotificationChannels.post(
            context = applicationContext,
            channel = NotificationChannels.REMINDERS,
            id = id.hashCode(),
            title = inputData.getString(ReminderScheduler.KEY_TITLE).orEmpty(),
            body = inputData.getString(ReminderScheduler.KEY_BODY).orEmpty(),
            openRoute = Screen.History.route,
        )
        Log.i(TAG, "Reminder $id shown")
        scheduleNextCarpoolDay(id)
        return Result.success()
    }

    private suspend fun stillOn(checkPath: String): Boolean {
        if (checkPath.isBlank()) return true
        return try {
            val doc = withTimeoutOrNull(CHECK_TIMEOUT_MS) {
                FirebaseFirestore.getInstance().document(checkPath).get().await()
            } ?: return true
            doc.exists() && (!checkPath.startsWith("bookings/") || doc.getString("status") == "Accepted")
        } catch (e: Exception) {
            true
        }
    }

    /** A carpool runs again next time - set that reminder now, in case the app isn't opened before then. */
    private fun scheduleNextCarpoolDay(id: String) {
        val days = inputData.getStringArray(ReminderScheduler.KEY_DAYS)?.toList().orEmpty()
        if (days.isEmpty()) return
        val lead = inputData.getInt(ReminderScheduler.KEY_LEAD, 0)
        val time = inputData.getString(ReminderScheduler.KEY_TIME).orEmpty()
        val lastDeparture = Instant.ofEpochMilli(inputData.getLong(ReminderScheduler.KEY_DEPARTURE, 0))
            .atZone(ZoneId.systemDefault()).toLocalDateTime()
        // Search from just after this departure, so the same trip isn't picked again.
        val next = ReminderTimes.nextCarpool(
            days = days,
            time = time,
            now = lastDeparture.minusMinutes(lead.toLong()).plusMinutes(1),
            leadMinutes = lead,
            startDate = LocalDate.now(),
        ) ?: return
        if (!next.isAfter(lastDeparture)) return
        ReminderScheduler(applicationContext).schedule(
            DepartureReminder(
                id = id,
                title = inputData.getString(ReminderScheduler.KEY_TITLE).orEmpty(),
                body = inputData.getString(ReminderScheduler.KEY_BODY).orEmpty(),
                departureAt = next,
                leadMinutes = lead,
                checkPath = inputData.getString(ReminderScheduler.KEY_CHECK_PATH).orEmpty(),
                carpoolDays = days,
                carpoolTime = time,
            )
        )
    }

    private companion object {
        const val TAG = "DepartureReminder"
        const val CHECK_TIMEOUT_MS = 10_000L
    }
}
