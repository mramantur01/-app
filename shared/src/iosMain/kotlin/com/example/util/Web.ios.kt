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
import platform.Foundation.setValue
import kotlin.coroutines.resume

@OptIn(kotlinx.cinterop.BetaInteropApi::class)
actual suspend fun httpGet(url: String, headers: Map<String, String>, timeoutSec: Int): String? = suspendCancellableCoroutine { cont ->
    val address = NSURL.URLWithString(url)
    if (address == null) {
        cont.resume(null)
        return@suspendCancellableCoroutine
    }
    val request = NSMutableURLRequest(uRL = address)
    request.setTimeoutInterval(timeoutSec.toDouble())
    request.setValue("KGTaxiiPhone/1.0", forHTTPHeaderField = "User-Agent")
    headers.forEach { (name, value) -> request.setValue(value, forHTTPHeaderField = name) }
    val task = NSURLSession.sharedSession.dataTaskWithRequest(request) { data, response, _ ->
        val ok = (response as? NSHTTPURLResponse)?.statusCode?.let { it in 200L..299L } == true
        cont.resume(if (ok && data != null) NSString.create(data, NSUTF8StringEncoding)?.toString() else null)
    }
    cont.invokeOnCancellation { task.cancel() }
    task.resume()
}

actual fun logProblem(tag: String, message: String) {
    // As one value: a "%" inside the message must not be read as a format.
    NSLog("%@", "$tag: $message")
}
