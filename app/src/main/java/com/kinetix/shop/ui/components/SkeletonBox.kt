package com.kinetix.shop.ui.components

import android.animation.ValueAnimator
import androidx.compose.animation.core.InfiniteRepeatableSpec
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.kinetix.shop.ui.theme.KinetixTheme

@Composable
fun SkeletonBox(
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.small,
    startColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    endColor: Color = MaterialTheme.colorScheme.outlineVariant,
    animationSpec: InfiniteRepeatableSpec<Float> = DefaultSkeletonPulseSpec,
) {
    val sharedPulseState = LocalSkeletonPulseState.current
    val pulseState: State<Float> = if (sharedPulseState != null) {
        sharedPulseState
    } else {
        val animatorsEnabled = remember { ValueAnimator.areAnimatorsEnabled() }
        if (animatorsEnabled) {
            val transition = rememberInfiniteTransition(label = "skeleton_box_pulse")
            transition.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = animationSpec,
                label = "skeleton_box_alpha",
            )
        } else {
            remember { mutableFloatStateOf(0.35f) }
        }
    }

    Box(
        modifier = modifier
            .clip(shape)
            .drawBehind {
                drawRect(
                    color = lerp(
                        start = startColor,
                        stop = endColor,
                        fraction = pulseState.value,
                    )
                )
            },
    )
}

@Preview(showBackground = true, backgroundColor = 0xFF131210)
@Composable
private fun SkeletonBoxPreview() {
    KinetixTheme {
        SkeletonBox(
            modifier = Modifier
                .width(160.dp)
                .height(24.dp),
        )
    }
}
