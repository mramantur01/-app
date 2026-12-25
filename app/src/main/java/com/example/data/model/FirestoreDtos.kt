package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

// --- FIRESTORE DATA MODELS (@Keep + @IgnoreExtraProperties + defaults, NO is-prefixed Booleans) ---

@Keep
@IgnoreExtraProperties
data class UserProfileDto(
    @DocumentId val id: String = "",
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
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TripRecordDto(
    @DocumentId val id: String = "",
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
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SavedPlaceDto(
    @DocumentId val id: String = "",
    val userId: String = "",
    val label: String = "",
    val address: String = "",
    val city: String = "Бишкек",
    val lat: Double = 42.8746,
    val lng: Double = 74.5698,
    val category: String = "FAVORITE",
    val rating: Double = 4.8,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FamilyMemberDto(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val relation: String = "Teen",
    val phone: String = "",
    val monthlyLimitSom: Long = 10000L,
    val teenControlEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class VehicleMaintenanceDto(
    @DocumentId val id: String = "",
    val userId: String = "",
    val vehicleName: String = "Toyota Camry 70",
    val serviceTitle: String = "Замена моторного масла",
    val dueMileageKm: Long = 95000L,
    val currentMileageKm: Long = 92400L,
    val fuelLitersPer100Km: Double = 8.5,
    val completed: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
