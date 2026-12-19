package com.example.util

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Buttons waiting for the server. A button whose key is here shows a spinner and ignores taps,
 * so the person sees at once that the tap worked and cannot send the same thing twice.
 * Kept outside KgTaxiUiState, which is at its field limit.
 * Without a connection the server never answers: after [LIMIT_MS] the button works again.
 */
object Busy {
    const val LIMIT_MS = 20_000L

    var keys by mutableStateOf(emptySet<String>())
        private set

    operator fun contains(key: String) = key in keys

    fun launch(scope: CoroutineScope, key: String, block: suspend CoroutineScope.() -> Unit) {
        if (key in keys) return
        keys = keys + key
        scope.launch { withTimeoutOrNull(LIMIT_MS, block) }.invokeOnCompletion { keys = keys - key }
    }
}
