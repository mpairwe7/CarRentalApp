package me.mpairwelauben.rental

import android.app.Application
import android.content.Context
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.CreationExtras
import io.ktor.client.engine.okhttp.OkHttp
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import me.mpairwelauben.rental.data.CachedFleetRepository
import me.mpairwelauben.rental.data.RoomBookingRepository
import me.mpairwelauben.rental.data.MlKitPermitScanner
import me.mpairwelauben.rental.data.RentalDatabase
import me.mpairwelauben.rental.domain.BookCarUseCase
import me.mpairwelauben.rental.domain.BookingRepository
import me.mpairwelauben.rental.domain.FleetRepository
import me.mpairwelauben.rental.domain.PermitScanner
import me.mpairwelauben.rental.ui.book.DriverDraft
import me.mpairwelauben.rental.ui.book.OpenCheckouts
import me.mpairwelauben.rental.shared.AvailabilityFeed
import me.mpairwelauben.rental.shared.RentalApi
import me.mpairwelauben.rental.shared.RentalRemote
import me.mpairwelauben.rental.shared.createRentalHttpClient

class RentalApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

/** The object graph, built by hand. */
class AppContainer(context: Context) {
    private val http = createRentalHttpClient(OkHttp.create())
    private val wsBase = BuildConfig.API_BASE_URL.replaceFirst("http", "ws")

    private val dao = RentalDatabase.create(context).rental()
    private val remote: RentalRemote = RentalApi(http, BuildConfig.API_BASE_URL)

    val fleet: FleetRepository = CachedFleetRepository(dao, remote, AvailabilityFeed(http, "$wsBase/availability"))
    val bookings: BookingRepository = RoomBookingRepository(remote, dao)
    val bookCar = BookCarUseCase(bookings)
    val scanner: PermitScanner = MlKitPermitScanner(context)
    val today: () -> Long = { LocalDate.now().toEpochDay() }
    val driverDraft = DriverDraft()
    val checkouts = OpenCheckouts()

    /** Outlives screens, so work that must finish (saving a booking the server accepted) isn't cut off by Back. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
}

val CreationExtras.container: AppContainer get() = (this[APPLICATION_KEY] as RentalApp).container
