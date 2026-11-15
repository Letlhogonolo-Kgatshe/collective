package com.collective.app.util

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeParseException

/**
 * When a departure reminder should go off. A one-off trip and a booked
 * service slot have one departure; a carpool departs on each of its days, so
 * its next reminder is always the next running day still ahead of us.
 */
object ReminderTimes {
    /** How far ahead a carpool's next day is looked for (two weeks covers any set of days). */
    private const val CARPOOL_SEARCH_DAYS = 14L

    /** A one-off departure, if its reminder ([leadMinutes] before) is still in the future. */
    fun oneOff(departure: LocalDateTime, now: LocalDateTime, leadMinutes: Int): LocalDateTime? =
        departure.takeIf { leadMinutes > 0 && it.minusMinutes(leadMinutes.toLong()).isAfter(now) }

    /** A trip's "2026-10-10" + "17:00", or null if either is malformed. */
    fun tripDeparture(date: String, time: String): LocalDateTime? {
        val at = parseTime(time) ?: return null
        return try {
            LocalDateTime.of(LocalDate.parse(date), at)
        } catch (e: DateTimeParseException) {
            null
        }
    }

    /**
     * The next carpool departure whose reminder is still ahead: the first of
     * [days] ("MON".."SUN"; empty = weekdays) on or after [startDate], at [time].
     */
    fun nextCarpool(
        days: List<String>,
        time: String,
        now: LocalDateTime,
        leadMinutes: Int,
        startDate: LocalDate? = null,
    ): LocalDateTime? {
        if (leadMinutes <= 0) return null
        val at = parseTime(time) ?: return null
        val runningDays = RideSchedule.normalizeDays(days).ifEmpty { RideSchedule.WEEKDAYS }
        val firstDay = listOfNotNull(now.toLocalDate(), startDate).max()
        for (offset in 0..CARPOOL_SEARCH_DAYS) {
            val day = firstDay.plusDays(offset)
            if (RideSchedule.WEEK[day.dayOfWeek.value - 1] !in runningDays) continue
            val departure = LocalDateTime.of(day, at)
            if (departure.minusMinutes(leadMinutes.toLong()).isAfter(now)) return departure
        }
        return null
    }

    /** "07:30" -> 07:30; null for anything else. */
    fun parseTime(time: String): LocalTime? = try {
        LocalTime.parse(time.trim())
    } catch (e: DateTimeParseException) {
        null
    }
}
