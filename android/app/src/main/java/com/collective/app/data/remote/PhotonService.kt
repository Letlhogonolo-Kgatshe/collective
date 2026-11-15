package com.collective.app.data.remote

import com.collective.app.data.remote.dto.PhotonResponse
import retrofit2.http.GET
import retrofit2.http.Query

/**
 * Address search for the Transport screen: Photon, a free geocoder built on
 * OpenStreetMap data, so no API key is needed.
 * Reference: https://photon.komoot.io/
 */
interface PhotonService {
    @GET("api/")
    suspend fun search(
        @Query("q") query: String,
        @Query("lat") lat: Double? = null,
        @Query("lon") lon: Double? = null,
        @Query("location_bias_scale") bias: Double? = null,
        @Query("limit") limit: Int = 8,
        // minLon,minLat,maxLon,maxLat - keeps results inside the area the app serves.
        @Query("bbox") bbox: String? = null,
        @Query("lang") lang: String = "en",
    ): PhotonResponse
}
