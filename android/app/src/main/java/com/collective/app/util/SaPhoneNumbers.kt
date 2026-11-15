package com.collective.app.util

/** South African mobile networks, by the number ranges ICASA allocated to them. */
enum class MobileNetwork(val displayName: String) {
    VODACOM("Vodacom"),
    MTN("MTN"),
    CELL_C("Cell C"),
    TELKOM("Telkom Mobile"),
}

sealed interface PhoneCheck {
    /** [e164] is the stored form, e.g. "+27821234567"; [national] the familiar "082 123 4567". */
    data class Valid(val e164: String, val national: String, val networks: List<MobileNetwork>) : PhoneCheck

    data class Invalid(val reason: PhoneError) : PhoneCheck
}

enum class PhoneError { EMPTY, WRONG_LENGTH, NOT_SOUTH_AFRICAN, NOT_A_MOBILE_PREFIX, PLACEHOLDER_DIGITS }

/**
 * The phone standard for Collective: South African **mobile** numbers only,
 * as students arrange lifts and services by phone/WhatsApp.
 *
 * Accepted ways of typing one: `082 123 4567`, `0821234567`, `+27 82 123 4567`,
 * `27821234567`. Every number is stored as E.164 (`+27821234567`).
 *
 * A number is a valid mobile number when its 3-digit prefix (after the 0)
 * belongs to a mobile network's allocation:
 *   Vodacom 060, 064, 066, 071, 072, 076, 079, 082
 *   MTN     060, 063, 073, 078, 083
 *   Cell C  061, 062, 065, 074, 084
 *   Telkom  061, 067, 068, 081
 * 060 and 061 are shared between two networks. Anything else - landlines
 * (021, 011…), toll-free/shared-cost (080, 086), VoIP (087) and unallocated
 * ranges like 088 - is refused. Since number portability (2006) a number may
 * have moved network, so the network shown is the one it was issued by.
 *
 * firestore.rules repeats the prefix check (validPhone) so a number that
 * skips the app can't be stored either.
 */
object SaPhoneNumbers {

    private val NETWORKS_BY_PREFIX: Map<String, List<MobileNetwork>> = buildMap {
        fun add(network: MobileNetwork, vararg prefixes: String) =
            prefixes.forEach { put(it, (get(it) ?: emptyList()) + network) }
        add(MobileNetwork.VODACOM, "60", "64", "66", "71", "72", "76", "79", "82")
        add(MobileNetwork.MTN, "60", "63", "73", "78", "83")
        add(MobileNetwork.CELL_C, "61", "62", "65", "74", "84")
        add(MobileNetwork.TELKOM, "61", "67", "68", "81")
    }

    /** Mobile prefixes as they appear after the country code ("82"), or after the trunk 0 ("082"). */
    val MOBILE_PREFIXES: Set<String> get() = NETWORKS_BY_PREFIX.keys

    /**
     * Keeps only what can be part of a phone number - digits, plus a leading
     * "+" - so letters and symbols can't even be typed. Also caps the length.
     */
    fun sanitizeInput(raw: String): String {
        val plus = raw.trimStart().startsWith("+")
        // The longest valid form is 27 + 9 digits.
        val digits = raw.filter { it.isDigit() }.take(11)
        return if (plus) "+$digits" else digits
    }

    fun check(input: String): PhoneCheck {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return PhoneCheck.Invalid(PhoneError.EMPTY)
        val digits = trimmed.filter { it.isDigit() }

        // Reduce every accepted format to the 9 digits after +27 / 0.
        val subscriber = when {
            trimmed.startsWith("+") ->
                if (digits.startsWith("27")) digits.drop(2) else return PhoneCheck.Invalid(PhoneError.NOT_SOUTH_AFRICAN)
            digits.startsWith("27") && digits.length == 11 -> digits.drop(2)
            digits.startsWith("0") -> digits.drop(1)
            else -> return PhoneCheck.Invalid(
                if (digits.length == 10 || digits.length == 9) PhoneError.NOT_SOUTH_AFRICAN else PhoneError.WRONG_LENGTH
            )
        }
        if (subscriber.length != 9) return PhoneCheck.Invalid(PhoneError.WRONG_LENGTH)

        val networks = NETWORKS_BY_PREFIX[subscriber.take(2)]
            ?: return PhoneCheck.Invalid(PhoneError.NOT_A_MOBILE_PREFIX)
        // "082 000 0000", "083 111 1111": a prefix followed by one repeated digit is a placeholder, not a number.
        if (subscriber.drop(2).toSet().size == 1) return PhoneCheck.Invalid(PhoneError.PLACEHOLDER_DIGITS)

        val national = "0${subscriber.take(2)} ${subscriber.substring(2, 5)} ${subscriber.substring(5)}"
        return PhoneCheck.Valid(e164 = "+27$subscriber", national = national, networks = networks)
    }

    fun isValid(input: String): Boolean = check(input) is PhoneCheck.Valid

    /** User-facing reason, in English (ViewModels surface it as their error message). */
    fun errorMessage(error: PhoneError): String = when (error) {
        PhoneError.EMPTY -> "Enter your cellphone number"
        PhoneError.WRONG_LENGTH -> "A cellphone number has 10 digits, e.g. 082 123 4567"
        PhoneError.NOT_SOUTH_AFRICAN -> "Enter a South African number (starting with 0 or +27)"
        PhoneError.NOT_A_MOBILE_PREFIX ->
            "That isn't a Vodacom, MTN, Cell C or Telkom cellphone number - check the first three digits (e.g. 082, 073, 084, 081)"
        PhoneError.PLACEHOLDER_DIGITS -> "That doesn't look like a real number"
    }
}
