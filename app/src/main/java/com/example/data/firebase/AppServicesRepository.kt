package com.example.data.firebase

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import com.example.data.model.changedTo
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/** Price of one tariff set by the owner. */
data class TariffPrice(val baseSom: Int, val perKmSom: Int)

/**
 * Settings the owner changes from the owner panel without a new app version:
 * tariff prices, commission and the first-ride promo code. Stored in config/app.
 */
data class AppConfig(
    val commissionPercent: Int? = null,
    /** Rates by date (config/commission); empty until the owner changes the rate for the first time. */
    val commissionHistory: List<com.example.data.model.CommissionPeriod> = emptyList(),
    val tariffs: Map<String, TariffPrice> = emptyMap(),
    /** Prices that differ in one city: city name -> tariff id -> price. Other tariffs use [tariffs]. */
    val cityTariffs: Map<String, Map<String, TariffPrice>> = emptyMap(),
    /** Order page extras the owner switched off (keys from OrderOptions). */
    val hiddenOptions: List<String> = emptyList(),
    val promoCode: String = "",
    val promoPercent: Int = 0,
    val promoActive: Boolean = false,
    /** Intercity seat price by route id (owner panel). */
    val intercity: Map<String, Int> = emptyMap(),
    /** Discount for a friend's first ride by an invite code. */
    val referralPercent: Int = 20,
    /** Daily goal for drivers: this many trips in a day gives [goalBonusSom]. 0 = off. */
    val goalTrips: Int = 0,
    val goalBonusSom: Int = 0,
    /** A driver who owes more than this cannot go on the line. 0 = no limit. */
    val debtLimitSom: Int = 0,
    /** Drivers top up in advance: with an empty account no orders reach them. Replaces the debt limit. */
    val prepaid: Boolean = false,
    /** Where drivers send the commission: a phone number (MBank etc.) and the name it shows. */
    val payPhone: String = "",
    val payName: String = "",
    /** Night tariff: +[nightPercent]% for taxi from [nightFromHour]:00 to [nightToHour]:00. 0 = off. */
    val nightPercent: Int = 0,
    val nightFromHour: Int = 23,
    val nightToHour: Int = 6,
    /** Holiday surcharge for taxi, switched on by the owner for the day. 0 = off. */
    val holidayPercent: Int = 0,
    /** What the passenger pays the driver for a call when cancelling after the driver arrived. 0 = off. */
    val lateCancelSom: Int = 0
) {
    /** Surcharge in percent that applies at [millis] (night + holiday). */
    fun timeSurchargePercent(millis: Long = System.currentTimeMillis()): Int {
        val hour = java.util.Calendar.getInstance().apply { timeInMillis = millis }.get(java.util.Calendar.HOUR_OF_DAY)
        val night = nightPercent > 0 && nightFromHour != nightToHour && if (nightFromHour < nightToHour) {
            hour in nightFromHour until nightToHour
        } else {
            hour >= nightFromHour || hour < nightToHour
        }
        return (if (night) nightPercent else 0) + holidayPercent
    }
}

/** A message to support or a complaint about a ride. */
data class SupportTicket(
    val id: String,
    val userId: String,
    val name: String,
    val phone: String,
    val text: String,
    val rideId: String?,
    val status: String,
    val createdAtMillis: Long
)

/** One of my own messages to support, with its state. */
data class MyTicket(
    val id: String,
    val text: String,
    val topic: String,
    val status: String,
    val createdAtMillis: Long,
    val lastReplyAtMillis: Long,
    val userSeenAtMillis: Long
) {
    val hasUnreadReply get() = lastReplyAtMillis > userSeenAtMillis
}

data class SupportLine(val fromSupport: Boolean, val text: String, val createdAtMillis: Long)

private fun db(context: Context): FirebaseFirestore =
    FirebaseFirestore.getInstance(context.applicationContext.getString(R.string.firestore_database_id))

/** Automatic top-up through the bank. The server (functions/) does the work; the app only asks for a payment link. */
class PaymentRepository(context: Context) {
    private val switch = db(context).collection("config").document("payments")

    /** True once passengers can pay by card. */
    fun observeCardOn(): Flow<Boolean> =
        switch.snapshots()
            .map { it.getBoolean("card") == true }
            .catch { e ->
                if (e is CancellationException) throw e
                emit(false)
            }

