package com.example.ui.icons

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.EmaaIconType
import com.example.ui.theme.LocalLiquidColors

/**
 * Small animated custom illustration tile used on built-in and custom gesture cards
 * instead of emoji — uses subtle continuous motion specific to each gesture type.
 */
@Composable
fun AnimatedGestureIllustration(
    iconType: EmaaIconType,
    modifier: Modifier = Modifier,
    containerSize: Dp = 54.dp,
    isActive: Boolean = true
) {
    val liquid = LocalLiquidColors.current
    val transition = rememberInfiniteTransition(label = "gesture_anim_${iconType.name}")

    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1750, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "gesture_phase"
    )

    val offsetY = when (iconType) {
        EmaaIconType.PALM_SWIPE_UP, EmaaIconType.NEXT_VIDEO -> (3f - phase * 6f).dp
        EmaaIconType.PALM_SWIPE_DOWN, EmaaIconType.PREV_VIDEO, EmaaIconType.HEAD_NOD -> (-3f + phase * 6f).dp
        EmaaIconType.EYEBROW_RAISE -> (1.5f - phase * 3.5f).dp
        else -> 0.dp
    }

    val offsetX = when (iconType) {
        EmaaIconType.HEAD_TURN -> (-3f + phase * 6f).dp
        else -> 0.dp
    }

    val scale = when (iconType) {
        EmaaIconType.THUMB_UP,
        EmaaIconType.THUMB_DOWN,
        EmaaIconType.CLOSED_FIST,
        EmaaIconType.CHEEK_PUFF,
        EmaaIconType.MOUTH_OPEN,
        EmaaIconType.HEART_LIKE,
        EmaaIconType.KISS -> 0.94f + phase * 0.12f
        EmaaIconType.EYE_BLINK, EmaaIconType.DOUBLE_BLINK -> 1f - phase * 0.08f
        else -> 1f
    }

    val rotation = when (iconType) {
        EmaaIconType.VICTORY, EmaaIconType.ILOVEYOU, EmaaIconType.WINK, EmaaIconType.SMILE -> -4f + phase * 8f
        else -> 0f
    }

    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = modifier
            .size(containerSize)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(
                        liquid.accentPrimary.copy(alpha = if (isActive) 0.16f else 0.07f),
                        liquid.accentViolet.copy(alpha = if (isActive) 0.18f else 0.07f)
                    )
                )
            )
            .border(0.75.dp, liquid.hairlineBorder, shape),
        contentAlignment = Alignment.Center
    ) {
        EmaaIcon(
            type = iconType,
            size = containerSize * 0.52f,
            useGradientAccent = isActive,
            tint = if (isActive) liquid.accentPrimary else liquid.textMuted,
            modifier = Modifier
                .offset(x = offsetX, y = offsetY)
                .scale(scale)
                .rotate(rotation)
        )
    }
}
