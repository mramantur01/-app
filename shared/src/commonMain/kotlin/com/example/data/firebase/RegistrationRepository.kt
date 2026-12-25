package com.example.data.firebase

import com.example.data.db.Db
import com.example.data.db.DbError
import com.example.data.db.DocRef
import com.example.data.db.ServerTime
import kotlinx.coroutines.CancellationException

/** Photo slots of the registration. */
enum class RegPhoto(val id: String, private val ru: String, private val kg: String) {
    PASSPORT("passport", "Паспорт (ID-карта) — лицевая сторона", "Паспорт, алдыңкы бети"),
    PASSPORT_BACK("passport_back", "Паспорт (ID-карта) — обратная сторона", "Паспорт, арткы бети"),
    SELFIE_DOC("selfie_passport", "Селфи с паспортом в руке: видно лицо и паспорт", "Паспорт менен селфи"),
    DRIVER_FACE("driver_face", "Ваше фото (лицо) — его увидят пассажиры", "Сүрөтүңүз (жүз) — жүргүнчүлөр көрөт"),
    LICENSE("license", "Водительское удостоверение — лицевая сторона", "Айдоочулук күбөлүк, алдыңкы"),
    LICENSE_BACK("license_back", "Водительское удостоверение — обратная сторона", "Айдоочулук күбөлүк, арткы"),
    TECH_PASSPORT("tech_passport", "Техпаспорт авто (свидетельство о регистрации)", "Унаанын техпаспорту"),
    INSURANCE("insurance", "Полис ОСАГО (страховка авто)", "ОСАГО полиси (унаа камсыздандыруу)"),
    TAXI_LICENSE("taxi_license", "Лицензия такси (если есть)", "Такси лицензиясы (бар болсо)"),
    NO_CRIMINAL("no_criminal", "Справка о несудимости (МВД / Тундук)", "Соттолбогондугу тууралуу справка"),
    CAR_FRONT("car_front", "Авто спереди (виден номер)", "Унаа алдынан (номер көрүнсүн)"),
    CAR_BACK("car_back", "Авто сзади (виден номер)", "Унаа артынан (номер көрүнсүн)"),
    CAR_LEFT("car_left", "Авто слева", "Унаа сол жагынан"),
    CAR_RIGHT("car_right", "Авто справа", "Унаа оң жагынан"),
    CAR_INTERIOR("car_interior", "Салон: передние сиденья", "Салон: алдыңкы отургучтар"),
    CAR_BACK_SEATS("car_back_seats", "Салон: задние сиденья", "Салон: арткы отургучтар"),
    CAR_TRUNK("car_trunk", "Багажник", "Жүк салгыч");

    val title: String get() = com.example.i18n.t(ru, kg)

    companion object {
        val PASSENGER = listOf(PASSPORT, PASSPORT_BACK, SELFIE_DOC)
        val DRIVER_DOCS = listOf(DRIVER_FACE, PASSPORT, PASSPORT_BACK, SELFIE_DOC, LICENSE, LICENSE_BACK, TECH_PASSPORT, INSURANCE, NO_CRIMINAL)
        /** Photo check, one step after another: passport, licence, the driver's face, then the car. */
        val PHOTO_CHECK = listOf(PASSPORT, PASSPORT_BACK, SELFIE_DOC, LICENSE, LICENSE_BACK, NO_CRIMINAL, DRIVER_FACE, CAR_FRONT, CAR_BACK, CAR_LEFT, CAR_RIGHT, CAR_INTERIOR, CAR_BACK_SEATS, CAR_TRUNK)
        /** Steps the driver may skip. */
        val PHOTO_CHECK_OPTIONAL = setOf(NO_CRIMINAL)
        val CAR = listOf(CAR_FRONT, CAR_BACK, CAR_LEFT, CAR_RIGHT, CAR_INTERIOR, CAR_BACK_SEATS, CAR_TRUNK)
        /** Added later: rules published before them refuse these, which must not stop the rest. */
        private val NEWER = setOf(CAR_BACK_SEATS, CAR_TRUNK)
        fun optionalOnServer(kind: RegPhoto) = kind in NEWER
    }
}

/** What we know about this user's registration. */
data class RegistrationInfo(
    /** "passenger", "driver", or null when the user hasn't registered yet. */
    val type: String? = null,
    val fullName: String = "",
    /** Driver application status: "pending", "approved", "rejected" (null for passengers). */
    val driverStatus: String? = null,
    val rejectReason: String? = null,
    val phone: String = "",
    /** Last photo check of a driver (registration time if none yet). */
    val photoCheckAt: Long? = null
)

