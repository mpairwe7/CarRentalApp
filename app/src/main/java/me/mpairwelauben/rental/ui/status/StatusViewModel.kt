package me.mpairwelauben.rental.ui.status

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import me.mpairwelauben.rental.domain.BookingRepository
import me.mpairwelauben.rental.shared.Booking
import me.mpairwelauben.rental.shared.BookingStatus
import me.mpairwelauben.rental.shared.backoffDelayMillis

data class StatusUiState(
    val booking: Booking? = null,
    val offline: Boolean = false,
    val cancelling: Boolean = false,
    val cancelFailed: Boolean = false,
    /** The server said no, for example because its day has reached the start day while the phone's hasn't. */
    val cancelRefused: Boolean = false,
    /** False while the phone couldn't save this booking (a full disk), so it is missing from My bookings. */
    val savedOnPhone: Boolean = true,
    val today: Long = 0,
) {
    /** Matches the server rule: awaiting the deposit, or confirmed and not yet started. */
    val canCancel: Boolean
        get() = !cancelling && !cancelRefused && booking != null && (
            booking.status == BookingStatus.AWAITING_DEPOSIT ||
                (booking.status == BookingStatus.CONFIRMED && booking.period.startDay > today)
            )
}

/**
 * Polls the booking until the deposit settles. A short wait like this doesn't justify a WebSocket:
 * a few small requests, then it stops by itself.
 */
class StatusViewModel(
    private val bookingId: String,
    private val accessToken: String,
    private val bookings: BookingRepository,
    private val today: () -> Long,
    pollMillis: Long = 3_000,
) : ViewModel() {
    private data class Cancel(
        val running: Boolean = false,
        val failed: Boolean = false,
        val refused: Boolean = false,
        val result: Booking? = null,
    )

    private val cancel = MutableStateFlow(Cancel())

    private val savedOnPhone = bookings.myBookings.map { saved -> saved.any { it.id == bookingId } }

    private val polling = flow {
        var failures = 0
        var latest: Booking? = null
        while (true) {
            try {
                val booking = bookings.refresh(bookingId, accessToken)
                latest = booking
                failures = 0
                emit(StatusUiState(booking))
                // Each poll also saves the booking on the phone, so keep going while that hasn't worked yet.
                if (booking.status != BookingStatus.AWAITING_DEPOSIT && savedOnPhone.first()) return@flow
                delay(pollMillis)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emit(StatusUiState(latest, offline = true))
                delay(backoffDelayMillis(failures++))
            }
        }
    }

    val state: StateFlow<StatusUiState> = combine(polling, cancel, savedOnPhone) { polled, cancel, savedOnPhone ->
        val booking = cancel.result ?: polled.booking
        polled.copy(
            booking = booking,
            cancelling = cancel.running,
            // A lost reply can hide a cancellation that went through. Once the server shows it, there's no error.
            cancelFailed = cancel.failed && booking?.status != BookingStatus.CANCELLED,
            cancelRefused = cancel.refused,
            savedOnPhone = savedOnPhone,
            today = today(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StatusUiState(today = today()))

    fun cancel() {
        if (cancel.value.running) return
        cancel.value = Cancel(running = true)
        viewModelScope.launch {
            cancel.value = try {
                // The server answers a refusal with the booking as it stands, still holding the car.
                bookings.cancel(bookingId, accessToken).let { Cancel(refused = it.status.holdsCar, result = it) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                reconcileAfterFailedCancel()
            }
        }
    }

    /**
     * The reply may have been lost after the server cancelled, and polling has stopped for a confirmed booking.
     * Ask for the status once: report failure only if the booking still holds the car, or the server can't be reached.
     */
    private suspend fun reconcileAfterFailedCancel(): Cancel {
        val now = try {
            bookings.refresh(bookingId, accessToken)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        return Cancel(failed = now == null || now.status.holdsCar, result = now)
    }
}
