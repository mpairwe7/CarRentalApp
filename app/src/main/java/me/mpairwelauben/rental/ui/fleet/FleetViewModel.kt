package me.mpairwelauben.rental.ui.fleet

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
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
    /** Nothing saved and nothing downloaded yet, as on a first launch with no network. */
    val noFleet: Boolean = true,
)

/** Why a picked range can't be booked. Days are counted like [RentalPeriod]: the end day is the return day. */
enum class DatesProblem { RETURN_SAME_DAY, TOO_LONG }

fun datesProblem(startDay: Long, endDay: Long): DatesProblem? = when {
    endDay <= startDay -> DatesProblem.RETURN_SAME_DAY
    endDay - startDay > RentalPeriod.MAX_DAYS -> DatesProblem.TOO_LONG
    else -> null
}

/** Which cars to show and whether each is free for [period]. Pure, so it is tested without Android. */
fun fleetRows(snapshot: FleetSnapshot, category: CarCategory?, period: RentalPeriod?): List<CarRow> =
    snapshot.cars
        .filter { category == null || it.category == category }
        .map { car ->
            val free = period?.let { p -> snapshot.busy[car.id].orEmpty().none { it.overlaps(p) } }
            CarRow(car, free, period?.let { Pricing.quote(car, it) })
        }

/** The chosen dates and category are in [savedState], so they come back if the system kills the app in the background. */
class FleetViewModel(
    private val repository: FleetRepository,
    private val today: () -> Long,
    private val savedState: SavedStateHandle = SavedStateHandle(),
) : ViewModel() {
    private data class Filters(val category: CarCategory? = null, val period: RentalPeriod? = null)
    /** [foundNoCars] comes from a fresh read after the download, so the spinner stays until the list itself has the cars. */
    private data class Refresh(val offline: Boolean = false, val foundNoCars: Boolean = false)

    private val filters = MutableStateFlow(
        Filters(
            category = savedState.get<String>(CATEGORY)?.let { name -> CarCategory.entries.find { it.name == name } },
            period = savedState.get<LongArray>(PERIOD)?.let { RentalPeriod.of(it[0], it[1], today()) },
        ),
    )
    private val lastRefresh = MutableStateFlow(Refresh())

    val state: StateFlow<FleetUiState> = combine(
        repository.fleet,
        repository.live().onStart { emit(ConnectionState.Connecting) },
        filters,
        lastRefresh,
    ) { snapshot, connection, filters, refresh ->
        FleetUiState(
            rows = fleetRows(snapshot, filters.category, filters.period),
            category = filters.category,
            period = filters.period,
            connection = connection,
            loading = snapshot.cars.isEmpty() && !refresh.foundNoCars,
            offline = refresh.offline,
            noFleet = snapshot.cars.isEmpty(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FleetUiState())

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            lastRefresh.value = Refresh()
            val offline = !repository.refresh()
            lastRefresh.value = Refresh(offline, foundNoCars = repository.fleet.first().cars.isEmpty())
        }
    }

    fun selectCategory(category: CarCategory?) {
        filters.update { it.copy(category = category) }
        savedState[CATEGORY] = category?.name
    }

    /** Ignores ranges the shared rules refuse (past dates, 0 days, more than 30). The date picker explains them first. */
    fun selectDates(startDay: Long, endDay: Long) {
        val period = RentalPeriod.of(startDay, endDay, today()) ?: return
        filters.update { it.copy(period = period) }
        savedState[PERIOD] = longArrayOf(period.startDay, period.endDay)
    }

    fun todayDay(): Long = today()

    private companion object {
        const val CATEGORY = "category"
        const val PERIOD = "period"
    }
}
