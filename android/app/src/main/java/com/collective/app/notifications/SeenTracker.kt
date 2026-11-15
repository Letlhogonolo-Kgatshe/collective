package com.collective.app.notifications

/**
 * The "notify once" rule every listener shares: an event notifies when its
 * key appears that wasn't there last time. The first look after install or
 * sign-in ([known] is null) only records what's already there - a phone
 * shouldn't light up with every old booking and message at once.
 *
 * Push notifications (PushNotifications) record their keys in the same sets,
 * so an event shown from a push isn't shown again by the in-app listeners.
 */
object SeenTracker {
    const val REQUESTS = "requests"
    const val UPDATES = "updates"
    const val MESSAGES = "messages"
    const val REVIEWS = "reviews"

    fun fresh(known: Set<String>?, now: Set<String>): Set<String> =
        if (known == null) emptySet() else now - known

    /**
     * For a push: whether to show it, and the set to store afterwards (null =
     * leave it). Before the listener's first look the set is still null, so the
     * push shows without being recorded - that first look only takes a baseline.
     */
    fun claimForPush(known: Set<String>?, key: String): Pair<Boolean, Set<String>?> = when {
        known == null -> true to null
        key in known -> false to null
        else -> true to (known + key)
    }

    /** The key an answered booking is remembered under - once per answer. */
    fun updateKey(bookingId: String, status: String?): String = "$bookingId|$status"
}
