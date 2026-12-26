package com.example.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/**
 * A sideways swipe over the page. [onRight] is "back", [onLeft] is "forward"; null means the swipe is left
 * to whoever is above. A map, a slider or a sideways row that takes the finger keeps it.
 */
fun Modifier.swipeSideways(onRight: (() -> Unit)?, onLeft: (() -> Unit)? = null): Modifier = composed {
    val right by rememberUpdatedState(onRight)
    val left by rememberUpdatedState(onLeft)
    pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            var dx = 0f
            var dy = 0f
            var mine = false
            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (event.changes.size > 1 || (!mine && change.isConsumed)) break
                if (!change.pressed) {
                    if (mine && abs(dx) > 90.dp.toPx()) (if (dx > 0) right else left)?.invoke()
                    break
                }
                dx += change.positionChange().x
                dy += change.positionChange().y
                if (!mine) {
                    if (abs(dy) > viewConfiguration.touchSlop && abs(dy) >= abs(dx)) break
                    mine = abs(dx) > viewConfiguration.touchSlop * 2 && abs(dx) > abs(dy) * 2 &&
                        (if (dx > 0) right else left) != null
                }
                if (mine) change.consume()
            }
        }
    }
}

/** The two tabs of a page tell it here what a swipe does. */
class SwipeTabs {
    var right by mutableStateOf<(() -> Unit)?>(null)
    var left by mutableStateOf<(() -> Unit)?>(null)
}

val LocalSwipeTabs = staticCompositionLocalOf<SwipeTabs?> { null }
