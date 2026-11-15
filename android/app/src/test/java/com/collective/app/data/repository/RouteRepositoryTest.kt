package com.collective.app.data.repository

import com.collective.app.data.model.LatLng
import com.collective.app.data.model.RoadRoute
import com.collective.app.data.remote.OsrmService
import com.collective.app.data.remote.dto.OsrmGeometry
import com.collective.app.data.remote.dto.OsrmResponse
import com.collective.app.data.remote.dto.OsrmRoute
import com.google.common.truth.Truth.assertThat
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.io.IOException

/** Road routes from OSRM: parsing, the straight-line fallback, and the cache. */
class RouteRepositoryTest {

    private val uct = LatLng(-33.9577, 18.4612)
    private val waterfront = LatLng(-33.9036, 18.4216)

    private val okResponse = OsrmResponse(
        code = "Ok",
        routes = listOf(
            OsrmRoute(
                distance = 9_140.0,
                duration = 1_010.0,
                geometry = OsrmGeometry(listOf(listOf(18.4612, -33.9577), listOf(18.44, -33.93), listOf(18.4216, -33.9036))),
            ),
        ),
    )

    @Test
    fun `OSRM's lon,lat pairs become our points, with km and minutes`() {
        val route = RouteRepository.toRoute(okResponse)!!
        assertThat(route.points.first()).isEqualTo(uct)
        assertThat(route.points).hasSize(3)
        assertThat(route.distanceKm).isWithin(0.001).of(9.14)
        assertThat(route.durationMin).isEqualTo(17)
        assertThat(route.summary).isEqualTo("%.1f km · 17 min".format(9.14))
    }

    @Test
    fun `no route found means no route`() {
        assertThat(RouteRepository.toRoute(OsrmResponse(code = "NoRoute", routes = emptyList()))).isNull()
    }

    @Test
    fun `coordinates are sent lon,lat in OSRM's order`() {
        assertThat(RouteRepository.coordinates(uct, waterfront)).isEqualTo("18.461200,-33.957700;18.421600,-33.903600")
    }

    @Test
    fun `when OSRM is down, the map gets the straight line and an estimate`() = runTest {
        val service = mockk<OsrmService>()
        coEvery { service.route(any(), any(), any()) } throws IOException("offline")
        val route = RouteRepository(service).route(uct, waterfront)
        assertThat(route.isEstimate).isTrue()
        assertThat(route.points).containsExactly(uct, waterfront).inOrder()
        assertThat(route.summary).startsWith("~")
    }

    @Test
    fun `the same trip is only asked for once`() = runTest {
        val service = mockk<OsrmService>()
        coEvery { service.route(any(), any(), any()) } returns okResponse
        val repository = RouteRepository(service)
        repository.route(uct, waterfront)
        repository.route(uct, waterfront)
        coVerify(exactly = 1) { service.route(any(), any(), any()) }
    }

    @Test
    fun `long trips show whole kilometres and hours`() {
        val trip = RoadRoute(points = emptyList(), distanceKm = 52.6, durationMin = 75)
        assertThat(trip.summary).isEqualTo("53 km · 1 h 15 min")
    }
}
