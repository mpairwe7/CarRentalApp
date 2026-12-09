package me.mpairwelauben.rental.data

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.tasks.await
import me.mpairwelauben.rental.domain.FleetRepository
import me.mpairwelauben.rental.domain.FleetSnapshot
import me.mpairwelauben.rental.domain.PermitScanner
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
