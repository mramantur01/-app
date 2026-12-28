package com.example

import com.example.ui.components.hasGoogleMapsKey
import com.example.ui.components.TripMap
import com.example.ui.components.GoogleTripMap
import com.example.ui.components.DriverMap
import com.example.ui.components.GoogleDriverMap
import com.example.util.AndroidPhoneJobs
import com.example.util.ThisPhone
import android.app.Application
import com.example.data.db.AndroidAccounts
import com.example.data.db.AndroidDb
import com.example.data.db.AndroidServerCalls
import com.example.data.db.Cloud
import com.example.util.AppKind
import com.example.util.NewsAlerts
import com.example.util.RegistrationDraft
import com.example.util.RoadServer

/** Tells the shared code which app this is, before any screen, service or notification starts. */
class KgApp : Application() {
    init {
        AppKind.isDriver = BuildConfig.DRIVER_APP
        AppKind.version = BuildConfig.VERSION_NAME
        RoadServer.mapboxToken = BuildConfig.MAPBOX_TOKEN
        RegistrationDraft.account = { AndroidAccounts.uid }
        ThisPhone.jobs = AndroidPhoneJobs(this)
        Cloud.database = { AndroidDb.of(this) }
        Cloud.accounts = AndroidAccounts
        Cloud.server = AndroidServerCalls
        if (hasGoogleMapsKey) {
            TripMap.google = { GoogleTripMap(it) }
            DriverMap.google = { GoogleDriverMap(it) }
        }
        Cloud.onSeatRequest = { tripId -> NewsAlerts.watchRequest(this, tripId) }
    }
}
