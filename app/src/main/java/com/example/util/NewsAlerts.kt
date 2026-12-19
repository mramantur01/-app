package com.example.util

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.firebase.IntercityRepository
import com.example.data.firebase.IntercityTrip
import com.example.data.firebase.RideOffer
import com.example.data.firebase.RideRepository
import com.example.data.firebase.RideStatus
import com.example.data.firebase.SharedRide
import com.example.data.firebase.TripRequest
import com.example.i18n.t
import java.util.concurrent.TimeUnit

/** One thing to tell. [key] is remembered, so it is told only once. A silent one is only remembered. */
data class News(val key: String, val title: String = "", val body: String = "", val myTrips: Boolean = false) {
    val silent: Boolean get() = title.isEmpty()
}

/** What happened to the passenger's and the driver's orders, also while the app is closed. */
object NewsAlerts {
    private const val PREFS = "news_alerts"
    private const val KEY_TOLD = "told"
    private const val KEY_ASKED = "asked"
    private const val WORK_NAME = "news_check"

    private fun route(r: SharedRide) =
        if (r.serviceType == "INTERCITY") "${r.city} → ${r.dropoffAddress}" else "${r.pickupAddress} → ${r.dropoffAddress}"

    private fun route(trip: IntercityTrip) = "${trip.fromCity} → ${trip.toCity}"

    /** The passenger's pre-orders: offers, a driver found, a driver gone. */
    fun passengerRides(rides: List<SharedRide>, offers: Map<String, List<RideOffer>>, told: Set<String>): List<News> =
        rides.filter { it.scheduledAtMillis != null }.flatMap { r ->
            val wasBooked = told.filter { it.startsWith("booked_${r.id}_") }
            when (r.status) {
                RideStatus.BOOKED -> listOf(
                    News("booked_${r.id}_${r.driverId}", t("Водитель взял ваш предзаказ", "Айдоочу алдын ала буйрутмаңызды алды"),
                        "${r.driverName.orEmpty()} • ${r.driverCar.orEmpty()} ${r.driverPlate.orEmpty()}. ${route(r)}", myTrips = true)
                )
                RideStatus.SEARCHING -> offers[r.id].orEmpty().map { o ->
                    News("offer_${r.id}_${o.driverId}_${o.priceSom}", t("Водитель предложил цену: ${o.priceSom} сом", "Айдоочу баа сунуштады: ${o.priceSom} сом"),
                        t("${o.name}. ${route(r)}. Нажмите, чтобы выбрать.", "${o.name}. ${route(r)}. Тандоо үчүн басыңыз."), myTrips = true)
                } + wasBooked.map { key ->
                    News("left_" + key.removePrefix("booked_"), t("Водитель отказался от поездки", "Айдоочу сапардан баш тартты"),
                        t("${route(r)}. Заказ снова виден другим водителям.", "${route(r)}. Буйрутма кайра башка айдоочуларга көрүнөт."), myTrips = true)
                }
                else -> emptyList()
            }
        }

    /** Intercity trips where the passenger holds seats: cancelled, moved to another time, set off. */
    fun passengerTrips(trips: List<IntercityTrip>, told: Set<String>): List<News> = trips.flatMap { trip ->
        when (trip.status) {
            IntercityTrip.CANCELLED -> listOf(News("cancel_${trip.id}", t("Водитель отменил поездку", "Айдоочу сапарды жокко чыгарды"), route(trip), myTrips = true))
            IntercityTrip.STARTED -> listOf(News("started_${trip.id}", t("Водитель выехал", "Айдоочу жолго чыкты"), route(trip), myTrips = true))
            IntercityTrip.OPEN -> {
                val key = "time_${trip.id}_${trip.departureMillis}"
                val moved = told.any { it.startsWith("time_${trip.id}_") } && key !in told
                listOf(
                    if (moved) News(key, t("Водитель поменял время выезда", "Айдоочу чыгуу убактысын өзгөрттү"), "${route(trip)}: ${formatDeparture(trip.departureMillis)}", myTrips = true)
                    else News(key)
                )
            }
            else -> emptyList()
        }
    }

    /** The driver answered the passenger's request for a lower price. */
    fun requestAnswer(tripId: String, request: TripRequest?): News? = when (request?.status) {
        TripRequest.ACCEPTED -> News("answer_${tripId}_${request.agreedSom}", t("Водитель дал цену: ${request.agreedSom} сом", "Айдоочу баа берди: ${request.agreedSom} сом"),
            t("Откройте поездку и забронируйте места.", "Сапарды ачып, орундарды брондоңуз."), myTrips = true)
        TripRequest.DECLINED -> News("answer_${tripId}_no", t("Водитель не даёт скидку", "Айдоочу арзандатуу бербейт"),
            t("Можно забронировать по обычной цене.", "Кадимки баа менен брондосо болот."), myTrips = true)
        else -> null
    }

