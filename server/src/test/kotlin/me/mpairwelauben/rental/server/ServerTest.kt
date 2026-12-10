package me.mpairwelauben.rental.server

import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import me.mpairwelauben.rental.shared.ApiException
import me.mpairwelauben.rental.shared.AvailabilityFeed
import me.mpairwelauben.rental.shared.BookRequest
import me.mpairwelauben.rental.shared.BookingProblem
import me.mpairwelauben.rental.shared.BookingStatus
import me.mpairwelauben.rental.shared.BookingRejected
import me.mpairwelauben.rental.shared.FeedUpdate
import me.mpairwelauben.rental.shared.InMemoryRentalBackend
import me.mpairwelauben.rental.shared.RentalApi
import me.mpairwelauben.rental.shared.RentalPeriod
import me.mpairwelauben.rental.shared.createRentalHttpClient

class ServerTest {
    private var created = 0
    private val backend = InMemoryRentalBackend(clock = { 0 }, today = { 100 }, newId = { "booking-${++created}" }, newToken = { "token-$created" })
    private val request = BookRequest("k1", "prado", RentalPeriod(100, 102), "Sarah Nakato", "UG48217735", "0772123456")

    private fun ApplicationTestBuilder.api(): RentalApi {
        application { module(backend, simulateDeposits = false, sweepHolds = false) }
        return RentalApi(createRentalHttpClient(client.engine), baseUrl = "")
    }

    @Test
    fun `lists the fleet with no bookings yet`() = testApplication {
        val fleet = api().fleet()
        assertEquals(6, fleet.cars.size)
        assertEquals(emptyList(), fleet.busy.getValue("prado"))
    }

    @Test
    fun `books a car and refuses a second renter for overlapping days with 409`() = testApplication {
        val api = api()
        val booking = api.book(request).booking

        val clash = assertFailsWith<BookingRejected> {
            api.book(request.copy(idempotencyKey = "k2", renterName = "Okello John", period = RentalPeriod(101, 103)))
        }

        assertEquals("Toyota Land Cruiser Prado", booking.carName)
        assertEquals(BookingProblem.Reason.CAR_UNAVAILABLE, clash.problem.reason)
        assertEquals(booking.id, api.book(request).booking.id, "same key returns the same booking")
    }

    @Test
    fun `refuses an invalid permit with 422`() = testApplication {
        val rejected = assertFailsWith<BookingRejected> { api().book(request.copy(permitNumber = "x")) }
        assertEquals(BookingProblem.Reason.INVALID_BOOKING, rejected.problem.reason)
    }

    @Test
    fun `other renters see the car taken over the live feed`() = testApplication {
        val api = api()
        val feed = AvailabilityFeed(createRentalHttpClient(client.engine), "/availability")

        coroutineScope {
            val taken = async {
                feed.connect()
                    .filterIsInstance<FeedUpdate.Availability>()
                    .filter { it.change.carId == "prado" && it.change.busy.isNotEmpty() }
                    .first()
            }
            backend.subscribers.first { it > 0 }
            api.book(request)

            assertEquals(listOf(RentalPeriod(100, 102)), taken.await().change.busy)
        }
    }

    @Test
    fun `a booking can only be read with its access token`() = testApplication {
        val api = api()
        val placed = api.book(request)

        assertEquals(placed.booking, api.booking(placed.booking.id, placed.accessToken))
        val stranger = assertFailsWith<ApiException> { api.booking(placed.booking.id, "guessed-token") }
        assertEquals(404, stranger.status)
    }

    @Test
    fun `a booking can be cancelled with its token, freeing the car`() = testApplication {
        val api = api()
        val placed = api.book(request)

        assertEquals(BookingStatus.CANCELLED, api.cancelBooking(placed.booking.id, placed.accessToken).status)
        assertEquals(emptyList(), api.fleet().busy.getValue("prado"))
        assertEquals(404, assertFailsWith<ApiException> { api.cancelBooking(placed.booking.id, "guessed-token") }.status)
    }
}
