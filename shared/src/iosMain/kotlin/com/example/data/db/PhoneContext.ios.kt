package com.example.data.db

import androidx.compose.runtime.Composable

actual abstract class PhoneContext

/** An iPhone app needs nothing to reach its memory: one value for all. */
object IosPhone : PhoneContext()

actual fun PhoneContext.keyValues(name: String): KeyValues = IosKeyValues(name)

@Composable
actual fun phoneContext(): PhoneContext = IosPhone
