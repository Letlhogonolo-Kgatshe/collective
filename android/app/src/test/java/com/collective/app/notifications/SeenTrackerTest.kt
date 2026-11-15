package com.collective.app.notifications

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** The notify-once rule shared by the request, answer, message and review notifications. */
class SeenTrackerTest {

    @Test
    fun `the first look after sign-in notifies nothing`() {
        assertThat(SeenTracker.fresh(known = null, now = setOf("b1", "b2"))).isEmpty()
    }

    @Test
    fun `only new keys notify, once`() {
        assertThat(SeenTracker.fresh(known = setOf("b1"), now = setOf("b1", "b2"))).containsExactly("b2")
        assertThat(SeenTracker.fresh(known = setOf("b1", "b2"), now = setOf("b1", "b2"))).isEmpty()
    }

    @Test
    fun `a booking answered notifies once per answer`() {
        // Keyed "id|status": pending -> accepted is new; seeing it accepted again is not.
        val accepted = SeenTracker.fresh(known = emptySet(), now = setOf("b1|Accepted"))
        assertThat(accepted).containsExactly("b1|Accepted")
        assertThat(SeenTracker.fresh(known = setOf("b1|Accepted"), now = setOf("b1|Accepted"))).isEmpty()
    }

    @Test
    fun `a push shows once and the in-app listener then skips it`() {
        val (show, stored) = SeenTracker.claimForPush(known = setOf("m1"), key = "m2")
        assertThat(show).isTrue()
        assertThat(stored).containsExactly("m1", "m2")
        // The listener now sees m2 as already known.
        assertThat(SeenTracker.fresh(known = stored, now = setOf("m1", "m2"))).isEmpty()
    }

    @Test
    fun `a push the listener already showed is not shown again`() {
        assertThat(SeenTracker.claimForPush(known = setOf("m1"), key = "m1")).isEqualTo(false to null)
    }

    @Test
    fun `a push before the listener first looks shows without starting the baseline`() {
        // Recording it would turn every older booking or message into "new" for the listener.
        assertThat(SeenTracker.claimForPush(known = null, key = "m1")).isEqualTo(true to null)
    }

    @Test
    fun `push types match the backend notify types`() {
        assertThat(PushEvent.entries.map { it.wire })
            .containsExactly("booking_request", "booking_update", "message", "review")
    }
}
