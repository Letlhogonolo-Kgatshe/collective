package com.collective.app.security

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** When the biometric lock appears. */
class AppLockTest {

    @Test
    fun `locks on a cold start when enabled and signed in`() {
        assertThat(AppLock.shouldLock(enabled = true, signedIn = true, coldStart = true, awayMs = null)).isTrue()
    }

    @Test
    fun `never locks when turned off or signed out`() {
        assertThat(AppLock.shouldLock(enabled = false, signedIn = true, coldStart = true, awayMs = null)).isFalse()
        assertThat(AppLock.shouldLock(enabled = true, signedIn = false, coldStart = true, awayMs = null)).isFalse()
    }

    @Test
    fun `relocks only after a minute in the background`() {
        assertThat(AppLock.shouldLock(enabled = true, signedIn = true, coldStart = false, awayMs = 5_000)).isFalse()
        assertThat(AppLock.shouldLock(enabled = true, signedIn = true, coldStart = false, awayMs = AppLock.RELOCK_AFTER_MS + 1)).isTrue()
    }

    @Test
    fun `returning without having left (e g a language change) does not lock`() {
        assertThat(AppLock.shouldLock(enabled = true, signedIn = true, coldStart = false, awayMs = null)).isFalse()
    }
}
