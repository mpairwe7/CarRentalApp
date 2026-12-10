package me.mpairwelauben.rental.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import kotlin.test.assertEquals
import me.mpairwelauben.rental.shared.Booking
import me.mpairwelauben.rental.shared.BookingStatus
import me.mpairwelauben.rental.shared.RentalPeriod
import me.mpairwelauben.rental.shared.SampleFleet
import me.mpairwelauben.rental.shared.Ugx
import me.mpairwelauben.rental.ui.book.BookingMsg
import me.mpairwelauben.rental.ui.book.BookingReducer
import me.mpairwelauben.rental.ui.book.BookingScreen
import me.mpairwelauben.rental.ui.book.BookingState
import me.mpairwelauben.rental.ui.status.StatusScreen
import me.mpairwelauben.rental.ui.status.StatusUiState
import me.mpairwelauben.rental.ui.theme.RentalTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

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
    }
}
