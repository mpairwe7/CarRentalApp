package me.mpairwelauben.rental.shared

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

sealed interface BookResult {
    data class Booked(val booking: Booking, val accessToken: String, val created: Boolean) : BookResult
    data class Rejected(val problem: BookingProblem) : BookResult
}

sealed interface CancelResult {
    data class Cancelled(val booking: Booking) : CancelResult

    /** The rental has started or the booking already ended, so it can't be cancelled from the app. */
    data class TooLate(val booking: Booking) : CancelResult
    data object NotFound : CancelResult
}

/**
 * The rental desk's state. One lock covers the availability check and the insert, so two renters
 * racing for the same car on the same days can't both win. The Ktor server wraps this class, and
 * app tests use it directly as the backend.
 *
 * A booking whose deposit isn't approved within [holdWindowMillis] stops holding the car. Availability and
 * every read apply the expiry lazily, so a renter is never blocked by a sweeper that hasn't run yet;
 * [expireStaleHolds] only tells live screens. Expiry is always stored before availability is worked out, and
 * availability counts stored statuses only, so a hold is never free and current at once, whatever the clock does.
 */
class InMemoryRentalBackend(
    private val fleet: List<Car> = SampleFleet.cars,
    private val clock: () -> Long,
    private val today: () -> Long,
    private val newId: () -> String,
    private val newToken: () -> String,
    private val holdWindowMillis: Long = DEFAULT_HOLD_WINDOW_MILLIS,
) {
    private val mutex = Mutex()
    private val carsById = fleet.associateBy { it.id }
    private val bookings = mutableMapOf<String, Booking>()
    private val tokens = mutableMapOf<String, String>() // booking id -> access token
    private val checkouts = mutableMapOf<String, Pair<String, String>>() // key -> (request fingerprint, booking id)
    private var changeCount = 0L
    private val changes = MutableSharedFlow<AvailabilityChanged>(extraBufferCapacity = 64, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    val updates: SharedFlow<AvailabilityChanged> = changes.asSharedFlow()
    val subscribers: StateFlow<Int> = changes.subscriptionCount

    suspend fun fleet(): FleetResponse = mutex.withLock {
        bookings.keys.toList().forEach { current(it) }
        FleetResponse(fleet, fleet.associate { it.id to busyFor(it.id) }, changeCount)
    }

    /** The booking, but only for the holder of its access token. Unknown id and wrong token look the same. */
    suspend fun booking(id: String, accessToken: String?): Booking? = mutex.withLock {
        if (accessToken == null || tokens[id] != accessToken) return@withLock null
        current(id)
    }

    /** Expires every deposit hold older than the window and announces the freed cars. Returns what it expired. */
    suspend fun expireStaleHolds(): List<Booking> = mutex.withLock {
        bookings.keys.toList().mapNotNull { id -> bookings.getValue(id).takeIf { isStale(it) }?.let { current(id) } }
    }

    /** Cancels a booking awaiting its deposit, or a confirmed one before its first day. Frees the car. */
    suspend fun cancel(id: String, accessToken: String?): CancelResult = mutex.withLock {
        if (accessToken == null || tokens[id] != accessToken) return@withLock CancelResult.NotFound
        val booking = current(id)!!
        val cancellable = booking.status == BookingStatus.AWAITING_DEPOSIT ||
            (booking.status == BookingStatus.CONFIRMED && booking.period.startDay > today())
        if (!cancellable) return@withLock CancelResult.TooLate(booking)
        CancelResult.Cancelled(store(booking, BookingStatus.CANCELLED))
    }

    suspend fun book(request: BookRequest): BookResult = mutex.withLock {
        val payer = MobileMoneyNumber.parse(request.payerPhone)
        val permit = PermitNumber.parse(request.permitNumber)
        val fingerprint = checkoutOf(request.carId, request.period, request.permitNumber, request.payerPhone)

        checkouts[request.idempotencyKey]?.let { (seen, bookingId) ->
            return@withLock if (seen == fingerprint) {
                BookResult.Booked(current(bookingId)!!, tokens.getValue(bookingId), created = false)
            } else {
                rejected(BookingProblem.Reason.KEY_REUSED, "This checkout was already used for a different booking")
            }
        }

        val car = carsById[request.carId] ?: return@withLock invalid("That car is no longer in the fleet")
        val period = RentalPeriod.of(request.period.startDay, request.period.endDay, today())
            ?: return@withLock invalid("Choose 1 to ${RentalPeriod.MAX_DAYS} days, starting today or later")
        val name = request.renterName.trim()
        if (!RenterName.isValid(name)) return@withLock invalid("Enter the driver's full name")
        if (permit == null) return@withLock invalid("Enter a valid driving permit number")
        if (payer == null) return@withLock invalid("Enter an MTN or Airtel Uganda number")
        // Store overdue holds on this car as EXPIRED before booking over them. Otherwise a clock that steps
        // back could make the old hold current again, and both bookings could be confirmed. A hold that lapses
        // after this point still counts as busy below, because availability reads stored statuses only.
        bookings.values.filter { it.carId == car.id }.map { it.id }.forEach { current(it) }
        if (busyFor(car.id).any { it.overlaps(period) }) {
            return@withLock rejected(
                BookingProblem.Reason.CAR_UNAVAILABLE,
                "${car.name} was just booked for some of those days. Pick other dates or another car.",
            )
        }

        val quote = Pricing.quote(car, period)
        val now = clock()
        val booking = Booking(
            newId(), car.id, car.name, period, name, permit.value, payer.e164,
            quote.rental, quote.deposit, BookingStatus.AWAITING_DEPOSIT, now,
            branch = car.branch, holdExpiresAt = now + holdWindowMillis,
        )
        val token = newToken()
        bookings[booking.id] = booking
        tokens[booking.id] = token
        checkouts[request.idempotencyKey] = fingerprint to booking.id
        announce(car.id)
        BookResult.Booked(booking, token, created = true)
    }

    /** Moves a booking on. A failed deposit or a cancellation frees the car, and the live feed says so. */
    suspend fun advance(id: String, to: BookingStatus): Booking? = mutex.withLock {
        val current = current(id) ?: return@withLock null
        if (!BookingFlow.canMove(current.status, to)) return@withLock null
        store(current, to)
    }

    /** The booking as it stands now, with an overdue deposit hold expired first. Call only under [mutex]. */
    private fun current(id: String): Booking? {
        val booking = bookings[id] ?: return null
        return if (isStale(booking)) store(booking, BookingStatus.EXPIRED) else booking
    }

    private fun isStale(booking: Booking) =
        booking.status == BookingStatus.AWAITING_DEPOSIT && clock() - booking.createdAt >= holdWindowMillis

    private fun store(booking: Booking, to: BookingStatus): Booking = booking.copy(status = to).also {
        bookings[it.id] = it
        if (booking.status.holdsCar != to.holdsCar) announce(it.carId)
    }

    private fun announce(carId: String) {
        changes.tryEmit(AvailabilityChanged(carId, busyFor(carId), ++changeCount))
    }

    private fun busyFor(carId: String): List<RentalPeriod> =
        bookings.values.filter { it.carId == carId && it.status.holdsCar }.map { it.period }.sortedBy { it.startDay }

    private fun invalid(message: String) = rejected(BookingProblem.Reason.INVALID_BOOKING, message)

    private fun rejected(reason: BookingProblem.Reason, message: String) = BookResult.Rejected(BookingProblem(reason, message))

    companion object {
        /** Long enough to approve a USSD payment prompt, short enough not to keep a car off the market. */
        const val DEFAULT_HOLD_WINDOW_MILLIS = 10 * 60_000L
    }
}

object SampleFleet {
    val cars = listOf(
        Car("vitz", "Toyota Vitz", 2016, CarCategory.ECONOMY, 5, Transmission.AUTOMATIC, Ugx(90_000), "Kampala Road"),
        Car("premio", "Toyota Premio", 2015, CarCategory.ECONOMY, 5, Transmission.AUTOMATIC, Ugx(120_000), "Entebbe Airport"),
        Car("rav4", "Toyota RAV4", 2018, CarCategory.SUV, 5, Transmission.AUTOMATIC, Ugx(180_000), "Kampala Road"),
        Car("prado", "Toyota Land Cruiser Prado", 2017, CarCategory.SUV, 7, Transmission.AUTOMATIC, Ugx(350_000), "Entebbe Airport"),
        Car("noah", "Toyota Noah", 2014, CarCategory.VAN, 8, Transmission.AUTOMATIC, Ugx(200_000), "Kampala Road"),
        Car("hilux", "Toyota Hilux", 2019, CarCategory.PICKUP, 5, Transmission.MANUAL, Ugx(250_000), "Mbarara"),
    )
}
