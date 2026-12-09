package me.mpairwelauben.rental.ui.book

import me.mpairwelauben.rental.shared.Car
import me.mpairwelauben.rental.shared.MobileMoneyNumber
import me.mpairwelauben.rental.shared.PermitNumber
import me.mpairwelauben.rental.shared.PlacedBooking
import me.mpairwelauben.rental.shared.Pricing
import me.mpairwelauben.rental.shared.Quote
import me.mpairwelauben.rental.shared.RentalPeriod

sealed interface Notice {
    data object CarGone : Notice
    data object NoPermitFound : Notice
    data object ScanFailed : Notice
    data object Unreachable : Notice
    data class Refused(val message: String) : Notice
}

/** Everything the booking screen shows. Only [BookingReducer] makes a new one. */
data class BookingState(
    val period: RentalPeriod,
    val car: Car? = null,
    val name: String = "",
    val permit: String = "",
    val phone: String = "",
    val scanning: Boolean = false,
    val submitting: Boolean = false,
    val notice: Notice? = null,
    val booked: PlacedBooking? = null,
) {
    val quote: Quote? get() = car?.let { Pricing.quote(it, period) }
    val permitValid: Boolean get() = PermitNumber.parse(permit) != null
    val phoneNetwork get() = MobileMoneyNumber.parse(phone)?.network
    val canSubmit: Boolean
        get() = car != null && name.trim().length >= 2 && permitValid && phoneNetwork != null && !submitting && !scanning
}

/** Every event that can change the booking screen: what the user did, and what came back from side effects. */
sealed interface BookingMsg {
    data class CarLoaded(val car: Car?) : BookingMsg
    data class NameChanged(val value: String) : BookingMsg
    data class PermitChanged(val value: String) : BookingMsg
    data class PhoneChanged(val value: String) : BookingMsg
    data object ScanStarted : BookingMsg
    data class ScanFinished(val recognisedText: String) : BookingMsg
    data object ScanFailed : BookingMsg
    data object Submitted : BookingMsg
    data class Booked(val placed: PlacedBooking) : BookingMsg
    data class Refused(val message: String) : BookingMsg
    data object Unreachable : BookingMsg
    data object Navigated : BookingMsg
}

/** MVI reducer: a pure function from the current state and one message to the next state. */
object BookingReducer {
    fun reduce(state: BookingState, msg: BookingMsg): BookingState = when (msg) {
        is BookingMsg.CarLoaded -> state.copy(car = msg.car, notice = if (msg.car == null) Notice.CarGone else null)
        is BookingMsg.NameChanged -> state.copy(name = msg.value, notice = null)
        is BookingMsg.PermitChanged -> state.copy(permit = msg.value.uppercase(), notice = null)
        is BookingMsg.PhoneChanged -> state.copy(phone = msg.value, notice = null)
        BookingMsg.ScanStarted -> state.copy(scanning = true, notice = null)
        is BookingMsg.ScanFinished -> PermitNumber.findIn(msg.recognisedText)
            ?.let { state.copy(scanning = false, permit = it.value) }
            ?: state.copy(scanning = false, notice = Notice.NoPermitFound)
        BookingMsg.ScanFailed -> state.copy(scanning = false, notice = Notice.ScanFailed)
        BookingMsg.Submitted -> if (state.canSubmit) state.copy(submitting = true, notice = null) else state
        is BookingMsg.Booked -> state.copy(submitting = false, booked = msg.placed)
        is BookingMsg.Refused -> state.copy(submitting = false, notice = Notice.Refused(msg.message))
        BookingMsg.Unreachable -> state.copy(submitting = false, notice = Notice.Unreachable)
        BookingMsg.Navigated -> state.copy(booked = null)
    }
}
