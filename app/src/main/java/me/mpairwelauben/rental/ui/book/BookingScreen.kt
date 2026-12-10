package me.mpairwelauben.rental.ui.book

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import me.mpairwelauben.rental.R
import me.mpairwelauben.rental.shared.Quote
import me.mpairwelauben.rental.shared.Ugx
import me.mpairwelauben.rental.ui.ViewModels
import me.mpairwelauben.rental.ui.label

@Composable
fun BookingRoute(
    onBack: () -> Unit,
    onBooked: (bookingId: String, accessToken: String) -> Unit,
    viewModel: BookingViewModel = viewModel(factory = ViewModels.booking),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let(viewModel::onPermitPhoto)
    }
    LaunchedEffect(state.booked) {
        state.booked?.let {
            onBooked(it.booking.id, it.accessToken)
            viewModel.onNavigated()
        }
    }
    BookingScreen(
        state = state,
        onBack = onBack,
        onName = viewModel::onNameChange,
        onPermit = viewModel::onPermitChange,
        onPhone = viewModel::onPhoneChange,
        onScan = { pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        onSubmit = viewModel::submit,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookingScreen(
    state: BookingState,
    onBack: () -> Unit,
    onName: (String) -> Unit,
    onPermit: (String) -> Unit,
    onPhone: (String) -> Unit,
    onScan: () -> Unit,
    onSubmit: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(state.car?.name ?: stringResource(R.string.book_car)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(state.period.label(), style = MaterialTheme.typography.titleMedium)
            state.car?.let { Text(stringResource(R.string.collect_at, it.branch)) }
            state.quote?.let { QuoteCard(it) }

            val nameError = state.showErrors && !state.nameValid
            val permitError = state.showErrors && !state.permitValid
            val phoneError = state.showErrors && state.phoneNetwork == null
            val focus = remember { List(3) { FocusRequester() } }
            LaunchedEffect(state.invalidSubmits) {
                listOf(nameError, permitError, phoneError).indexOf(true).takeIf { it >= 0 }?.let { focus[it].requestFocus() }
            }

            OutlinedTextField(
                value = state.name,
                onValueChange = onName,
                label = { Text(stringResource(R.string.driver_name)) },
                singleLine = true,
                isError = nameError,
                supportingText = if (nameError) ({ Text(stringResource(R.string.error_name)) }) else null,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier.fillMaxWidth().focusRequester(focus[0]),
            )
            OutlinedTextField(
                value = state.permit,
                onValueChange = onPermit,
                label = { Text(stringResource(R.string.permit_number)) },
                singleLine = true,
                isError = permitError,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                supportingText = { Text(stringResource(if (permitError) R.string.error_permit else R.string.permit_hint)) },
                trailingIcon = {
                    if (state.scanning) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        TextButton(onClick = onScan) { Text(stringResource(R.string.scan)) }
                    }
                },
                modifier = Modifier.fillMaxWidth().focusRequester(focus[1]),
            )
            OutlinedTextField(
                value = state.phone,
                onValueChange = onPhone,
                label = { Text(stringResource(R.string.mobile_money_number)) },
                singleLine = true,
                isError = phoneError,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                supportingText = {
                    Text(if (phoneError) stringResource(R.string.error_phone) else state.phoneNetwork?.label ?: stringResource(R.string.phone_hint))
                },
                modifier = Modifier.fillMaxWidth().focusRequester(focus[2]),
            )

            state.notice?.let {
                Text(it.text(), color = MaterialTheme.colorScheme.error, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }

            if (state.carTaken) {
                Text(
                    stringResource(R.string.notice_car_taken, state.car?.name.orEmpty()),
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
                Button(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.choose_another_car)) }
            } else {
                Button(onClick = onSubmit, enabled = state.canPay, modifier = Modifier.fillMaxWidth()) {
                    if (state.submitting) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Text(stringResource(R.string.pay_now, state.quote?.dueNow?.format().orEmpty()))
                    }
                }
            }
            Text(stringResource(R.string.deposit_note), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun QuoteCard(quote: Quote) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            QuoteRow(pluralStringResource(R.plurals.rental_days, quote.days, quote.days), quote.base)
            if (quote.discount != Ugx.ZERO) QuoteRow(stringResource(R.string.weekly_discount), quote.discount, negative = true)
            QuoteRow(stringResource(R.string.refundable_deposit), quote.deposit)
            QuoteRow(stringResource(R.string.due_now), quote.dueNow, emphasised = true)
        }
    }
}

@Composable
private fun QuoteRow(label: String, amount: Ugx, negative: Boolean = false, emphasised: Boolean = false) {
    val style = if (emphasised) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = style)
        Text((if (negative) "− " else "") + amount.format(), style = style)
    }
}

@Composable
private fun Notice.text(): String = when (this) {
    Notice.CarGone -> stringResource(R.string.notice_car_gone)
    Notice.NoPermitFound -> stringResource(R.string.notice_no_permit)
    Notice.ScanFailed -> stringResource(R.string.notice_scan_failed)
    Notice.Unreachable -> stringResource(R.string.notice_unreachable)
    is Notice.Refused -> message
}
