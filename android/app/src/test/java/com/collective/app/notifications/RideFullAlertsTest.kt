package com.collective.app.notifications

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** When the driver's "ride full" alert fires. */
class RideFullAlertsTest {

    @Test
    fun `the first look only records a baseline - no alerts for rides already full`() {
        assertThat(RideFullAlerts.newlyFull(known = null, nowFull = setOf("r1", "r2"))).isEmpty()
    }

    @Test
    fun `a ride that just filled up alerts once`() {
        assertThat(RideFullAlerts.newlyFull(known = setOf("r1"), nowFull = setOf("r1", "r2"))).containsExactly("r2")
        assertThat(RideFullAlerts.newlyFull(known = setOf("r1", "r2"), nowFull = setOf("r1", "r2"))).isEmpty()
    }

    @Test
    fun `a ride that freed a seat and filled again alerts again`() {
        // r1 freed a seat (dropped out of the known set), then filled again.
        assertThat(RideFullAlerts.newlyFull(known = emptySet(), nowFull = setOf("r1"))).containsExactly("r1")
    }
}