    /** The passenger's linked cards (last digits only); the chosen one is marked. */
    fun observeMyCards(uid: String): Flow<List<com.example.data.model.SavedCard>> =
        switch.firestore.collection("passenger_cards").document(uid).snapshots()
            .map { doc ->
                if (!doc.exists()) return@map emptyList<com.example.data.model.SavedCard>()
                val active = doc.getString("active")
                val list = (doc.get("cards") as? List<*>).orEmpty().mapNotNull { raw ->
                    val card = raw as? Map<*, *> ?: return@mapNotNull null
                    val id = card["id"] as? String ?: return@mapNotNull null
                    com.example.data.model.SavedCard(id, card["mask"] as? String ?: "", id == active)
                }
                // A card linked before several were possible.
                list.ifEmpty { listOf(com.example.data.model.SavedCard("c1", doc.getString("mask").orEmpty(), true)) }
            }
            .catch { e ->
                if (e is CancellationException) throw e
                emit(emptyList())
            }

    private suspend fun ask(name: String, data: Map<String, Any>): Map<*, *>? =
        com.google.firebase.functions.FirebaseFunctions.getInstance("asia-southeast1")
            .getHttpsCallable(name).call(data).await().getData() as? Map<*, *>

    private suspend fun <T> attempt(block: suspend () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    /** The bank's page: to link a card for good ([rideId] = null) or to pay one ride. */
    suspend fun cardPage(rideId: String?): Result<String> = attempt {
        val answer = if (rideId == null) ask("bindCard", emptyMap()) else ask("createRidePayment", mapOf("rideId" to rideId))
        val link = answer?.get("link") as? String
        check(link != null && link.startsWith("https://")) { "no link" }
        link
    }

    /** Removes one card, or all of them when [cardId] is null. */
    suspend fun unbindCard(cardId: String? = null): Result<Unit> =
        attempt { ask("unbindCard", if (cardId == null) emptyMap() else mapOf("cardId" to cardId)); Unit }

    suspend fun selectCard(cardId: String): Result<Unit> = attempt { ask("selectCard", mapOf("cardId" to cardId)); Unit }

    /** Takes the price of the ride from the linked card. */
    suspend fun payWithLinkedCard(rideId: String): Result<String> =
        attempt { ask("payRideWithCard", mapOf("rideId" to rideId))?.get("result") as? String ?: "checking" }

    /** How much always stays on the account when money is taken out. */
    fun observeKeepSom(): Flow<Int> =
        switch.snapshots()
            .map { it.getLong("keepSom")?.toInt() ?: 200 }
            .catch { e ->
                if (e is CancellationException) throw e
                emit(200)
            }

    /** True once the bank can send money out. */
    fun observePayoutOn(): Flow<Boolean> =
        switch.snapshots()
            .map { it.getBoolean("payout") == true }
            .catch { e ->
                if (e is CancellationException) throw e
                emit(false)
            }

    /** Takes card earnings out to the card linked to [phone]. The server checks how much is allowed. */
    suspend fun requestPayout(amountSom: Int, phone: String, requestId: String): Result<String> = try {
        val answer = com.google.firebase.functions.FirebaseFunctions.getInstance("asia-southeast1")
            .getHttpsCallable("requestPayout")
            .call(mapOf("amountSom" to amountSom, "phone" to phone, "requestId" to requestId))
            .await()
        Result.success((answer.getData() as? Map<*, *>)?.get("result") as? String ?: "checking")
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    /** True once the bank is connected; until then the app shows nothing about it. */
    fun observeQrOn(): Flow<Boolean> =
        switch.snapshots()
            .map { it.getBoolean("qr") == true }
            .catch { e ->
                if (e is CancellationException) throw e
                emit(false)
            }

    suspend fun createTopupLink(amountSom: Int): Result<String> = try {
        val answer = com.google.firebase.functions.FirebaseFunctions.getInstance("asia-southeast1")
            .getHttpsCallable("createTopupQr")
            .call(if (amountSom > 0) mapOf("amountSom" to amountSom) else emptyMap<String, Any>())
            .await()
        val link = (answer.getData() as? Map<*, *>)?.get("link") as? String
        // Only a web address is ever drawn or opened.
        if (link != null && link.startsWith("https://")) Result.success(link) else Result.failure(IllegalStateException("no link"))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}

class AppConfigRepository(context: Context) {
    private val doc = db(context).collection("config").document("app")
    private val taxDoc = db(context).collection("config").document("tax")
    private val commissionDoc = db(context).collection("config").document("commission")

    private fun commissionPeriods(snap: com.google.firebase.firestore.DocumentSnapshot) =
        (snap.get("periods") as? List<*>).orEmpty().mapNotNull { item ->
            val m = item as? Map<*, *> ?: return@mapNotNull null
            val from = (m["from"] as? Number)?.toLong() ?: return@mapNotNull null
            val percent = (m["percent"] as? Number)?.toInt() ?: return@mapNotNull null
            com.example.data.model.CommissionPeriod(from, percent)
        }.sortedBy { it.from }

    /** Periods of state tax withholding. Kept apart from config/app so saving prices never erases them. */
    fun observeTax(): Flow<List<com.example.data.model.TaxPeriod>> =
        taxDoc.snapshots()
            .map { snap ->
                (snap.get("periods") as? List<*>).orEmpty().mapNotNull { item ->
                    val m = item as? Map<*, *> ?: return@mapNotNull null
                    val from = (m["from"] as? Number)?.toLong() ?: return@mapNotNull null
                    com.example.data.model.TaxPeriod(
                        from = from,
                        to = (m["to"] as? Number)?.toLong() ?: 0L,
                        incomePercent = (m["income"] as? Number)?.toInt() ?: 0,
                        socialPercent = (m["social"] as? Number)?.toInt() ?: 0
                    )
                }
            }
            .catch { e ->
                if (e is CancellationException) throw e
                emit(emptyList())
            }

    /** Prices and settings together with the commission history, so a balance is never counted with only half of them. */
    fun observe(): Flow<AppConfig> =
        observeApp().combine(
            commissionDoc.snapshots()
                .map { commissionPeriods(it) }
                .catch { e ->
                    if (e is CancellationException) throw e
                    emit(emptyList())
                }
        ) { config, history -> config.copy(commissionHistory = history) }

    private fun observeApp(): Flow<AppConfig> =
        doc.snapshots()
            .map { snap ->
                @Suppress("UNCHECKED_CAST")
                val tariffs = (snap.get("tariffs") as? Map<String, Map<String, Any?>>).orEmpty()
                    .mapNotNull { (id, m) ->
                        val base = (m["baseSom"] as? Number)?.toInt() ?: return@mapNotNull null
                        val perKm = (m["perKmSom"] as? Number)?.toInt() ?: return@mapNotNull null
                        id to TariffPrice(base, perKm)
                    }.toMap()
                val cityTariffs = (snap.get("cityTariffs") as? Map<*, *>).orEmpty().mapNotNull { (city, list) ->
                    val prices = (list as? Map<*, *>).orEmpty().mapNotNull { (id, m) ->
                        val p = m as? Map<*, *>
                        val base = (p?.get("baseSom") as? Number)?.toInt()
                        val perKm = (p?.get("perKmSom") as? Number)?.toInt()
                        if (id is String && base != null && perKm != null) id to TariffPrice(base, perKm) else null
                    }.toMap()
                    if (city is String && prices.isNotEmpty()) city to prices else null
                }.toMap()
                AppConfig(
                    commissionPercent = snap.getLong("commissionPercent")?.toInt(),
                    tariffs = tariffs,
                    cityTariffs = cityTariffs,
                    hiddenOptions = (snap.get("hiddenOptions") as? List<*>).orEmpty().filterIsInstance<String>(),
                    promoCode = snap.getString("promoCode").orEmpty(),
                    promoPercent = snap.getLong("promoPercent")?.toInt() ?: 0,
                    promoActive = snap.getBoolean("promoActive") == true,
                    intercity = (snap.get("intercity") as? Map<*, *>).orEmpty()
                        .mapNotNull { (k, v) -> (k as? String)?.let { id -> (v as? Number)?.toInt()?.let { id to it } } }.toMap(),
                    referralPercent = snap.getLong("referralPercent")?.toInt() ?: 20,
                    goalTrips = snap.getLong("goalTrips")?.toInt() ?: 0,
                    goalBonusSom = snap.getLong("goalBonusSom")?.toInt() ?: 0,
                    debtLimitSom = snap.getLong("debtLimitSom")?.toInt() ?: 0,
                    prepaid = snap.getBoolean("prepaid") == true,
                    payPhone = snap.getString("payPhone").orEmpty(),
                    payName = snap.getString("payName").orEmpty(),
                    nightPercent = snap.getLong("nightPercent")?.toInt() ?: 0,
                    nightFromHour = snap.getLong("nightFromHour")?.toInt() ?: 23,
                    nightToHour = snap.getLong("nightToHour")?.toInt() ?: 6,
                    holidayPercent = snap.getLong("holidayPercent")?.toInt() ?: 0,
                    lateCancelSom = snap.getLong("lateCancelSom")?.toInt() ?: 0
                )
            }
            .catch { e ->
                if (e is CancellationException) throw e
                emit(AppConfig())
            }

    suspend fun save(config: AppConfig): Result<Unit> = try {
        // Only sent when filled in, so saving prices works the same as before without them.
        val payment = mapOf("payPhone" to config.payPhone.trim().take(20), "payName" to config.payName.trim().take(60))
            .filterValues { it.isNotEmpty() }
        // Also only sent when switched on, so prices can be saved before the new rules are published.
        val extras = buildMap<String, Any> {
            if (config.nightPercent > 0) {
                put("nightPercent", config.nightPercent.coerceIn(0, 200))
                put("nightFromHour", config.nightFromHour.coerceIn(0, 23))
                put("nightToHour", config.nightToHour.coerceIn(0, 23))
            }
            if (config.holidayPercent > 0) put("holidayPercent", config.holidayPercent.coerceIn(0, 200))
            if (config.lateCancelSom > 0) put("lateCancelSom", config.lateCancelSom.coerceIn(0, 5000))
            if (config.prepaid) put("prepaid", true)
        }
        val percent = (config.commissionPercent ?: 14).coerceIn(0, 50)
        val previous = doc.get().await().getLong("commissionPercent")?.toInt() ?: 14
        val history = commissionPeriods(commissionDoc.get().await())
        val next = history.changedTo(percent, previous, System.currentTimeMillis())
        val batch = doc.firestore.batch()
        if (next != history) batch.set(
            commissionDoc,
            mapOf("periods" to next.map { mapOf("from" to it.from, "percent" to it.percent) }, "updatedAt" to FieldValue.serverTimestamp())
        )
        batch.set(
            doc,
            mapOf<String, Any>(
                "commissionPercent" to percent,
                "tariffs" to config.tariffs.mapValues { (_, p) ->
                    mapOf("baseSom" to p.baseSom.coerceIn(0, 5000), "perKmSom" to p.perKmSom.coerceIn(0, 500))
                },
                "cityTariffs" to config.cityTariffs.mapValues { (_, list) ->
                    list.mapValues { (_, p) -> mapOf("baseSom" to p.baseSom.coerceIn(0, 5000), "perKmSom" to p.perKmSom.coerceIn(0, 500)) }
                },
                "hiddenOptions" to config.hiddenOptions.take(20),
                "promoCode" to config.promoCode.trim().uppercase().take(20),
                "promoPercent" to config.promoPercent.coerceIn(0, 90),
                "promoActive" to config.promoActive,
                "intercity" to config.intercity.mapValues { (_, v) -> v.coerceIn(0, 50000) },
                "referralPercent" to config.referralPercent.coerceIn(0, 90),
                "goalTrips" to config.goalTrips.coerceIn(0, 100),
                "goalBonusSom" to config.goalBonusSom.coerceIn(0, 100000),
                "debtLimitSom" to config.debtLimitSom.coerceIn(0, 1000000),
                "updatedAt" to FieldValue.serverTimestamp()
            ) + payment + extras
        )
        batch.commit().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "config/app")
        Result.failure(e)
    }
}

class SupportRepository(context: Context, private val auth: FirebaseAuth = Firebase.auth) {
    private val col = db(context).collection("support_tickets")

    suspend fun send(name: String, phone: String, text: String, rideId: String?, topic: String? = null): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Войдите в аккаунт"))
        return try {
            val data = mutableMapOf<String, Any>(
                "userId" to uid,
                "name" to name.take(80).ifBlank { "Пользователь" },
                "phone" to phone.take(20),
                "text" to text.trim().take(1000),
                "status" to "open",
                "createdAt" to FieldValue.serverTimestamp()
            )
            if (!rideId.isNullOrBlank()) data["rideId"] = rideId.take(60)
            if (!topic.isNullOrBlank()) data["topic"] = topic.take(20)
            col.add(data).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "support_tickets")
            Result.failure(e)
        }
    }

