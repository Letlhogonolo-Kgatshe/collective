package com.collective.app.notifications

/**
 * The person whose chat is open right now. Their new messages already appear
 * on screen, so they don't also need a notification.
 */
object ActiveChat {
    @Volatile
    var otherUserId: String? = null
}
