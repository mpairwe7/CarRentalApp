package me.mpairwelauben.rental.ui.fleet

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import me.mpairwelauben.rental.R
import me.mpairwelauben.rental.shared.Car
import me.mpairwelauben.rental.shared.CarCategory
import me.mpairwelauben.rental.shared.ConnectionState
import me.mpairwelauben.rental.shared.RentalPeriod
import me.mpairwelauben.rental.shared.Transmission
import me.mpairwelauben.rental.ui.ViewModels
import me.mpairwelauben.rental.ui.label

private const val DAY_MILLIS = 86_400_000L

@Composable
fun FleetRoute(
    onBook: (Car, RentalPeriod) -> Unit,
    onMyBookings: () -> Unit,
    viewModel: FleetViewModel = viewModel(factory = ViewModels.fleet),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var pickingDates by rememberSaveable { mutableStateOf(false) }

    FleetScreen(
        state = state,
        onPickDates = { pickingDates = true },
        onCategory = viewModel::selectCategory,
        onRefresh = viewModel::refresh,
        onMyBookings = onMyBookings,
        onCar = { row ->
            val period = state.period
            if (period == null) pickingDates = true else if (row.free == true) onBook(row.car, period)
        },
    )
    if (pickingDates) {
        RentalDatesDialog(
            todayDay = viewModel.todayDay(),
            onDismiss = { pickingDates = false },
            onConfirm = { start, end ->
                viewModel.selectDates(start, end)
                pickingDates = false
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FleetScreen(
    state: FleetUiState,
    onPickDates: () -> Unit,
    onCategory: (CarCategory?) -> Unit,
    onRefresh: () -> Unit,
    onMyBookings: () -> Unit,
    onCar: (CarRow) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.company_name), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                actions = {
                    TextButton(onClick = onMyBookings) { Text(stringResource(R.string.my_bookings)) }
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Outlined.Refresh, contentDescription = stringResource(R.string.refresh))
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Text(
                state.statusLine(),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp)
                    // Announce only the stale-data notice: reconnect attempts would talk over the renter every few seconds.
                    .semantics { if (state.showingSaved) liveRegion = LiveRegionMode.Polite },
            )
            OutlinedButton(onClick = onPickDates, modifier = Modifier.padding(horizontal = 16.dp).widthIn(max = 600.dp).fillMaxWidth()) {
                Icon(Icons.Outlined.DateRange, contentDescription = null)
                Text(state.period?.label() ?: stringResource(R.string.choose_dates), modifier = Modifier.padding(start = 8.dp))
            }
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(selected = state.category == null, onClick = { onCategory(null) }, label = { Text(stringResource(R.string.all_cars)) })
                CarCategory.entries.forEach { category ->
                    FilterChip(selected = state.category == category, onClick = { onCategory(category) }, label = { Text(category.label) })
                }
            }
            when {
                state.loading -> Box(Modifier.fillMaxSize(), Alignment.Center) {
                    val loading = stringResource(R.string.loading_cars)
                    CircularProgressIndicator(Modifier.semantics { contentDescription = loading })
                }
                state.noFleet -> Column(
                    Modifier.fillMaxSize().padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        stringResource(if (state.offline) R.string.fleet_unavailable_offline else R.string.no_cars_available),
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                    OutlinedButton(onClick = onRefresh) { Text(stringResource(R.string.retry)) }
                }
                state.rows.isEmpty() -> Box(Modifier.fillMaxSize().padding(24.dp), Alignment.Center) {
                    Text(stringResource(R.string.no_cars))
                }
                else -> LazyVerticalGrid(GridCells.Adaptive(minSize = 340.dp)) {
                    items(state.rows, key = { it.car.id }) { row -> CarListItem(row, chosenDates = state.period != null, onCar) }
                }
            }
        }
    }
}

@Composable
private fun FleetUiState.statusLine(): String {
    val connection = when (val c = connection) {
        ConnectionState.Live -> stringResource(R.string.availability_live)
        ConnectionState.Connecting -> stringResource(R.string.connecting)
        is ConnectionState.Offline -> stringResource(R.string.offline_retrying, (c.retryInMillis / 1_000).toInt().coerceAtLeast(1))
    }
    return if (showingSaved) stringResource(R.string.showing_saved_fleet) else connection
}

private val FleetUiState.showingSaved get() = offline && !noFleet

@Composable
private fun CarListItem(row: CarRow, chosenDates: Boolean, onCar: (CarRow) -> Unit) {
    val car = row.car
    val gearbox = stringResource(if (car.transmission == Transmission.AUTOMATIC) R.string.automatic else R.string.manual)
    ListItem(
        modifier = Modifier.clickable(
            enabled = row.free != false,
            onClickLabel = stringResource(if (chosenDates) R.string.action_book else R.string.action_choose_dates),
            role = Role.Button,
        ) { onCar(row) },
        headlineContent = { Text("${car.name} · ${car.year}", fontWeight = FontWeight.Medium) },
        supportingContent = {
            Column {
                val seats = pluralStringResource(R.plurals.seats, car.seats, car.seats)
                Text(stringResource(R.string.car_details, car.category.label, seats, gearbox, car.branch))
                when (row.free) {
                    true -> Text(stringResource(R.string.available), color = MaterialTheme.colorScheme.primary)
                    false -> Text(stringResource(R.string.taken_for_dates), color = MaterialTheme.colorScheme.error)
                    null -> Unit
                }
            }
        },
        trailingContent = {
            Column(horizontalAlignment = Alignment.End) {
                Text(row.quote?.rental?.format() ?: car.dailyRate.format(), style = MaterialTheme.typography.titleSmall)
                Text(
                    if (row.quote != null) pluralStringResource(R.plurals.for_days, row.quote.days, row.quote.days) else stringResource(R.string.per_day),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RentalDatesDialog(todayDay: Long, onDismiss: () -> Unit, onConfirm: (Long, Long) -> Unit) {
    val pickerState = rememberDateRangePickerState(
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis / DAY_MILLIS >= todayDay
        },
    )
    val start = pickerState.selectedStartDateMillis?.div(DAY_MILLIS)
    val end = pickerState.selectedEndDateMillis?.div(DAY_MILLIS)
    val problem = if (start != null && end != null) datesProblem(start, end) else null
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(enabled = start != null && end != null && problem == null, onClick = { onConfirm(start!!, end!!) }) {
                Text(stringResource(R.string.ok))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    ) {
        DateRangePicker(state = pickerState, modifier = Modifier.weight(1f))
        problem?.let {
            Text(
                when (it) {
                    DatesProblem.RETURN_SAME_DAY -> stringResource(R.string.dates_return_same_day)
                    DatesProblem.TOO_LONG -> pluralStringResource(R.plurals.dates_too_long, RentalPeriod.MAX_DAYS, RentalPeriod.MAX_DAYS)
                },
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}
