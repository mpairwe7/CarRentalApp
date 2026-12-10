package me.mpairwelauben.rental.ui.book

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import me.mpairwelauben.rental.domain.BookCarUseCase
import me.mpairwelauben.rental.domain.BookingOutcome
import me.mpairwelauben.rental.domain.FleetRepository
import me.mpairwelauben.rental.domain.PermitScanner
import me.mpairwelauben.rental.shared.BookRequest
import me.mpairwelauben.rental.shared.RentalPeriod

/** The driver details last typed, in memory only, so trying another car doesn't mean typing them again. */
class DriverDraft(var name: String = "", var permit: String = "", var phone: String = "")

/**
 * Turns screen events into [BookingMsg]s, runs the side effects, and feeds their results back to the reducer.
 * A booking request runs in [appScope], so leaving the screen mid-request still saves the booking to My bookings.
 */
class BookingViewModel(
    private val carId: String,
    period: RentalPeriod,
    private val savedState: SavedStateHandle,
    private val fleet: FleetRepository,
    private val bookCar: BookCarUseCase,
    private val scanner: PermitScanner,
    private val draft: DriverDraft,
    private val appScope: CoroutineScope,
) : ViewModel() {
    // Saved state brings the form back if the system kills the app while the photo picker is open.
    private val _state = MutableStateFlow(
        BookingState(
            period,
            name = savedState[NAME] ?: draft.name,
            permit = savedState[PERMIT] ?: draft.permit,
            phone = savedState[PHONE] ?: draft.phone,
        ),
    )
    val state: StateFlow<BookingState> = _state.asStateFlow()

    /** Kept in saved state, so a retry after the app was killed still sends the same key. */
    private var checkoutKey: String
        get() = savedState.get<String>(KEY) ?: UUID.randomUUID().toString().also { savedState[KEY] = it }
        set(value) { savedState[KEY] = value }

    init {
        viewModelScope.launch { dispatch(BookingMsg.CarLoaded(fleet.fleet.first().cars.find { it.id == carId })) }
    }

    private fun dispatch(msg: BookingMsg) {
        val form = _state.updateAndGet { BookingReducer.reduce(it, msg) }
        savedState[NAME] = form.name
        savedState[PERMIT] = form.permit
        savedState[PHONE] = form.phone
        draft.name = form.name
        draft.permit = form.permit
        draft.phone = form.phone
    }

    fun onNameChange(value: String) = dispatch(BookingMsg.NameChanged(value))
    fun onPermitChange(value: String) = dispatch(BookingMsg.PermitChanged(value))
    fun onPhoneChange(value: String) = dispatch(BookingMsg.PhoneChanged(value))
    fun onNavigated() = dispatch(BookingMsg.Navigated)

    fun onPermitPhoto(image: Uri) {
        dispatch(BookingMsg.ScanStarted)
        viewModelScope.launch {
            val result = try {
                BookingMsg.ScanFinished(scanner.read(image))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                BookingMsg.ScanFailed
            }
            dispatch(result)
        }
    }

    fun submit() {
        val form = _state.value
        dispatch(BookingMsg.Submitted)
        if (!form.canSubmit) return
        val request = BookRequest(checkoutKey, carId, form.period, form.name.trim(), form.permit, form.phone)
        val outcome = appScope.async { bookCar(request) }
        viewModelScope.launch {
            val msg = when (val result = outcome.await()) {
                is BookingOutcome.Booked -> BookingMsg.Booked(result.placed)
                is BookingOutcome.Refused -> {
                    checkoutKey = UUID.randomUUID().toString() // the next attempt is a new checkout
                    BookingMsg.Refused(result.problem)
                }
                BookingOutcome.Unreachable -> BookingMsg.Unreachable
            }
            dispatch(msg)
        }
    }

    private companion object {
        const val KEY = "checkoutKey"
        const val NAME = "name"
        const val PERMIT = "permit"
        const val PHONE = "phone"
    }
}
