package com.collective.app.util

import com.collective.app.data.model.User
import com.collective.app.data.model.Vehicle
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.LocalDate

/** Verified drivers (badge validity, plate format, the application form) and service time-slot clashes. */
class DriverVerificationTest {

    private val today = LocalDate.of(2026, 10, 5)

    @Test
    fun `the badge needs an in-person approval and a licence that hasn't expired`() {
        val verified = User(driverStatus = DriverVerification.VERIFIED, licenceExpiry = "2028-01-31")
        assertThat(DriverVerification.isVerified(verified, today)).isTrue()
        assertThat(DriverVerification.isVerified(verified.copy(licenceExpiry = "2026-10-04"), today)).isFalse()
        assertThat(DriverVerification.isVerified(verified.copy(driverStatus = DriverVerification.PENDING), today)).isFalse()
        assertThat(DriverVerification.isVerified(verified.copy(licenceExpiry = "not a date"), today)).isFalse()
    }

    @Test
    fun `plates are normalised and checked for shape`() {
        assertThat(DriverVerification.normalizePlate("  ca   123-456 ")).isEqualTo("CA 123-456")
        assertThat(DriverVerification.isValidPlate("CA 123-456")).isTrue()
        assertThat(DriverVerification.isValidPlate("ABC 123 GP")).isTrue()
        assertThat(DriverVerification.isValidPlate("THABO WP")).isTrue()
        assertThat(DriverVerification.isValidPlate("C")).isFalse()
        assertThat(DriverVerification.isValidPlate("CA 123/456")).isFalse()
        assertThat(DriverVerification.isValidPlate("ABCDEFGHIJK 12")).isFalse()
    }

    @Test
    fun `the application form needs a car, a plate and a licence that is still valid`() {
        val ok = DriverVerification.validate("VW", "Polo", "White", "CA 123-456", today.plusYears(2), today)
        assertThat(ok).isNull()
        assertThat(DriverVerification.validate("", "Polo", "White", "CA 123-456", today.plusYears(2), today)).isNotNull()
        assertThat(DriverVerification.validate("VW", "Polo", "White", "?", today.plusYears(2), today)).isNotNull()
        assertThat(DriverVerification.validate("VW", "Polo", "White", "CA 123-456", null, today)).isNotNull()
        assertThat(DriverVerification.validate("VW", "Polo", "White", "CA 123-456", today.minusDays(1), today)).isNotNull()
    }

    @Test
    fun `ride cards describe the car as colour make model and plate`() {
        assertThat(Vehicle("VW", "Polo", "White", "CA 123-456").description).isEqualTo("White VW Polo · CA 123-456")
    }

    @Test
    fun `slots less than an hour apart clash`() {
        val two = 1_000_000_000L
        assertThat(BookingSlots.clashes(two, listOf(two + 30 * 60_000L))).isTrue()
        assertThat(BookingSlots.clashes(two, listOf(two + 60 * 60_000L))).isFalse()
        assertThat(BookingSlots.clashes(two, emptyList())).isFalse()
    }

    @Test
    fun `a revoked driver loses the badge, whatever their licence date`() {
        val revoked = User(driverStatus = DriverVerification.REVOKED, licenceExpiry = "2099-01-01")
        assertThat(DriverVerification.isVerified(revoked)).isFalse()
    }
}
