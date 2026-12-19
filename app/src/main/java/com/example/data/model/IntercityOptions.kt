package com.example.data.model

/**
 * What the passenger chose for an intercity order beyond the route: the car (4 or 7 seats),
 * seats or the whole cabin, their own price and small wishes for the driver.
 * Kept in one field of the UI state (the state class is near its field limit).
 */
data class IntercityOptions(
    val car7: Boolean = true,
    val wholeCabin: Boolean = false,
    /** Price per seat, or for the whole cabin; null = the recommended price. */
    val ownPriceSom: Int? = null,
    /** How many people ride when the whole cabin is booked (with seats it is the seat count). */
    val people: Int = 1,
    val luggage: Int = 0,
    val childSeat: Boolean = false,
    val pet: Boolean = false,
    val doorPickup: Boolean = false,
    val noSmoking: Boolean = false,
    val airCon: Boolean = false,
    /** Whole cabin only: the driver may pick up other passengers on the way. */
    val allowCompany: Boolean = false
) {
    val capacity: Int get() = if (car7) 7 else 4

    /** Seats the order takes: all of them for the whole cabin. */
    fun allSeats(): Set<Int> = (1..capacity).toSet()

    /** Recommended price for the order: the route's seat price for each seat, plus the front seat extra. */
    fun recommended(route: IntercityRoute, seats: Set<Int>): Int =
        seats.sumOf { route.seatPriceSom + if (it == 1) route.frontSeatExtraSom else 0 }

    /** The recommended value the passenger changes: per seat, or for the whole cabin. */
    fun recommendedUnit(route: IntercityRoute, seats: Set<Int>): Int =
        if (wholeCabin) recommended(route, seats) else route.seatPriceSom

    /** The price the passenger may offer: from 75% up to ten times the recommended one, while the order stays within 100000 som. */
    fun allowed(route: IntercityRoute, seats: Set<Int>): IntRange {
        val rec = recommendedUnit(route, seats)
        val most = 100_000 / (if (wholeCabin) 1 else seats.size.coerceAtLeast(1))
        return (rec * 75 / 100)..(rec * 10).coerceAtMost(most)
    }

    /** Order total in som: own price (kept inside the allowed range) or the recommended one. */
    fun total(route: IntercityRoute, seats: Set<Int>): Int {
        val own = ownPriceSom ?: return recommended(route, seats)
        val unit = own.coerceIn(allowed(route, seats))
        return if (wholeCabin) unit else unit * seats.size
    }

    /** Wishes for the driver, as short phrases for the order comment. */
    fun notes(seatCount: Int): List<String> = listOfNotNull(
        if (wholeCabin) "весь салон, ${if (car7) "7" else "4"}-местная, людей: $people"
        else "${if (car7) "7" else "4"}-местная, мест: $seatCount",
        "багаж: $luggage".takeIf { luggage > 0 },
        "детское кресло".takeIf { childSeat },
        "с животным".takeIf { pet },
        "заберите у двери".takeIf { doorPickup },
        "не курить".takeIf { noSmoking },
        "кондиционер".takeIf { airCon },
        "можно подсадить попутчиков".takeIf { wholeCabin && allowCompany }
    )
}
