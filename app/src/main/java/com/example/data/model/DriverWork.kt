package com.example.data.model

import com.example.data.firebase.RideStatus
import com.example.data.firebase.SharedRide
import com.example.util.OwnerPayoutGatewayClient

/**
 * Passenger's request to change the route during a trip. It changes the ride only after
 * the driver accepts it. status: "pending", "accepted" or "rejected".
 */
data class RouteRequest(
    val dropoffAddress: String,
    val dropoffLat: Double,
    val dropoffLng: Double,
    val stopAddress: String? = null,
    val stopLat: Double? = null,
    val stopLng: Double? = null,
    val priceSom: Int,
    val status: String = "pending"
) {
    fun toMap(): Map<String, Any> = buildMap {
        put("dropoffAddress", dropoffAddress.take(200))
        put("dropoffLat", dropoffLat)
        put("dropoffLng", dropoffLng)
        if (!stopAddress.isNullOrBlank() && stopLat != null && stopLng != null) {
            put("stopAddress", stopAddress.take(200))
            put("stopLat", stopLat)
            put("stopLng", stopLng)
        }
        put("priceSom", priceSom)
        put("status", status)
    }

    companion object {
        fun from(m: Map<*, *>?): RouteRequest? {
            if (m == null) return null
            return RouteRequest(
                dropoffAddress = m["dropoffAddress"] as? String ?: return null,
                dropoffLat = (m["dropoffLat"] as? Number)?.toDouble() ?: return null,
                dropoffLng = (m["dropoffLng"] as? Number)?.toDouble() ?: return null,
                stopAddress = m["stopAddress"] as? String,
                stopLat = (m["stopLat"] as? Number)?.toDouble(),
                stopLng = (m["stopLng"] as? Number)?.toDouble(),
                priceSom = (m["priceSom"] as? Number)?.toInt() ?: return null,
                status = m["status"] as? String ?: "pending"
            )
        }

        /**
         * New price for a changed route: the old price plus the tariff's per-km price for the extra
         * distance (or minus it for a shorter route), never below the tariff's start price.
         */
        fun newPrice(
            oldPrice: Int,
            pickup: GeoPoint,
            oldDropoff: GeoPoint,
            newDropoff: GeoPoint,
            stop: GeoPoint?,
            perKmSom: Int,
            baseSom: Int
        ): Int {
            // The road factor is applied once, the same as in the ride's own price; a short leg has no minimum,
            // so a stop next to the pickup does not add kilometres that are not there.
            fun road(a: GeoPoint, b: GeoPoint) = KgGeoCatalog.straightKm(a, b) * 1.28
            val oldKm = road(pickup, oldDropoff)
            val newKm = if (stop != null) road(pickup, stop) + road(stop, newDropoff) else road(pickup, newDropoff)
            val stopFee = if (stop != null) 30 else 0
            return (oldPrice + ((newKm - oldKm) * perKmSom).toInt() + stopFee).coerceAtLeast(baseSom).coerceAtMost(100000)
        }
    }
}

/**
 * A time span in which the service withholds the state tax from drivers (config/tax, set by the owner).
 * Past spans keep their own rates, so a change never recounts old orders. [to] = 0: still running.
 */
data class TaxPeriod(val from: Long, val to: Long, val incomePercent: Int, val socialPercent: Int) {
    fun covers(millis: Long): Boolean = millis >= from && (to == 0L || millis < to)

    /** Income tax and social fund are rounded separately, the same as in the owner's report. */
    fun taxOn(baseSom: Int): Int =
        Math.round(baseSom * incomePercent / 100.0).toInt() + Math.round(baseSom * socialPercent / 100.0).toInt()
}

/** Money between the driver and the service. Debt > 0: the driver owes the service. */
/** The commission that applies to orders made from [from] on. Kept oldest first. */
data class CommissionPeriod(val from: Long, val percent: Int)

/** Percent for an order made at [millis], so a new rate never changes what old orders cost. */
fun List<CommissionPeriod>.rateAt(millis: Long, current: Int): Int =
    if (isEmpty()) current else (lastOrNull { it.from <= millis } ?: first()).percent

/** The history after the owner saves [percent]; [previous] was in force until now. Unchanged when the rate is the same. */
fun List<CommissionPeriod>.changedTo(percent: Int, previous: Int, now: Long): List<CommissionPeriod> {
    if (percent == (lastOrNull()?.percent ?: previous)) return this
    return (ifEmpty { listOf(CommissionPeriod(0L, previous)) } + CommissionPeriod(now, percent)).takeLast(100)
}

