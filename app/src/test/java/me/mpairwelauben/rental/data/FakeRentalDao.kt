package me.mpairwelauben.rental.data

import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import me.mpairwelauben.rental.shared.BookingStatus

/** In-memory stand-in for Room. It inherits the real replaceFleet, applyAvailability and saveBookingStatus logic. */
class FakeRentalDao : RentalDao() {
    /** Makes saving bookings and their statuses fail, as a full disk would. */
    var failBookingWrites = false

    private val cars = MutableStateFlow<List<CarEntity>>(emptyList())
    private val busy = MutableStateFlow<List<BusyEntity>>(emptyList())
    private val myBookings = MutableStateFlow<Map<String, SavedBookingEntity>>(emptyMap())

    override fun observeCars(): Flow<List<CarEntity>> = cars.map { rows -> rows.sortedBy { it.position } }
    override fun observeBusy(): Flow<List<BusyEntity>> = busy.map { rows -> rows.sortedBy { it.startDay } }
    override suspend fun clearCars() { cars.value = emptyList() }
    override suspend fun insertCars(cars: List<CarEntity>) { this.cars.value += cars }
    override suspend fun clearBusy() { busy.value = emptyList() }
    override suspend fun clearBusyFor(carId: String) { busy.value = busy.value.filterNot { it.carId == carId } }
    override suspend fun insertBusy(periods: List<BusyEntity>) { busy.value += periods }

    override fun observeMyBookings(): Flow<List<SavedBookingEntity>> =
        myBookings.map { all -> all.values.sortedByDescending { it.bookedAt } }
    override suspend fun upsertBooking(booking: SavedBookingEntity) {
        if (failBookingWrites) throw IOException("disk full")
        myBookings.value += booking.id to booking
    }
    override suspend fun bookingStatus(id: String): BookingStatus? = myBookings.value[id]?.status
    override suspend fun updateBookingStatus(id: String, status: BookingStatus) {
        if (failBookingWrites) throw IOException("disk full")
        myBookings.value[id]?.let { myBookings.value += id to it.copy(status = status) }
    }
}
