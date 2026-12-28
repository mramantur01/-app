package com.example.util

import kotlinx.coroutines.suspendCancellableCoroutine
import platform.Foundation.NSHTTPURLResponse
import platform.Foundation.NSLog
import platform.Foundation.NSMutableURLRequest
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSURLSession
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.dataTaskWithRequest
import platform.Foundation.setHTTPBody
import platform.Foundation.setHTTPMethod
import platform.Foundation.setValue
import kotlin.coroutines.resume

actual suspend fun httpGet(url: String, headers: Map<String, String>, timeoutSec: Int): String? = ask(url, headers, timeoutSec) {}

/** Sends [body] as JSON; null when the server did not answer well. */
internal suspend fun httpPostJson(url: String, body: String, headers: Map<String, String>, timeoutSec: Int): String? =
    ask(url, headers + ("Content-Type" to "application/json"), timeoutSec) {
        setHTTPMethod("POST")
        setHTTPBody(body.encodeToByteArray().toData())
    }

@OptIn(kotlinx.cinterop.BetaInteropApi::class)
private suspend fun ask(url: String, headers: Map<String, String>, timeoutSec: Int, more: NSMutableURLRequest.() -> Unit): String? = suspendCancellableCoroutine { cont ->
    val address = NSURL.URLWithString(url)
    if (address == null) {
        cont.resume(null)
        return@suspendCancellableCoroutine
    }
    val request = NSMutableURLRequest(uRL = address)
    request.setTimeoutInterval(timeoutSec.toDouble())
    request.setValue("KGTaxiiPhone/1.0", forHTTPHeaderField = "User-Agent")
    headers.forEach { (name, value) -> request.setValue(value, forHTTPHeaderField = name) }
    request.more()
    val task = NSURLSession.sharedSession.dataTaskWithRequest(request) { data, response, _ ->
        val ok = (response as? NSHTTPURLResponse)?.statusCode?.let { it in 200L..299L } == true
        cont.resume(if (ok && data != null) NSString.create(data, NSUTF8StringEncoding)?.toString() else null)
    }
    cont.invokeOnCancellation { task.cancel() }
    task.resume()
}

actual fun logProblem(tag: String, message: String) {
    // As one value: a "%" inside the message must not be read as a format. NSString, because a Kotlin string is handed
    // to a C function as plain bytes, and "%@" reading them closes the app.
    @Suppress("CAST_NEVER_SUCCEEDS")
    NSLog("%@", "$tag: $message" as NSString)
}
