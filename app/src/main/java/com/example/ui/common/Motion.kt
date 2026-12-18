package com.example.ui.common

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.keyframes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.delay

/** Same cubic-bezier curves used in style.css. */
object Motion {
    /** cubic-bezier(0.34, 1.56, 0.64, 1): the overshoot used by popIn and the logo. */
    val Pop = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)

    /** cubic-bezier(0.2, 0.9, 0.3, 1): used by search container and logo word. */
    val Smooth = CubicBezierEasing(0.2f, 0.9f, 0.3f, 1f)

    /** cubic-bezier(0.16, 1, 0.3, 1): used by the results panel and lifts. */
    val Sheet = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

    /** CSS ease-out: cubic-bezier(0, 0, 0.58, 1). */
    val EaseOut = CubicBezierEasing(0f, 0f, 0.58f, 1f)
}

/**
 * Mirrors the CSS `popIn` keyframes:
 * 0% scale .85 / opacity 0, 60% scale 1.04 / opacity 1, 100% scale 1 / opacity 1.
 * Runs once after [delayMillis], and stays at the final state.
 */
@Composable
fun Modifier.popIn(delayMillis: Int = 0): Modifier {
    val scale = remember { Animatable(0.85f) }
    val alpha = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        if (delayMillis > 0) delay(delayMillis.toLong())
        scale.animateTo(
            1f,
            keyframes {
                durationMillis = 500
                0.85f at 0 using Motion.Pop
                1.04f at 300 using Motion.Pop
                1f at 500
            },
        )
    }
    LaunchedEffect(Unit) {
        if (delayMillis > 0) delay(delayMillis.toLong())
        alpha.animateTo(
            1f,
            keyframes {
                durationMillis = 500
                0f at 0 using Motion.Pop
                1f at 300
                1f at 500
            },
        )
    }
    return this.graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
        this.alpha = alpha.value
    }
}
