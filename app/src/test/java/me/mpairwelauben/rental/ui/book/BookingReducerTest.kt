package me.mpairwelauben.rental.ui.book

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import me.mpairwelauben.rental.shared.Booking
import me.mpairwelauben.rental.shared.BookingStatus
import me.mpairwelauben.rental.shared.PlacedBooking
import me.mpairwelauben.rental.shared.RentalPeriod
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
    }

    @Test
    fun `a scan with no number keeps what was typed and says so`() {
        val state = start.after(BookingMsg.PermitChanged("AB123456"), BookingMsg.ScanStarted, BookingMsg.ScanFinished("REPUBLIC OF UGANDA"))
        assertEquals("AB123456", state.permit)
        assertEquals(Notice.NoPermitFound, state.notice)
    }

    @Test
    fun `submitting an incomplete form changes nothing`() {
        val incomplete = filledIn.after(BookingMsg.PhoneChanged("123"))
        assertSame(incomplete, BookingReducer.reduce(incomplete, BookingMsg.Submitted))
    }

    @Test
    fun `while submitting the form can't be sent again, and a refusal shows the reason`() {
        val submitting = filledIn.after(BookingMsg.Submitted)
        assertTrue(submitting.submitting)
        assertFalse(submitting.canSubmit)

        val refused = submitting.after(BookingMsg.Refused("Toyota RAV4 was just booked"))
        assertFalse(refused.submitting)
        assertEquals(Notice.Refused("Toyota RAV4 was just booked"), refused.notice)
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
