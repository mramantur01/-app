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

/** Where the panel rests: -1 put down (only the handle), 0 as usual, 1 pulled up. */
internal fun restingLevel(progress: Float, from: Int, velocityY: Float): Int = when {
    // A quick flick goes one step in its direction.
    velocityY < -300f -> if (progress < 0f) 0 else 1
    velocityY > 300f -> if (progress > 0f) 0 else -1
    // A slow drag: by how far the panel went.
    progress - from > 0.15f -> kotlin.math.ceil(progress - 0.15f).toInt()
    progress - from < -0.15f -> kotlin.math.floor(progress + 0.15f).toInt()
    else -> from
}.coerceIn(-1, 1)

/** A panel that follows the finger between put down (-1), usual (0) and open (1) and then glides to one of them. */
class PanelDrag(private val scope: CoroutineScope, private val onRest: (Int) -> Unit) {
    var progress by mutableFloatStateOf(0f)
        private set

    /** How many pixels the panel travels from usual to open. */
    var range = 1f

    /** How many pixels it travels from usual to put down. */
    var lowRange = 1f
    var level = 0
    private var job: Job? = null
    private var target = 0f
    private var moved = false

    /** [dy] is positive when the finger goes down. */
    fun drag(dy: Float) {
        job?.cancel()
        moved = true
        val span = if (progress > 0f || (progress == 0f && dy < 0f)) range else lowRange
        progress = (progress - dy / span).coerceIn(-1f, 1f)
    }

    /** The finger is up. */
    fun release(velocityY: Float) {
        if (!moved) return
        moved = false
        val to = restingLevel(progress, level, velocityY)
        glide(to, -velocityY / if (progress > 0f) range else lowRange)
        onRest(to)
    }

    fun glide(to: Int, velocity: Float = 0f) {
        val goal = to.toFloat()
        if (job?.isActive == true && target == goal) return
        job?.cancel()
        target = goal
        job = scope.launch {
            animate(progress, goal, velocity, spring(stiffness = Spring.StiffnessMediumLow)) { value, _ -> progress = value.coerceIn(-1f, 1f) }
        }
    }

    /** For the scrolling content of the panel: the panel moves first, the list scrolls when it is open. */
    val nested = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (source != NestedScrollSource.UserInput) return Offset.Zero
            val between = progress != -1f && progress != 0f && progress != 1f
            if (!between && !(available.y < 0f && progress < 1f)) return Offset.Zero
            drag(available.y)
            return Offset(0f, available.y)
        }

        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            // The list is at its top and the finger still goes down: lower the panel.
            if (source != NestedScrollSource.UserInput || available.y <= 0f || progress <= -1f) return Offset.Zero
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
fun rememberPanelDrag(level: Int, onRest: (Int) -> Unit): PanelDrag {
    val scope = rememberCoroutineScope()
    val latest by rememberUpdatedState(onRest)
    val panel = remember { PanelDrag(scope) { latest(it) } }
    panel.level = level
    LaunchedEffect(level) { panel.glide(level) }
    return panel
}
