package com.example.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat

/** A dialog that takes the whole screen, also under the clock and the bottom bar. */
fun wholeScreenDialog(): DialogProperties =
    DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)

/** The clock and the battery over such a dialog: light on a [dark] page, dark on a light one. Called inside the dialog. */
@Composable
fun WholeScreenBars(dark: Boolean) {
    val view = LocalView.current
    // The dialog is a window of its own and does not take the colours of the app's window.
    val window = (view.parent as? DialogWindowProvider)?.window ?: return
    SideEffect {
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }
}
