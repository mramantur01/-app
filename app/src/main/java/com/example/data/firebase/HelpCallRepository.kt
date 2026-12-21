package com.example.data.firebase

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/** Why a driver asks the drivers near by for help. The key is stored, the text is shown. */
enum class HelpReason(val key: String, val ru: String, val kg: String, val urgent: Boolean) {
    CONFLICT("conflict", "Конфликт с пассажиром", "Жүргүнчү менен кагылышуу", true),
    CRASH("crash", "Попал в ДТП", "ЖТОга туш болдум", true),
    STUCK("stuck", "Застрял на дороге", "Жолдо калдым", false),
    BREAKDOWN("breakdown", "Поломка, не едет", "Бузулду, жүрбөйт", false),
    BATTERY("battery", "Сел аккумулятор, нужен прикурить", "Аккумулятор отурду, от алдыруу керек", false),
    TIRE("tire", "Прокол колеса", "Дөңгөлөк тешилди", false),
    FUEL("fuel", "Кончился бензин", "Бензин бүттү", false),
    THREAT("threat", "Угрожают или нападают", "Коркутууда же кол салууда", true),
    HEALTH("health", "Мне плохо, нужна помощь", "Мага жаман, жардам керек", true),
    PASSENGER_UNWELL("passenger_unwell", "Пассажир без сознания или пьяный", "Жүргүнчү эсинен ооду же мас", false),
    NO_PAY("no_pay", "Пассажир не платит", "Жүргүнчү төлөбөйт", false),
    OTHER("other", "Другое", "Башка", false);

    companion object {
        fun of(key: String) = entries.firstOrNull { it.key == key } ?: OTHER
    }
}

data class HelpCall(
    val id: String, val driverId: String, val name: String, val car: String, val plate: String,
    val reason: HelpReason, val note: String, val lat: Double, val lng: Double, val address: String, val createdAtMillis: Long
)

data class HelpAnswer(val uid: String, val name: String, val car: String, val coming: Boolean, val km: Double)

/** help_calls/{id}: a driver in trouble; answers sit under responses/{uid}. */
class HelpCallRepository(context: Context, private val auth: FirebaseAuth = Firebase.auth) {
    private val calls = FirebaseFirestore.getInstance(context.applicationContext.getString(R.string.firestore_database_id)).collection("help_calls")
    val uid: String? get() = auth.currentUser?.uid

    /** Returns the id of the new call. */
    suspend fun create(reason: HelpReason, note: String, lat: Double, lng: Double, city: String, name: String, car: String, plate: String, address: String): Result<String> = runCatching {
        val me = uid ?: error("not signed in")
        val ref = calls.document("help_${me.take(20)}_${System.currentTimeMillis()}")
        ref.set(
            mapOf(
                "driverId" to me, "name" to name.take(80), "car" to car.take(80), "plate" to plate.take(20),
                "reason" to reason.key, "note" to note.take(120), "lat" to lat.coerceIn(-90.0, 90.0), "lng" to lng.coerceIn(-180.0, 180.0),
                "address" to address.take(200), "city" to city.take(50), "status" to "open", "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()
        ref.id
    }

    suspend fun finish(id: String): Result<Unit> = runCatching { calls.document(id).update("status", "cancelled").await() }

    fun answers(id: String): Flow<List<HelpAnswer>> =
        calls.document(id).collection("responses").snapshots()
            .map { s -> s.documents.map { d -> HelpAnswer(d.id, d.getString("name").orEmpty(), d.getString("car").orEmpty(), d.getString("status") == "coming", d.getDouble("km") ?: 0.0) } }
            .catch { emit(emptyList()) }

    /** Calls still open; the screen picks those near the driver and recent. */
    fun openCalls(): Flow<List<HelpCall>> =
        calls.whereEqualTo("status", "open").snapshots()
            .map { s ->
                s.documents.mapNotNull { d ->
                    val at = d.getTimestamp("createdAt")?.toDate()?.time ?: return@mapNotNull null
                    HelpCall(
                        d.id, d.getString("driverId").orEmpty(), d.getString("name").orEmpty(), d.getString("car").orEmpty(), d.getString("plate").orEmpty(),
                        HelpReason.of(d.getString("reason").orEmpty()), d.getString("note").orEmpty(), d.getDouble("lat") ?: 0.0, d.getDouble("lng") ?: 0.0,
                        d.getString("address").orEmpty(), at
                    )
                }
            }
            .catch { emit(emptyList()) }

    suspend fun answer(callId: String, coming: Boolean, name: String, car: String, km: Double): Result<Unit> = runCatching {
        val me = uid ?: error("not signed in")
        calls.document(callId).collection("responses").document(me).set(
            mapOf("name" to name.take(80), "car" to car.take(80), "status" to if (coming) "coming" else "cannot", "km" to km.coerceIn(0.0, 500.0), "updatedAt" to FieldValue.serverTimestamp())
        ).await()
    }
}
