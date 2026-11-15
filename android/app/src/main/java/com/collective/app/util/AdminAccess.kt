package com.collective.app.util

import com.collective.app.BuildConfig

/**
 * Which accounts see the admin/user-directory entry. Configured at build time
 * via COLLECTIVE_ADMIN_EMAILS (gradle.properties / local.properties).
 *
 * This is presentation only - isAdmin() in firestore.rules enforces the same
 * list on the database itself, so hiding the entry is a convenience, not the
 * security boundary.
 */
object AdminAccess {

    fun isAdmin(email: String?, configuredEmails: String = BuildConfig.ADMIN_EMAILS): Boolean {
        if (email.isNullOrBlank()) return false
        val allowed = configuredEmails
            .split(",")
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
        return email.trim().lowercase() in allowed
    }
}
