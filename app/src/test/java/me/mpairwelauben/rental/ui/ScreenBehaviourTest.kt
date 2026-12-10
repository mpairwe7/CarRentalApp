package me.mpairwelauben.rental.ui

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import me.mpairwelauben.rental.domain.FleetSnapshot
import me.mpairwelauben.rental.shared.Booking
import me.mpairwelauben.rental.shared.BookingStatus
import me.mpairwelauben.rental.shared.ConnectionState
import me.mpairwelauben.rental.shared.RentalPeriod
import me.mpairwelauben.rental.shared.SampleFleet
import me.mpairwelauben.rental.shared.Ugx
import me.mpairwelauben.rental.ui.book.BookingMsg
import me.mpairwelauben.rental.ui.book.BookingReducer
import me.mpairwelauben.rental.ui.book.BookingScreen
import me.mpairwelauben.rental.ui.book.BookingState
import me.mpairwelauben.rental.ui.fleet.FleetScreen
import me.mpairwelauben.rental.ui.fleet.FleetUiState
import me.mpairwelauben.rental.ui.fleet.fleetRows
import me.mpairwelauben.rental.ui.status.StatusScreen
import me.mpairwelauben.rental.ui.status.StatusUiState
import me.mpairwelauben.rental.ui.theme.RentalTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSettings

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class ScreenBehaviourTest {
    @get:Rule val rule = createComposeRule()

    private val car = SampleFleet.cars.first { it.id == "rav4" }
    private val booking = Booking(
        "bk1", car.id, car.name, RentalPeriod(105, 107), "Sarah Nakato", "UG48217735", "+256772123456",
        Ugx(360_000), car.category.deposit, BookingStatus.CONFIRMED, 0, branch = car.branch,
    )

    @Test
    fun `cancelling asks first, and Keep booking keeps it`() {
        var cancels = 0
        rule.setContent { RentalTheme { StatusScreen(StatusUiState(booking, today = 100), {}, { cancels++ }) } }
        val confirm = hasText("Cancel booking") and hasAnyAncestor(isDialog())

        rule.onNodeWithText("Cancel booking").performClick()
        rule.onNodeWithText("Keep booking").performClick()
        assertEquals(0, cancels)

        rule.onNodeWithText("Cancel booking").performClick()
        rule.onNode(hasText("bk1", substring = true) and hasAnyAncestor(isDialog())).assertExists("the dialog gives the reference to quote")
        rule.onNode(confirm).performClick()
        assertEquals(1, cancels)
    }

    @Test
    fun `tapping Pay with a wrong number says what to fix and moves focus there`() {
        var state by mutableStateOf(
            BookingState(RentalPeriod(101, 103), car = car, name = "Sarah Nakato", permit = "UG48217735", phone = "0712 345678"),
        )
        rule.setContent {
            RentalTheme {
                BookingScreen(state, {}, {}, {}, {}, {}, onSubmit = { state = BookingReducer.reduce(state, BookingMsg.Submitted) })
            }
        }
        rule.onNodeWithText("Pay", substring = true).performScrollTo().performClick()

        rule.onNodeWithText("Enter an MTN or Airtel Uganda number, like 0772 123456").assertExists()
        rule.onNode(hasSetTextAction() and hasText("0712 345678")).assertIsFocused()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Error, "Enter an MTN or Airtel Uganda number, like 0772 123456"))
    }

    @Test
    fun `rebuilding the screen after a wrong Pay, as on rotating or unfolding, leaves focus alone`() {
        val shown = BookingState(RentalPeriod(101, 103), car = car, name = "Sarah Nakato", permit = "UG48217735", phone = "0712 345678", invalidSubmits = 1)
        rule.setContent { RentalTheme { BookingScreen(shown, {}, {}, {}, {}, {}, {}) } }

        rule.onNode(hasSetTextAction() and hasText("0712 345678")).assertIsNotFocused()
    }

    @Test
    fun `a first launch with no network says the cars couldn't load, not that saved ones are shown`() {
        rule.setContent {
            RentalTheme { FleetScreen(FleetUiState(connection = ConnectionState.Offline(4_000), loading = false, offline = true), {}, {}, {}, {}, {}) }
        }

        rule.onNodeWithText("showing the saved fleet", substring = true).assertDoesNotExist()
        rule.onNodeWithText("Couldn't load the cars", substring = true).assert(isAnnounced)
    }

    @Test
    fun `car rows say what a tap does, and a taken car is disabled`() {
        val period = RentalPeriod(101, 104)
        val snapshot = FleetSnapshot(SampleFleet.cars, mapOf("vitz" to listOf(RentalPeriod(102, 103))))
        rule.setContent {
            RentalTheme { FleetScreen(FleetUiState(fleetRows(snapshot, null, period), period = period, loading = false, noFleet = false), {}, {}, {}, {}, {}) }
        }
        rule.onNodeWithText("Toyota Vitz", substring = true).assertIsNotEnabled()
        rule.onNodeWithText("Toyota Premio", substring = true).assert(hasClickLabel("book this car")).assertIsEnabled()
    }

    @Test
    fun `name and phone declare their autofill types, and sending is spoken`() {
        val state = BookingState(RentalPeriod(101, 103), car = car, name = "Sarah Nakato", permit = "UG48217735", phone = "0772123456")
        rule.setContent { RentalTheme { BookingScreen(state.copy(submitting = true), {}, {}, {}, {}, {}, {}) } }

        rule.onNode(hasSetTextAction() and hasText("Sarah Nakato"))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ContentType, ContentType.PersonFullName))
        rule.onNode(hasSetTextAction() and hasText("0772123456"))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ContentType, ContentType.PhoneNumber))
        rule.onNodeWithContentDescription("Sending your booking").assertExists()
        rule.onNodeWithText("Toyota RAV4", substring = true).assert(isHeading())
    }

    @Test
    fun `a permit read from a photo is announced with a request to check it`() {
        val state = BookingState(RentalPeriod(101, 103), car = car, permit = "UG48217735", permitScanned = true)
        rule.setContent { RentalTheme { BookingScreen(state, {}, {}, {}, {}, {}, {}) } }
        rule.onNodeWithText("Read from your photo. Check it matches your permit.").assert(isAnnounced)
    }

    @Test
    fun `the status headline is a heading, and a failed cancel is announced`() {
        rule.setContent { RentalTheme { StatusScreen(StatusUiState(booking, today = 100, cancelFailed = true), {}, {}) } }
        rule.onNodeWithText("Booked. See you at pickup").assert(isHeading()).assert(isAnnounced)
        rule.onNodeWithText("Couldn't cancel", substring = true).assert(isAnnounced)
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
    fun `on a tablet the form keeps a readable width`() {
        val state = BookingState(RentalPeriod(101, 103), car = car, name = "Sarah Nakato")
        rule.setContent { RentalTheme { BookingScreen(state, {}, {}, {}, {}, {}, {}) } }
        val field = rule.onNode(hasSetTextAction() and hasText("Sarah Nakato")).getUnclippedBoundsInRoot()
        assertTrue(field.width <= 600.dp, "field is ${field.width} wide")
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
    fun `on a tablet cars sit side by side`() {
        val rows = fleetRows(FleetSnapshot(SampleFleet.cars, emptyMap()), null, null)
        rule.setContent { RentalTheme { FleetScreen(FleetUiState(rows, loading = false, noFleet = false), {}, {}, {}, {}, {}) } }
        val first = rule.onNodeWithText("Toyota Vitz", substring = true).getUnclippedBoundsInRoot()
        val second = rule.onNodeWithText("Toyota Premio", substring = true).getUnclippedBoundsInRoot()
        assertEquals(first.top, second.top)
        assertTrue(second.left >= first.right, "the second car starts where the first ends")
    }

    @Test
    fun `the payment deadline follows the phone's 24-hour clock`() {
        ShadowSettings.set24HourTimeFormat(true)
        val deadline = Instant.parse("2026-12-12T14:32:00Z").atZone(ZoneId.systemDefault())
        val awaiting = booking.copy(status = BookingStatus.AWAITING_DEPOSIT, holdExpiresAt = deadline.toInstant().toEpochMilli())
        rule.setContent { RentalTheme { StatusScreen(StatusUiState(awaiting, today = 100), {}, {}) } }

        rule.onNodeWithText("Approve by ${deadline.format(DateTimeFormatter.ofPattern("HH:mm"))}.", substring = true).assertExists()
    }

    @Test
    @Config(qualifiers = "w740dp-h360dp-land-xhdpi", fontScale = 1.5f)
    fun `in landscape with large text every status action can still be reached`() {
        rule.setContent { RentalTheme { StatusScreen(StatusUiState(booking, today = 100, cancelFailed = true), {}, {}) } }
        rule.onNodeWithText("Back to cars").performScrollTo().assertIsDisplayed()
    }

    private val isAnnounced = SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite)

    private fun hasClickLabel(label: String) =
        SemanticsMatcher("onClick label is '$label'") { it.config.getOrNull(SemanticsActions.OnClick)?.label == label }
}
