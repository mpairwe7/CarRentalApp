package me.mpairwelauben.rental.ui.status

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import me.mpairwelauben.rental.shared.Booking
import me.mpairwelauben.rental.shared.BookingStatus
import me.mpairwelauben.rental.shared.RentalRemote
import me.mpairwelauben.rental.shared.backoffDelayMillis

data class StatusUiState(val booking: Booking? = null, val offline: Boolean = false)

/**
 * Polls the booking until the deposit settles. A short wait like this doesn't justify a WebSocket:
 * a few small requests, then it stops by itself.
 */
class StatusViewModel(bookingId: String, accessToken: String, remote: RentalRemote, pollMillis: Long = 3_000) : ViewModel() {
    val state: StateFlow<StatusUiState> = flow {
        var failures = 0
        var latest: Booking? = null
        while (true) {
            try {
                val booking = remote.booking(bookingId, accessToken)
                latest = booking
                failures = 0
                emit(StatusUiState(booking))
                if (booking.status != BookingStatus.AWAITING_DEPOSIT) return@flow
                delay(pollMillis)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emit(StatusUiState(latest, offline = true))
                delay(backoffDelayMillis(failures++))
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StatusUiState())
}
