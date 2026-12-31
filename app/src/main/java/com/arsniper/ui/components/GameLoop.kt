package com.arsniper.ui.components

import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.InfiniteRepeatableSpec
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember

/**
 * Endless movement of the game's screens (monsters that float, a pulse, a loading ring). The system's own version stops completely
 * on a phone where "remove animations" is on (Dean's A54: the main menu stood still and the loading ring was a dot), and in a game
 * these small movements are part of the picture. Same use as rememberInfiniteTransition.
 */
class GameLoop internal constructor() {
    @Composable
    fun animateFloat(initialValue: Float, targetValue: Float, animationSpec: InfiniteRepeatableSpec<Float>, label: String = ""): State<Float> {
        val state = remember { mutableFloatStateOf(initialValue) }
        LaunchedEffect(initialValue, targetValue) {
            val spec = animationSpec.vectorize(Float.VectorConverter)
            val a = AnimationVector1D(initialValue)
            val b = AnimationVector1D(targetValue)
            val v = AnimationVector1D(0f)
            var start = -1L
            while (true) withInfiniteAnimationFrameNanos { now ->
                if (start < 0L) start = now
                state.floatValue = spec.getValueFromNanos(now - start, a, b, v).value
            }
        }
        return state
    }
}

@Composable
fun rememberGameLoop(label: String = ""): GameLoop = remember { GameLoop() }
