package com.example.data.model

import com.example.util.nowMillis

import com.example.i18n.t
import com.example.data.firebase.IntercityTrip
import com.example.data.firebase.RideStatus
import com.example.data.firebase.SharedRide

/**
 * Sample rows shown on empty screens while the service is being set up. They are only drawn:
 * nothing is written to the database, they are not counted in money or debt, and real data replaces them.
 * Before the real launch set [ON] to false (or delete this file and the places that use it).
 */
object DemoExamples {
    const val ON = true

    fun isDemo(id: String): Boolean = id.startsWith("demo-")

    /** The real list, or samples while it is empty. */
    fun rides(real: List<SharedRide>, now: Long = nowMillis()): List<SharedRide> {
        if (!ON || real.isNotEmpty()) return real
        val hour = 3_600_000L
        return listOf(
            ride(1, "Площадь Ала-Тоо", "ТРЦ Asia Mall", 210, now - hour),
            ride(2, "ЦУМ «Айчүрөк»", "Ошский рынок", 160, now - 3 * hour),
            ride(3, "Южные ворота", "Аэропорт «Манас»", 640, now - 26 * hour),
            ride(4, "мкр. Джал", "пр. Чуй, 155", 190, now - 74 * hour, RideStatus.CANCELLED)
        )
    }

    fun intercityTrips(now: Long = nowMillis(), from: String = "Бишкек", to: String = ""): List<IntercityTrip> = if (!ON) emptyList() else listOf(
        IntercityTrip(
            id = "demo-trip", driverId = "demo-driver", driverName = t("Азамат (пример)", "Азамат (мисал)"), driverCar = "Toyota Camry",
            driverPlate = "01KG123ABC", fromCity = from.ifBlank { "Бишкек" }, toCity = to.ifBlank { "Чолпон-Ата" }, departureMillis = now + 5 * 3_600_000L,
            seatsTotal = 4, seatsLeft = 2, pricePerSeat = 500, comment = t("Пример поездки водителя", "Айдоочунун сапарынын мисалы"),
            status = IntercityTrip.OPEN, bookedIds = emptyList()
        )
    )

    private fun ride(n: Int, from: String, to: String, price: Int, at: Long, status: String = RideStatus.COMPLETED) = SharedRide(
        id = "demo-$n", passengerId = "demo-passenger", passengerName = t("Айгуль (пример)", "Айгүл (мисал)"), status = status,
        driverId = "demo-driver", driverName = t("Азамат (пример)", "Азамат (мисал)"), driverCar = "Honda Fit", driverPlate = "08KG456ABC",
        driverPayPhone = null, serviceType = ServiceType.TAXI.name, city = "Бишкек",
        pickupAddress = t("Пример: $from", "Мисал: $from"), dropoffAddress = to, pickupLat = 0.0, pickupLng = 0.0, dropoffLat = 0.0, dropoffLng = 0.0,
        priceSom = price, comment = null, driverLat = null, driverLng = null, createdAtMillis = at
    )
}
