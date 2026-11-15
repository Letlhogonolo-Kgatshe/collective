package com.collective.app.ui.components

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.collective.app.R
import com.collective.app.data.remote.UserMessages
import com.collective.app.data.repository.AuthRepository
import com.collective.app.data.repository.RideRepository
import com.collective.app.ui.auth.LoginViewModel
import com.collective.app.ui.profile.SLOT_CLASH_MESSAGE
import com.collective.app.util.PhoneError
import com.collective.app.util.SaPhoneNumbers

/**
 * The repositories and view models describe problems in plain English (it
 * keeps them easy to log and test). This turns those messages into the
 * user's language - English, Afrikaans or Setswana - at the moment they're
 * shown. A message it doesn't know is shown as it is.
 */
object ErrorMessages {

    private val exact: Map<String, Int> = mapOf(
        "Not signed in" to R.string.error_not_signed_in,
        "Price can't be negative" to R.string.error_price_negative,
        "That password isn't right" to R.string.error_wrong_password,
        AuthRepository.WRONG_CREDENTIALS to R.string.error_wrong_credentials,
        AuthRepository.SIGN_IN_FAILED to R.string.error_sign_in_failed,
        AuthRepository.EMAIL_IN_USE to R.string.error_email_in_use,
        AuthRepository.WEAK_PASSWORD to R.string.error_weak_password,
        AuthRepository.INVALID_EMAIL to R.string.error_invalid_email,
        "Google sign-in failed" to R.string.error_sign_in_failed,
        "Registration failed" to R.string.error_registration_failed,
        "Give the service a title" to R.string.error_service_title,
        "You need to be online to delete your account" to R.string.error_delete_offline,
        "You can't report yourself" to R.string.error_report_self,
        "You can't rate yourself" to R.string.error_rate_self,
        "You can't message yourself" to R.string.error_message_self,
        "You can't message this person" to R.string.error_message_blocked,
        "You can't block yourself" to R.string.error_block_self,
        "Type a message first" to R.string.error_message_empty,
        "A message can't be empty" to R.string.error_message_empty,
        "This ride is full" to R.string.error_ride_full,
        "This ride is full - decline the request or free up a seat" to R.string.error_ride_full_accept,
        "This account has no email address" to R.string.error_no_email,
        "That listing is no longer available" to R.string.error_not_found,
        "Service not found" to R.string.error_not_found,
        "Ride not found" to R.string.error_not_found,
        "User not found" to R.string.error_not_found,
        UserMessages.NOT_FOUND to R.string.error_not_found,
        UserMessages.NOT_ALLOWED to R.string.error_not_allowed,
        UserMessages.OFFLINE to R.string.error_offline,
        "Pick a time that hasn't passed yet" to R.string.error_time_passed,
        "Only the provider or driver can update this booking" to R.string.error_not_provider,
        "Offer at least one seat" to R.string.error_seats,
        "A rating must be between 1 and 5 stars" to R.string.error_rating_range,
        "Confirm with the same account you're signed in with" to R.string.error_wrong_account,
        "Choose a reason" to R.string.error_choose_reason,
        "Couldn't finish deleting your account - please try again" to R.string.error_delete_failed,
        "Couldn't check your password" to R.string.error_password_check,
        "Couldn't send the reset email" to R.string.error_reset_email,
        "Booking failed" to R.string.error_booking_failed,
        "Enter your email and password" to R.string.error_email_password,
        "Enter your password" to R.string.error_enter_password,
        SLOT_CLASH_MESSAGE to R.string.error_slot_clash,
        RideRepository.NOT_VERIFIED_MESSAGE to R.string.error_not_verified,
        LoginViewModel.KEY_RESET_MESSAGE to R.string.error_fingerprint_reset,
        LoginViewModel.PASSWORD_CHANGED_MESSAGE to R.string.error_password_changed,
        SaPhoneNumbers.errorMessage(PhoneError.EMPTY) to R.string.error_phone_empty,
        SaPhoneNumbers.errorMessage(PhoneError.WRONG_LENGTH) to R.string.error_phone_length,
        SaPhoneNumbers.errorMessage(PhoneError.NOT_SOUTH_AFRICAN) to R.string.error_phone_not_sa,
        SaPhoneNumbers.errorMessage(PhoneError.NOT_A_MOBILE_PREFIX) to R.string.error_phone_prefix,
        SaPhoneNumbers.errorMessage(PhoneError.PLACEHOLDER_DIGITS) to R.string.error_phone_placeholder,
    )

    private val bookingTransition = Regex("^A \\w+ booking can't be marked \\w+$")

    /** The string to show for [message], or null when it isn't a known message. */
    @StringRes
    fun resFor(message: String): Int? {
        exact[message]?.let { return it }
        return when {
            message.startsWith("Messages can be at most") -> R.string.error_message_too_long
            message.startsWith("Keep the review under") -> R.string.error_review_too_long
            bookingTransition.matches(message) -> R.string.error_booking_transition
            message.startsWith("Failed to load") || message.startsWith("Could not load") -> R.string.error_load_failed
            message.startsWith("Failed to") || message.startsWith("Couldn't") -> R.string.error_action_failed
            else -> null
        }
    }
}

/** [message] in the user's language (see [ErrorMessages]). */
@Composable
fun localizedError(message: String): String =
    ErrorMessages.resFor(message)?.let { stringResource(it) } ?: message