data class DriverRegistration(
    val fullName: String,
    val phone: String,
    val city: String,
    val passportNumber: String,
    val licenseNumber: String,
    val experienceYears: Int,
    val payPhone: String,
    val carMake: String,
    val carModel: String,
    val carYear: Int,
    val carColor: String,
    val plate: String,
    val tariffs: List<String>,
    /** "ДД.ММ.ГГГГ". */
    val birthDate: String = "",
    /** "Самозанятый", "ИП" or "Через таксопарк". */
    val workType: String = "",
    /** ОСАГО valid until, "ДД.ММ.ГГГГ". */
    val insuranceUntil: String = "",
    /** Taxi licence valid until, "ДД.ММ.ГГГГ" (empty = no licence yet). */
    val taxiLicenseUntil: String = "",
    /** Contact e-mail, required in the application. */
    val email: String = ""
)

/**
 * Registration of passengers (passport) and drivers (passport, licence, car, photo check).
 * Photos are stored as small JPEGs inside Firestore documents (no Cloud Storage needed):
 * registrations/{uid}/photos/{kind}. Only the owner and admins can read them (firestore.rules).
 */
class RegistrationRepository(private val db: Db, private val currentUid: () -> String?) {
    private val uid get() = currentUid()

    suspend fun fetch(): RegistrationInfo {
        val id = uid ?: return RegistrationInfo()
        return try {
            val reg = db.collection("registrations").document(id).get()
            if (!reg.exists()) return RegistrationInfo()
            val type = reg.getString("type")
            var status: String? = null
            var reason: String? = null
            if (type == "driver") {
                val app = db.collection("driver_applications").document(id).get()
                if (app.exists()) {
                    status = app.getString("status") ?: "pending"
                    reason = app.getString("rejectReason")
                }
            }
            RegistrationInfo(
                type, reg.getString("fullName").orEmpty(), status, reason, reg.getString("phone").orEmpty(),
                photoCheckAt = reg.getMillis("photoCheckAt") ?: reg.getMillis("createdAt")
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            db.report(e, OperationType.GET, "registrations/$id")
            // Unknown: don't force the registration screen on a network error.
            RegistrationInfo(type = "unknown")
        }
    }

    private suspend fun savePhotos(id: String, photos: Map<RegPhoto, String>) {
        photos.forEach { (kind, data) ->
            try {
                db.collection("registrations").document(id).collection("photos").document(kind.id).set(
                    mapOf("kind" to kind.id, "data" to data, "createdAt" to ServerTime)
                )
            } catch (e: Exception) {
                if (db.errorOf(e) != DbError.PERMISSION_DENIED || !RegPhoto.optionalOnServer(kind)) throw e
            }
        }
    }

    /** Which of the driver's photos are on the server, or null when they cannot be read now. */
    suspend fun fetchOwnPhotoKinds(): Set<String>? {
        val id = uid ?: return null
        return try {
            db.collection("registrations").document(id).collection("photos")
                .get(fromServer = true).documents.map { it.id }.toSet()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    /** The front photo of the driver's own car, or null when it was never sent. */
    suspend fun fetchOwnCarPhoto(): String? {
        val id = uid ?: return null
        return try {
            db.collection("registrations").document(id).collection("photos").document(RegPhoto.CAR_FRONT.id).get().getString("data")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    /** The signed-in driver's face photo: the latest one taken, else the one passengers see. */
    suspend fun fetchOwnFace(): String? {
        val id = uid ?: return null
        suspend fun read(ref: DocRef) = try {
            ref.get().getString("data")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        return read(db.collection("registrations").document(id).collection("photos").document(RegPhoto.DRIVER_FACE.id))
            ?: read(db.collection("driver_avatars").document(id))
    }

    /** Puts a checked photo where passengers see it. False when the rules don't allow it yet. */
    suspend fun saveOwnAvatar(data: String): Boolean {
        val id = uid ?: return false
        return runCatchingFs("driver_avatars/$id") {
            db.collection("driver_avatars").document(id).set(mapOf("data" to data, "updatedAt" to ServerTime))
        }.isSuccess
    }

    /** Adds or replaces one document photo of the signed-in driver (profile and car pages). */
    suspend fun saveDocPhoto(kind: RegPhoto, data: String): Result<Unit> {
        val id = uid ?: return Result.failure(IllegalStateException("Войдите в аккаунт"))
        return runCatchingFs("registrations/$id/photos/${kind.id}") { savePhotos(id, mapOf(kind to data)) }
    }

    /** Deletes a driver's photo; the copy passengers see goes first, so nothing stays on show. */
    suspend fun deletePhoto(kind: RegPhoto): Result<Unit> {
        val id = uid ?: return Result.failure(IllegalStateException("Войдите в аккаунт"))
        return runCatchingFs("registrations/$id/photos/${kind.id} delete") {
            val shown = when (kind) {
                RegPhoto.DRIVER_FACE -> "driver_avatars"
                RegPhoto.CAR_FRONT -> "driver_car_photos"
                else -> null
            }
            if (shown != null) db.collection(shown).document(id).delete()
            db.collection("registrations").document(id).collection("photos").document(kind.id).delete()
        }
    }

    suspend fun registerPassenger(
        fullName: String,
        phone: String,
        passportNumber: String,
        photos: Map<RegPhoto, String>
    ): Result<Unit> {
        val id = uid ?: return Result.failure(IllegalStateException("Войдите в аккаунт"))
        return runCatchingFs("registrations/$id") {
            savePhotos(id, photos)
            db.collection("registrations").document(id).set(
                mapOf(
                    "userId" to id,
                    "type" to "passenger",
                    "fullName" to fullName.trim().take(80),
                    "phone" to phone.trim().take(20),
                    "passportNumber" to passportNumber.trim().uppercase().take(20),
                    "createdAt" to ServerTime
                )
            )
        }
    }

    suspend fun registerDriver(reg: DriverRegistration, photos: Map<RegPhoto, String>): Result<Unit> {
        val id = uid ?: return Result.failure(IllegalStateException("Войдите в аккаунт"))
        return runCatchingFs("driver_applications/$id") {
            savePhotos(id, photos)
            val car = if (reg.carYear > 0) "${reg.carMake} ${reg.carModel} ${reg.carYear}, ${reg.carColor.lowercase()}"
                else "${reg.carMake} • ${reg.carModel.lowercase()}"
            db.collection("driver_applications").document(id).set(
                listOfNotNull(
                    "userId" to id,
                    "fullName" to reg.fullName.trim().take(80),
                    "phone" to reg.phone.trim().take(20),
                    "city" to reg.city.trim().take(50),
                    "car" to car.take(80),
                    "plate" to reg.plate.trim().uppercase().take(20),
                    "licenseNumber" to reg.licenseNumber.trim().uppercase().take(30),
                    "experienceYears" to reg.experienceYears.coerceIn(0, 60),
                    "payPhone" to reg.payPhone.trim().take(20),
                    "passportNumber" to reg.passportNumber.trim().uppercase().take(20),
                    "carMake" to reg.carMake.take(40),
                    "carModel" to reg.carModel.take(40),
                    ("carYear" to reg.carYear).takeIf { reg.carYear > 0 },
                    "carColor" to reg.carColor.take(30),
                    "tariffs" to reg.tariffs.take(25),
                    "birthDate" to reg.birthDate.take(10),
                    "workType" to reg.workType.take(30),
                    "email" to reg.email.trim().take(80),
                    "insuranceUntil" to reg.insuranceUntil.take(10),
                    ("taxiLicenseUntil" to reg.taxiLicenseUntil.take(10)).takeIf { reg.taxiLicenseUntil.isNotBlank() },
                    "status" to "pending",
                    "createdAt" to ServerTime
                ).toMap()
            )
            db.collection("registrations").document(id).set(
                mapOf(
                    "userId" to id,
                    "type" to "driver",
                    "fullName" to reg.fullName.trim().take(80),
                    "phone" to reg.phone.trim().take(20),
                    "passportNumber" to reg.passportNumber.trim().uppercase().take(20),
                    "createdAt" to ServerTime
                )
            )
        }
    }

    /** Monthly photo check: new photos of the car and the driver, and the date of the check. */
    suspend fun submitPhotoCheck(photos: Map<RegPhoto, String>, markChecked: Boolean = true): Result<Unit> {
        val id = uid ?: return Result.failure(IllegalStateException("Войдите в аккаунт"))
        return runCatchingFs("registrations/$id") {
            savePhotos(id, photos)
            // A driver added by the taxi park has no registration form: the photos are enough then.
            val form = db.collection("registrations").document(id)
            if (markChecked && form.get().exists()) form.update(mapOf("photoCheckAt" to ServerTime))
        }
    }

    private suspend fun runCatchingFs(path: String, block: suspend () -> Unit): Result<Unit> =
        try {
            block()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            db.report(e, OperationType.WRITE, path)
            Result.failure(e)
        }
}