    /** My own tickets, newest first. Sorted here so no extra index is needed. */
    fun observeMine(): Flow<List<MyTicket>> {
        val uid = auth.currentUser?.uid ?: return kotlinx.coroutines.flow.flowOf(emptyList())
        return col.whereEqualTo("userId", uid).limit(50).snapshots()
            .map { qs ->
                qs.documents.map { d ->
                    MyTicket(
                        id = d.id,
                        text = d.getString("text").orEmpty(),
                        topic = d.getString("topic").orEmpty(),
                        status = d.getString("status") ?: "open",
                        createdAtMillis = d.getTimestamp("createdAt")?.toDate()?.time ?: System.currentTimeMillis(),
                        lastReplyAtMillis = d.getTimestamp("lastReplyAt")?.toDate()?.time ?: 0L,
                        userSeenAtMillis = d.getTimestamp("userSeenAt")?.toDate()?.time ?: 0L
                    )
                }.sortedByDescending { it.createdAtMillis }
            }
            .catch { e ->
                if (e is CancellationException) throw e
                handleFirestoreError(e, OperationType.LIST, "support_tickets")
                emit(emptyList())
            }
    }

    fun observeThread(ticketId: String): Flow<List<SupportLine>> =
        col.document(ticketId).collection("messages").orderBy("createdAt").snapshots()
            .map { qs ->
                qs.documents.map { d ->
                    SupportLine(
                        fromSupport = d.getString("from") == "support",
                        text = d.getString("text").orEmpty(),
                        createdAtMillis = d.getTimestamp("createdAt")?.toDate()?.time ?: System.currentTimeMillis()
                    )
                }
            }
            .catch { e ->
                if (e is CancellationException) throw e
                handleFirestoreError(e, OperationType.LIST, "support_tickets/$ticketId/messages")
                emit(emptyList())
            }

