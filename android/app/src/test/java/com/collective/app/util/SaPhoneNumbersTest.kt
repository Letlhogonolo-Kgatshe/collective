package com.collective.app.util

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** The SA cellphone standard: formats, network prefixes, and what's refused. */
class SaPhoneNumbersTest {

    private fun valid(input: String) = SaPhoneNumbers.check(input) as PhoneCheck.Valid
    private fun error(input: String) = (SaPhoneNumbers.check(input) as PhoneCheck.Invalid).reason

    @Test
    fun `every common way of typing a number gives the same E164 form`() {
        listOf("0821234567", "082 123 4567", "+27 82 123 4567", "+27821234567", "27821234567", "082-123-4567")
            .forEach { assertThat(valid(it).e164).isEqualTo("+27821234567") }
    }

    @Test
    fun `numbers are matched to the network that issued them`() {
        assertThat(valid("0821234567").networks).containsExactly(MobileNetwork.VODACOM)
        assertThat(valid("0831234567").networks).containsExactly(MobileNetwork.MTN)
        assertThat(valid("0841234567").networks).containsExactly(MobileNetwork.CELL_C)
        assertThat(valid("0811234567").networks).containsExactly(MobileNetwork.TELKOM)
        assertThat(valid("0601234567").networks).containsExactly(MobileNetwork.VODACOM, MobileNetwork.MTN)
    }

    @Test
    fun `0888888888 and other non-mobile ranges are refused`() {
        assertThat(error("0888888888")).isEqualTo(PhoneError.NOT_A_MOBILE_PREFIX)
        assertThat(error("0214567890")).isEqualTo(PhoneError.NOT_A_MOBILE_PREFIX) // Cape Town landline
        assertThat(error("0800123456")).isEqualTo(PhoneError.NOT_A_MOBILE_PREFIX) // toll-free
        assertThat(error("0871234567")).isEqualTo(PhoneError.NOT_A_MOBILE_PREFIX) // VoIP
        assertThat(error("0751234567")).isEqualTo(PhoneError.NOT_A_MOBILE_PREFIX) // unallocated
    }

    @Test
    fun `wrong lengths and foreign numbers are refused`() {
        assertThat(error("082123456")).isEqualTo(PhoneError.WRONG_LENGTH)
        assertThat(error("08212345678")).isEqualTo(PhoneError.WRONG_LENGTH)
        assertThat(error("+44 7911 123456")).isEqualTo(PhoneError.NOT_SOUTH_AFRICAN)
        assertThat(error("")).isEqualTo(PhoneError.EMPTY)
    }

    @Test
    fun `a valid prefix followed by one repeated digit is a placeholder`() {
        assertThat(error("0820000000")).isEqualTo(PhoneError.PLACEHOLDER_DIGITS)
        assertThat(error("0831111111")).isEqualTo(PhoneError.PLACEHOLDER_DIGITS)
    }

    @Test
    fun `typing keeps only digits and a leading plus, capped at a full number`() {
        assertThat(SaPhoneNumbers.sanitizeInput("08a2-12b3 4567")).isEqualTo("0821234567")
        assertThat(SaPhoneNumbers.sanitizeInput("+27 82 123 4567 999")).isEqualTo("+27821234567")
        assertThat(SaPhoneNumbers.sanitizeInput("hello")).isEmpty()
    }

    @Test
    fun `national format is the familiar spaced form`() {
        assertThat(valid("+27731234567").national).isEqualTo("073 123 4567")
    }
}
