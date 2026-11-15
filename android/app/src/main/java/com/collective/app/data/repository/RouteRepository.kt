package com.collective.app.data.repository

import android.util.Log
import com.collective.app.data.model.LatLng
import com.collective.app.data.model.RoadRoute
import com.collective.app.data.remote.OsrmService
import com.collective.app.data.remote.dto.OsrmResponse
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

/**
 * Real road routes for the Transport map (custom feature), from OSRM.
 * Results are cached per From/To pair, so panning the map or switching
 * tabs never asks again; if OSRM is slow or down, the map gets the straight
 * line and an estimate instead of an error.
 *
 * Reference: https://project-osrm.org/docs/v5.24.0/api/
 */
@Singleton
class RouteRepository @Inject constructor(
    private val osrmService: OsrmService,
) {
    private val cache = mutableMapOf<String, RoadRoute>()

    suspend fun route(from: LatLng, to: LatLng): RoadRoute {
        val key = cacheKey(from, to)
        cache[key]?.let { return it }
        val road = try {
            withTimeoutOrNull(TIMEOUT_MS) { toRoute(osrmService.route(coordinates(from, to))) }
        } catch (e: Exception) {
            Log.w(TAG, "OSRM route failed: ${e.message}")
            null
        }
        if (road == null) {
            Log.i(TAG, "No road route - showing the straight line")
            return RoadRoute.straightLine(from, to)
        }
        Log.d(TAG, "Road route: ${road.summary} (${road.points.size} points)")
        cache[key] = road
        return road
    }

    companion object {
        private const val TAG = "RouteRepository"
        private const val TIMEOUT_MS = 8_000L

        /** "18.4612,-33.9577;18.4241,-33.9249" - OSRM wants lon,lat. */
        fun coordinates(from: LatLng, to: LatLng): String =
            String.format(Locale.US, "%.6f,%.6f;%.6f,%.6f", from.longitude, from.latitude, to.longitude, to.latitude)

        /** Rounded to ~100 m, so a nudged pin reuses the same route. */
        fun cacheKey(from: LatLng, to: LatLng): String =
            String.format(Locale.US, "%.3f,%.3f>%.3f,%.3f", from.latitude, from.longitude, to.latitude, to.longitude)

        /** OSRM's answer -> a route, or null when it found none. */
        fun toRoute(response: OsrmResponse): RoadRoute? {
            if (response.code != "Ok") return null
            val best = response.routes?.firstOrNull() ?: return null
            val points = best.geometry?.coordinates.orEmpty()
                .filter { it.size >= 2 }
                .map { LatLng(latitude = it[1], longitude = it[0]) }
            if (points.size < 2) return null
            return RoadRoute(
                points = points,
                distanceKm = best.distance / 1000.0,
                durationMin = (best.duration / 60.0).roundToInt().coerceAtLeast(1),
            )
        }
    }
}
