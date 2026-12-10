package me.mpairwelauben.rental.ui.status

import java.io.IOException
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import me.mpairwelauben.rental.data.FakeRentalDao
import me.mpairwelauben.rental.data.RoomBookingRepository
import me.mpairwelauben.rental.domain.BookingRepository
import me.mpairwelauben.rental.shared.BookRequest
import me.mpairwelauben.rental.shared.Booking
import me.mpairwelauben.rental.shared.BookingStatus
import me.mpairwelauben.rental.shared.InMemoryRentalBackend
import me.mpairwelauben.rental.shared.RentalPeriod
import me.mpairwelauben.rental.shared.asRemote
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StatusViewModelTest {
    private var serverDay = 100L
    private val backend = InMemoryRentalBackend(clock = { 0 }, today = { serverDay }, newId = { "b1" }, newToken = { "t1" })
    private val dao = FakeRentalDao()
    private val repository = RoomBookingRepository(backend.asRemote(), dao, clock = { 0 })
    private val request = BookRequest("k1", "rav4", RentalPeriod(101, 103), "Sarah Nakato", "UG48217735", "0772123456")

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(bookings: BookingRepository = repository) =
        StatusViewModel("b1", "t1", bookings, today = { 100 }, pollMillis = 1_000)

    @Test
    fun `a cancellation whose reply was lost shows as cancelled, even once polling has stopped`() = runTest {
        repository.place(request)
        backend.advance("b1", BookingStatus.CONFIRMED)
        val lostReply = object : BookingRepository by repository {
            override suspend fun cancel(id: String, accessToken: String): Booking {
                repository.cancel(id, accessToken)
                throw IOException("connection reset")
            }
        }
        val viewModel = viewModel(lostReply)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }

        viewModel.cancel()

        assertEquals(BookingStatus.CANCELLED, viewModel.state.value.booking?.status)
        assertFalse(viewModel.state.value.cancelFailed)
    }

    @Test
    fun `a cancellation that can't reach the server says so and keeps the button`() = runTest {
        repository.place(request)
        backend.advance("b1", BookingStatus.CONFIRMED)
        var offline = false
        val network = object : BookingRepository by repository {
            override suspend fun refresh(id: String, accessToken: String): Booking =
                if (offline) throw IOException("no network") else repository.refresh(id, accessToken)
            override suspend fun cancel(id: String, accessToken: String): Booking = throw IOException("no network")
        }
        val viewModel = viewModel(network)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        offline = true

        viewModel.cancel()

        assertTrue(viewModel.state.value.cancelFailed)
        assertTrue(viewModel.state.value.canCancel, "the renter can try again")
    }

    @Test
    fun `a refused cancellation says so and hides the button`() = runTest {
        repository.place(request)
        backend.advance("b1", BookingStatus.CONFIRMED)
        serverDay = 101 // the server's day has reached the start day; the phone's hasn't
        val viewModel = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        assertTrue(viewModel.state.value.canCancel, "by the phone's date it looks cancellable")

        viewModel.cancel()

        assertTrue(viewModel.state.value.cancelRefused)
        assertFalse(viewModel.state.value.canCancel)
        assertEquals(BookingStatus.CONFIRMED, viewModel.state.value.booking?.status)
    }

    @Test
    fun `warns while the phone couldn't save the booking, until a status check saves it`() = runTest {
        dao.failBookingWrites = true
        repository.place(request)
        val viewModel = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        assertFalse(viewModel.state.value.savedOnPhone)

        dao.failBookingWrites = false
        advanceTimeBy(1_001) // the next poll

        assertTrue(viewModel.state.value.savedOnPhone)
    }

    @Test
    fun `keeps trying to save a booking that was confirmed while the phone was full`() = runTest {
        dao.failBookingWrites = true
        repository.place(request)
        backend.advance("b1", BookingStatus.CONFIRMED)
        val viewModel = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        assertEquals(BookingStatus.CONFIRMED, viewModel.state.value.booking?.status)
        assertFalse(viewModel.state.value.savedOnPhone)

        dao.failBookingWrites = false
        advanceTimeBy(1_001)

        assertTrue(viewModel.state.value.savedOnPhone, "saved even though the status had already settled")
    }
}
