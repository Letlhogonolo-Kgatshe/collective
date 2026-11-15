package com.collective.app.data.model

import kotlin.math.roundToInt

/**
 * A driving route between two places: the road's shape for the map, and
 * how long and far it is. [isEstimate] means the road router couldn't be
 * reached, so it's a straight line with a distance-based guess instead.
 */
data class RoadRoute(
    val points: List<LatLng>,
    val distanceKm: Double,
    val durationMin: Int,
    val isEstimate: Boolean = false,
) {
    /** "12.4 km · 18 min" (an estimate gets a "~"). */
    val summary: String
        get() {
            val km = if (distanceKm < 10) "%.1f".format(distanceKm) else distanceKm.roundToInt().toString()
            val minutes = if (durationMin >= 60) "${durationMin / 60} h ${durationMin % 60} min" else "$durationMin min"
            return (if (isEstimate) "~" else "") + "$km km · $minutes"
        }

    companion object {
        /**
         * When OSRM is unreachable: the straight line, with the distance
         * stretched by 1.3 for real roads and an average city speed of 35 km/h.
         */
        fun straightLine(from: LatLng, to: LatLng): RoadRoute {
            val km = from.distanceKmTo(to) * ROAD_FACTOR
            return RoadRoute(
                points = listOf(from, to),
                distanceKm = km,
                durationMin = (km / CITY_SPEED_KMH * 60).roundToInt().coerceAtLeast(1),
                isEstimate = true,
            )
        }

        private const val ROAD_FACTOR = 1.3
        private const val CITY_SPEED_KMH = 35.0
    }
}
