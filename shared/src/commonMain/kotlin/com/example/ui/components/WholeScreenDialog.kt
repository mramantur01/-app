package com.example.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.window.DialogProperties

/** A dialog that takes the whole screen, also under the clock and the bottom bar. */
expect fun wholeScreenDialog(): DialogProperties

/** The clock and the battery over such a dialog: light on a [dark] page, dark on a light one. Called inside the dialog. */
@Composable
expect fun WholeScreenBars(dark: Boolean)