    /** A follow-up from the author: adds the line and puts the ticket back to "open". */
    suspend fun sendFollowUp(ticketId: String, text: String): Result<Unit> = try {
        col.document(ticketId).collection("messages")
            .add(mapOf("from" to "user", "text" to text.trim().take(1000), "createdAt" to FieldValue.serverTimestamp())).await()
        col.document(ticketId).update(mapOf("status" to "open", "lastUserAt" to FieldValue.serverTimestamp())).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "support_tickets/$ticketId/messages")
        Result.failure(e)
    }

    suspend fun markSeen(ticketId: String) {
        try { col.document(ticketId).update("userSeenAt", FieldValue.serverTimestamp()).await() }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { }
    }

    /** All tickets, newest first (owner only). */
    fun observeAll(): Flow<List<SupportTicket>> =
        col.orderBy("createdAt", Query.Direction.DESCENDING).limit(100).snapshots()
            .map { qs ->
                qs.documents.map { d ->
                    SupportTicket(
                        id = d.id,
                        userId = d.getString("userId").orEmpty(),
                        name = d.getString("name").orEmpty(),
                        phone = d.getString("phone").orEmpty(),
                        text = d.getString("text").orEmpty(),
                        rideId = d.getString("rideId"),
                        status = d.getString("status") ?: "open",
                        createdAtMillis = d.getTimestamp("createdAt")?.toDate()?.time ?: 0L
                    )
                }
            }
            .catch { e ->
                if (e is CancellationException) throw e
                handleFirestoreError(e, OperationType.LIST, "support_tickets")
                emit(emptyList())
            }

    suspend fun resolve(id: String): Result<Unit> = try {
        col.document(id).update(mapOf("status" to "resolved", "resolvedAt" to FieldValue.serverTimestamp())).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "support_tickets/$id")
        Result.failure(e)
    }
}

