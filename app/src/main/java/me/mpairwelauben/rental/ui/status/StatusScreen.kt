package me.mpairwelauben.rental.ui.status

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import me.mpairwelauben.rental.R
import me.mpairwelauben.rental.shared.BookingStatus
import me.mpairwelauben.rental.ui.ViewModels
import me.mpairwelauben.rental.ui.theme.contentWidth
import me.mpairwelauben.rental.ui.label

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
                val loading = stringResource(R.string.loading_booking)
                CircularProgressIndicator(Modifier.semantics { contentDescription = loading })
                if (state.offline) {
                    Text(stringResource(R.string.status_offline), modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                }
            }
            return@Scaffold
        }
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).contentWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val headline = when (booking.status) {
                BookingStatus.AWAITING_DEPOSIT -> stringResource(R.string.status_awaiting_deposit)
                BookingStatus.CONFIRMED -> stringResource(R.string.status_confirmed)
                BookingStatus.DEPOSIT_FAILED -> stringResource(R.string.status_deposit_failed)
                BookingStatus.EXPIRED -> stringResource(R.string.status_expired)
                BookingStatus.CANCELLED -> stringResource(R.string.status_cancelled)
            }
            Text(
                headline,
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics {
                    heading()
                    liveRegion = LiveRegionMode.Polite
                },
            )
            if (booking.status == BookingStatus.AWAITING_DEPOSIT) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                booking.holdExpiresAt?.let { Text(stringResource(R.string.pay_by, formatTime(it))) }
            }
            if (state.offline) Text(stringResource(R.string.status_offline), style = MaterialTheme.typography.bodySmall)

            Text(booking.carName, style = MaterialTheme.typography.titleMedium)
            Text(booking.period.label())
            if (booking.branch.isNotEmpty()) Text(stringResource(R.string.collect_at, booking.branch))
            Text(stringResource(R.string.booked_for, booking.renterName))
            SelectionContainer { Text(stringResource(R.string.booking_reference, booking.id)) }
            Text(stringResource(R.string.paid_breakdown, booking.rental.format(), booking.deposit.format()))
            if (!state.savedOnPhone) {
                Text(
                    stringResource(R.string.not_saved_on_phone),
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }

            var confirming by rememberSaveable { mutableStateOf(false) }
            if (state.canCancel || state.cancelling) {
                OutlinedButton(onClick = { confirming = true }, enabled = state.canCancel, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.cancel_booking))
                }
            }
            if (confirming && state.canCancel) {
                AlertDialog(
                    onDismissRequest = { confirming = false },
                    title = { Text(stringResource(R.string.cancel_confirm_title)) },
                    text = {
                        Text(
                            if (booking.status == BookingStatus.CONFIRMED) stringResource(R.string.cancel_confirm_confirmed, booking.id)
                            else stringResource(R.string.cancel_confirm_awaiting),
                        )
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                confirming = false
                                onCancel()
                            },
                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        ) { Text(stringResource(R.string.cancel_booking)) }
                    },
                    dismissButton = { TextButton(onClick = { confirming = false }) { Text(stringResource(R.string.keep_booking)) } },
                )
            }
            val announced = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            if (state.cancelFailed) Text(stringResource(R.string.cancel_failed), color = MaterialTheme.colorScheme.error, modifier = announced)
            if (state.cancelRefused) Text(stringResource(R.string.cancel_refused), color = MaterialTheme.colorScheme.error, modifier = announced)
            if (booking.status != BookingStatus.AWAITING_DEPOSIT) {
                Button(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.back_to_cars)) }
            }
        }
    }
}

/** "14:32" in the phone's time zone and clock style. */
private fun formatTime(epochMillis: Long): String =
    Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
