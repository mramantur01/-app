package com.example.util

/**
 * A skipped order stays away from this driver while it goes round the others.
 * The same pause as the server's before it starts a new round (functions/dispatch.js, ROUND_PAUSE_MS).
 */
object OfferSkips {
    const val PAUSE_MS = 60_000L

    fun hidden(skippedAt: Long?, now: Long): Boolean = skippedAt != null && now - skippedAt < PAUSE_MS
}
