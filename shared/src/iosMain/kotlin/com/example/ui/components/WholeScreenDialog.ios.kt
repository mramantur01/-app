package com.example.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.window.DialogProperties

actual fun wholeScreenDialog(): DialogProperties =
    DialogProperties(usePlatformDefaultWidth = false, usePlatformInsets = false)

/** An iPhone's dialog lives in the app's own window, so its clock already has the right colour. */
@Composable
actual fun WholeScreenBars(dark: Boolean) = Unit
