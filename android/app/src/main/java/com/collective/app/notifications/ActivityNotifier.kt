package com.collective.app.notifications

import android.content.Context
import android.util.Log
import com.collective.app.R
import com.collective.app.data.remote.Collections
import com.collective.app.data.repository.NotificationType
import com.collective.app.data.repository.SettingsRepository
import com.collective.app.ui.navigation.Screen
import com.collective.app.util.ReminderTimes
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Custom feature: notifications for everything that needs the user's
 * attention, each with its own switch in Settings -> Notifications:
 *  - a new booking request on one of their services or rides;
 *  - their own booking accepted or declined;
 *  - a new message (not while that chat is open);
 *  - a new review about them.
 * It also keeps the departure reminders (ReminderScheduler) in step with the
 * user's accepted bookings - on both sides of the booking.
 *
 * These Firestore listeners run while the app process is alive. When the app
 * is closed, the same alerts arrive as Firebase Cloud Messaging pushes
 * (PushNotifications), and the shared SeenTracker keys stop either one from
 * showing an event twice.
 */
@Singleton
class ActivityNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
    private val firestore: FirebaseFirestore,
    private val firebaseAuth: FirebaseAuth,
    private val settingsRepository: SettingsRepository,
    private val reminderScheduler: ReminderScheduler,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val mutex = Mutex()
    private val registrations = mutableListOf<ListenerRegistration>()
    private var leadWatcher: Job? = null
    private var watchedUid: String? = null

    // Latest accepted bookings on each side, for the reminders. Null until that listener has answered.
    private var acceptedMine: List<DocumentSnapshot>? = null
    private var acceptedIncoming: List<DocumentSnapshot>? = null

    // Small caches so titles and names aren't fetched again for every event.
    private val names = mutableMapOf<String, String>()
    private val listings = mutableMapOf<String, DocumentSnapshot?>()

    fun start() {
        firebaseAuth.addAuthStateListener { auth -> watch(auth.currentUser?.uid) }
    }

    private fun watch(uid: String?) {
        if (uid == watchedUid) return
        registrations.forEach { it.remove() }
        registrations.clear()
        leadWatcher?.cancel()
        acceptedMine = null
        acceptedIncoming = null
        val previous = watchedUid
        watchedUid = uid
        // Signed out: nobody's trips should remind on this phone any more.
        if (uid == null) {
            if (previous != null) reminderScheduler.cancelAll()
            return
        }
        Log.d(TAG, "Watching bookings, messages and reviews for notifications")
        val bookings = firestore.collection(Collections.BOOKINGS)
        listen(bookings.whereEqualTo("providerId", uid)) { docs -> onIncomingBookings(uid, docs) }
        listen(bookings.whereEqualTo("userId", uid)) { docs -> onMyBookings(uid, docs) }
        listen(firestore.collection(Collections.MESSAGES).whereEqualTo("receiverId", uid).limit(MAX_MESSAGES)) { docs ->
            onMessages(uid, docs)
        }
        listen(firestore.collection(Collections.RATINGS).whereEqualTo("targetId", uid)) { docs -> onReviews(uid, docs) }
        // Changing the reminder time in Settings moves every reminder.
        leadWatcher = scope.launch {
            settingsRepository.reminderLeadMinutes.distinctUntilChanged().drop(1).collect {
                mutex.withLock { reconcileReminders() }
            }
        }
    }

    private fun listen(query: Query, onDocs: suspend (List<DocumentSnapshot>) -> Unit) {
        registrations += query.addSnapshotListener { snapshot, error ->
            if (error != null) {
                Log.w(TAG, "Notification listener stopped: ${error.code}")
                return@addSnapshotListener
            }
            val docs = snapshot?.documents ?: return@addSnapshotListener
            scope.launch { mutex.withLock { onDocs(docs) } }
        }
    }

    // ---- Booking requests (provider/driver side)

    private suspend fun onIncomingBookings(uid: String, docs: List<DocumentSnapshot>) {
        val requests = docs.filter { it.getString("status") == "Pending" && it.getString("userId") != uid }
        val fresh = diff(uid, SeenTracker.REQUESTS, requests.map { it.id }.toSet())
        if (fresh.isNotEmpty() && enabled(NotificationType.BOOKING_REQUESTS)) {
            requests.filter { it.id in fresh }.forEach { booking ->
                val who = nameOf(booking.getString("userId"))
                val what = listingTitle(booking)
                val slot = slotText(booking)
                NotificationChannels.post(
                    context = context,
                    channel = NotificationChannels.BOOKINGS,
                    id = ("request" + booking.id).hashCode(),
                    title = context.getString(R.string.notif_request_title),
                    body = if (slot != null) context.getString(R.string.notif_request_body_slot, who, what, slot)
                    else context.getString(R.string.notif_request_body, who, what),
                    openRoute = Screen.History.route,
                )
            }
        }
        acceptedIncoming = docs.filter { it.getString("status") == "Accepted" }
        reconcileReminders()
    }

    // ---- Accepted / declined (booker side)

    private suspend fun onMyBookings(uid: String, docs: List<DocumentSnapshot>) {
        val answered = docs.filter { it.getString("status") in listOf("Accepted", "Declined") }
        // Keyed with the status, so a booking notifies once per answer.
        val fresh = diff(uid, SeenTracker.UPDATES, answered.map { SeenTracker.updateKey(it.id, it.getString("status")) }.toSet())
        if (fresh.isNotEmpty() && enabled(NotificationType.BOOKING_UPDATES)) {
            answered.filter { SeenTracker.updateKey(it.id, it.getString("status")) in fresh }.forEach { booking ->
                val accepted = booking.getString("status") == "Accepted"
                val who = nameOf(booking.getString("providerId"))
                val what = listingTitle(booking)
                NotificationChannels.post(
                    context = context,
                    channel = NotificationChannels.BOOKINGS,
                    id = ("update" + booking.id).hashCode(),
                    title = context.getString(if (accepted) R.string.notif_accepted_title else R.string.notif_declined_title),
                    body = context.getString(if (accepted) R.string.notif_accepted_body else R.string.notif_declined_body, who, what),
                    openRoute = Screen.History.route,
                )
            }
        }
        acceptedMine = docs.filter { it.getString("status") == "Accepted" }
        reconcileReminders()
    }

    // ---- Messages

    private suspend fun onMessages(uid: String, docs: List<DocumentSnapshot>) {
        val unread = docs.filter { doc ->
            doc.getBoolean("read") != true &&
                @Suppress("UNCHECKED_CAST") ((doc.get("hiddenFor") as? List<String>)?.contains(uid) != true)
        }
        val fresh = diff(uid, SeenTracker.MESSAGES, unread.map { it.id }.toSet())
        if (fresh.isEmpty() || !enabled(NotificationType.MESSAGES)) return
        // One notification per person, showing their latest message.
        unread.filter { it.id in fresh }
            .groupBy { it.getString("senderId").orEmpty() }
            .forEach { (senderId, messages) ->
                if (senderId.isBlank() || senderId == ActiveChat.otherUserId) return@forEach
                val latest = messages.maxByOrNull { it.getTimestamp("timestamp")?.seconds ?: 0L } ?: return@forEach
                val name = nameOf(senderId)
                val count = unread.count { it.getString("senderId") == senderId }
                NotificationChannels.post(
                    context = context,
                    channel = NotificationChannels.MESSAGES,
                    id = ("chat$senderId").hashCode(),
                    title = if (count > 1) context.getString(R.string.notif_messages_title, name, count) else name,
                    body = latest.getString("message").orEmpty(),
                    openRoute = Screen.Chat.createRoute(senderId, name),
                )
            }
    }

    // ---- Reviews

    private suspend fun onReviews(uid: String, docs: List<DocumentSnapshot>) {
        val fresh = diff(uid, SeenTracker.REVIEWS, docs.map { it.id }.toSet())
        if (fresh.isEmpty() || !enabled(NotificationType.REVIEWS)) return
        docs.filter { it.id in fresh }.forEach { review ->
            val stars = review.getLong("stars")?.toInt() ?: 0
            val comment = review.getString("comment").orEmpty().trim()
            NotificationChannels.post(
                context = context,
                channel = NotificationChannels.REVIEWS,
                id = ("review" + review.id).hashCode(),
                title = context.getString(R.string.notif_review_title),
                body = if (comment.isNotEmpty()) context.getString(R.string.notif_review_body, stars, comment)
                else context.getString(R.string.notif_review_body_stars, stars),
                openRoute = Screen.Reviews.createRoute(uid, nameOf(uid)),
            )
        }
    }

    // ---- Departure reminders

    /**
     * Makes the scheduled reminders match the accepted bookings: one per
     * passenger seat or service slot, one per trip for the driver. Anything
     * scheduled that no longer matches (declined, deleted, completed) is cancelled.
     */
    private suspend fun reconcileReminders() {
        val mine = acceptedMine ?: return
        val incoming = acceptedIncoming ?: return
        val lead = settingsRepository.reminderLeadMinutes.first()
        val now = LocalDateTime.now()
        val wanted = if (lead == 0) emptyList() else buildList {
            mine.forEach { booking -> passengerOrClientReminder(booking, lead, now)?.let(::add) }
            incoming.filter { it.getString("serviceId") != null }
                .forEach { booking -> providerSlotReminder(booking, lead, now)?.let(::add) }
            incoming.mapNotNull { it.getString("rideId") }.groupingBy { it }.eachCount()
                .forEach { (rideId, passengers) -> driverReminder(rideId, passengers, lead, now)?.let(::add) }
        }
        val wantedIds = wanted.map { it.id }.toSet()
        (reminderScheduler.scheduledIds() - wantedIds).forEach(reminderScheduler::cancel)
        wanted.forEach(reminderScheduler::schedule)
    }

    private suspend fun passengerOrClientReminder(booking: DocumentSnapshot, lead: Int, now: LocalDateTime): DepartureReminder? {
        val id = "booking_${booking.id}"
        val check = "${Collections.BOOKINGS}/${booking.id}"
        val rideId = booking.getString("rideId")
        if (rideId != null) {
            val ride = listing(Collections.RIDES, rideId) ?: return null
            val (departure, days) = nextDeparture(ride, lead, now) ?: return null
            val driverName = nameOf(ride.getString("driverId"))
            val vehicle = vehicleOf(ride.getString("driverId"))
            return DepartureReminder(
                id = id,
                title = context.getString(R.string.reminder_title_passenger, leadText(lead)),
                body = context.getString(
                    R.string.reminder_body_passenger,
                    route(ride),
                    ride.getString("time").orEmpty(),
                    listOfNotNull(driverName, vehicle).joinToString(", "),
                ),
                departureAt = departure,
                leadMinutes = lead,
                checkPath = check,
                carpoolDays = days,
                carpoolTime = if (days.isNotEmpty()) ride.getString("time").orEmpty() else "",
            )
        }
        val slot = slotTime(booking) ?: return null
        val departure = ReminderTimes.oneOff(slot, now, lead) ?: return null
        return DepartureReminder(
            id = id,
            title = context.getString(R.string.reminder_title_service, leadText(lead)),
            body = context.getString(
                R.string.reminder_body_service,
                listingTitle(booking),
                nameOf(booking.getString("providerId")),
                slot.format(TIME),
            ),
            departureAt = departure,
            leadMinutes = lead,
            checkPath = check,
        )
    }

    private suspend fun providerSlotReminder(booking: DocumentSnapshot, lead: Int, now: LocalDateTime): DepartureReminder? {
        val slot = slotTime(booking) ?: return null
        val departure = ReminderTimes.oneOff(slot, now, lead) ?: return null
        return DepartureReminder(
            id = "booking_${booking.id}",
            title = context.getString(R.string.reminder_title_provider, leadText(lead)),
            body = context.getString(
                R.string.reminder_body_provider,
                listingTitle(booking),
                nameOf(booking.getString("userId")),
                slot.format(TIME),
            ),
            departureAt = departure,
            leadMinutes = lead,
            checkPath = "${Collections.BOOKINGS}/${booking.id}",
        )
    }

    private suspend fun driverReminder(rideId: String, passengers: Int, lead: Int, now: LocalDateTime): DepartureReminder? {
        val ride = listing(Collections.RIDES, rideId) ?: return null
        val (departure, days) = nextDeparture(ride, lead, now) ?: return null
        return DepartureReminder(
            id = "ride_$rideId",
            title = context.getString(R.string.reminder_title_driver, leadText(lead)),
            body = context.getString(R.string.reminder_body_driver, route(ride), ride.getString("time").orEmpty(), passengers),
            departureAt = departure,
            leadMinutes = lead,
            checkPath = "${Collections.RIDES}/$rideId",
            carpoolDays = days,
            carpoolTime = if (days.isNotEmpty()) ride.getString("time").orEmpty() else "",
        )
    }

    /** The ride's next departure still worth reminding about, plus its days if it's a carpool. */
    private fun nextDeparture(ride: DocumentSnapshot, lead: Int, now: LocalDateTime): Pair<LocalDateTime, List<String>>? {
        val time = ride.getString("time").orEmpty()
        return if (ride.getBoolean("isCarpool") == true) {
            @Suppress("UNCHECKED_CAST")
            val days = (ride.get("recurringDays") as? List<String>).orEmpty().ifEmpty { listOf("MON", "TUE", "WED", "THU", "FRI") }
            val start = runCatching { LocalDate.parse(ride.getString("date").orEmpty()) }.getOrNull()
            ReminderTimes.nextCarpool(days, time, now, lead, start)?.let { it to days }
        } else {
            val departure = ReminderTimes.tripDeparture(ride.getString("date").orEmpty(), time) ?: return null
            ReminderTimes.oneOff(departure, now, lead)?.let { it to emptyList() }
        }
    }

    // ---- Helpers

    private suspend fun diff(uid: String, channel: String, now: Set<String>): Set<String> {
        val fresh = SeenTracker.fresh(settingsRepository.seenKeys(uid, channel), now)
        settingsRepository.setSeenKeys(uid, channel, now)
        return fresh
    }

    private suspend fun enabled(type: NotificationType): Boolean = settingsRepository.notificationEnabled(type).first()

    private suspend fun nameOf(userId: String?): String {
        if (userId.isNullOrBlank()) return context.getString(R.string.messages_unknown_student)
        names[userId]?.let { return it }
        val name = runCatching {
            val doc = firestore.collection(Collections.USERS).document(userId).get().await()
            listOfNotNull(doc.getString("firstName"), doc.getString("lastName")).joinToString(" ").trim()
        }.getOrNull().orEmpty().ifBlank { context.getString(R.string.messages_unknown_student) }
        names[userId] = name
        return name
    }

    private suspend fun vehicleOf(userId: String?): String? {
        if (userId.isNullOrBlank()) return null
        return runCatching {
            val doc = firestore.collection(Collections.USERS).document(userId).get().await()
            if (doc.getString("driverStatus") != "verified") return@runCatching null
            @Suppress("UNCHECKED_CAST")
            val vehicle = doc.get("vehicle") as? Map<String, Any?> ?: return@runCatching null
            listOf("colour", "make", "model").mapNotNull { (vehicle[it] as? String)?.takeIf(String::isNotBlank) }
                .joinToString(" ").ifBlank { null }
        }.getOrNull()
    }

    private suspend fun listing(collection: String, id: String): DocumentSnapshot? {
        val key = "$collection/$id"
        if (listings.containsKey(key)) return listings[key]
        val doc = runCatching { firestore.collection(collection).document(id).get().await() }.getOrNull()
            ?.takeIf { it.exists() }
        listings[key] = doc
        return doc
    }

    /** "Calculus tutoring", or "Rondebosch → Waterfront" for a ride. */
    private suspend fun listingTitle(booking: DocumentSnapshot): String {
        booking.getString("serviceId")?.let { id ->
            return listing(Collections.SERVICES, id)?.getString("title") ?: context.getString(R.string.notif_a_service)
        }
        booking.getString("rideId")?.let { id ->
            return listing(Collections.RIDES, id)?.let(::route) ?: context.getString(R.string.notif_a_ride)
        }
        return context.getString(R.string.notif_a_service)
    }

    private fun route(ride: DocumentSnapshot): String =
        "${ride.getString("pickupLocation").orEmpty()} → ${ride.getString("destination").orEmpty()}"

    private fun slotTime(booking: DocumentSnapshot): LocalDateTime? =
        (booking.get("scheduledFor") as? Timestamp)?.toDate()?.toInstant()?.atZone(ZoneId.systemDefault())?.toLocalDateTime()

    private fun slotText(booking: DocumentSnapshot): String? = slotTime(booking)?.format(SLOT)

    private fun leadText(minutes: Int): String = context.getString(
        when (minutes) {
            30 -> R.string.reminder_lead_30
            120 -> R.string.reminder_lead_120
            else -> R.string.reminder_lead_60
        }
    )

    private companion object {
        const val TAG = "ActivityNotifier"
        const val MAX_MESSAGES = 100L
        val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
        val SLOT: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d MMM, HH:mm")
    }
}
