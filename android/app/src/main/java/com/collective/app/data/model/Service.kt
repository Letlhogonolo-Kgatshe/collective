package com.collective.app.data.model

/** Mirrors the `services` Firestore collection / backend Service type. */
data class Service(
    val serviceId: String = "",
    val userId: String = "",
    val title: String = "",
    val description: String = "",
    val category: String = "other", // academic | tech | creative | errands | other
    val price: Double = 0.0,
    val availability: String = "",
    // Denormalised for convenient display on cards without an extra lookup -
    // populated client-side after fetching the owning user (see ServicesViewModel).
    val providerName: String? = null,
    val providerRating: Double? = null,
)
