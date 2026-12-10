package me.mpairwelauben.rental.data

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.tasks.await
import me.mpairwelauben.rental.domain.BookingRepository
import me.mpairwelauben.rental.domain.FleetRepository
import me.mpairwelauben.rental.domain.FleetSnapshot
import me.mpairwelauben.rental.domain.PermitScanner
import me.mpairwelauben.rental.domain.SavedBooking
import me.mpairwelauben.rental.shared.BookRequest
import me.mpairwelauben.rental.shared.Booking
import me.mpairwelauben.rental.shared.PlacedBooking
import me.mpairwelauben.rental.shared.AvailabilityFeed
import me.mpairwelauben.rental.shared.ConnectionState
import me.mpairwelauben.rental.shared.FeedUpdate
import me.mpairwelauben.rental.shared.RentalPeriod
import me.mpairwelauben.rental.shared.RentalRemote

/** Shows the saved fleet at once; a download or a live update replaces it in Room. */
class CachedFleetRepository(
    private val dao: RentalDao,
    private val remote: RentalRemote,
    private val feed: AvailabilityFeed,
) : FleetRepository {

    override val fleet: Flow<FleetSnapshot> = combine(dao.observeCars(), dao.observeBusy()) { cars, busy ->
        FleetSnapshot(
            cars = cars.map(CarEntity::toCar),
            busy = busy.groupBy({ it.carId }, { RentalPeriod(it.startDay, it.endDay) }),
        )
    }

    override suspend fun refresh(): Boolean = try {
        dao.replaceFleet(remote.fleet())
        true
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        false
    }

    override fun live(): Flow<ConnectionState> = feed.connect()
        .onEach { if (it is FeedUpdate.Availability) dao.applyAvailability(it.change) }
        .filterIsInstance<FeedUpdate.Connection>()
        .map { it.state }
}

class RoomBookingRepository(
    private val remote: RentalRemote,
    private val dao: RentalDao,
    private val clock: () -> Long = System::currentTimeMillis,
) : BookingRepository {

    override val myBookings: Flow<List<SavedBooking>> = dao.observeMyBookings().map { rows ->
        rows.map { SavedBooking(it.id, it.accessToken, it.carName, RentalPeriod(it.startDay, it.endDay), it.status) }
    }

    // The server has the booking now. If saving it here fails (a full disk), the renter still goes on to its
    // status screen with the token in hand, which warns that it isn't in My bookings; each status check there
    // saves it again. Letting the error out would make the caller retry, then drop the booking.
    // A renter who has already left that screen has no token in hand, so the unwritten booking waits in [unsaved].
    override suspend fun place(request: BookRequest): PlacedBooking =
        remote.book(request).also { save(it.booking, it.accessToken) }

    override suspend fun refresh(id: String, accessToken: String): Booking =
        remote.booking(id, accessToken).also { save(it, accessToken) }

    override suspend fun refreshSaved() = quietly {
        unsaved.values.toList().forEach { (booking, accessToken) -> save(booking, accessToken) }
        // Only bookings that still hold a car can change; the rest are final. A failed request keeps that
        // booking's saved status and moves on, so one dropped request doesn't leave the rest stale.
        dao.observeMyBookings().first().filter { it.status.holdsCar }.forEach { quietly { refresh(it.id, it.accessToken) } }
    }

    override suspend fun cancel(id: String, accessToken: String): Booking =
        remote.cancelBooking(id, accessToken).also { save(it, accessToken) }

    /** The server's latest copy of each booking that couldn't be written, with its token, until a write succeeds. */
    private val unsaved = ConcurrentHashMap<String, Pair<Booking, String>>()

    /** The saved copy only feeds My bookings, so failing to write it never hides the server's answer. */
    private suspend fun save(b: Booking, accessToken: String) {
        try {
            dao.saveBooking(SavedBookingEntity(b.id, accessToken, b.carName, b.period.startDay, b.period.endDay, b.status, clock()))
            unsaved.remove(b.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            unsaved[b.id] = b to accessToken
        }
    }

    private suspend fun quietly(step: suspend () -> Unit) {
        try {
            step()
        } catch (e: CancellationException) {
            throw e
        } catch (ignored: Exception) {
        }
    }
}

/** Reads the permit with ML Kit's on-device Latin text recogniser. Works offline once Play services has the model. */
class MlKitPermitScanner(private val context: Context) : PermitScanner {
    override suspend fun read(image: Uri): String {
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        return try {
            recognizer.process(InputImage.fromFilePath(context, image)).await().text
        } finally {
            recognizer.close()
        }
    }
}
