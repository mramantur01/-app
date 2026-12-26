package com.example

import android.app.Application
import com.example.data.db.AndroidAccounts
import com.example.util.AppKind
import com.example.util.RegistrationDraft
import com.example.util.RoadServer

/** Tells the shared code which app this is, before any screen, service or notification starts. */
class KgApp : Application() {
    init {
        AppKind.isDriver = BuildConfig.DRIVER_APP
        RoadServer.mapboxToken = BuildConfig.MAPBOX_TOKEN
        RegistrationDraft.account = { AndroidAccounts.uid }
    }
}
