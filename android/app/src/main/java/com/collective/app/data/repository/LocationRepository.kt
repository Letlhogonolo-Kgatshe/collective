package com.collective.app.data.repository

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.collective.app.data.model.LatLng
import com.collective.app.data.model.LocationSuggestion
import com.collective.app.data.remote.PhotonService
import com.collective.app.data.remote.dto.PhotonFeature
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LocationRepository @Inject constructor(
    private val photonService: PhotonService,
    @ApplicationContext private val context: Context,
) {
    companion object {
        private const val TAG = "LocationRepository"
        private const val LAT_CAPE_TOWN = -33.9249
        private const val LON_CAPE_TOWN = 18.4241
        private const val BIAS_SCALE = 0.6 // Bias results towards Cape Town
        private const val MIN_QUERY_LENGTH = 3 // Avoid firing a search per keystroke on very short input

        /**
         * Western Cape (minLon,minLat,maxLon,maxLat). Without it, "Cavendish"
         * or "Claremont" came back as places in the UK and US first.
         */
        private const val WESTERN_CAPE_BBOX = "17.6,-35.0,24.3,-30.3"

        /**
         * Photon results -> suggestions. The name is what the place is called
         * ("Cavendish Square"); the address line says where it is (street,
         * suburb, town) - it used to repeat only "Cape Town, Western Cape,
         * South Africa", so different places looked identical. Duplicates
         * (same name and area) are dropped.
         */
        fun toSuggestions(features: List<PhotonFeature>): List<LocationSuggestion> =
            features.mapNotNull { feature ->
                val coords = feature.geometry.coordinates
                if (coords.size < 2) return@mapNotNull null
                val props = feature.properties
                val street = listOfNotNull(props.street, props.housenumber).joinToString(" ").ifBlank { null }
                val name = props.name ?: street ?: return@mapNotNull null
                val area = listOfNotNull(
                    street.takeIf { it != name },
                    props.district ?: props.locality,
                    props.city ?: props.county,
                ).filter { it.isNotBlank() && it != name }.distinct().joinToString(", ")
                LocationSuggestion(name = name, latLng = LatLng(coords[1], coords[0]), fullAddress = area)
            }.distinctBy { it.name.lowercase() to it.fullAddress.lowercase() }

        /**
         * Used whenever the device's live location isn't available (permission
         * denied, location off, or no last-known fix yet): Varsity College's
         * Newlands campus, Cape Town.
         */
        val FALLBACK_LOCATION = LatLng(-33.9769, 18.4472)
    }

    fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    /** The device's last-known fix (GPS, falling back to network), or null if unavailable/not permitted. */
    fun getLastKnownLocation(): LatLng? {
        if (!hasLocationPermission()) return null
        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return null
        return listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            .filter { locationManager.isProviderEnabled(it) }
            .mapNotNull { provider ->
                try {
                    locationManager.getLastKnownLocation(provider)
                } catch (e: SecurityException) {
                    null
                }
            }
            .maxByOrNull { it.time }
            ?.let { LatLng(it.latitude, it.longitude) }
    }

    /** [getLastKnownLocation] with the Newlands/Varsity College fallback applied. */
    fun getCurrentOrFallbackLocation(): LatLng {
        val fix = getLastKnownLocation()
        if (fix == null) Log.d(TAG, "No device location available - using the Newlands campus fallback")
        return fix ?: FALLBACK_LOCATION
    }

    suspend fun searchLocations(query: String): List<LocationSuggestion> {
        if (query.isBlank() || query.trim().length < MIN_QUERY_LENGTH) return emptyList()
        return try {
            val response = photonService.search(
                query = query.trim(),
                lat = LAT_CAPE_TOWN,
                lon = LON_CAPE_TOWN,
                bias = BIAS_SCALE,
                bbox = WESTERN_CAPE_BBOX,
            )
            toSuggestions(response.features)
        } catch (e: Exception) {
            // Autocomplete is a convenience: a failed lookup just shows no suggestions.
            Log.w(TAG, "Photon location search failed for a ${query.length}-char query: ${e.javaClass.simpleName}")
            emptyList()
        }
    }
}
