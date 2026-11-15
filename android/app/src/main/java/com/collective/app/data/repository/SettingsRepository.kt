package com.collective.app.data.repository

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** The kinds of alert a user can switch on or off separately (Settings -> Notifications). */
enum class NotificationType { BOOKING_REQUESTS, BOOKING_UPDATES, MESSAGES, REVIEWS }

data class EmergencyContact(val name: String, val phoneE164: String)

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "collective_settings")

/**
 * App preferences that belong to this device rather than the account: the
 * theme and the ride search radius. (Language is stored by the OS through
 * AppCompatDelegate's per-app locales instead.)
 *
 * Reference: https://developer.android.com/topic/libraries/architecture/datastore
 */
@Singleton
class SettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    val themeMode: Flow<ThemeMode> = context.settingsStore.data.map { prefs ->
        prefs[THEME_KEY]?.let { stored -> ThemeMode.entries.firstOrNull { it.name == stored } } ?: ThemeMode.SYSTEM
    }

    /** How close a ride's pickup/drop-off must be to a picked place to match (Transport search). */
    val rideRadiusKm: Flow<Int> = context.settingsStore.data.map { prefs ->
        prefs[RADIUS_KEY]?.takeIf { it in RIDE_RADIUS_OPTIONS } ?: DEFAULT_RIDE_RADIUS_KM
    }

    /** Settings -> Notifications -> "Ride full" alerts for rides this user offers. */
    val rideFullAlerts: Flow<Boolean> = context.settingsStore.data.map { prefs -> prefs[RIDE_ALERTS_KEY] ?: true }

    suspend fun setRideFullAlerts(enabled: Boolean) {
        context.settingsStore.edit { it[RIDE_ALERTS_KEY] = enabled }
        Log.i(TAG, "Ride-full alerts ${if (enabled) "on" else "off"}")
    }

    /**
     * The user's rides that were already full last time we looked - so each
     * ride alerts once when it fills, not on every app start. Null until the
     * first look (which records a baseline without alerting).
     */
    suspend fun knownFullRides(userId: String): Set<String>? =
        context.settingsStore.data.first()[fullRidesKey(userId)]

    suspend fun setKnownFullRides(userId: String, rideIds: Set<String>) {
        context.settingsStore.edit { it[fullRidesKey(userId)] = rideIds }
    }

    private fun fullRidesKey(userId: String) = stringSetPreferencesKey("full_rides_$userId")

    /** Settings -> Notifications: one switch per kind of alert (all on by default). */
    fun notificationEnabled(type: NotificationType): Flow<Boolean> =
        context.settingsStore.data.map { prefs -> prefs[notificationKey(type)] ?: true }

    suspend fun setNotificationEnabled(type: NotificationType, enabled: Boolean) {
        context.settingsStore.edit { it[notificationKey(type)] = enabled }
        Log.i(TAG, "${type.name} notifications ${if (enabled) "on" else "off"}")
    }

    private fun notificationKey(type: NotificationType) = booleanPreferencesKey("notify_${type.name.lowercase()}")

    /** How long before a ride or booked slot the departure reminder comes; 0 = no reminders. */
    val reminderLeadMinutes: Flow<Int> = context.settingsStore.data.map { prefs ->
        prefs[REMINDER_LEAD_KEY]?.takeIf { it in REMINDER_LEAD_OPTIONS } ?: DEFAULT_REMINDER_LEAD_MINUTES
    }

    suspend fun setReminderLeadMinutes(minutes: Int) {
        if (minutes !in REMINDER_LEAD_OPTIONS) return
        context.settingsStore.edit { it[REMINDER_LEAD_KEY] = minutes }
        Log.i(TAG, "Departure reminders: ${if (minutes == 0) "off" else "$minutes min before"}")
    }

    /**
     * What a notification listener had already seen last time (booking ids,
     * "id|status" pairs, message ids...), per user and kind - so each event
     * notifies once, not again on every app start. Null before the first look.
     */
    suspend fun seenKeys(userId: String, channel: String): Set<String>? =
        context.settingsStore.data.first()[seenKey(userId, channel)]

    suspend fun setSeenKeys(userId: String, channel: String, keys: Set<String>) {
        context.settingsStore.edit { it[seenKey(userId, channel)] = keys }
    }

    private fun seenKey(userId: String, channel: String) = stringSetPreferencesKey("seen_${channel}_$userId")

    /**
     * Who the SOS button texts. Kept on this phone only (never uploaded), as
     * it's someone else's personal number.
     */
    val emergencyContact: Flow<EmergencyContact?> = context.settingsStore.data.map { prefs ->
        val phone = prefs[EMERGENCY_PHONE_KEY]
        if (phone.isNullOrBlank()) null else EmergencyContact(prefs[EMERGENCY_NAME_KEY].orEmpty(), phone)
    }

    suspend fun setEmergencyContact(contact: EmergencyContact?) {
        context.settingsStore.edit {
            if (contact == null) {
                it.remove(EMERGENCY_NAME_KEY)
                it.remove(EMERGENCY_PHONE_KEY)
            } else {
                it[EMERGENCY_NAME_KEY] = contact.name
                it[EMERGENCY_PHONE_KEY] = contact.phoneE164
            }
        }
        Log.i(TAG, "Emergency contact ${if (contact == null) "removed" else "saved"}")
    }

    /** Settings -> Account -> Unlock with fingerprint or face. */
    val biometricLock: Flow<Boolean> = context.settingsStore.data.map { prefs -> prefs[BIOMETRIC_KEY] ?: false }

    suspend fun setBiometricLock(enabled: Boolean) {
        context.settingsStore.edit { it[BIOMETRIC_KEY] = enabled }
        Log.i(TAG, "Biometric unlock ${if (enabled) "on" else "off"}")
    }

    /** The clasping-hands animation has played once on this phone; later launches go straight in. */
    suspend fun introAnimationSeen(): Boolean = context.settingsStore.data.first()[INTRO_ANIMATION_KEY] ?: false

    suspend fun setIntroAnimationSeen() {
        context.settingsStore.edit { it[INTRO_ANIMATION_KEY] = true }
    }

    /** False until the first-run introduction has been finished or skipped. */
    val onboardingDone: Flow<Boolean> = context.settingsStore.data.map { prefs -> prefs[ONBOARDING_KEY] ?: false }

    suspend fun setOnboardingDone(done: Boolean) {
        context.settingsStore.edit { it[ONBOARDING_KEY] = done }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.settingsStore.edit { it[THEME_KEY] = mode.name }
        Log.i(TAG, "Theme set to $mode")
    }

    suspend fun setRideRadiusKm(km: Int) {
        if (km !in RIDE_RADIUS_OPTIONS) return
        context.settingsStore.edit { it[RADIUS_KEY] = km }
        Log.i(TAG, "Ride search radius set to $km km")
    }

    companion object {
        private const val TAG = "SettingsRepository"
        private val THEME_KEY = stringPreferencesKey("theme_mode")
        private val RADIUS_KEY = intPreferencesKey("ride_radius_km")
        private val RIDE_ALERTS_KEY = booleanPreferencesKey("ride_full_alerts")
        private val BIOMETRIC_KEY = booleanPreferencesKey("biometric_lock")
        private val ONBOARDING_KEY = booleanPreferencesKey("onboarding_done")
        private val INTRO_ANIMATION_KEY = booleanPreferencesKey("intro_animation_seen")
        private val EMERGENCY_NAME_KEY = stringPreferencesKey("emergency_contact_name")
        private val EMERGENCY_PHONE_KEY = stringPreferencesKey("emergency_contact_phone")
        private val REMINDER_LEAD_KEY = intPreferencesKey("reminder_lead_minutes")
        const val DEFAULT_REMINDER_LEAD_MINUTES = 60
        /** 0 = off. */
        val REMINDER_LEAD_OPTIONS = listOf(0, 30, 60, 120)
        const val DEFAULT_RIDE_RADIUS_KM = 5
        val RIDE_RADIUS_OPTIONS = listOf(2, 5, 10, 20)
    }
}
