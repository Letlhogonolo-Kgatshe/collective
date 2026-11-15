package com.collective.app.ui.services

import com.collective.app.MainDispatcherRule
import com.collective.app.data.model.Service
import com.collective.app.data.remote.dto.CreateServiceRequest
import com.collective.app.data.repository.ServiceRepository
import com.collective.app.data.repository.UserRepository
import com.collective.app.util.GamifiedAction
import com.collective.app.util.Resource
import com.google.common.truth.Truth.assertThat
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** Covers ServicesViewModel: Categorized search/filtering, plus the Gamification hook on service creation. */
class ServicesViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var serviceRepository: ServiceRepository
    private lateinit var userRepository: UserRepository

    private val sampleService = Service(
        serviceId = "s1",
        userId = "u1",
        title = "Maths tutoring",
        description = "Calculus help",
        category = "academic",
        price = 150.0,
        availability = "Evenings",
    )

    @Before
    fun setUp() {
        serviceRepository = mockk()
        userRepository = mockk(relaxed = true)
        coEvery { serviceRepository.refreshServices(any(), any()) } returns Resource.Success(listOf(sampleService))
        every { userRepository.currentUserId } returns "u1"
    }

    private fun buildViewModel() = ServicesViewModel(serviceRepository, userRepository)

    @Test
    fun `initial load populates services from the repository`() = runTest {
        val viewModel = buildViewModel()
        advanceUntilIdle()

        assertThat(viewModel.uiState.value.services).containsExactly(sampleService)
        assertThat(viewModel.uiState.value.isLoading).isFalse()
    }

    @Test
    fun `selecting a category refreshes with that category`() = runTest {
        val viewModel = buildViewModel()
        advanceUntilIdle()

        viewModel.onCategorySelected("tech")
        advanceUntilIdle()

        assertThat(viewModel.uiState.value.selectedCategory).isEqualTo("tech")
        coVerify { serviceRepository.refreshServices("tech", null) }
    }

    @Test
    fun `search query is forwarded to the repository`() = runTest {
        val viewModel = buildViewModel()
        advanceUntilIdle()

        viewModel.onSearchQueryChange("laptop")
        advanceUntilIdle()

        coVerify { serviceRepository.refreshServices("all", "laptop") }
    }

    @Test
    fun `createService awards Gamification points on success`() = runTest {
        val viewModel = buildViewModel()
        advanceUntilIdle()

        val request = CreateServiceRequest(
            title = sampleService.title,
            description = sampleService.description,
            category = sampleService.category,
            price = sampleService.price,
            availability = sampleService.availability,
        )
        coEvery { serviceRepository.createService(request) } returns Resource.Success(sampleService)

        viewModel.createService(request)
        advanceUntilIdle()

        // Paid against this listing's id, so the same listing can't pay twice.
        coVerify { userRepository.awardGamification(GamifiedAction.SERVICE_CREATED, "s1") }
    }

    @Test
    fun `createService does not award points when creation fails`() = runTest {
        val viewModel = buildViewModel()
        advanceUntilIdle()

        val request = CreateServiceRequest("x", "y", "other", 0.0, "")
        coEvery { serviceRepository.createService(request) } returns Resource.Error("failed")

        viewModel.createService(request)
        advanceUntilIdle()

        coVerify(exactly = 0) { userRepository.awardGamification(any(), any()) }
    }
}
