package me.mpairwelauben.rental.ui.fleet

import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.flow.flowOf
import me.mpairwelauben.rental.domain.FleetRepository
import me.mpairwelauben.rental.domain.FleetSnapshot
import me.mpairwelauben.rental.shared.ConnectionState
import me.mpairwelauben.rental.shared.CarCategory
import me.mpairwelauben.rental.shared.RentalPeriod
import me.mpairwelauben.rental.shared.SampleFleet
import org.junit.After
import org.junit.Before
import org.junit.Test

private object EmptyFleet : FleetRepository {
    override val fleet = flowOf(FleetSnapshot(emptyList(), emptyMap()))
    override suspend fun refresh() = false
    override fun live() = emptyFlow<ConnectionState>()
}

@OptIn(ExperimentalCoroutinesApi::class)
class FleetRowsTest {
    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private val snapshot = FleetSnapshot(SampleFleet.cars, busy = mapOf("rav4" to listOf(RentalPeriod(100, 103))))

    @Test
    fun `without dates every car is listed with no availability or quote`() {
        val rows = fleetRows(snapshot, category = null, period = null)
        assertEquals(SampleFleet.cars.size, rows.size)
        assertNull(rows.first().free)
        assertNull(rows.first().quote)
    }

    @Test
    fun `a car booked on any of the chosen days is marked taken`() {
        val rows = fleetRows(snapshot, CarCategory.SUV, RentalPeriod(102, 105)).associateBy { it.car.id }
        assertEquals(setOf("rav4", "prado"), rows.keys)
        assertEquals(false, rows.getValue("rav4").free)
        assertEquals(true, rows.getValue("prado").free)
        assertEquals(3, rows.getValue("prado").quote?.days)
    }

    @Test
    fun `the date picker explains a same-day return and a rental over 30 days`() {
        assertEquals(DatesProblem.RETURN_SAME_DAY, datesProblem(100, 100))
        assertNull(datesProblem(100, 101))
        assertNull(datesProblem(100, 130))
        assertEquals(DatesProblem.TOO_LONG, datesProblem(100, 131))
    }

    @Test
    fun `on a first launch the spinner stays until the downloaded cars are on screen`() = runTest {
        val cars = FleetSnapshot(SampleFleet.cars, emptyMap())
        var saved = FleetSnapshot(emptyList(), emptyMap())
        val download = CompletableDeferred<Unit>()
        val changes = MutableSharedFlow<FleetSnapshot>()
        val slowPhone = object : FleetRepository {
            override val fleet get() = flow { emit(saved); emitAll(changes) }
            override suspend fun refresh() = download.await().let { saved = cars; true }
            override fun live() = emptyFlow<ConnectionState>()
        }
        val viewModel = FleetViewModel(slowPhone, today = { 100 })
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }

        download.complete(Unit)
        assertTrue(viewModel.state.value.loading, "the cars are saved, but the open list hasn't been told yet")

        changes.emit(cars)
        assertEquals(SampleFleet.cars.size, viewModel.state.value.rows.size)
    }

    @Test
    fun `chosen dates and category come back after the app is killed`() = runTest {
        fun shown(viewModel: FleetViewModel): FleetUiState {
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
            return viewModel.state.value
        }
        val saved = SavedStateHandle()
        FleetViewModel(EmptyFleet, today = { 100 }, saved).apply {
            selectDates(101, 104)
            selectCategory(CarCategory.SUV)
        }
        val restored = shown(FleetViewModel(EmptyFleet, today = { 100 }, saved))
        assertEquals(RentalPeriod(101, 104), restored.period)
        assertEquals(CarCategory.SUV, restored.category)
        assertNull(shown(FleetViewModel(EmptyFleet, today = { 102 }, saved)).period, "dates now in the past are dropped")
    }

    @Test
    fun `back to back rentals don't clash`() {
        val rav4 = fleetRows(snapshot, null, RentalPeriod(103, 104)).first { it.car.id == "rav4" }
        assertEquals(true, rav4.free)
    }
}
