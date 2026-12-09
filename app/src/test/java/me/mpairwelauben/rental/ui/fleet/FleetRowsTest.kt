package me.mpairwelauben.rental.ui.fleet

import kotlin.test.assertEquals
import kotlin.test.assertNull
import me.mpairwelauben.rental.domain.FleetSnapshot
import me.mpairwelauben.rental.shared.CarCategory
import me.mpairwelauben.rental.shared.RentalPeriod
import me.mpairwelauben.rental.shared.SampleFleet
import org.junit.Test

class FleetRowsTest {
    private val snapshot = FleetSnapshot(SampleFleet.cars, busy = mapOf("rav4" to listOf(RentalPeriod(100, 103))))

    @Test
    fun `without dates every car is listed with no availability or quote`() {
        val rows = fleetRows(snapshot, category = null, period = null)
        assertEquals(SampleFleet.cars.size, rows.size)
        assertNull(rows.first().free)
        assertNull(rows.first().quote)
    }

    @Test
    fun `a car booked on any of the chosen days is marked taken`() {
        val rows = fleetRows(snapshot, CarCategory.SUV, RentalPeriod(102, 105)).associateBy { it.car.id }
        assertEquals(setOf("rav4", "prado"), rows.keys)
        assertEquals(false, rows.getValue("rav4").free)
        assertEquals(true, rows.getValue("prado").free)
        assertEquals(3, rows.getValue("prado").quote?.days)
    }

    @Test
    fun `back to back rentals don't clash`() {
        val rav4 = fleetRows(snapshot, null, RentalPeriod(103, 104)).first { it.car.id == "rav4" }
        assertEquals(true, rav4.free)
    }
}
