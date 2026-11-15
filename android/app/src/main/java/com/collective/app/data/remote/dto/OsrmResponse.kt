package com.collective.app.data.remote.dto

import com.google.gson.annotations.SerializedName

data class OsrmResponse(
    @SerializedName("code") val code: String?,
    @SerializedName("routes") val routes: List<OsrmRoute>?,
)

data class OsrmRoute(
    /** Metres along the road. */
    @SerializedName("distance") val distance: Double,
    /** Seconds of driving, without live traffic. */
    @SerializedName("duration") val duration: Double,
    @SerializedName("geometry") val geometry: OsrmGeometry?,
)

data class OsrmGeometry(
    /** GeoJSON line: [lon, lat] pairs. */
    @SerializedName("coordinates") val coordinates: List<List<Double>>,
)
