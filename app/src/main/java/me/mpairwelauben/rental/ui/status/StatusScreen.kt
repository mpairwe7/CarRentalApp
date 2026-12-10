package me.mpairwelauben.rental.ui.status

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import me.mpairwelauben.rental.R
import me.mpairwelauben.rental.shared.BookingStatus
import me.mpairwelauben.rental.ui.ViewModels
import me.mpairwelauben.rental.ui.formatDay

@Composable
fun StatusRoute(onDone: () -> Unit, viewModel: StatusViewModel = viewModel(factory = ViewModels.status)) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    StatusScreen(state, onDone, viewModel::cancel)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatusScreen(state: StatusUiState, onDone: () -> Unit, onCancel: () -> Unit) {
    Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.your_booking)) }) }) { padding ->
        val booking = state.booking
        if (booking == null) {
            Column(
                Modifier.fillMaxSize().padding(padding).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CircularProgressIndicator()
                if (state.offline) {
                    Text(stringResource(R.string.status_offline), modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                }
            }
            return@Scaffold
        }
        Column(
            Modifier.fillMaxSize().padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val headline = when (booking.status) {
                BookingStatus.AWAITING_DEPOSIT -> stringResource(R.string.status_awaiting_deposit)
                BookingStatus.CONFIRMED -> stringResource(R.string.status_confirmed)
                BookingStatus.DEPOSIT_FAILED -> stringResource(R.string.status_deposit_failed)
                BookingStatus.EXPIRED -> stringResource(R.string.status_expired)
                BookingStatus.CANCELLED -> stringResource(R.string.status_cancelled)
            }
            Text(headline, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            if (booking.status == BookingStatus.AWAITING_DEPOSIT) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (state.offline) Text(stringResource(R.string.status_offline), style = MaterialTheme.typography.bodySmall)

            Text(booking.carName, style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.dates_chosen, formatDay(booking.period.startDay), formatDay(booking.period.endDay), booking.period.days))
            Text(stringResource(R.string.booked_for, booking.renterName))
            Text(stringResource(R.string.paid_breakdown, booking.rental.format(), booking.deposit.format()))
            if (!state.savedOnPhone) {
                Text(
                    stringResource(R.string.not_saved_on_phone),
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }

            if (state.canCancel || state.cancelling) {
                OutlinedButton(onClick = onCancel, enabled = state.canCancel, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.cancel_booking))
                }
            }
            if (state.cancelFailed) Text(stringResource(R.string.cancel_failed), color = MaterialTheme.colorScheme.error)
            if (state.cancelRefused) Text(stringResource(R.string.cancel_refused), color = MaterialTheme.colorScheme.error)
            if (booking.status != BookingStatus.AWAITING_DEPOSIT) {
                Button(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.back_to_cars)) }
            }
        }
    }
}
