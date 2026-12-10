package me.mpairwelauben.rental.shared

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

val RentalJson = Json { ignoreUnknownKeys = true }

@Serializable
enum class BookingStatus {
    AWAITING_DEPOSIT, CONFIRMED, DEPOSIT_FAILED, EXPIRED, CANCELLED;

    /** Whether the booking keeps the car off the road for other renters. */
    val holdsCar: Boolean get() = this == AWAITING_DEPOSIT || this == CONFIRMED
}

@Serializable
data class Booking(
    val id: String,
    val carId: String,
    val carName: String,
    val period: RentalPeriod,
    val renterName: String,
    val permitNumber: String,
    val payer: String,
    val rental: Ugx,
    val deposit: Ugx,
    val status: BookingStatus,
    val createdAt: Long,
    /** Where the car is collected and returned. */
    val branch: String = "",
    /** Epoch millis after which an unapproved deposit releases the car. Null from servers that don't say. */
    val holdExpiresAt: Long? = null,
)

object BookingFlow {
    private val next = mapOf(
        BookingStatus.AWAITING_DEPOSIT to setOf(
            BookingStatus.CONFIRMED, BookingStatus.DEPOSIT_FAILED, BookingStatus.EXPIRED, BookingStatus.CANCELLED,
        ),
        BookingStatus.CONFIRMED to setOf(BookingStatus.CANCELLED),
    )

    fun canMove(from: BookingStatus, to: BookingStatus): Boolean = to in next[from].orEmpty()
}

/**
 * Answer to `POST /bookings`. Only the renter who booked gets [accessToken]; reading the booking requires it,
 * so a booking id alone never reveals a renter's name, permit number or phone.
 */
@Serializable
data class PlacedBooking(val booking: Booking, val accessToken: String)

/** The driver's name as the rental desk accepts it. The app checks the same rule before sending. */
object RenterName {
    const val MAX_LENGTH = 60

    fun isValid(raw: String): Boolean = raw.trim().length in 2..MAX_LENGTH
}

/** Body of `POST /bookings`. The server prices the booking itself and checks the car is free. */
@Serializable
data class BookRequest(
    val idempotencyKey: String,
    val carId: String,
    val period: RentalPeriod,
    val renterName: String,
    val permitNumber: String,
    val payerPhone: String,
)

/**
 * What makes two requests the same checkout: the car, the dates, the permit and the payer. The server refuses an
 * idempotency key that comes back with a different checkout, so the app starts a new key when any of them changes.
 */
fun checkoutOf(carId: String, period: RentalPeriod, permitNumber: String, payerPhone: String): String =
    listOf(carId, period, PermitNumber.parse(permitNumber)?.value, MobileMoneyNumber.parse(payerPhone)?.e164).joinToString("|")

@Serializable
data class BookingProblem(val reason: Reason, val message: String) {
    @Serializable
    enum class Reason { CAR_UNAVAILABLE, KEY_REUSED, INVALID_BOOKING }
}

/**
 * `GET /cars`: the fleet and, for each car, the periods it is already taken.
 * [version] counts every availability change so far, so newer and older news can be told apart.
 */
@Serializable
data class FleetResponse(val cars: List<Car>, val busy: Map<String, List<RentalPeriod>>, val version: Long = 0)

/** Pushed on the `/availability` WebSocket whenever a car's bookings change. */
@Serializable
data class AvailabilityChanged(val carId: String, val busy: List<RentalPeriod>, val version: Long = 0)