    /** The driver's pre-orders: chosen by the passenger, cancelled by the passenger. */
    fun driverRides(rides: List<SharedRide>, told: Set<String>): List<News> =
        rides.filter { it.scheduledAtMillis != null }.mapNotNull { r ->
            when {
                r.status == RideStatus.BOOKED -> News("chosen_${r.id}", t("Пассажир выбрал вас", "Жүргүнчү сизди тандады"),
                    "${route(r)}: ${formatDeparture(r.scheduledAtMillis!!)} • ${r.priceSom} сом", myTrips = true)
                r.status == RideStatus.CANCELLED && "chosen_${r.id}" in told -> News("gone_${r.id}", t("Пассажир отменил предзаказ", "Жүргүнчү алдын ала буйрутманы жокко чыгарды"), route(r))
                else -> null
            }
        }

    /** Passengers asking the driver for a lower price. */
    fun driverRequests(trip: IntercityTrip, requests: List<TripRequest>): List<News> = requests.map {
        News("ask_${trip.id}_${it.passengerId}", t("Пассажир просит скидку", "Жүргүнчү арзандатуу сурап жатат"),
            t("${it.name}: ${route(trip)}. Нажмите, чтобы ответить.", "${it.name}: ${route(trip)}. Жооп берүү үчүн басыңыз."), myTrips = true)
    }

    /** Shows what is new and remembers it. */
    @Synchronized
    fun publish(context: Context, news: List<News>) {
        val told = told(context).toMutableSet()
        news.filter { told.add(it.key) && !it.silent }.take(5).forEach {
            SoundAndNotificationManager.postNotification(context, it.title, it.body, notificationId = it.key.hashCode(), myTrips = it.myTrips)
        }
        // Oldest first, so the list can be kept short.
        val all = (stored(context, KEY_TOLD) + news.map { it.key }).distinct().takeLast(600)
        prefs(context).edit().putString(KEY_TOLD, all.joinToString("\\n")).apply()
    }

    /** The driver took this order himself: nothing to announce. */
    fun mine(context: Context, rideId: String) = publish(context, listOf(News("chosen_$rideId")))

    /** The passenger asked for a discount on this trip: watch for the answer. */
    @Synchronized
    fun watchRequest(context: Context, tripId: String) {
        val asked = (stored(context, KEY_ASKED) - tripId + tripId).takeLast(20)
        prefs(context).edit().putString(KEY_ASKED, asked.joinToString("\\n")).apply()
        // A new request may get the same answer again.
        val told = stored(context, KEY_TOLD).filterNot { it.startsWith("answer_$tripId") }
        prefs(context).edit().putString(KEY_TOLD, told.joinToString("\\n")).apply()
    }

    private fun told(context: Context): Set<String> = stored(context, KEY_TOLD).toSet()

    private fun stored(context: Context, key: String): List<String> =
        prefs(context).getString(key, "").orEmpty().split("\\n").filter { it.isNotEmpty() }

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** One look at everything of this account. Throws when the data cannot be read. */
    suspend fun check(context: Context) {
        val rides = RideRepository(context)
        val intercity = IntercityRepository(context)
        val told = told(context)
        if (AppKind.isDriver) {
            publish(context, driverRides(rides.fetchMyRides(asDriver = true), told))
            val asks = intercity.fetchMyDriverTrips().filter { it.status == IntercityTrip.OPEN }.flatMap { driverRequests(it, intercity.fetchRequests(it.id)) }
            publish(context, asks)
        } else {
            val mine = rides.fetchMyRides(asDriver = false)
            val offers = mine.filter { it.scheduledAtMillis != null && it.status == RideStatus.SEARCHING && !it.isExpired }
                .associate { it.id to intercity.fetchOffers(it.id) }
            publish(context, passengerRides(mine, offers, told))
            publish(context, passengerTrips(intercity.fetchMyBookedTrips(), told))
            publish(context, stored(context, KEY_ASKED).mapNotNull { requestAnswer(it, intercity.fetchMyRequest(it)) })
        }
    }

    fun schedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<NewsWorker>(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }
}

/** The background look at the orders. */
class NewsWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result =
        runCatching { NewsAlerts.check(applicationContext) }.fold({ Result.success() }, { Result.retry() })
}
