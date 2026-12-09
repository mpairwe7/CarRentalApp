package me.mpairwelauben.rental.domain

import java.io.IOException
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.test.runTest
import me.mpairwelauben.rental.shared.BookRequest
import me.mpairwelauben.rental.shared.Booking
import me.mpairwelauben.rental.shared.FleetResponse
import me.mpairwelauben.rental.shared.InMemoryRentalBackend
import me.mpairwelauben.rental.shared.PlacedBooking
import me.mpairwelauben.rental.shared.RentalPeriod
import me.mpairwelauben.rental.shared.RentalRemote
import me.mpairwelauben.rental.shared.asRemote
import org.junit.Test

class BookCarUseCaseTest {
    private var created = 0
    private val backend = InMemoryRentalBackend(clock = { 0 }, today = { 100 }, newId = { "b${++created}" }, newToken = { "t$created" })
    private val request = BookRequest("k1", "rav4", RentalPeriod(100, 103), "Sarah Nakato", "UG48217735", "0772123456")

    /** Reaches the desk, but loses the first [lostReplies] answers, like a connection that drops after sending. */
    private inner class LossyRemote(private var lostReplies: Int = 0, private var unreachable: Int = 0) : RentalRemote {
        private val real = backend.asRemote()
        override suspend fun fleet(): FleetResponse = real.fleet()
        override suspend fun booking(id: String, accessToken: String): Booking = real.booking(id, accessToken)
        override suspend fun book(request: BookRequest): PlacedBooking {
            if (unreachable > 0) { unreachable--; throw IOException("no network") }
            val placed = real.book(request)
            if (lostReplies > 0) { lostReplies--; throw IOException("connection reset") }
            return placed
        }
    }

    private fun useCase(remote: RentalRemote) = BookCarUseCase(remote, waitBeforeRetry = {})

    @Test
    fun `a lost reply is retried with the same key and books once`() = runTest {
        val outcome = assertIs<BookingOutcome.Booked>(useCase(LossyRemote(lostReplies = 2))(request))
        assertEquals("b1", outcome.placed.booking.id)
        assertEquals(1, created)
    }

    @Test
    fun `a car taken by someone else is refused with the reason`() = runTest {
        backend.book(request.copy(idempotencyKey = "other", renterName = "Okello John"))
        val outcome = assertIs<BookingOutcome.Refused>(useCase(LossyRemote())(request))
        assertEquals(true, outcome.message.contains("just booked"))
    }

    @Test
    fun `gives up after three failed attempts`() = runTest {
        assertEquals(BookingOutcome.Unreachable, useCase(LossyRemote(unreachable = 3))(request))
        assertEquals(0, created)
    }
}
