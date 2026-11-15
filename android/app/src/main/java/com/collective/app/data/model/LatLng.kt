package com.collective.app.data.model

import android.os.Parcelable
import kotlinx.parcelize.Parcelize
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

@Parcelize
data class LatLng(
    val latitude: Double,
    val longitude: Double
) : Parcelable {

    /** Great-circle distance to [other], in kilometres (haversine formula). */
    fun distanceKmTo(other: LatLng): Double {
        val earthRadiusKm = 6371.0
        val dLat = Math.toRadians(other.latitude - latitude)
        val dLon = Math.toRadians(other.longitude - longitude)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(latitude)) * cos(Math.toRadians(other.latitude)) *
            sin(dLon / 2) * sin(dLon / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return earthRadiusKm * c
    }
}
