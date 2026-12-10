package me.mpairwelauben.rental.domain

import android.net.Uri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import me.mpairwelauben.rental.shared.BookRequest
import me.mpairwelauben.rental.shared.Booking
import me.mpairwelauben.rental.shared.BookingProblem
import me.mpairwelauben.rental.shared.BookingStatus
import me.mpairwelauben.rental.shared.PlacedBooking
import me.mpairwelauben.rental.shared.BookingRejected
import me.mpairwelauben.rental.shared.Car
import me.mpairwelauben.rental.shared.ConnectionState
import me.mpairwelauben.rental.shared.RentalPeriod
import me.mpairwelauben.rental.shared.backoffDelayMillis

data class FleetSnapshot(val cars: List<Car>, val busy: Map<String, List<RentalPeriod>>)

/** A booking made from this phone, with the token needed to read or cancel it. */
data class SavedBooking(
    val id: String,
    val accessToken: String,
    val carName: String,
    val period: RentalPeriod,
    val status: BookingStatus,
)

interface BookingRepository {
    val myBookings: Flow<List<SavedBooking>>

    /** Books and keeps the booking on the phone. Throws [BookingRejected] or a network error. */
    suspend fun place(request: BookRequest): PlacedBooking

    /** Fetches the latest status and saves it. */
    suspend fun refresh(id: String, accessToken: String): Booking

    /** Refreshes every saved booking that can still change. Offline, the saved statuses stay as they are. */
    suspend fun refreshSaved()

    /** Asks to cancel and saves the result, which is the booking as it now stands. */
    suspend fun cancel(id: String, accessToken: String): Booking
}

interface FleetRepository {
    val fleet: Flow<FleetSnapshot>
    suspend fun refresh(): Boolean

    /** Keeps the saved availability current for as long as it is collected, and reports the connection. */
    fun live(): Flow<ConnectionState>
}

fun interface PermitScanner {
    /** Returns all text recognised in the photo. */
    suspend fun read(image: Uri): String
}

sealed interface BookingOutcome {
    data class Booked(val placed: PlacedBooking) : BookingOutcome
    data class Refused(val problem: BookingProblem) : BookingOutcome
    data object Unreachable : BookingOutcome
}

/** Books a car, retrying network failures with the same idempotency key so a retry can't book twice. */
class BookCarUseCase(
    private val bookings: BookingRepository,
    private val maxAttempts: Int = 3,
    private val waitBeforeRetry: suspend (attempt: Int) -> Unit = { delay(backoffDelayMillis(it)) },
) {
    suspend operator fun invoke(request: BookRequest): BookingOutcome {
        var failures = 0
        while (true) {
            try {
                return BookingOutcome.Booked(bookings.place(request))
            } catch (e: BookingRejected) {
                return BookingOutcome.Refused(e.problem)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (++failures >= maxAttempts) return BookingOutcome.Unreachable
                waitBeforeRetry(failures)
            }
        }
    }
}
