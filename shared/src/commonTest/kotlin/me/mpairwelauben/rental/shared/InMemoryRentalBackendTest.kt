package me.mpairwelauben.rental.shared

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class InMemoryRentalBackendTest {
    private var created = 0
    private val backend = InMemoryRentalBackend(clock = { 0 }, today = { 100 }, newId = { "booking-${++created}" }, newToken = { "token-$created" })

    private fun request(
        key: String = "k1",
        carId: String = "rav4",
        period: RentalPeriod = RentalPeriod(100, 103),
        permit: String = "UG48217735",
        phone: String = "0772123456",
    ) = BookRequest(key, carId, period, "Sarah Nakato", permit, phone)

    @Test
    fun bookingPricesTheRentalAndTakesTheCarForThoseDays() = runTest {
        val booked = assertIs<BookResult.Booked>(backend.book(request()))
        assertEquals(Ugx(540_000), booked.booking.rental)
        assertEquals(BookingStatus.AWAITING_DEPOSIT, booked.booking.status)
        assertEquals(listOf(RentalPeriod(100, 103)), backend.fleet().busy.getValue("rav4"))
    }

    @Test
    fun aSecondRenterCannotTakeOverlappingDays() = runTest {
        backend.book(request())
        val clash = assertIs<BookResult.Rejected>(backend.book(request(key = "k2", period = RentalPeriod(102, 104))))
        assertEquals(BookingProblem.Reason.CAR_UNAVAILABLE, clash.problem.reason)
        assertIs<BookResult.Booked>(backend.book(request(key = "k3", period = RentalPeriod(103, 104))))
    }

    @Test
    fun retryingWithTheSameKeyReturnsTheSameBooking() = runTest {
        val first = assertIs<BookResult.Booked>(backend.book(request()))
        val retry = assertIs<BookResult.Booked>(backend.book(request()))
        assertTrue(first.created)
        assertFalse(retry.created)
        assertEquals(1, created)
        assertEquals(first.accessToken, retry.accessToken)
    }

    @Test
    fun bookingsAreOnlyReadableWithTheirToken() = runTest {
        val booked = assertIs<BookResult.Booked>(backend.book(request()))
        assertEquals(booked.booking, backend.booking(booked.booking.id, booked.accessToken))
        assertEquals(null, backend.booking(booked.booking.id, "wrong"))
    }

    @Test
    fun aFailedDepositFreesTheCarAndTellsTheFeed() = runTest {
        val booking = assertIs<BookResult.Booked>(backend.book(request())).booking
        backend.advance(booking.id, BookingStatus.DEPOSIT_FAILED)
        assertEquals(emptyList(), backend.fleet().busy.getValue("rav4"))
        assertIs<BookResult.Booked>(backend.book(request(key = "k2")))
    }

    @Test
    fun refusesBadPermitsPhonesNamesAndPastDates() = runTest {
        assertIs<BookResult.Rejected>(backend.book(request(key = "a", permit = "ABC")))
        assertIs<BookResult.Rejected>(backend.book(request(key = "b", phone = "0412123456")))
        assertIs<BookResult.Rejected>(backend.book(request(key = "c", period = RentalPeriod(90, 92))))
        assertIs<BookResult.Rejected>(backend.book(BookRequest("d", "rav4", RentalPeriod(100, 101), " ", "UG48217735", "0772123456")))
    }
}
