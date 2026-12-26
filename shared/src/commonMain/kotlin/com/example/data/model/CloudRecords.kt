package com.example.data.model

import com.example.data.firebase.Doc

// What is kept in the cloud under users/{uid}.

data class UserProfileDto(
    val id: String = "",
    val userId: String = "",
    val displayName: String = "Гость KG Taxi",
    val phone: String = "",
    val email: String = "",
    val homeAddress: String = "",
    val workAddress: String = "",
    val paymentMethod: String = "MBANK",
    val kgOneActive: Boolean = false,
    val businessProfileActive: Boolean = false,
    val companyName: String = "Ala-Too Solutions",
    val companyEmail: String = "receipts@company.kg",
    val bonusPoints: Long = 250L,
    val preferredCity: String = "Бишкек",
    val language: String = "RU",
    val darkTheme: Boolean = false,
    val soundEnabled: Boolean = true,
    val createdAtMillis: Long? = null
) {
    companion object {
        private val def = UserProfileDto()

        /** A missing field keeps its default. */
        fun from(d: Doc) = UserProfileDto(
            id = d.id,
            userId = d.getString("userId") ?: def.userId,
            displayName = d.getString("displayName") ?: def.displayName,
            phone = d.getString("phone") ?: def.phone,
            email = d.getString("email") ?: def.email,
            homeAddress = d.getString("homeAddress") ?: def.homeAddress,
            workAddress = d.getString("workAddress") ?: def.workAddress,
            paymentMethod = d.getString("paymentMethod") ?: def.paymentMethod,
            kgOneActive = d.getBoolean("kgOneActive") ?: def.kgOneActive,
            businessProfileActive = d.getBoolean("businessProfileActive") ?: def.businessProfileActive,
            companyName = d.getString("companyName") ?: def.companyName,
            companyEmail = d.getString("companyEmail") ?: def.companyEmail,
            bonusPoints = d.getLong("bonusPoints") ?: def.bonusPoints,
            preferredCity = d.getString("preferredCity") ?: def.preferredCity,
            language = d.getString("language") ?: def.language,
            darkTheme = d.getBoolean("darkTheme") ?: def.darkTheme,
            soundEnabled = d.getBoolean("soundEnabled") ?: def.soundEnabled,
            createdAtMillis = d.getMillis("createdAt", estimate = true)
        )
    }
}

data class TripRecordDto(
    val id: String = "",
    val userId: String = "",
    val serviceType: String = "TAXI",
    val tariffName: String = "Комфорт",
    val city: String = "Бишкек",
    val pickupAddress: String = "",
    val dropoffAddress: String = "",
    val distanceKm: Double = 0.0,
    val durationMin: Long = 0L,
    val totalPriceSom: Long = 0L,
    val paymentMethod: String = "MBANK",
    val status: String = "COMPLETED",
    val driverName: String = "",
    val driverCar: String = "",
    val safetyPin: String = "4829",
    val rating: Long = 0L,
    val tipSom: Long = 0L,
    val businessTrip: Boolean = false,
    val lostItemNote: String = "",
    val createdAtMillis: Long? = null
) {
    companion object {
        private val def = TripRecordDto()

        /** A missing field keeps its default. */
        fun from(d: Doc) = TripRecordDto(
            id = d.id,
            userId = d.getString("userId") ?: def.userId,
            serviceType = d.getString("serviceType") ?: def.serviceType,
            tariffName = d.getString("tariffName") ?: def.tariffName,
            city = d.getString("city") ?: def.city,
            pickupAddress = d.getString("pickupAddress") ?: def.pickupAddress,
            dropoffAddress = d.getString("dropoffAddress") ?: def.dropoffAddress,
            distanceKm = d.getDouble("distanceKm") ?: def.distanceKm,
            durationMin = d.getLong("durationMin") ?: def.durationMin,
            totalPriceSom = d.getLong("totalPriceSom") ?: def.totalPriceSom,
            paymentMethod = d.getString("paymentMethod") ?: def.paymentMethod,
            status = d.getString("status") ?: def.status,
            driverName = d.getString("driverName") ?: def.driverName,
            driverCar = d.getString("driverCar") ?: def.driverCar,
            safetyPin = d.getString("safetyPin") ?: def.safetyPin,
            rating = d.getLong("rating") ?: def.rating,
            tipSom = d.getLong("tipSom") ?: def.tipSom,
            businessTrip = d.getBoolean("businessTrip") ?: def.businessTrip,
            lostItemNote = d.getString("lostItemNote") ?: def.lostItemNote,
            createdAtMillis = d.getMillis("createdAt", estimate = true)
        )
    }
}