/** A company asks for a business account: the owner checks it and approves. */
class BusinessRequestRepository(context: Context, private val auth: FirebaseAuth = Firebase.auth) {
    private val col = db(context).collection("business_requests")

    data class Request(val company: String, val inn: String, val contact: String, val phone: String, val status: String)

    fun observeMine(): Flow<Request?> {
        val uid = auth.currentUser?.uid ?: return kotlinx.coroutines.flow.flowOf(null)
        return col.document(uid).snapshots()
            .map { d ->
                if (!d.exists()) null else Request(
                    company = d.getString("company").orEmpty(), inn = d.getString("inn").orEmpty(),
                    contact = d.getString("contact").orEmpty(), phone = d.getString("phone").orEmpty(),
                    status = d.getString("status") ?: "pending"
                )
            }
            .catch { e ->
                if (e is CancellationException) throw e
                emit(null)
            }
    }

    suspend fun submit(company: String, inn: String, contact: String, phone: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Войдите в аккаунт"))
        return try {
            col.document(uid).set(mapOf(
                "userId" to uid, "company" to company.trim().take(80), "inn" to inn.filter { it.isDigit() }.take(14),
                "contact" to contact.trim().take(60), "phone" to phone.trim().take(20),
                "status" to "pending", "createdAt" to FieldValue.serverTimestamp()
            )).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "business_requests/$uid")
            Result.failure(e)
        }
    }
}

