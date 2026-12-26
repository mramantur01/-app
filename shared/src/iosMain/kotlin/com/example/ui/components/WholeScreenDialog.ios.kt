package com.example.ui.components

import androidx.compose.ui.window.DialogProperties

actual fun wholeScreenDialog(): DialogProperties =
    DialogProperties(usePlatformDefaultWidth = false, usePlatformInsets = false)
