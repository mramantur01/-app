package com.example.i18n

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Current language for the newer screens (home, order, registration, support).
 * Set from the app root when the user switches RU / KG; reading it recomposes the screen.
 */
object Lang {
    var kg by mutableStateOf(false)
    var en by mutableStateOf(false)
}

/** Russian, Kyrgyz or English text depending on the chosen language. */
fun t(ru: String, kg: String): String = when {
    Lang.kg -> kg
    Lang.en -> En.of(ru)
    else -> ru
}
