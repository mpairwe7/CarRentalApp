package me.mpairwelauben.rental.domain

import android.net.Uri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import me.mpairwelauben.rental.shared.BookRequest
import me.mpairwelauben.rental.shared.PlacedBooking
import me.mpairwelauben.rental.shared.BookingRejected
import me.mpairwelauben.rental.shared.Car
import me.mpairwelauben.rental.shared.ConnectionState
import me.mpairwelauben.rental.shared.RentalPeriod
import me.mpairwelauben.rental.shared.RentalRemote
import me.mpairwelauben.rental.shared.backoffDelayMillis

data class FleetSnapshot(val cars: List<Car>, val busy: Map<String, List<RentalPeriod>>)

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
    data class Refused(val message: String) : BookingOutcome
    data object Unreachable : BookingOutcome
}

/** Books a car, retrying network failures with the same idempotency key so a retry can't book twice. */
class BookCarUseCase(
    private val remote: RentalRemote,
    private val maxAttempts: Int = 3,
    private val waitBeforeRetry: suspend (attempt: Int) -> Unit = { delay(backoffDelayMillis(it)) },
) {
    suspend operator fun invoke(request: BookRequest): BookingOutcome {
        var failures = 0
        while (true) {
            try {
                return BookingOutcome.Booked(remote.book(request))
            } catch (e: BookingRejected) {
                return BookingOutcome.Refused(e.problem.message)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (++failures >= maxAttempts) return BookingOutcome.Unreachable
                waitBeforeRetry(failures)
            }
        }
    }
}
