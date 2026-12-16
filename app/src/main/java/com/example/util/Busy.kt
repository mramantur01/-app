package com.example.util

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Buttons waiting for the server. A button whose key is here shows a spinner and ignores taps,
 * so the person sees at once that the tap worked and cannot send the same thing twice.
 * Kept outside KgTaxiUiState, which is at its field limit.
 */
object Busy {
    var keys by mutableStateOf(emptySet<String>())
        private set

    operator fun contains(key: String) = key in keys

    fun launch(scope: CoroutineScope, key: String, block: suspend CoroutineScope.() -> Unit) {
        if (key in keys) return
        keys = keys + key
        scope.launch(block = block).invokeOnCompletion { keys = keys - key }
    }
}
