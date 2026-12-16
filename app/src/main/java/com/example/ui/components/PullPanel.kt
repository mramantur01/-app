package com.example.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp

/** Swiping anywhere on a bottom panel (not only on the small handle): down closes it, up opens it. */
@Composable
fun rememberPullPanel(onOpen: (Boolean) -> Unit): NestedScrollConnection {
    val setOpen by rememberUpdatedState(onOpen)
    val threshold = with(androidx.compose.ui.platform.LocalDensity.current) { 24.dp.toPx() }
    return remember(threshold) {
        object : NestedScrollConnection {
            var pulled = 0f

            // One swipe does one thing: the panel moves under the finger afterwards, which looks like a swipe back.
            var done = false
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                // Only the part of the swipe the list itself could not scroll counts.
                if (done || source != NestedScrollSource.UserInput || consumed.y != 0f) return Offset.Zero
                pulled += available.y
                if (pulled > threshold) { done = true; setOpen(false) } else if (pulled < -threshold) { done = true; setOpen(true) }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                pulled = 0f
                done = false
                return Velocity.Zero
            }
        }
    }
}
