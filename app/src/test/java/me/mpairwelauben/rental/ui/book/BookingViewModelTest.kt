package me.mpairwelauben.rental.ui.book

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import java.io.IOException
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import me.mpairwelauben.rental.data.FakeRentalDao
import me.mpairwelauben.rental.data.RoomBookingRepository
import me.mpairwelauben.rental.domain.BookCarUseCase
import me.mpairwelauben.rental.domain.BookingRepository
import me.mpairwelauben.rental.domain.FleetRepository
import me.mpairwelauben.rental.domain.FleetSnapshot
import me.mpairwelauben.rental.shared.BookRequest
import me.mpairwelauben.rental.shared.ConnectionState
import me.mpairwelauben.rental.shared.InMemoryRentalBackend
import me.mpairwelauben.rental.shared.RentalPeriod
import me.mpairwelauben.rental.shared.SampleFleet
import me.mpairwelauben.rental.shared.asRemote
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BookingViewModelTest {
    private val backend = InMemoryRentalBackend(clock = { 0 }, today = { 100 }, newId = { "b1" }, newToken = { "t1" })
    private val dao = FakeRentalDao()
    private val repository = RoomBookingRepository(backend.asRemote(), dao, clock = { 0 })
    private val fleet = object : FleetRepository {
        override val fleet = flowOf(FleetSnapshot(SampleFleet.cars, emptyMap()))
        override suspend fun refresh() = true
        override fun live() = emptyFlow<ConnectionState>()
    }

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(
        saved: SavedStateHandle = SavedStateHandle(),
        draft: DriverDraft = DriverDraft(),
        bookings: BookingRepository = repository,
        checkouts: OpenCheckouts = OpenCheckouts(),
        appScope: CoroutineScope,
    ) = BookingViewModel("rav4", RentalPeriod(101, 103), saved, fleet, BookCarUseCase(bookings), { "" }, draft, checkouts, appScope)

    private fun BookingViewModel.fillIn() {
        onNameChange("Sarah Nakato")
        onPermitChange("UG48217735")
        onPhoneChange("0772123456")
    }

    @Test
    fun `leaving the screen while the booking is sent still saves it to My bookings`() = runTest {
        val reply = CompletableDeferred<Unit>()
        val slow = object : BookingRepository by repository {
            override suspend fun place(request: BookRequest) = reply.await().let { repository.place(request) }
        }
        val screen = viewModel(bookings = slow, appScope = backgroundScope).apply { fillIn() }
        assertTrue(screen.state.value.canSubmit, "the form is complete")
        screen.submit()
        screen.viewModelScope.cancel() // Back: the screen and its ViewModel are gone
        reply.complete(Unit)
        runCurrent() // advanceUntilIdle skips work left only in backgroundScope

        assertEquals(listOf("b1"), dao.observeMyBookings().first().map { it.id })
    }

    @Test
    fun `a booking the phone couldn't save while the renter was away is saved when My bookings next opens`() = runTest {
        dao.failBookingWrites = true
        val screen = viewModel(appScope = backgroundScope).apply { fillIn() }
        screen.submit()
        screen.viewModelScope.cancel() // Back: no status screen is left holding the access token
        runCurrent()
        assertEquals(emptyList(), dao.observeMyBookings().first(), "the server took the booking, the full disk didn't")

        dao.failBookingWrites = false
        repository.refreshSaved()

        assertEquals(listOf("b1"), dao.observeMyBookings().first().map { it.id })
    }

    @Test
    fun `coming back after the reply was lost finds that booking instead of calling the car taken`() = runTest {
        val lostReply = object : BookingRepository by repository {
            override suspend fun place(request: BookRequest) = backend.book(request).let { throw IOException("reply lost") }
        }
        val checkouts = OpenCheckouts()
        val draft = DriverDraft()
        val first = viewModel(draft = draft, bookings = lostReply, checkouts = checkouts, appScope = backgroundScope).apply { fillIn() }
        first.submit()
        advanceTimeBy(60_000)
        runCurrent()
        assertEquals(Notice.Unreachable, first.state.value.notice, "every retry lost its reply")

        val again = viewModel(draft = draft, checkouts = checkouts, appScope = backgroundScope)
        again.submit()
        runCurrent()

        assertEquals("b1", again.state.value.booked?.booking?.id)
        assertEquals(listOf("b1"), dao.observeMyBookings().first().map { it.id })
    }

    @Test
    fun `correcting the phone number after a lost reply starts a new checkout`() = runTest {
        var replyLost = true
        val flaky = object : BookingRepository by repository {
            override suspend fun place(request: BookRequest) =
                if (replyLost) backend.book(request).let { throw IOException("reply lost") } else repository.place(request)
        }
        val screen = viewModel(bookings = flaky, appScope = backgroundScope).apply { fillIn() }
        screen.submit()
        advanceTimeBy(60_000)
        runCurrent()
        assertEquals(Notice.Unreachable, screen.state.value.notice)

        replyLost = false
        screen.onPhoneChange("0752123456")
        screen.submit()
        runCurrent()

        assertTrue(screen.state.value.carTaken, "the first attempt holds the car, and the app says so")
        assertNull(screen.state.value.notice, "not the server's 'checkout already used' refusal")
    }

    @Test
    fun `the form comes back after the app is killed, and the details carry over to the next car`() = runTest {
        val saved = SavedStateHandle()
        val draft = DriverDraft()
        viewModel(saved, draft, appScope = backgroundScope).fillIn()

        assertEquals("Sarah Nakato", viewModel(saved, DriverDraft(), appScope = backgroundScope).state.value.name, "process death keeps saved state only")
        val nextCar = viewModel(SavedStateHandle(), draft, appScope = backgroundScope).state.value
        assertEquals("UG48217735", nextCar.permit)
        assertEquals("0772123456", nextCar.phone)
    }
}
