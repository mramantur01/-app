package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** A panel that follows the finger between closed (0) and open (1) and then glides to one of them. */
class PanelDrag(private val scope: CoroutineScope, private val onOpen: (Boolean) -> Unit) {
    var progress by mutableFloatStateOf(0f)
        private set

    /** How many pixels the panel travels from closed to open. */
    var range = 1f
    var open = false
    private var job: Job? = null
    private var target = 0f
    private var moved = false

    /** [dy] is positive when the finger goes down. */
    fun drag(dy: Float) {
        job?.cancel()
        moved = true
        progress = (progress - dy / range).coerceIn(0f, 1f)
    }

    /** The finger is up: a quick flick decides by direction, a slow one by how far the panel went. */
    fun release(velocityY: Float) {
        if (!moved) return
        moved = false
        val up = when {
            velocityY < -300f -> true
            velocityY > 300f -> false
            open -> progress > 0.8f
            else -> progress > 0.15f
        }
        glide(up, -velocityY / range)
        onOpen(up)
    }

    fun glide(up: Boolean, velocity: Float = 0f) {
        val goal = if (up) 1f else 0f
        if (job?.isActive == true && target == goal) return
        job?.cancel()
        target = goal
        job = scope.launch {
            animate(progress, goal, velocity, spring(stiffness = Spring.StiffnessMediumLow)) { value, _ -> progress = value.coerceIn(0f, 1f) }
        }
    }

    /** For the scrolling content of the panel: the panel moves first, the list scrolls when it is open. */
    val nested = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (source != NestedScrollSource.UserInput) return Offset.Zero
            val between = progress > 0f && progress < 1f
            if (!between && !(available.y < 0f && progress < 1f)) return Offset.Zero
            drag(available.y)
            return Offset(0f, available.y)
        }

        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            // The list is at its top and the finger still goes down: close the panel.
            if (source != NestedScrollSource.UserInput || available.y <= 0f || progress <= 0f) return Offset.Zero
            drag(available.y)
            return Offset(0f, available.y)
        }

        override suspend fun onPreFling(available: Velocity): Velocity {
            if (!moved) return Velocity.Zero
            release(available.y)
            return available
        }
    }
}

@Composable
fun rememberPanelDrag(up: Boolean, onOpen: (Boolean) -> Unit): PanelDrag {
    val scope = rememberCoroutineScope()
    val latest by rememberUpdatedState(onOpen)
    val panel = remember { PanelDrag(scope) { latest(it) } }
    panel.open = up
    LaunchedEffect(up) { panel.glide(up) }
    return panel
}
