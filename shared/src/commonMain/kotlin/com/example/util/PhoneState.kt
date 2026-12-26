package com.example.util

import com.example.data.db.PhoneContext
import com.example.data.model.GeoPoint

/** Is there internet now. */
expect fun PhoneContext.isOnline(): Boolean
/** Calls [onChange] when the internet comes or goes. Returns what stops it. */
expect fun PhoneContext.watchOnline(onChange: (Boolean) -> Unit): () -> Unit
/** Is the app on the screen now. */
expect fun PhoneContext.isOnScreen(): Boolean
/** Opens a web page in a window over the app; the back button returns to the app. */
expect fun PhoneContext.openPage(url: String)
/** Saves [text] as the file [name] and opens the phone's window "send with…". [subject], [message] and [email] are for a letter. */
expect suspend fun PhoneContext.shareFile(name: String, text: String, title: String, subject: String? = null, message: String? = null, email: String? = null)

/** What the phone's own maps call a place. */
data class StreetName(val street: String?, val house: String?, val town: String?)
/** The street at [point], or null when the phone does not know. */
expect suspend fun PhoneContext.streetAt(point: GeoPoint): StreetName?
