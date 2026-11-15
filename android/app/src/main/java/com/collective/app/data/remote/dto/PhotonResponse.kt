package com.collective.app.data.remote.dto

import com.google.gson.annotations.SerializedName

data class PhotonResponse(
    @SerializedName("features") val features: List<PhotonFeature>
)

data class PhotonFeature(
    @SerializedName("geometry") val geometry: PhotonGeometry,
    @SerializedName("properties") val properties: PhotonProperties
)

data class PhotonGeometry(
    @SerializedName("coordinates") val coordinates: List<Double> // [lon, lat]
)

data class PhotonProperties(
    @SerializedName("name") val name: String?,
    @SerializedName("city") val city: String?,
    @SerializedName("country") val country: String?,
    @SerializedName("state") val state: String?,
    @SerializedName("street") val street: String?,
    @SerializedName("housenumber") val housenumber: String?,
    @SerializedName("district") val district: String? = null,
    @SerializedName("locality") val locality: String? = null,
    @SerializedName("county") val county: String? = null,
)
