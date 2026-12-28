package com.example.util

import com.example.data.db.PhoneContext
import com.example.data.model.GeoPoint

// What a screen asks the phone to do. Each phone does it with its own apps and windows.

/** Opens the dialler with [number] filled in; the person presses the call button. False when the phone cannot call. */
expect fun PhoneContext.dial(number: String): Boolean

/** Opens a new SMS to [phones] with [text]; the person sends it. */
expect fun PhoneContext.writeSms(phones: List<String>, text: String): Boolean

/** The phone's own window "send with…". */
expect fun PhoneContext.shareText(text: String, title: String? = null, subject: String? = null)

/** Puts [text] where "paste" takes it from. */
expect fun PhoneContext.copyText(text: String)

/** The phone's own page with the notifications of this app. */
expect fun PhoneContext.openNotificationSettings()

/** The phone's own page about this app: what it may use. */
expect fun PhoneContext.openAppSettings()

/** Opens a web page or another app's link. */
expect fun PhoneContext.openLink(url: String): Boolean

/** Shows the point in the phone's map app. */
expect fun PhoneContext.showOnMap(lat: Double, lng: Double): Boolean

/** Turn-by-turn way to [to] in the chosen map app ("GOOGLE", "2GIS", "YANDEX"), or in the browser when it is not installed. */
expect fun PhoneContext.openNavigator(to: GeoPoint, label: String, provider: String)

/** A short message over the screen that goes away by itself. */
expect fun PhoneContext.say(text: String, long: Boolean = true)

/** The phone's calendar opened at [at]; [onPicked] gets the chosen day with the time of [at]. */
expect fun PhoneContext.pickDate(at: Long, min: Long? = null, max: Long? = null, onPicked: (Long) -> Unit)

/** The phone's clock opened at [at]; [onPicked] gets the same day with the chosen time. */
expect fun PhoneContext.pickTime(at: Long, onPicked: (Long) -> Unit)

/** Where the phone is now, or null when there is no permission, no GPS or no answer. */
expect suspend fun PhoneContext.whereAmI(): GeoPoint?
/** Where the phone last was in the past ten minutes, at once and without a new search. */
expect fun PhoneContext.lastKnownPlace(): GeoPoint?

/** Milliseconds since the phone was switched on: does not jump when the clock is changed. */
expect fun upTimeMillis(): Long
