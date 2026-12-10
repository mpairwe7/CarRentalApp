package me.mpairwelauben.rental.ui.book

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import me.mpairwelauben.rental.R
import me.mpairwelauben.rental.shared.Quote
import me.mpairwelauben.rental.shared.RenterName
import me.mpairwelauben.rental.shared.Ugx
import me.mpairwelauben.rental.ui.ViewModels
import me.mpairwelauben.rental.ui.theme.contentWidth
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
                title = { Text(stringResource(R.string.book_car), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()
                .verticalScroll(rememberScrollState()).contentWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            state.car?.let {
                Text("${it.name} · ${it.year}", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
            }
            Text(state.period.label(), style = MaterialTheme.typography.titleMedium)
            state.car?.let { Text(stringResource(R.string.collect_at, it.branch)) }
            state.quote?.let { QuoteCard(it) }

            val nameError = state.showErrors && !state.nameValid
            val permitError = state.showErrors && !state.permitValid
            val phoneError = state.showErrors && state.phoneNetwork == null
            val focus = remember { List(3) { FocusRequester() } }
            // Counted from when this screen was built, so rotating or unfolding doesn't move focus without a tap.
            val submitsWhenShown = remember { state.invalidSubmits }
            LaunchedEffect(state.invalidSubmits) {
                if (state.invalidSubmits == submitsWhenShown) return@LaunchedEffect
                listOf(nameError, permitError, phoneError).indexOf(true).takeIf { it >= 0 }?.let { focus[it].requestFocus() }
            }

            val nameErrorText = pluralStringResource(R.plurals.error_name, RenterName.MAX_LENGTH, RenterName.MAX_LENGTH)
            OutlinedTextField(
                value = state.name,
                onValueChange = onName,
                label = { Text(stringResource(R.string.driver_name)) },
                singleLine = true,
                isError = nameError,
                supportingText = if (nameError) ({ Text(nameErrorText) }) else null,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth().focusRequester(focus[0]).semantics {
                    contentType = ContentType.PersonFullName
                    if (nameError) error(nameErrorText)
                },
            )
            val permitErrorText = stringResource(R.string.error_permit)
            OutlinedTextField(
                value = state.permit,
                onValueChange = onPermit,
                label = { Text(stringResource(R.string.permit_number)) },
                singleLine = true,
                isError = permitError,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Next),
                supportingText = {
                    when {
                        permitError -> Text(permitErrorText)
                        state.permitScanned -> Text(
                            stringResource(R.string.permit_scanned),
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        )
                        else -> Text(stringResource(R.string.permit_hint))
                    }
                },
                trailingIcon = {
                    if (state.scanning) {
                        val reading = stringResource(R.string.reading_permit)
                        CircularProgressIndicator(Modifier.size(20.dp).semantics { contentDescription = reading }, strokeWidth = 2.dp)
                    } else {
                        TextButton(onClick = onScan) { Text(stringResource(R.string.scan)) }
                    }
                },
                modifier = Modifier.fillMaxWidth().focusRequester(focus[1]).semantics { if (permitError) error(permitErrorText) },
            )
            val phoneErrorText = stringResource(R.string.error_phone)
            OutlinedTextField(
                value = state.phone,
                onValueChange = onPhone,
                label = { Text(stringResource(R.string.mobile_money_number)) },
                singleLine = true,
                isError = phoneError,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Done),
                supportingText = { Text(if (phoneError) phoneErrorText else state.phoneNetwork?.label ?: stringResource(R.string.phone_hint)) },
                modifier = Modifier.fillMaxWidth().focusRequester(focus[2]).semantics {
                    contentType = ContentType.PhoneNumber
                    if (phoneError) error(phoneErrorText)
                },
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
                        val sending = stringResource(R.string.sending_booking)
                        CircularProgressIndicator(Modifier.size(18.dp).semantics { contentDescription = sending }, strokeWidth = 2.dp)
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
    // With large text the amount moves under its label rather than splitting a word or a number.
    FlowRow(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.SpaceBetween) {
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
