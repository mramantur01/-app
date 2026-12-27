package com.example.ui.components

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

/**
 * A full-screen dialog window starts under the status bar and runs past the screen by as much, so its
 * last lines are hidden. Pad the dialog's bottom with this. A dialog opened from another dialog knows nothing
 * about the bars, so the app's own window is asked too.
 */
@Composable
internal fun dialogHiddenBottom(): Dp {
    val app = LocalContext.current.findActivity()?.window?.decorView?.let { ViewCompat.getRootWindowInsets(it) }
        ?.getInsets(WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.navigationBars())
    return with(LocalDensity.current) {
        maxOf(WindowInsets.statusBars.getTop(this) + WindowInsets.navigationBars.getBottom(this), (app?.top ?: 0) + (app?.bottom ?: 0)).toDp()
    }
}
