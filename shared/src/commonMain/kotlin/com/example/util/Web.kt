package com.example.util

/**
 * Reads an address from the internet: the answer as text, or null when there is no network, no answer in
 * [timeoutSec] seconds or the server refused.
 */
expect suspend fun httpGet(url: String, headers: Map<String, String> = emptyMap(), timeoutSec: Int = 8): String?

/** A line for the phone's technical log (never shown to people). */
expect fun logProblem(tag: String, message: String)

/** Text as part of a web address, the same as java.net.URLEncoder: a space becomes "+". */
fun urlEncode(text: String): String = buildString {
    for (b in text.encodeToByteArray()) {
        val c = (b.toInt() and 0xFF).toChar()
        when {
            c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c in ".-*_" -> append(c)
            c == ' ' -> append('+')
            else -> append('%').append((b.toInt() and 0xFF).toString(16).uppercase().padStart(2, '0'))
        }
    }
}
