package me.mpairwelauben.rental.data

import kotlin.test.assertEquals
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import me.mpairwelauben.rental.shared.BookRequest
import me.mpairwelauben.rental.shared.BookingStatus
import me.mpairwelauben.rental.shared.InMemoryRentalBackend
import me.mpairwelauben.rental.shared.RentalPeriod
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
}
