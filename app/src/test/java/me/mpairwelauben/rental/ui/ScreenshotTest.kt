package me.mpairwelauben.rental.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.core.graphics.applyCanvas
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import me.mpairwelauben.rental.domain.FleetSnapshot
import me.mpairwelauben.rental.domain.SavedBooking
import me.mpairwelauben.rental.shared.Booking
import me.mpairwelauben.rental.shared.BookingStatus
import me.mpairwelauben.rental.shared.ConnectionState
import me.mpairwelauben.rental.shared.RentalPeriod
import me.mpairwelauben.rental.shared.SampleFleet
import me.mpairwelauben.rental.shared.Ugx
import me.mpairwelauben.rental.ui.book.BookingScreen
import me.mpairwelauben.rental.ui.book.BookingState
import me.mpairwelauben.rental.ui.fleet.FleetScreen
import me.mpairwelauben.rental.ui.fleet.FleetUiState
import me.mpairwelauben.rental.ui.fleet.fleetRows
import me.mpairwelauben.rental.ui.mybookings.MyBookingsScreen
import me.mpairwelauben.rental.ui.status.StatusScreen
import me.mpairwelauben.rental.ui.status.StatusUiState
import me.mpairwelauben.rental.ui.theme.RentalTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders every screen at the window sizes and settings the audit checks, saves each render under
 * `app/build/screenshots` for people to look at, and runs the accessibility checks on it.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
// shortcut: Robolectric needs Java 21 for SDK 36 and the build uses 17; move to 36 with the JDK.
@Config(application = Application::class, sdk = [35])
class ScreenshotTest(private val screen: String) {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test @Config(qualifiers = "w360dp-h740dp-xhdpi")
    fun phone() = captureAll("phone")

    @Test @Config(qualifiers = "w360dp-h740dp-xhdpi", fontScale = 2f)
    fun phoneLargestFont() = captureAll("phone-font200")

    @Test @Config(qualifiers = "w740dp-h360dp-land-xhdpi")
    fun phoneLandscape() = captureAll("phone-landscape")

    @Test @Config(qualifiers = "w673dp-h841dp-xhdpi")
    fun foldableOpen() = captureAll("foldable")

    @Test @Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
    fun tablet() = captureAll("tablet")

    @Test @Config(qualifiers = "w360dp-h740dp-night-xhdpi")
    fun phoneDark() = captureAll("phone-dark")

    // Draws the window straight into a bitmap: captureToImage waits for a frame that Robolectric's paused clock never draws.
    private fun captureAll(device: String) {
        rule.setContent { RentalTheme { screens.getValue(screen)() } }
        rule.waitForIdle()
        val window = rule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(window.width, window.height, Bitmap.Config.ARGB_8888).applyCanvas { window.draw(this) }
        File("build/screenshots/$device-$screen.png").apply { parentFile!!.mkdirs() }.outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        rule.onRoot().checkAccessibility()
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun names() = screens.keys.map { arrayOf(it) }

        private val today = LocalDate.of(2026, 12, 10).toEpochDay()
        private val period = RentalPeriod(today + 2, today + 5)
        private val snapshot = FleetSnapshot(SampleFleet.cars, mapOf("rav4" to listOf(RentalPeriod(today + 3, today + 4))))
        private val car = SampleFleet.cars.first { it.id == "prado" }
        private val booking = Booking(
            "bk_7Q2M", car.id, car.name, period, "Achieng Mary Okello", "UG1234567", "+256772123456",
            Ugx(1_050_000), car.category.deposit, BookingStatus.AWAITING_DEPOSIT, 0,
            branch = car.branch,
            holdExpiresAt = LocalDate.of(2026, 12, 10).atTime(14, 32).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
        )

        private val screens: Map<String, @Composable () -> Unit> = linkedMapOf(
            "fleet" to {
                FleetScreen(
                    FleetUiState(fleetRows(snapshot, null, period), period = period, connection = ConnectionState.Live, loading = false, noFleet = false),
                    {}, {}, {}, {}, {},
                )
            },
            "fleet-first-launch-offline" to {
                FleetScreen(FleetUiState(connection = ConnectionState.Offline(4_000), loading = false, offline = true), {}, {}, {}, {}, {})
            },
            "booking" to {
                BookingScreen(
                    BookingState(RentalPeriod(today + 2, today + 3), car = car, name = "Achieng Mary Okello", permit = "UG12-345", phone = "0772 123"),
                    {}, {}, {}, {}, {}, {},
                )
            },
            "status-awaiting" to { StatusScreen(StatusUiState(booking, today = today), {}, {}) },
            "status-confirmed" to {
                StatusScreen(StatusUiState(booking.copy(status = BookingStatus.CONFIRMED), today = today, cancelFailed = true), {}, {})
            },
            "my-bookings" to {
                MyBookingsScreen(
                    listOf(
                        SavedBooking("a", "t", car.name, period, BookingStatus.CONFIRMED),
                        SavedBooking("b", "t", "Toyota Vitz", RentalPeriod(today - 9, today - 8), BookingStatus.EXPIRED),
                    ),
                    {}, { _, _ -> },
                )
            },
        )
    }
}
