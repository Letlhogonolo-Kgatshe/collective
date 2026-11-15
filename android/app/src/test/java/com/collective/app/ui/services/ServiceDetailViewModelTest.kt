package com.collective.app.ui.services

import androidx.lifecycle.SavedStateHandle
import com.collective.app.MainDispatcherRule
import com.collective.app.data.model.Booking
import com.collective.app.data.model.Service
import com.collective.app.data.model.User
import com.collective.app.data.repository.BookingRepository
import com.collective.app.data.repository.ServiceRepository
import com.collective.app.data.repository.UserRepository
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

/** Covers ServiceDetailViewModel: loading, and booking (no points until the booking is completed). */
class ServiceDetailViewModelTest {

    private companion object {
        const val SLOT = 1_900_000_000_000L
    }

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var serviceRepository: ServiceRepository
    private lateinit var userRepository: UserRepository
    private lateinit var bookingRepository: BookingRepository

    private val service = Service(
        serviceId = "s1",
        userId = "provider-1",
        title = "Maths tutoring",
        description = "Calculus help",
        category = "academic",
        price = 150.0,
        availability = "Evenings",
    )
    private val provider = User(userId = "provider-1", firstName = "Naledi", lastName = "M", badges = emptyList())

    @Before
    fun setUp() {
        serviceRepository = mockk()
        userRepository = mockk(relaxed = true)
        bookingRepository = mockk()

        coEvery { serviceRepository.getServiceById("s1") } returns Resource.Success(service)
        coEvery { userRepository.getUser("provider-1") } returns Resource.Success(provider)
        every { userRepository.currentUserId } returns "student-1"
    }

    private fun buildViewModel() = ServiceDetailViewModel(
        SavedStateHandle(mapOf("serviceId" to "s1")),
        serviceRepository,
        userRepository,
        bookingRepository,
    )

    @Test
    fun `loads the service and its provider on init`() = runTest {
        val viewModel = buildViewModel()
        advanceUntilIdle()

        assertThat(viewModel.uiState.value.service).isEqualTo(service)
        assertThat(viewModel.uiState.value.provider).isEqualTo(provider)
    }

    @Test
    fun `booking succeeds without paying points until the booking is completed`() = runTest {
        coEvery { bookingRepository.createBooking("s1", null, 150.0, SLOT, "Chapter 4") } returns
            Resource.Success(Booking(bookingId = "b1", userId = "student-1", serviceId = "s1", price = 150.0))

        val viewModel = buildViewModel()
        advanceUntilIdle()

        viewModel.bookService(SLOT, "Chapter 4")
        advanceUntilIdle()

        assertThat(viewModel.uiState.value.bookingSuccess).isTrue()
        // Book-and-cancel loops must not farm points (feedback item); completion pays instead.
        coVerify(exactly = 0) { userRepository.awardGamification(any(), any()) }
    }

    @Test
    fun `a failed booking does not award any points`() = runTest {
        coEvery { bookingRepository.createBooking("s1", null, 150.0, SLOT, "Chapter 4") } returns Resource.Error("Booking failed")

        val viewModel = buildViewModel()
        advanceUntilIdle()

        viewModel.bookService(SLOT, "Chapter 4")
        advanceUntilIdle()

        assertThat(viewModel.uiState.value.bookingSuccess).isFalse()
        assertThat(viewModel.uiState.value.errorMessage).isEqualTo("Booking failed")
        coVerify(exactly = 0) { userRepository.awardGamification(any(), any()) }
    }
}
