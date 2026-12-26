package com.example.data.local

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import okio.Path.Companion.toPath
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSUserDomainMask

// The phone's own database and settings, opened the iPhone way.

/** The app's private folder for its data (not shown in Files); made on the first start. */
@OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
private fun dataFolder(): String {
    val dir = NSSearchPathForDirectoriesInDomains(NSApplicationSupportDirectory, NSUserDomainMask, true).first() as String
    NSFileManager.defaultManager.createDirectoryAtPath(dir, withIntermediateDirectories = true, attributes = null, error = null)
    return dir
}

/** One for the whole app: two stores on one file would break it. */
val iosPreferences: AppPreferencesStore by lazy {
    AppPreferencesStore(PreferenceDataStoreFactory.createWithPath(produceFile = { "${dataFolder()}/kg_taxi_prefs.preferences_pb".toPath() }))
}

val iosDatabase: KgTaxiDatabase by lazy {
    Room.databaseBuilder<KgTaxiDatabase>(name = "${dataFolder()}/${KgTaxiDatabase.FILE}")
        .setDriver(BundledSQLiteDriver())
        .fallbackToDestructiveMigration(dropAllTables = true)
        .build()
}
