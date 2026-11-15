package com.collective.app.util

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

/** When departure reminders go off: one-off trips and slots once, carpools on each running day. */
class ReminderTimesTest {

    // Monday 5 October 2026, 08:00.
    private val mondayMorning = LocalDateTime.of(2026, 10, 5, 8, 0)

    @Test
    fun `a one-off reminder is set while it is still ahead`() {
        val departure = LocalDateTime.of(2026, 10, 5, 17, 0)
        assertThat(ReminderTimes.oneOff(departure, mondayMorning, leadMinutes = 60)).isEqualTo(departure)
    }

    @Test
    fun `no reminder once the reminder time has passed, or when reminders are off`() {
        val soon = mondayMorning.plusMinutes(30)
        assertThat(ReminderTimes.oneOff(soon, mondayMorning, leadMinutes = 60)).isNull()
        assertThat(ReminderTimes.oneOff(soon.plusDays(1), mondayMorning, leadMinutes = 0)).isNull()
    }

    @Test
    fun `a trip's date and time combine, and junk is ignored`() {
        assertThat(ReminderTimes.tripDeparture("2026-10-10", "17:30")).isEqualTo(LocalDateTime.of(2026, 10, 10, 17, 30))
        assertThat(ReminderTimes.tripDeparture("10/10/2026", "17:30")).isNull()
        assertThat(ReminderTimes.tripDeparture("2026-10-10", "half five")).isNull()
    }

    @Test
    fun `a carpool reminds on its next running day`() {
        // Runs Mon/Wed at 07:30 - Monday's has passed (it's 08:00), so Wednesday.
        val next = ReminderTimes.nextCarpool(listOf("MON", "WED"), "07:30", mondayMorning, leadMinutes = 60)
        assertThat(next).isEqualTo(LocalDateTime.of(2026, 10, 7, 7, 30))
    }

    @Test
    fun `a carpool later today still reminds today`() {
        val next = ReminderTimes.nextCarpool(listOf("MON"), "17:00", mondayMorning, leadMinutes = 120)
        assertThat(next).isEqualTo(LocalDateTime.of(2026, 10, 5, 17, 0))
    }

    @Test
    fun `a carpool with no days set runs on weekdays, and not before it starts`() {
        val friday = LocalDateTime.of(2026, 10, 9, 18, 0)
        // Saturday and Sunday are skipped.
        assertThat(ReminderTimes.nextCarpool(emptyList(), "07:30", friday, leadMinutes = 30))
            .isEqualTo(LocalDateTime.of(2026, 10, 12, 7, 30))
        // Starts next Wednesday: nothing earlier.
        assertThat(ReminderTimes.nextCarpool(listOf("MON", "WED"), "07:30", mondayMorning, 30, LocalDate.of(2026, 10, 14)))
            .isEqualTo(LocalDateTime.of(2026, 10, 14, 7, 30))
    }
}
