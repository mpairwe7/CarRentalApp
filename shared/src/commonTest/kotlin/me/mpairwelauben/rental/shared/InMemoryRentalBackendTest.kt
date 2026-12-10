package me.mpairwelauben.rental.shared

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class InMemoryRentalBackendTest {
    private var created = 0
    private var now = 0L

    /** When true, every clock read moves time on by 1 ms, so two checks in one call see different times. */
    private var ticking = false
    private var day = 100L
    private val window = 600_000L
    private val backend = InMemoryRentalBackend(
        clock = { now.also { if (ticking) now++ } },
        today = { day },
        newId = { "booking-${++created}" },
        newToken = { "token-$created" },
        holdWindowMillis = window,
    )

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
    fun bookingTellsTheRenterWhereToCollectAndWhenThePaymentIsDue() = runTest {
        now = 5_000
        val booked = assertIs<BookResult.Booked>(backend.book(request()))
        assertEquals("Kampala Road", booked.booking.branch)
        assertEquals(5_000 + window, booked.booking.holdExpiresAt)
    }

    @Test
    fun driverNameFollowsTheSharedRule() = runTest {
        val tooLong = request().copy(renterName = "A".repeat(RenterName.MAX_LENGTH + 1))
        assertEquals(BookingProblem.Reason.INVALID_BOOKING, assertIs<BookResult.Rejected>(backend.book(tooLong)).problem.reason)
        assertIs<BookResult.Booked>(backend.book(request().copy(renterName = "  " + "A".repeat(RenterName.MAX_LENGTH) + " ")))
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

    @Test
    fun anUnpaidHoldStopsBlockingTheCarAfterTheWindow() = runTest {
        val first = assertIs<BookResult.Booked>(backend.book(request()))
        now += window

        assertEquals(emptyList(), backend.fleet().busy.getValue("rav4"), "availability ignores the stale hold")
        assertIs<BookResult.Booked>(backend.book(request(key = "k2")), "another renter can now book those days")
        assertEquals(BookingStatus.EXPIRED, backend.booking(first.booking.id, first.accessToken)?.status)
        assertEquals(null, backend.advance(first.booking.id, BookingStatus.CONFIRMED), "a deposit landing late is refused")
    }

    @Test
    fun theSweeperExpiresOnlyOverdueHoldsAndTellsTheFeed() = runTest {
        val overdue = assertIs<BookResult.Booked>(backend.book(request())).booking
        val confirmed = assertIs<BookResult.Booked>(backend.book(request(key = "k2", carId = "prado"))).booking
        backend.advance(confirmed.id, BookingStatus.CONFIRMED)
        val versionBefore = backend.fleet().version
        now += window

        assertEquals(listOf(overdue.id), backend.expireStaleHolds().map { it.id })
        assertTrue(backend.fleet().version > versionBefore, "the freed car is announced")
    }

    @Test
    fun bookingsCanBeCancelledUntilTheRentalStarts() = runTest {
        val pending = assertIs<BookResult.Booked>(backend.book(request()))
        val confirmed = assertIs<BookResult.Booked>(backend.book(request(key = "k2", carId = "prado", period = RentalPeriod(101, 103))))
        backend.advance(confirmed.booking.id, BookingStatus.CONFIRMED)

        assertIs<CancelResult.Cancelled>(backend.cancel(pending.booking.id, pending.accessToken))
        assertEquals(emptyList(), backend.fleet().busy.getValue("rav4"), "cancelling frees the car")

        day = 101
        assertIs<CancelResult.TooLate>(backend.cancel(confirmed.booking.id, confirmed.accessToken), "the rental has started")
        assertEquals(CancelResult.NotFound, backend.cancel(pending.booking.id, "guessed"))
    }

    @Test
    fun aHoldBookedOverStaysExpiredIfTheClockStepsBack() = runTest {
        val first = assertIs<BookResult.Booked>(backend.book(request())).booking
        now = window
        val second = assertIs<BookResult.Booked>(backend.book(request(key = "k2", phone = "0701234567"))).booking

        now = window - 1 // the server's wall clock is corrected backwards
        assertEquals(null, backend.advance(first.id, BookingStatus.CONFIRMED), "the old hold can't be confirmed")
        assertEquals(BookingStatus.CONFIRMED, backend.advance(second.id, BookingStatus.CONFIRMED)?.status)
    }

    @Test
    fun aHoldThatLapsesWhileABookingIsCheckedIsNeverConfirmedTwice() = runTest {
        val first = assertIs<BookResult.Booked>(backend.book(request())).booking
        now = window - 1
        ticking = true // current at the first look, overdue by the next one
        val second = backend.book(request(key = "k2", phone = "0701234567"))
        ticking = false
        now = window - 2 // then the server's clock steps back

        val firstConfirmed = backend.advance(first.id, BookingStatus.CONFIRMED) != null
        val secondConfirmed = (second as? BookResult.Booked)?.let { backend.advance(it.booking.id, BookingStatus.CONFIRMED) } != null
        assertFalse(firstConfirmed && secondConfirmed, "one car, one confirmed booking for those days")
    }
}
