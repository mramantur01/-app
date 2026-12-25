package com.example.data.firebase

import com.example.util.nowMillis

/** A driver's own intercity trip: seats are booked one by one, the price is per seat. */
data class IntercityTrip(
    val id: String,
    val driverId: String,
    val driverName: String,
    val driverCar: String,
    val driverPlate: String,
    val fromCity: String,
    val toCity: String,
    val departureMillis: Long,
    val seatsTotal: Int,
    val seatsLeft: Int,
    val pricePerSeat: Int,
    val comment: String,
    val status: String,
    val bookedIds: List<String>,
    /** Seat numbers already taken (1 = next to the driver, 2.. = rows behind). */
    val takenSeats: List<Int> = emptyList()
) {
    companion object {
        const val OPEN = "open"
        /** The driver has set off with the passengers. */
        const val STARTED = "started"
        const val CANCELLED = "cancelled"
        const val COMPLETED = "completed"

        fun from(d: Doc): IntercityTrip? {
            if (!d.exists()) return null
            return IntercityTrip(
                id = d.id,
                driverId = d.getString("driverId") ?: return null,
                driverName = d.getString("driverName").orEmpty(),
                driverCar = d.getString("driverCar").orEmpty(),
                driverPlate = d.getString("driverPlate").orEmpty(),
                fromCity = d.getString("fromCity").orEmpty(),
                toCity = d.getString("toCity").orEmpty(),
                departureMillis = d.getMillis("departureAt") ?: return null,
                seatsTotal = d.getLong("seatsTotal")?.toInt() ?: 0,
                seatsLeft = d.getLong("seatsLeft")?.toInt() ?: 0,
                pricePerSeat = d.getLong("pricePerSeat")?.toInt() ?: 0,
                comment = d.getString("comment").orEmpty(),
                status = d.getString("status").orEmpty(),
                bookedIds = (d.get("bookedIds") as? List<*>)?.filterIsInstance<String>().orEmpty(),
                takenSeats = (d.get("takenSeats") as? List<*>)?.mapNotNull { (it as? Number)?.toInt() }.orEmpty()
            )
        }
    }
}

/** "Поехали" is offered: it is nearly time, or every seat is taken. */
fun IntercityTrip.canStart(now: Long = nowMillis()): Boolean =
    status == IntercityTrip.OPEN && (seatsLeft == 0 || departureMillis < now + 60 * 60 * 1000L)

/** The time to leave has passed (within a day) and there are still free seats. */
fun IntercityTrip.isLate(now: Long = nowMillis()): Boolean =
    status == IntercityTrip.OPEN && seatsLeft > 0 && departureMillis <= now && departureMillis > now - 24 * 60 * 60 * 1000L

/** A driver's offer for an open intercity pre-order: the price for the whole order. */
data class RideOffer(
    val driverId: String, val name: String, val car: String, val plate: String, val payPhone: String,
    val ratingAvg: Double, val trips: Int, val priceSom: Int, val status: String, val askDiscount: Boolean
) {
    companion object {
        const val PENDING = "pending"
        const val DECLINED = "declined"

        fun from(d: Doc): RideOffer? {
            if (!d.exists()) return null
            return RideOffer(
                driverId = d.id, name = d.getString("driverName").orEmpty(), car = d.getString("driverCar").orEmpty(),
                plate = d.getString("driverPlate").orEmpty(), payPhone = d.getString("driverPayPhone").orEmpty(),
                ratingAvg = d.getDouble("driverRatingAvg") ?: 0.0, trips = d.getLong("driverTrips")?.toInt() ?: 0,
                priceSom = d.getLong("priceSom")?.toInt() ?: 0, status = d.getString("status").orEmpty(),
                askDiscount = d.getBoolean("askDiscount") ?: false
            )
        }
    }
}

/** A message of the talk before the booking. */
data class TripMessage(val id: String, val fromDriver: Boolean, val text: String, val at: Long)

/** A talk of one passenger with the driver: who and the last words. */
data class TripChatThread(val passengerId: String, val name: String, val lastText: String, val lastFromDriver: Boolean, val lastAt: Long)

/** Phone numbers stay hidden until the booking: a text with 7 or more digits (also spread out) is not sent. */
fun hidesPhone(text: String): Boolean = text.count { it.isDigit() } >= 7 || text.contains("+996")

/** One passenger's booking inside a trip. */
data class SeatBooking(val passengerId: String, val name: String, val phone: String, val seats: Int, val seatIds: List<Int> = emptyList(), val priceSom: Int = 0)

/** A passenger asks for a discount; the driver answers with the agreed total price for all the seats, or refuses. */
data class TripRequest(
    val passengerId: String, val name: String, val phone: String, val seatIds: List<Int>,
    val status: String, val agreedSom: Int
) {
    companion object {
        const val PENDING = "pending"
        const val ACCEPTED = "accepted"
        const val DECLINED = "declined"

        fun from(d: Doc): TripRequest? {
            if (!d.exists()) return null
            return TripRequest(
                passengerId = d.id,
                name = d.getString("passengerName").orEmpty(),
                phone = "",
                seatIds = (d.get("seatIds") as? List<*>)?.mapNotNull { (it as? Number)?.toInt() }.orEmpty(),
                status = d.getString("status").orEmpty(),
                agreedSom = d.getLong("agreedSom")?.toInt() ?: 0
            )
        }
    }
}
