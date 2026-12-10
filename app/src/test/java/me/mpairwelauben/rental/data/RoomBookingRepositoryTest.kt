package me.mpairwelauben.rental.data

import java.io.IOException
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import me.mpairwelauben.rental.shared.BookRequest
import me.mpairwelauben.rental.shared.BookingStatus
import me.mpairwelauben.rental.shared.InMemoryRentalBackend
import me.mpairwelauben.rental.shared.RentalPeriod
import me.mpairwelauben.rental.shared.RentalRemote
import me.mpairwelauben.rental.shared.asRemote
import org.junit.Test

class RoomBookingRepositoryTest {
    private val backend = InMemoryRentalBackend(clock = { 0 }, today = { 100 }, newId = { "b1" }, newToken = { "t1" })
    private val dao = FakeRentalDao()
    private val repository = RoomBookingRepository(backend.asRemote(), dao, clock = { 7 })
    private val request = BookRequest("k1", "rav4", RentalPeriod(101, 103), "Sarah Nakato", "UG48217735", "0772123456") // starts tomorrow, so it can still be cancelled

    @Test
    fun `a booking stays listed on the phone with its token`() = runTest {
        repository.place(request)

        val saved = repository.myBookings.first().single()
        assertEquals("b1", saved.id)
        assertEquals("t1", saved.accessToken)
        assertEquals("Toyota RAV4", saved.carName)
        assertEquals(BookingStatus.AWAITING_DEPOSIT, saved.status)
    }

    @Test
    fun `refreshing and cancelling update the saved status`() = runTest {
        repository.place(request)
        backend.advance("b1", BookingStatus.CONFIRMED)

        repository.refresh("b1", "t1")
        assertEquals(BookingStatus.CONFIRMED, repository.myBookings.first().single().status)

        repository.cancel("b1", "t1")
        assertEquals(BookingStatus.CANCELLED, repository.myBookings.first().single().status)
    }

    @Test
    fun `a booking the server accepted is still returned when saving it fails`() = runTest {
        dao.failBookingWrites = true

        val placed = repository.place(request)

        assertEquals("t1", placed.accessToken, "the renter can still open its status screen")
        assertTrue(repository.myBookings.first().isEmpty())
    }

    @Test
    fun `a late poll reply can't undo a cancellation`() = runTest {
        repository.place(request)
        backend.advance("b1", BookingStatus.CONFIRMED)
        repository.cancel("b1", "t1")

        // A poll the server answered with CONFIRMED before the cancellation reached it.
        dao.saveBookingStatus("b1", BookingStatus.CONFIRMED)

        assertEquals(BookingStatus.CANCELLED, repository.myBookings.first().single().status)
    }

    @Test
    fun `opening My bookings catches up on holds that expired meanwhile`() = runTest {
        var now = 0L
        val backend = InMemoryRentalBackend(clock = { now }, today = { 100 }, newId = { "b1" }, newToken = { "t1" })
        val repository = RoomBookingRepository(backend.asRemote(), dao, clock = { 7 })
        repository.place(request)
        now = InMemoryRentalBackend.DEFAULT_HOLD_WINDOW_MILLIS

        repository.refreshSaved()

        assertEquals(BookingStatus.EXPIRED, repository.myBookings.first().single().status)
    }

    @Test
    fun `the server's answer still comes back when saving its status fails`() = runTest {
        repository.place(request)
        backend.advance("b1", BookingStatus.CONFIRMED)
        dao.failBookingWrites = true

        assertEquals(BookingStatus.CONFIRMED, repository.refresh("b1", "t1").status)
        assertEquals(BookingStatus.CANCELLED, repository.cancel("b1", "t1").status)
    }

    @Test
    fun `one failed request doesn't stop My bookings refreshing the rest`() = runTest {
        var now = 0L
        var ids = 0
        val backend = InMemoryRentalBackend(clock = { now }, today = { 100 }, newId = { "b${++ids}" }, newToken = { "t$ids" })
        val remote = backend.asRemote()
        val flaky = object : RentalRemote by remote {
            override suspend fun booking(id: String, accessToken: String) =
                if (id == "b2") throw IOException("connection reset") else remote.booking(id, accessToken)
        }
        val repository = RoomBookingRepository(flaky, dao, clock = { ids.toLong() })
        repository.place(request)
        repository.place(request.copy(idempotencyKey = "k2", carId = "prado"))
        now = InMemoryRentalBackend.DEFAULT_HOLD_WINDOW_MILLIS

        repository.refreshSaved() // newest first, so the failing b2 comes before b1

        val statuses = repository.myBookings.first().associate { it.id to it.status }
        assertEquals(mapOf("b1" to BookingStatus.EXPIRED, "b2" to BookingStatus.AWAITING_DEPOSIT), statuses)
    }

    @Test
    fun `a booking whose first save failed is saved by the next status check once storage recovers`() = runTest {
        dao.failBookingWrites = true
        repository.place(request)
        assertTrue(repository.myBookings.first().isEmpty())

        dao.failBookingWrites = false
        repository.refresh("b1", "t1")

        assertEquals(listOf("b1" to "t1"), repository.myBookings.first().map { it.id to it.accessToken })
    }
}
