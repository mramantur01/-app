package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Room

// The phone's own database and settings, opened the Android way (the same files as always).

private val Context.kgTaxiPrefsDataStore by preferencesDataStore(name = "kg_taxi_prefs")

fun AppPreferencesStore(context: Context): AppPreferencesStore = AppPreferencesStore(context.kgTaxiPrefsDataStore)

@Volatile
private var database: KgTaxiDatabase? = null
private val databaseLock = Any()

fun KgTaxiDatabase.Companion.getInstance(context: Context): KgTaxiDatabase = database ?: synchronized(databaseLock) {
    database ?: Room.databaseBuilder(context.applicationContext, KgTaxiDatabase::class.java, KgTaxiDatabase.FILE)
        // Written to the disk at once: the usual way loses the last changes when the phone goes off suddenly.
        .setJournalMode(androidx.room.RoomDatabase.JournalMode.TRUNCATE)
        .fallbackToDestructiveMigration(dropAllTables = true)
        .build()
        .also { database = it }
}
