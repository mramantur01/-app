package com.example.util

import com.example.data.db.PhoneContext
import com.example.data.model.GeoPoint

object ExternalMapNavigator {

    /**
     * Opens real turn-by-turn navigation in Google Maps, 2GIS, or Yandex Navigator
     * (whichever map service is installed, falling back to the phone's own map or the browser).
     */
    fun openTurnByTurnNavigation(
        context: PhoneContext,
        destination: GeoPoint,
        label: String,
        preferredProvider: String = "GOOGLE"
    ) = context.openNavigator(destination, label, preferredProvider)
}
