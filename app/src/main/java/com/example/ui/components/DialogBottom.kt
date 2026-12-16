package com.example.ui.components

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp

/**
 * A full-screen dialog window starts under the status bar and runs past the screen by as much, so its
 * last lines are hidden. Read this outside the Dialog and pad the dialog's bottom with it.
 */
@Composable
internal fun dialogHiddenBottom(): Dp =
    with(LocalDensity.current) { (WindowInsets.statusBars.getTop(this) + WindowInsets.navigationBars.getBottom(this)).toDp() }
