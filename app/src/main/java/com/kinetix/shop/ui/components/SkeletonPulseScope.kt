package com.kinetix.shop.ui.components

import android.animation.ValueAnimator
import androidx.compose.animation.core.InfiniteRepeatableSpec
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier

internal val LocalSkeletonPulseState = staticCompositionLocalOf<State<Float>?> { null }

internal val DefaultSkeletonPulseSpec: InfiniteRepeatableSpec<Float> = infiniteRepeatable(
    animation = tween(durationMillis = 850),
    repeatMode = RepeatMode.Reverse,
)

@Composable
fun SkeletonPulseScope(
    modifier: Modifier = Modifier,
    animationSpec: InfiniteRepeatableSpec<Float> = DefaultSkeletonPulseSpec,
    content: @Composable () -> Unit,
) {
    val animatorsEnabled = remember { ValueAnimator.areAnimatorsEnabled() }
    val pulseState: State<Float> = if (animatorsEnabled) {
        val transition = rememberInfiniteTransition(label = "skeleton_pulse")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = animationSpec,
            label = "skeleton_alpha",
        )
    } else {
        remember { mutableFloatStateOf(0.35f) }
    }

    CompositionLocalProvider(
        LocalSkeletonPulseState provides pulseState,
    ) {
        Box(modifier = modifier) {
            content()
        }
    }
}
