package me.mpairwelauben.rental.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.serialization.Serializable
import me.mpairwelauben.rental.R
import me.mpairwelauben.rental.container
import me.mpairwelauben.rental.shared.RentalPeriod
import me.mpairwelauben.rental.ui.book.BookingRoute
import me.mpairwelauben.rental.ui.book.BookingViewModel
import me.mpairwelauben.rental.ui.fleet.FleetRoute
import me.mpairwelauben.rental.ui.fleet.FleetViewModel
import me.mpairwelauben.rental.ui.mybookings.MyBookingsRoute
import me.mpairwelauben.rental.ui.mybookings.MyBookingsViewModel
import me.mpairwelauben.rental.ui.status.StatusRoute
import me.mpairwelauben.rental.ui.status.StatusViewModel
import me.mpairwelauben.rental.ui.theme.RentalTheme

sealed interface Destination {
    @Serializable
    data object Fleet : Destination

    @Serializable
    data class Book(val carId: String, val startDay: Long, val endDay: Long) : Destination

    @Serializable
    data class Status(val bookingId: String, val accessToken: String) : Destination

    @Serializable
    data object MyBookings : Destination
}

object ViewModels {
    val fleet = viewModelFactory { initializer { FleetViewModel(container.fleet, container.today, createSavedStateHandle()) } }
    val booking = viewModelFactory {
        initializer {
            val handle = createSavedStateHandle()
            val route = handle.toRoute<Destination.Book>()
            BookingViewModel(
                route.carId, RentalPeriod(route.startDay, route.endDay), handle,
                container.fleet, container.bookCar, container.scanner, container.driverDraft, container.checkouts, container.appScope,
            )
        }
    }
    val myBookings = viewModelFactory { initializer { MyBookingsViewModel(container.bookings) } }
    val status = viewModelFactory {
        initializer {
            val route = createSavedStateHandle().toRoute<Destination.Status>()
            StatusViewModel(route.bookingId, route.accessToken, container.bookings, container.today)
        }
    }
}

@Composable
fun RentalNavHost() {
    val nav = rememberNavController()
    NavHost(nav, startDestination = Destination.Fleet) {
        composable<Destination.Fleet> {
            FleetRoute(
                onBook = { car, period -> nav.navigate(Destination.Book(car.id, period.startDay, period.endDay)) },
                onMyBookings = { nav.navigate(Destination.MyBookings) },
            )
        }
        composable<Destination.Book> {
            BookingRoute(
                onBack = { nav.popBackStack() },
                onBooked = { id, token -> nav.navigate(Destination.Status(id, token)) { popUpTo<Destination.Fleet>() } },
            )
        }
        composable<Destination.Status> {
            StatusRoute(onDone = { nav.popBackStack<Destination.Fleet>(inclusive = false) })
        }
        composable<Destination.MyBookings> {
            MyBookingsRoute(
                onBack = { nav.popBackStack() },
                onOpen = { id, token -> nav.navigate(Destination.Status(id, token)) },
            )
        }
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            RentalTheme {
                // Material3 1.3's Scaffold insets leave out display cutouts, so landscape content could sit under the camera.
                Box(
                    Modifier.background(MaterialTheme.colorScheme.background)
                        .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)),
                ) { RentalNavHost() }
            }
        }
    }
}

/** "Fri 12 Dec" in the phone's language, read when called so a language change shows at once. */
fun formatDay(epochDay: Long): String = LocalDate.ofEpochDay(epochDay).format(DateTimeFormatter.ofPattern("EEE d MMM"))

/** "Fri 12 Dec to Mon 15 Dec · 3 days" */
@Composable
fun RentalPeriod.label(): String = pluralStringResource(R.plurals.dates_chosen, days, formatDay(startDay), formatDay(endDay), days)
