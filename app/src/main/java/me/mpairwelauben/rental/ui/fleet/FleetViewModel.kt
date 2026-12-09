package me.mpairwelauben.rental.ui.fleet

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.mpairwelauben.rental.domain.FleetRepository
import me.mpairwelauben.rental.domain.FleetSnapshot
import me.mpairwelauben.rental.shared.Car
import me.mpairwelauben.rental.shared.CarCategory
import me.mpairwelauben.rental.shared.ConnectionState
import me.mpairwelauben.rental.shared.Pricing
import me.mpairwelauben.rental.shared.Quote
import me.mpairwelauben.rental.shared.RentalPeriod

/** [free] is null until dates are chosen. */
data class CarRow(val car: Car, val free: Boolean?, val quote: Quote?)

data class FleetUiState(
    val rows: List<CarRow> = emptyList(),
    val category: CarCategory? = null,
    val period: RentalPeriod? = null,
    val connection: ConnectionState = ConnectionState.Connecting,
    val loading: Boolean = true,
    val offline: Boolean = false,
)

/** Which cars to show and whether each is free for [period]. Pure, so it is tested without Android. */
fun fleetRows(snapshot: FleetSnapshot, category: CarCategory?, period: RentalPeriod?): List<CarRow> =
    snapshot.cars
        .filter { category == null || it.category == category }
        .map { car ->
            val free = period?.let { p -> snapshot.busy[car.id].orEmpty().none { it.overlaps(p) } }
            CarRow(car, free, period?.let { Pricing.quote(car, it) })
        }

class FleetViewModel(private val repository: FleetRepository, private val today: () -> Long) : ViewModel() {
    private data class Filters(val category: CarCategory? = null, val period: RentalPeriod? = null)
    private data class Loading(val loading: Boolean = true, val offline: Boolean = false)

    private val filters = MutableStateFlow(Filters())
    private val loading = MutableStateFlow(Loading())

    val state: StateFlow<FleetUiState> = combine(
        repository.fleet,
        repository.live().onStart { emit(ConnectionState.Connecting) },
        filters,
        loading,
    ) { snapshot, connection, filters, loading ->
        FleetUiState(
            rows = fleetRows(snapshot, filters.category, filters.period),
            category = filters.category,
            period = filters.period,
            connection = connection,
            loading = loading.loading && snapshot.cars.isEmpty(),
            offline = loading.offline,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FleetUiState())

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            loading.value = Loading(loading = true)
            loading.value = Loading(loading = false, offline = !repository.refresh())
        }
    }

    fun selectCategory(category: CarCategory?) = filters.update { it.copy(category = category) }

    /** Ignores ranges the shared rules refuse (past dates, 0 days, more than 30). */
    fun selectDates(startDay: Long, endDay: Long) {
        RentalPeriod.of(startDay, endDay, today())?.let { period -> filters.update { it.copy(period = period) } }
    }

    fun todayDay(): Long = today()
}
