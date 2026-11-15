package com.collective.app.data.model

data class LocationSuggestion(
    val name: String,
    val latLng: LatLng,
    val fullAddress: String
)
