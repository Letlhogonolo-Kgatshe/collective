package com.collective.app.util

import com.collective.app.data.model.Ride
import java.time.LocalDate
import java.time.format.DateTimeParseException

/**
 * The two kinds of ride on the Transport screen:
 *  - **Route** - a one-off trip on a set date ("Rondebosch → Waterfront,
 *    Fri 10 Oct, 17:00"); once that day has passed it has departed.
 *  - **Carpool** - a regular shared commute on set weekdays ("Every weekday,
 *    07:30"); it never departs.
 */
object RideSchedule {
    val WEEK = listOf("MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN")
    val WEEKDAYS = WEEK.take(5)

    fun isDeparted(ride: Ride, today: LocalDate = LocalDate.now()): Boolean {
        if (ride.isCarpool) return false
        return try {
            LocalDate.parse(ride.date).isBefore(today)
        } catch (e: DateTimeParseException) {
            false
        }
    }

    /** True on the day the ride happens: a trip's date, or one of a carpool's weekdays. */
    fun runsOn(ride: Ride, day: LocalDate = LocalDate.now()): Boolean =
        if (ride.isCarpool) {
            WEEK[day.dayOfWeek.value - 1] in ride.recurringDays
        } else {
            try {
                LocalDate.parse(ride.date) == day
            } catch (e: DateTimeParseException) {
                false
            }
        }

    /** Days in week order, unknown codes dropped. */
    fun normalizeDays(days: Collection<String>): List<String> = WEEK.filter { it in days }
}
