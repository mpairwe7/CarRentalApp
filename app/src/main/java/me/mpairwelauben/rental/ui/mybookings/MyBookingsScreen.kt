package me.mpairwelauben.rental.ui.mybookings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import me.mpairwelauben.rental.R
import me.mpairwelauben.rental.domain.BookingRepository
import me.mpairwelauben.rental.domain.SavedBooking
import me.mpairwelauben.rental.ui.ViewModels
import me.mpairwelauben.rental.ui.formatDay
import me.mpairwelauben.rental.ui.label

class MyBookingsViewModel(bookings: BookingRepository) : ViewModel() {
    val bookings: StateFlow<List<SavedBooking>?> =
        bookings.myBookings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        // A hold may have expired, or a deposit cleared, since the renter last looked.
        viewModelScope.launch { bookings.refreshSaved() }
    }
}

@Composable
fun MyBookingsRoute(
    onBack: () -> Unit,
    onOpen: (bookingId: String, accessToken: String) -> Unit,
    viewModel: MyBookingsViewModel = viewModel(factory = ViewModels.myBookings),
) {
    val bookings by viewModel.bookings.collectAsStateWithLifecycle()
    MyBookingsScreen(bookings, onBack, onOpen)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyBookingsScreen(bookings: List<SavedBooking>?, onBack: () -> Unit, onOpen: (String, String) -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.my_bookings)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
            )
        },
    ) { padding ->
        when {
            bookings == null -> Unit
            bookings.isEmpty() -> Box(Modifier.fillMaxSize().padding(padding).padding(24.dp), Alignment.Center) {
                Text(stringResource(R.string.no_bookings))
            }
            else -> LazyColumn(contentPadding = padding) {
                items(bookings, key = { it.id }) { booking ->
                    TextButton(onClick = { onOpen(booking.id, booking.accessToken) }) {
                        ListItem(
                            headlineContent = { Text(booking.carName) },
                            supportingContent = {
                                Text(
                                    stringResource(
                                        R.string.dates_chosen,
                                        formatDay(booking.period.startDay),
                                        formatDay(booking.period.endDay),
                                        booking.period.days,
                                    ),
                                )
                            },
                            trailingContent = { Text(booking.status.label()) },
                        )
                    }
                }
            }
        }
    }
}
