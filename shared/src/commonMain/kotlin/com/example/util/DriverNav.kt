package com.example.util

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** A tap on a pre-order (in the list or on a notification) asks for its full page. */
object DriverNav {
    /** When the car reached the pickup point: "На месте" then slides over by itself. Null while away from it. */
    var arrivingSince by androidx.compose.runtime.mutableStateOf<Long?>(null)
    /** How long the slide takes, so the driver sees it and the client is told right after. */
    const val ARRIVE_SLIDE_MS = 10_000L

    /** The intercity order to open on the «Межгород» tab; null when nothing is asked. */
    var intercityOrderId by mutableStateOf<String?>(null)

    /** A tap on a booking notification asks for «Межгород» → «Мои заказы». */
    var myTrips by mutableStateOf(false)
}
