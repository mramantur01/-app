package com.example.data.local

import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor

@Database(
    entities = [
        LocalProfileEntity::class,
        LocalTripEntity::class,
        LocalSavedPlaceEntity::class,
        LocalFamilyMemberEntity::class,
        LocalMaintenanceEntity::class
    ],
    version = 1,
    exportSchema = false
)
@ConstructedBy(KgTaxiDatabaseConstructor::class)
abstract class KgTaxiDatabase : RoomDatabase() {
    abstract fun dao(): KgTaxiDao

    /** Each app opens it its own way: Android in AndroidLocal.kt, iPhone in IosLocal.kt. */
    companion object {
        const val FILE = "kg_taxi_local.db"
    }
}

/** Filled in by Room for every platform. */
@Suppress("KotlinNoActualForExpect", "NO_ACTUAL_FOR_EXPECT", "EXPECT_ACTUAL_CLASSIFIERS_ARE_IN_BETA_WARNING")
expect object KgTaxiDatabaseConstructor : RoomDatabaseConstructor<KgTaxiDatabase> {
    override fun initialize(): KgTaxiDatabase
}