data class SavedPlaceDto(
    val id: String = "",
    val userId: String = "",
    val label: String = "",
    val address: String = "",
    val city: String = "Бишкек",
    val lat: Double = 42.8746,
    val lng: Double = 74.5698,
    val category: String = "FAVORITE",
    val rating: Double = 4.8,
    val createdAtMillis: Long? = null
) {
    companion object {
        private val def = SavedPlaceDto()

        /** A missing field keeps its default. */
        fun from(d: Doc) = SavedPlaceDto(
            id = d.id,
            userId = d.getString("userId") ?: def.userId,
            label = d.getString("label") ?: def.label,
            address = d.getString("address") ?: def.address,
            city = d.getString("city") ?: def.city,
            lat = d.getDouble("lat") ?: def.lat,
            lng = d.getDouble("lng") ?: def.lng,
            category = d.getString("category") ?: def.category,
            rating = d.getDouble("rating") ?: def.rating,
            createdAtMillis = d.getMillis("createdAt", estimate = true)
        )
    }
}

data class FamilyMemberDto(
    val id: String = "",
    val userId: String = "",
    val name: String = "",
    val relation: String = "Teen",
    val phone: String = "",
    val monthlyLimitSom: Long = 10000L,
    val teenControlEnabled: Boolean = true,
    val createdAtMillis: Long? = null
) {
    companion object {
        private val def = FamilyMemberDto()

        /** A missing field keeps its default. */
        fun from(d: Doc) = FamilyMemberDto(
            id = d.id,
            userId = d.getString("userId") ?: def.userId,
            name = d.getString("name") ?: def.name,
            relation = d.getString("relation") ?: def.relation,
            phone = d.getString("phone") ?: def.phone,
            monthlyLimitSom = d.getLong("monthlyLimitSom") ?: def.monthlyLimitSom,
            teenControlEnabled = d.getBoolean("teenControlEnabled") ?: def.teenControlEnabled,
            createdAtMillis = d.getMillis("createdAt", estimate = true)
        )
    }
}

data class VehicleMaintenanceDto(
    val id: String = "",
    val userId: String = "",
    val vehicleName: String = "Toyota Camry 70",
    val serviceTitle: String = "Замена моторного масла",
    val dueMileageKm: Long = 95000L,
    val currentMileageKm: Long = 92400L,
    val fuelLitersPer100Km: Double = 8.5,
    val completed: Boolean = false,
    val createdAtMillis: Long? = null
) {
    companion object {
        private val def = VehicleMaintenanceDto()

        /** A missing field keeps its default. */
        fun from(d: Doc) = VehicleMaintenanceDto(
            id = d.id,
            userId = d.getString("userId") ?: def.userId,
            vehicleName = d.getString("vehicleName") ?: def.vehicleName,
            serviceTitle = d.getString("serviceTitle") ?: def.serviceTitle,
            dueMileageKm = d.getLong("dueMileageKm") ?: def.dueMileageKm,
            currentMileageKm = d.getLong("currentMileageKm") ?: def.currentMileageKm,
            fuelLitersPer100Km = d.getDouble("fuelLitersPer100Km") ?: def.fuelLitersPer100Km,
            completed = d.getBoolean("completed") ?: def.completed,
            createdAtMillis = d.getMillis("createdAt", estimate = true)
        )
    }
}