/** Messages from the owner, newest first. */
class AnnouncementRepository(context: Context) {
    private val col = db(context).collection("announcements")

    fun observe(): Flow<List<com.example.data.model.Announcement>> =
        col.orderBy("createdAt", Query.Direction.DESCENDING).limit(60).snapshots()
            .map { qs ->
                qs.documents.map { d ->
                    com.example.data.model.Announcement(
                        id = d.id,
                        audience = d.getString("audience").orEmpty(),
                        city = d.getString("city").orEmpty(),
                        text = d.getString("text").orEmpty(),
                        createdAtMillis = d.getTimestamp("createdAt")?.toDate()?.time ?: System.currentTimeMillis(),
                        parkId = d.getString("parkId").orEmpty()
                    )
                }
            }
            .catch { e ->
                if (e is CancellationException) throw e
                handleFirestoreError(e, OperationType.LIST, "announcements")
                emit(emptyList())
            }
}

/** Live status of the signed-in user's driver application: "pending" / "approved" / "rejected" / null. */
class DriverApplicationWatcher(context: Context, private val auth: FirebaseAuth = Firebase.auth) {
    private val db = db(context)

    fun observe(): Flow<Pair<String?, String?>> {
        val uid = auth.currentUser?.uid ?: return emptyFlow()
        return db.collection("driver_applications").document(uid).snapshots()
            .map { s -> if (s.exists()) (s.getString("status") ?: "pending") to s.getString("rejectReason") else null to null }
            .catch { e ->
                if (e is CancellationException) throw e
                emit(null to null)
            }
    }
}

/**
 * Deletes the user's account and personal data (required by Google Play):
 * profile and its subcollections, registration with document photos, driver application,
 * push token, then the Firebase Auth user. Ride records stay for trip history of the other party.
 */
class AccountDeletionRepository(context: Context, private val auth: FirebaseAuth = Firebase.auth) {
    private val db = db(context)

    suspend fun deleteEverything(): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Войдите в аккаунт"))
        val uid = user.uid
        return try {
            val userDoc = db.collection("users").document(uid)
            for (sub in listOf("trips", "saved_places", "family_members", "maintenance_logs")) {
                runCatching {
                    userDoc.collection(sub).get().await().documents.forEach { it.reference.delete().await() }
                }
            }
            runCatching { userDoc.delete().await() }
            val reg = db.collection("registrations").document(uid)
            runCatching { reg.collection("photos").get().await().documents.forEach { it.reference.delete().await() } }
            runCatching { reg.delete().await() }
            runCatching { db.collection("driver_applications").document(uid).delete().await() }
            runCatching { db.collection("device_tokens").document(uid).delete().await() }
            user.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseAuthRecentLoginRequiredException) {
            Result.failure(IllegalStateException("Для удаления войдите в аккаунт заново и повторите."))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}


/**
 * "Пригласи друга": every user has a code (KG + 6 letters of the account id).
 * referrals/{code} = { uid } so a friend's code can be checked when they enter it.
 */
class ReferralRepository(context: Context, private val auth: FirebaseAuth = Firebase.auth) {
    private val col = db(context).collection("referrals")

    fun myCode(): String? = auth.currentUser?.uid?.let { uid ->
        "KG" + uid.filter { it.isLetterOrDigit() }.take(6).uppercase()
    }

    /** Registers my code once so friends can use it. */
    suspend fun ensureMyCode() {
        val uid = auth.currentUser?.uid ?: return
        val code = myCode() ?: return
        try {
            val doc = col.document(code)
            if (!doc.get().await().exists()) {
                doc.set(mapOf("uid" to uid, "createdAt" to FieldValue.serverTimestamp())).await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    /** Owner uid of the code, or null if there is no such code. */
    suspend fun ownerOf(code: String): String? = try {
        col.document(code.trim().uppercase()).get().await().getString("uid")
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
}
