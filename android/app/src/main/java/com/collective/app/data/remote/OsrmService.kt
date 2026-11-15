package com.collective.app.data.remote

import com.collective.app.data.remote.dto.OsrmResponse
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * OSRM - the free, open-source road router built on OpenStreetMap data (the
 * same map the Transport screen shows). No API key. The public server is a
 * demo service without an uptime guarantee, so callers always keep the
 * straight-line fallback.
 *
 * Reference: https://project-osrm.org/docs/v5.24.0/api/#route-service
 */
interface OsrmService {
    /** [coordinates] is "lon,lat;lon,lat" - OSRM's order, not ours. */
    @GET("route/v1/driving/{coordinates}")
    suspend fun route(
        @Path("coordinates", encoded = true) coordinates: String,
        @Query("overview") overview: String = "full",
        @Query("geometries") geometries: String = "geojson",
    ): OsrmResponse
}
