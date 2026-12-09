package me.mpairwelauben.rental.shared

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RentalRulesTest {
    private val rav4 = SampleFleet.cars.first { it.id == "rav4" }

    @Test
    fun periodsThatShareADayOverlapButBackToBackOnesDoNot() {
        val first = RentalPeriod(100, 103)
        assertTrue(first.overlaps(RentalPeriod(102, 105)))
        assertTrue(first.overlaps(RentalPeriod(99, 101)))
        assertFalse(first.overlaps(RentalPeriod(103, 105)), "returned on day 103, so it can go out again that day")
    }

    @Test
    fun periodMustBeOneToThirtyDaysFromToday() {
        assertEquals(RentalPeriod(10, 13), RentalPeriod.of(10, 13, today = 10))
        assertNull(RentalPeriod.of(9, 12, today = 10), "starts in the past")
        assertNull(RentalPeriod.of(10, 10, today = 10), "zero days")
        assertNull(RentalPeriod.of(10, 41, today = 10), "31 days")
    }

    @Test
    fun weeklyRentalsGetTenPercentOffAndTheDepositFollowsTheCategory() {
        val threeDays = Pricing.quote(rav4, RentalPeriod(0, 3))
        assertEquals(Ugx(540_000), threeDays.rental)
        assertEquals(Ugx.ZERO, threeDays.discount)

        val week = Pricing.quote(rav4, RentalPeriod(0, 7))
        assertEquals(Ugx(126_000), week.discount)
        assertEquals(Ugx(1_134_000), week.rental)
        assertEquals(CarCategory.SUV.deposit, week.deposit)
        assertEquals(Ugx(1_634_000), week.dueNow)
    }

    @Test
    fun readsThePermitNumberFromRecognisedText() {
        val ocr = """
            REPUBLIC OF UGANDA
            DRIVING PERMIT
            Name: NAKATO SARAH
            Date of expiry 20281231
            Permit No: UG 4821 7735
            Class B
        """.trimIndent()
        assertEquals("UG48217735", PermitNumber.findIn(ocr)?.value)
    }

    @Test
    fun fallsBackToTheLongestNumberLikeTokenAndIgnoresDates() {
        assertEquals("DL7731045", PermitNumber.findIn("DRIVING PERMIT\nDL7731045\n20290101")?.value)
        assertNull(PermitNumber.findIn("REPUBLIC OF UGANDA"))
    }

    @Test
    fun permitNeedsSixToTwelveLettersAndDigits() {
        assertEquals("AB123456", PermitNumber.parse(" ab 123456 ")?.value)
        assertNull(PermitNumber.parse("ABCDEFG"), "no digits")
        assertNull(PermitNumber.parse("A1B2"), "too short")
    }
}
