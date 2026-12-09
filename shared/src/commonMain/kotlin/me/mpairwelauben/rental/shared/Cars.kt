package me.mpairwelauben.rental.shared

import kotlinx.serialization.Serializable

@Serializable
enum class CarCategory(val label: String, val deposit: Ugx) {
    ECONOMY("Economy", Ugx(200_000)),
    SUV("SUV", Ugx(500_000)),
    VAN("Van", Ugx(300_000)),
    PICKUP("Pickup", Ugx(400_000)),
}

@Serializable
enum class Transmission { AUTOMATIC, MANUAL }

@Serializable
data class Car(
    val id: String,
    val name: String,
    val year: Int,
    val category: CarCategory,
    val seats: Int,
    val transmission: Transmission,
    val dailyRate: Ugx,
    val branch: String,
)

/**
 * Days are epoch-day numbers (days since 1970-01-01) and [endDay] is exclusive, so a one-day rental
 * is `RentalPeriod(d, d + 1)`. No date library is needed on any platform.
 */
@Serializable
data class RentalPeriod(val startDay: Long, val endDay: Long) {
    val days: Int get() = (endDay - startDay).toInt()

    fun overlaps(other: RentalPeriod): Boolean = startDay < other.endDay && other.startDay < endDay

    companion object {
        const val MAX_DAYS = 30

        /** Null unless the period is 1 to [MAX_DAYS] days long and doesn't start before [today]. */
        fun of(startDay: Long, endDay: Long, today: Long): RentalPeriod? {
            val days = endDay - startDay
            return if (startDay < today || days < 1 || days > MAX_DAYS) null else RentalPeriod(startDay, endDay)
        }
    }
}

data class Quote(val days: Int, val base: Ugx, val discount: Ugx, val deposit: Ugx) {
    val rental: Ugx get() = Ugx(base.shillings - discount.shillings)

    /** Paid now: the rental plus a refundable deposit, held on mobile money. */
    val dueNow: Ugx get() = rental + deposit
}

object Pricing {
    const val WEEKLY_DISCOUNT_PERCENT = 10

    fun quote(car: Car, period: RentalPeriod): Quote {
        val base = car.dailyRate * period.days
        val discount = if (period.days >= 7) Ugx(base.shillings * WEEKLY_DISCOUNT_PERCENT / 100) else Ugx.ZERO
        return Quote(period.days, base, discount, car.category.deposit)
    }
}
