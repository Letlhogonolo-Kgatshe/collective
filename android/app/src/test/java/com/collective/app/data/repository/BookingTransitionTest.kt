package com.collective.app.data.repository

import com.collective.app.data.repository.BookingRepository.Companion.STATUS_ACCEPTED
import com.collective.app.data.repository.BookingRepository.Companion.STATUS_COMPLETED
import com.collective.app.data.repository.BookingRepository.Companion.STATUS_DECLINED
import com.collective.app.data.repository.BookingRepository.Companion.STATUS_PENDING
import com.collective.app.data.repository.BookingRepository.Companion.isValidTransition
import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** The booking lifecycle - the same transitions validTransition() in firestore.rules allows. */
class BookingTransitionTest {

    @Test
    fun `a pending booking can be accepted or declined`() {
        assertThat(isValidTransition(STATUS_PENDING, STATUS_ACCEPTED)).isTrue()
        assertThat(isValidTransition(STATUS_PENDING, STATUS_DECLINED)).isTrue()
    }

    @Test
    fun `only an accepted booking can be completed`() {
        assertThat(isValidTransition(STATUS_ACCEPTED, STATUS_COMPLETED)).isTrue()
        assertThat(isValidTransition(STATUS_PENDING, STATUS_COMPLETED)).isFalse()
        assertThat(isValidTransition(STATUS_DECLINED, STATUS_COMPLETED)).isFalse()
    }

    @Test
    fun `finished bookings can't be reopened`() {
        assertThat(isValidTransition(STATUS_COMPLETED, STATUS_PENDING)).isFalse()
        assertThat(isValidTransition(STATUS_DECLINED, STATUS_ACCEPTED)).isFalse()
        assertThat(isValidTransition(STATUS_ACCEPTED, STATUS_PENDING)).isFalse()
    }
}
