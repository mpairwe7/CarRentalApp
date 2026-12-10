package me.mpairwelauben.rental.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import me.mpairwelauben.rental.R
import me.mpairwelauben.rental.shared.BookingStatus

/** Short status for lists. The status screen uses the longer headline strings. */
@Composable
fun BookingStatus.label(): String = stringResource(
    when (this) {
        BookingStatus.AWAITING_DEPOSIT -> R.string.label_awaiting_deposit
        BookingStatus.CONFIRMED -> R.string.label_confirmed
        BookingStatus.DEPOSIT_FAILED -> R.string.label_deposit_failed
        BookingStatus.EXPIRED -> R.string.label_expired
        BookingStatus.CANCELLED -> R.string.label_cancelled
    },
)
