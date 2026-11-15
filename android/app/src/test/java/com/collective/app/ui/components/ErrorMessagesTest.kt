package com.collective.app.ui.components

import com.collective.app.R
import com.collective.app.data.remote.UserMessages
import com.collective.app.data.repository.RideRepository
import com.collective.app.util.PhoneError
import com.collective.app.util.SaPhoneNumbers
import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** Messages from the data layer get a translated string; anything unknown is shown as it is. */
class ErrorMessagesTest {

    @Test
    fun `known messages map to their own string`() {
        assertThat(ErrorMessages.resFor("This ride is full")).isEqualTo(R.string.error_ride_full)
        assertThat(ErrorMessages.resFor(RideRepository.NOT_VERIFIED_MESSAGE)).isEqualTo(R.string.error_not_verified)
        assertThat(ErrorMessages.resFor(SaPhoneNumbers.errorMessage(PhoneError.WRONG_LENGTH))).isEqualTo(R.string.error_phone_length)
    }

    @Test
    fun `the permission error is about the user, not the Firebase console`() {
        assertThat(UserMessages.NOT_ALLOWED).doesNotContain("firestore.rules")
        assertThat(ErrorMessages.resFor(UserMessages.NOT_ALLOWED)).isEqualTo(R.string.error_not_allowed)
    }

    @Test
    fun `generic failures get the load or action message`() {
        assertThat(ErrorMessages.resFor("Failed to load rides")).isEqualTo(R.string.error_load_failed)
        assertThat(ErrorMessages.resFor("Failed to send message")).isEqualTo(R.string.error_action_failed)
        assertThat(ErrorMessages.resFor("Couldn't send the reset email")).isEqualTo(R.string.error_reset_email)
    }

    @Test
    fun `messages with numbers in them still match`() {
        assertThat(ErrorMessages.resFor("Messages can be at most 2000 characters")).isEqualTo(R.string.error_message_too_long)
        assertThat(ErrorMessages.resFor("A pending booking can't be marked completed")).isEqualTo(R.string.error_booking_transition)
    }

    @Test
    fun `an unknown message is left alone`() {
        assertThat(ErrorMessages.resFor("Something brand new")).isNull()
    }
}
