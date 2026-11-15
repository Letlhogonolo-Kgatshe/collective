package com.collective.app.data.repository

import com.collective.app.data.remote.dto.PhotonFeature
import com.collective.app.data.remote.dto.PhotonGeometry
import com.collective.app.data.remote.dto.PhotonProperties
import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** Address search results: each suggestion says what the place is and where it is. */
class LocationSuggestionsTest {

    private fun feature(
        name: String? = null,
        street: String? = null,
        number: String? = null,
        district: String? = null,
        city: String? = "Cape Town",
        coords: List<Double> = listOf(18.46, -33.98),
    ) = PhotonFeature(
        geometry = PhotonGeometry(coords),
        properties = PhotonProperties(
            name = name, city = city, country = "South Africa", state = "Western Cape",
            street = street, housenumber = number, district = district,
        ),
    )

    @Test
    fun `a named place shows its name, with the suburb and town underneath`() {
        val s = LocationRepository.toSuggestions(listOf(feature(name = "Cavendish Square", district = "Claremont"))).single()
        assertThat(s.name).isEqualTo("Cavendish Square")
        assertThat(s.fullAddress).isEqualTo("Claremont, Cape Town")
        assertThat(s.latLng.latitude).isEqualTo(-33.98) // Photon gives [lon, lat]
    }

    @Test
    fun `a bare street address uses the street as its name`() {
        val s = LocationRepository.toSuggestions(listOf(feature(street = "Main Road", number = "12", district = "Rondebosch"))).single()
        assertThat(s.name).isEqualTo("Main Road 12")
        assertThat(s.fullAddress).isEqualTo("Rondebosch, Cape Town")
    }

    @Test
    fun `duplicates and results with no usable name are dropped`() {
        val list = LocationRepository.toSuggestions(
            listOf(
                feature(name = "UCT", district = "Rondebosch"),
                feature(name = "UCT", district = "Rondebosch", coords = listOf(18.461, -33.957)),
                feature(),
                feature(name = "Broken", coords = listOf(18.4)),
            )
        )
        assertThat(list.map { it.name }).containsExactly("UCT")
    }
}