data class DriverBalance(
    val commissionSom: Int = 0,
    val cardPayoutSom: Int = 0,
    val bonusSom: Int = 0,
    val bonusDays: Int = 0,
    val paidSom: Int = 0,
    /** Commission from seats sold on the driver's own intercity trips. */
    val intercityCommissionSom: Int = 0,
    /** State tax and social fund on the driver's orders, cash and card alike. */
    val taxSom: Int = 0,
    /** The taxi park's own percent on the driver's orders; the owner passes it on to the park. */
    val parkSom: Int = 0
) {
    val debtSom: Int get() = commissionSom + intercityCommissionSom + taxSom + parkSom - cardPayoutSom - bonusSom - paidSom

    /** Prepaid mode: what is left on the driver's account. Below zero while old charges are unpaid. */
    val accountSom: Int get() = -debtSom

    companion object {
        /**
         * Same formula in the driver app and in the owner panel.
         * Cash ride: the driver keeps the money and owes the commission.
         * Card ride: the service got the money and owes the driver his part.
         * Bonus: for each day with at least [goalTrips] trips the driver gets [goalBonusSom].
         */
        fun compute(
            rides: List<SharedRide>,
            commissionPercent: Int,
            goalTrips: Int,
            goalBonusSom: Int,
            paidSom: Int,
            history: List<CommissionPeriod> = emptyList()
        ): DriverBalance {
            val done = rides.filter { it.status == RideStatus.COMPLETED }
            var commission = 0
            var cardPayout = 0
            done.forEach { r ->
                val split = OwnerPayoutGatewayClient.calculateOrderSplit(r.priceSom, history.rateAt(r.createdAtMillis, commissionPercent))
                // The driver's share is added only when the bank has confirmed the money reached the service.
                if (r.paidOnline) cardPayout += split.driverNetSom
                else commission += r.priceSom - split.driverNetSom
            }
            val days = if (goalTrips > 0 && goalBonusSom > 0) {
                done.groupBy { dayKey(it.createdAtMillis) }.count { (_, list) -> list.size >= goalTrips }
            } else 0
            return DriverBalance(commission, cardPayout, days * goalBonusSom, days, paidSom)
        }

        /**
         * Seats booked on the driver's intercity trips are paid in cash, so the driver owes the commission.
         * Charged once the departure time has passed; cancelled trips are free.
         */
        fun intercityCommission(
            trips: List<com.example.data.firebase.IntercityTrip>,
            commissionPercent: Int,
            now: Long = System.currentTimeMillis(),
            history: List<CommissionPeriod> = emptyList()
        ): Int = trips
            .filter { it.status != com.example.data.firebase.IntercityTrip.CANCELLED && it.departureMillis <= now }
            .sumOf { t ->
                val gross = (t.seatsTotal - t.seatsLeft).coerceAtLeast(0) * t.pricePerSeat
                if (gross == 0) 0 else gross - OwnerPayoutGatewayClient.calculateOrderSplit(gross, history.rateAt(t.departureMillis, commissionPercent)).driverNetSom
            }

        /** Tax on the full price of completed orders and departed intercity seats inside each period. */
        fun tax(
            rides: List<SharedRide>,
            trips: List<com.example.data.firebase.IntercityTrip>,
            periods: List<TaxPeriod>,
            now: Long = System.currentTimeMillis()
        ): Int = periods.sumOf { p ->
            val fromRides = rides.filter { it.status == RideStatus.COMPLETED && p.covers(it.createdAtMillis) }.sumOf { it.priceSom }
            val fromSeats = trips
                .filter { it.status != com.example.data.firebase.IntercityTrip.CANCELLED && it.departureMillis <= now && p.covers(it.departureMillis) }
                .sumOf { (it.seatsTotal - it.seatsLeft).coerceAtLeast(0) * it.pricePerSeat }
            p.taxOn(fromRides + fromSeats)
        }

        /** What the service takes from one cash order: commission, tax and the park's share. */
        fun orderFee(priceSom: Int, commissionPercent: Int, periods: List<TaxPeriod>, now: Long = System.currentTimeMillis()): Int =
            priceSom - OwnerPayoutGatewayClient.calculateOrderSplit(priceSom, commissionPercent).driverNetSom +
                periods.filter { it.covers(now) }.sumOf { it.taxOn(priceSom) }

        fun dayKey(millis: Long): Int {
            val c = java.util.Calendar.getInstance().apply { timeInMillis = millis }
            return c.get(java.util.Calendar.YEAR) * 1000 + c.get(java.util.Calendar.DAY_OF_YEAR)
        }
    }
}

/** Reasons a driver can give when cancelling an accepted order. */
val DRIVER_CANCEL_REASONS = listOf(
    "Пассажир не вышел",
    "Пассажир попросил отменить",
    "Слишком далеко ехать",
    "Неверный адрес подачи",
    "Поломка или ДТП",
    "Пассажир ведёт себя опасно",
    "Другая причина"
)
