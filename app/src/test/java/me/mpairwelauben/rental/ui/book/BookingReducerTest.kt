package me.mpairwelauben.rental.ui.book

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import me.mpairwelauben.rental.shared.Booking
import me.mpairwelauben.rental.shared.BookingProblem
import me.mpairwelauben.rental.shared.BookingStatus
import me.mpairwelauben.rental.shared.PlacedBooking
import me.mpairwelauben.rental.shared.RentalPeriod
import me.mpairwelauben.rental.shared.RenterName
import me.mpairwelauben.rental.shared.SampleFleet
import me.mpairwelauben.rental.shared.Ugx
import org.junit.Test

class BookingReducerTest {
    private val start = BookingState(period = RentalPeriod(100, 103))
    private val rav4 = SampleFleet.cars.first { it.id == "rav4" }

    private fun BookingState.after(vararg msgs: BookingMsg) = msgs.fold(this, BookingReducer::reduce)

    private val filledIn = start.after(
        BookingMsg.CarLoaded(rav4),
        BookingMsg.NameChanged("Sarah Nakato"),
        BookingMsg.PermitChanged("ug48217735"),
        BookingMsg.PhoneChanged("0772123456"),
    )

    @Test
    fun `a complete form can be submitted and shows the quote`() {
        assertTrue(filledIn.canSubmit)
        assertEquals("UG48217735", filledIn.permit)
        assertEquals(Ugx(1_040_000), filledIn.quote?.dueNow)
    }

    @Test
    fun `a scan fills the permit from the recognised text`() {
        val state = start.after(BookingMsg.ScanStarted, BookingMsg.ScanFinished("DRIVING PERMIT\nNo: UG 4821 7735"))
        assertFalse(state.scanning)
        assertEquals("UG48217735", state.permit)
        assertNull(state.notice)
        assertTrue(state.permitScanned, "the renter is asked to check a number read from a photo")
        assertFalse(state.after(BookingMsg.PermitChanged("UG48217736")).permitScanned)
    }

    @Test
    fun `a scan with no number keeps what was typed and says so`() {
        val state = start.after(BookingMsg.PermitChanged("AB123456"), BookingMsg.ScanStarted, BookingMsg.ScanFinished("REPUBLIC OF UGANDA"))
        assertEquals("AB123456", state.permit)
        assertEquals(Notice.NoPermitFound, state.notice)
    }

    @Test
    fun `tapping Pay with a wrong field shows the errors instead of sending`() {
        val incomplete = filledIn.after(BookingMsg.PhoneChanged("0712 345678"))
        assertTrue(incomplete.canPay)
        assertFalse(incomplete.showErrors)

        val tapped = incomplete.after(BookingMsg.Submitted)
        assertFalse(tapped.submitting)
        assertTrue(tapped.showErrors)
        assertEquals(2, tapped.after(BookingMsg.Submitted).invalidSubmits, "each tap moves focus to the wrong field again")
    }

    @Test
    fun `a name longer than the desk accepts is caught before sending`() {
        assertFalse(filledIn.after(BookingMsg.NameChanged("A".repeat(RenterName.MAX_LENGTH + 1))).canSubmit)
    }

    @Test
    fun `while submitting the form can't be sent again, and a refusal shows the reason`() {
        val submitting = filledIn.after(BookingMsg.Submitted)
        assertTrue(submitting.submitting)
        assertFalse(submitting.canPay)
        assertSame(submitting, BookingReducer.reduce(submitting, BookingMsg.Submitted))

        val refused = submitting.after(BookingMsg.Refused(BookingProblem(BookingProblem.Reason.INVALID_BOOKING, "Choose 1 to 30 days")))
        assertFalse(refused.submitting)
        assertEquals(Notice.Refused("Choose 1 to 30 days"), refused.notice)
    }

    @Test
    fun `a car taken meanwhile can't be paid for again, whatever is edited`() {
        val taken = filledIn.after(
            BookingMsg.Submitted,
            BookingMsg.Refused(BookingProblem(BookingProblem.Reason.CAR_UNAVAILABLE, "Toyota RAV4 was just booked")),
            BookingMsg.NameChanged("Sarah N. Nakato"),
        )
        assertTrue(taken.carTaken)
        assertFalse(taken.canPay)
        assertSame(taken, BookingReducer.reduce(taken, BookingMsg.Submitted))
    }

    @Test
    fun `a booking is handed to the screen once`() {
        val booking = Booking("b1", "rav4", "Toyota RAV4", RentalPeriod(100, 103), "Sarah Nakato", "UG48217735",
            "+256772123456", Ugx(540_000), Ugx(500_000), BookingStatus.AWAITING_DEPOSIT, 0)
        val booked = filledIn.after(BookingMsg.Submitted, BookingMsg.Booked(PlacedBooking(booking, "t1")))
        assertEquals("t1", booked.booked?.accessToken)
        assertNull(booked.after(BookingMsg.Navigated).booked)
    }
}
