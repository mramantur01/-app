package com.example.ui.components

import androidx.compose.runtime.Composable

/** The phone's own "back" (the button or the swipe from the edge) calls [onBack] while this is on the screen. */
@Composable
expect fun BackHandler(enabled: Boolean = true, onBack: () -> Unit)
