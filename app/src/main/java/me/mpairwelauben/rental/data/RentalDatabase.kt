package me.mpairwelauben.rental.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow
import me.mpairwelauben.rental.shared.AvailabilityChanged
import me.mpairwelauben.rental.shared.BookingFlow
import me.mpairwelauben.rental.shared.BookingStatus
import me.mpairwelauben.rental.shared.Car
import me.mpairwelauben.rental.shared.CarCategory
import me.mpairwelauben.rental.shared.FleetResponse
import me.mpairwelauben.rental.shared.Transmission
import me.mpairwelauben.rental.shared.Ugx

@Entity(tableName = "cars")
data class CarEntity(
    @PrimaryKey val id: String,
    val name: String,
    val year: Int,
    val category: CarCategory,
    val seats: Int,
    val transmission: Transmission,
    val dailyRate: Long,
    val branch: String,
    val position: Int,
)

@Entity(tableName = "busy_periods", primaryKeys = ["carId", "startDay"])
data class BusyEntity(val carId: String, val startDay: Long, val endDay: Long)

/** Bookings made from this phone, so the renter can always get back to them. */
@Entity(tableName = "my_bookings")
data class SavedBookingEntity(
    @PrimaryKey val id: String,
    val accessToken: String,
    val carName: String,
    val startDay: Long,
    val endDay: Long,
    val status: BookingStatus,
    val bookedAt: Long,
)

fun CarEntity.toCar() = Car(id, name, year, category, seats, transmission, Ugx(dailyRate), branch)

@Dao
abstract class RentalDao {
    @Query("SELECT * FROM cars ORDER BY position")
    abstract fun observeCars(): Flow<List<CarEntity>>

    @Query("SELECT * FROM busy_periods ORDER BY startDay")
    abstract fun observeBusy(): Flow<List<BusyEntity>>

    @Query("DELETE FROM cars")
    abstract suspend fun clearCars()

    @Insert
    abstract suspend fun insertCars(cars: List<CarEntity>)

    @Query("DELETE FROM busy_periods")
    abstract suspend fun clearBusy()

    @Query("DELETE FROM busy_periods WHERE carId = :carId")
    abstract suspend fun clearBusyFor(carId: String)

    @Insert
    abstract suspend fun insertBusy(periods: List<BusyEntity>)

    @Query("SELECT * FROM my_bookings ORDER BY bookedAt DESC")
    abstract fun observeMyBookings(): Flow<List<SavedBookingEntity>>

    @Upsert
    abstract suspend fun upsertBooking(booking: SavedBookingEntity)

    @Query("UPDATE my_bookings SET status = :status WHERE id = :id")
    abstract suspend fun updateBookingStatus(id: String, status: BookingStatus)

    @Query("SELECT status FROM my_bookings WHERE id = :id")
    abstract suspend fun bookingStatus(id: String): BookingStatus?

    /**
     * Saves [status] only if [BookingFlow] allows reaching it from the saved one. Replies can arrive out of
     * order, so a poll answered before a cancellation must not move the booking back from cancelled to confirmed.
     */
    @Transaction
    open suspend fun saveBookingStatus(id: String, status: BookingStatus) {
        val saved = bookingStatus(id) ?: return
        if (BookingFlow.canMove(saved, status)) updateBookingStatus(id, status)
    }

    /** Saves the server's copy of a booking: adds it if no earlier save succeeded, otherwise as [saveBookingStatus]. */
    @Transaction
    open suspend fun saveBooking(booking: SavedBookingEntity) {
        val saved = bookingStatus(booking.id)
        when {
            saved == null -> upsertBooking(booking)
            BookingFlow.canMove(saved, booking.status) -> updateBookingStatus(booking.id, booking.status)
        }
    }

    @Transaction
    open suspend fun replaceFleet(fleet: FleetResponse) {
        clearCars()
        clearBusy()
        insertCars(fleet.cars.mapIndexed { i, car ->
            CarEntity(car.id, car.name, car.year, car.category, car.seats, car.transmission, car.dailyRate.shillings, car.branch, i)
        })
        insertBusy(fleet.busy.flatMap { (carId, periods) -> periods.map { BusyEntity(carId, it.startDay, it.endDay) } })
    }

    /** A live update replaces one car's bookings. */
    @Transaction
    open suspend fun applyAvailability(change: AvailabilityChanged) {
        clearBusyFor(change.carId)
        insertBusy(change.busy.map { BusyEntity(change.carId, it.startDay, it.endDay) })
    }
}

/** Version 2 keeps the renter's own bookings. */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `my_bookings` (`id` TEXT NOT NULL, `accessToken` TEXT NOT NULL, " +
                "`carName` TEXT NOT NULL, `startDay` INTEGER NOT NULL, `endDay` INTEGER NOT NULL, " +
                "`status` TEXT NOT NULL, `bookedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        )
    }
}

@Database(entities = [CarEntity::class, BusyEntity::class, SavedBookingEntity::class], version = 2, exportSchema = true)
abstract class RentalDatabase : RoomDatabase() {
    abstract fun rental(): RentalDao

    companion object {
        fun create(context: Context): RentalDatabase =
            Room.databaseBuilder(context, RentalDatabase::class.java, "rental.db").addMigrations(MIGRATION_1_2).build()
    }
}
