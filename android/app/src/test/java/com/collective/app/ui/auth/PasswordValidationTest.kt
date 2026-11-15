package com.collective.app.ui.auth

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * Tests the POE's password policy (>= 8 chars, upper, lower, digit, symbol)
 * enforced by `isPasswordValid` in RegisterViewModel.kt. Deliberately does
 * NOT exercise `isEmailValid`/`RegisterViewModel.register()` here, since
 * those touch `android.util.Patterns`, which needs Robolectric/instrumentation
 * rather than a plain JVM unit test.
 */
class PasswordValidationTest {

    @Test
    fun `rejects passwords shorter than 8 characters`() {
        assertThat(isPasswordValid("Ab1!")).isFalse()
    }

    @Test
    fun `rejects passwords missing an uppercase letter`() {
        assertThat(isPasswordValid("lowercase1!")).isFalse()
    }

    @Test
    fun `rejects passwords missing a lowercase letter`() {
        assertThat(isPasswordValid("UPPERCASE1!")).isFalse()
    }

    @Test
    fun `rejects passwords missing a digit`() {
        assertThat(isPasswordValid("NoDigitsHere!")).isFalse()
    }

    @Test
    fun `rejects passwords missing a symbol`() {
        assertThat(isPasswordValid("NoSymbol123")).isFalse()
    }

    @Test
    fun `accepts a password satisfying every rule`() {
        assertThat(isPasswordValid("Collective1!")).isTrue()
    }
}
