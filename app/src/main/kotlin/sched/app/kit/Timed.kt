package sched.app.kit

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameMillis

/**
 * Time running out (BLUEPRINT: time running out): everything that drains (a message's life, its Undo, the answer ring, a hold)
 * runs on this one real-time clock, so it keeps its pace with the phone's animations turned off, which would otherwise run it
 * out at once.
 */
suspend fun Animatable<Float, AnimationVector1D>.runFor(millis: Int, to: Float, step: (Float) -> Unit = {}) {
    val from = value
    val start = withFrameMillis { it }
    var part = 0f
    while (part < 1f) {
        part = if (millis <= 0) 1f else ((withFrameMillis { it } - start).toFloat() / millis).coerceAtMost(1f)
        snapTo(from + (to - from) * part)
        step(value)
    }
}

/**
 * Drains from full to empty over [millis] while [running], then calls [onDone]; a new [key], or running again after a pause,
 * starts it full again. What is left (1 to 0) is read when drawing, so the drain never rebuilds anything.
 */
@Composable
fun rememberDrain(millis: Int, key: Any?, running: Boolean, onDone: () -> Unit): () -> Float {
    val left = remember(key) { Animatable(1f) }
    val done by rememberUpdatedState(onDone)
    LaunchedEffect(key, running) {
        if (!running) return@LaunchedEffect
        left.snapTo(1f)
        left.runFor(millis, 0f)
        done()
    }
    return { left.value }
}
