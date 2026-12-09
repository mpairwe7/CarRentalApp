package me.mpairwelauben.rental.ui.book

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.mpairwelauben.rental.domain.BookCarUseCase
import me.mpairwelauben.rental.domain.BookingOutcome
import me.mpairwelauben.rental.domain.FleetRepository
import me.mpairwelauben.rental.domain.PermitScanner
import me.mpairwelauben.rental.shared.BookRequest
import me.mpairwelauben.rental.shared.RentalPeriod

/** Turns screen events into [BookingMsg]s, runs the side effects, and feeds their results back to the reducer. */
class BookingViewModel(
    private val carId: String,
    period: RentalPeriod,
    private val savedState: SavedStateHandle,
    private val fleet: FleetRepository,
    private val bookCar: BookCarUseCase,
    private val scanner: PermitScanner,
) : ViewModel() {
    private val _state = MutableStateFlow(BookingState(period))
    val state: StateFlow<BookingState> = _state.asStateFlow()

    /** Kept in saved state, so a retry after the app was killed still sends the same key. */
    private var checkoutKey: String
        get() = savedState.get<String>(KEY) ?: UUID.randomUUID().toString().also { savedState[KEY] = it }
        set(value) { savedState[KEY] = value }

    init {
        viewModelScope.launch { dispatch(BookingMsg.CarLoaded(fleet.fleet.first().cars.find { it.id == carId })) }
    }

    private fun dispatch(msg: BookingMsg) = _state.update { BookingReducer.reduce(it, msg) }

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
        if (!_state.value.canSubmit) return
        dispatch(BookingMsg.Submitted)
        val form = _state.value
        val request = BookRequest(checkoutKey, carId, form.period, form.name.trim(), form.permit, form.phone)
        viewModelScope.launch {
            val msg = when (val outcome = bookCar(request)) {
                is BookingOutcome.Booked -> BookingMsg.Booked(outcome.placed)
                is BookingOutcome.Refused -> {
                    checkoutKey = UUID.randomUUID().toString() // the next attempt is a new checkout
                    BookingMsg.Refused(outcome.message)
                }
                BookingOutcome.Unreachable -> BookingMsg.Unreachable
            }
            dispatch(msg)
        }
    }

    private companion object {
        const val KEY = "checkoutKey"
    }
}
