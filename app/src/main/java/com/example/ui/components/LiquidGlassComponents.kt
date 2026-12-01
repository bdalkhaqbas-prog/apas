package com.example.ui.components

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.EmaaIconType
import com.example.model.EngineStatus
import com.example.model.HudOverlayEvent
import com.example.model.LiveGestureFeedback
import com.example.ui.icons.EmaaIcon
import com.example.ui.theme.LocalLiquidColors
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Authentic iOS press scale (0.97) with spring physics and light haptic feedback.
 */
fun Modifier.iosPressable(
    enabled: Boolean = true,
    onClick: () -> Unit
): Modifier = composed {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.97f else 1f,
        animationSpec = spring(
            dampingRatio = 0.7f,
            stiffness = Spring.StiffnessMedium
        ),
        label = "ios_press_scale"
    )
    this
        .scale(scale)
        .clickable(
            enabled = enabled,
            interactionSource = interactionSource,
            indication = null,
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
        )
}

/**
 * Slowly moving blurred gradient mesh canvas behind all Liquid Glass surfaces.
 * Uses RenderEffect blur (Modifier.blur) on Android 12+ (API 31+) and soft radial fallbacks on API 24-30.
 */
@Composable
fun AnimatedLiquidBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val liquid = LocalLiquidColors.current
    val infinite = rememberInfiniteTransition(label = "liquid_mesh_drift")
    val drift by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 22000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "mesh_angle"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(liquid.canvasBg)
    ) {
        if (!liquid.isAmoled) {
            val blurModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Modifier.blur(76.dp)
            } else {
                Modifier
            }
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .then(blurModifier)
            ) {
                val c1 = Offset(
                    x = size.width * (0.24f + 0.14f * cos(drift)),
                    y = size.height * (0.16f + 0.08f * sin(drift))
                )
                val c2 = Offset(
                    x = size.width * (0.78f + 0.12f * sin(drift * 0.8f)),
                    y = size.height * (0.45f + 0.12f * cos(drift * 0.8f))
                )
                val c3 = Offset(
                    x = size.width * (0.35f + 0.16f * cos(drift + 2.1f)),
                    y = size.height * (0.82f + 0.08f * sin(drift + 1.4f))
                )

                drawCircle(
                    brush = Brush.radialGradient(listOf(liquid.meshBlob1, Color.Transparent), c1, size.width * 0.72f),
                    radius = size.width * 0.72f,
                    center = c1
                )
                drawCircle(
                    brush = Brush.radialGradient(listOf(liquid.meshBlob2, Color.Transparent), c2, size.width * 0.76f),
                    radius = size.width * 0.76f,
                    center = c2
                )
                drawCircle(
                    brush = Brush.radialGradient(listOf(liquid.meshBlob3, Color.Transparent), c3, size.width * 0.70f),
                    radius = size.width * 0.70f,
                    center = c3
                )
            }
        }
        content()
    }
}

/**
 * Apple Liquid Glass translucent surface card:
 * 24dp rounded corners, luminous specular rim, hairline border, optional press scale 0.97.
 */
@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 24.dp,
    highlightAccent: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val liquid = LocalLiquidColors.current
    val shape = RoundedCornerShape(cornerRadius)

    val borderBrush = if (highlightAccent != null) {
        Brush.linearGradient(
            listOf(
                highlightAccent.copy(alpha = 0.65f),
                highlightAccent.copy(alpha = 0.22f)
            )
        )
    } else {
        Brush.linearGradient(
            listOf(
                liquid.glassHighlight.copy(alpha = if (liquid.isDark) 0.34f else 0.9f),
                liquid.hairlineBorder,
                liquid.hairlineBorder.copy(alpha = 0.12f)
            )
        )
    }

    val fillBrush = Brush.verticalGradient(
        listOf(
            liquid.glassFillStrong.copy(alpha = if (liquid.isDark) 0.72f else 0.84f),
            liquid.glassFill.copy(alpha = if (liquid.isDark) 0.62f else 0.76f)
        )
    )

    val interactiveMod = if (onClick != null) {
        Modifier.iosPressable(onClick = onClick)
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .then(interactiveMod)
            .clip(shape)
            .background(fillBrush, shape)
            .border(0.75.dp, borderBrush, shape),
        content = content
    )
}

/**
 * iOS Settings-style grouped inset section with small uppercase-feel Arabic section label
 * and a 24dp Liquid Glass container holding hairline-separated rows.
 */
@Composable
fun IosGroupedSection(
    title: String? = null,
    footer: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val liquid = LocalLiquidColors.current
    Column(modifier = modifier.fillMaxWidth()) {
        if (!title.isNullOrBlank()) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = liquid.textSecondary,
                modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 8.dp)
            )
        }
        LiquidGlassCard(cornerRadius = 24.dp, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.fillMaxWidth(), content = content)
        }
        if (!footer.isNullOrBlank()) {
            Text(
                text = footer,
                style = MaterialTheme.typography.bodySmall,
                color = liquid.textMuted,
                modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 7.dp)
            )
        }
    }
}

@Composable
fun IosInsetDivider() {
    val liquid = LocalLiquidColors.current
    HorizontalDivider(
        modifier = Modifier.padding(start = 58.dp, end = 16.dp),
        thickness = 0.5.dp,
        color = liquid.divider
    )
}

/**
 * Authentic iOS collapsible top bar: shows large bold title at rest and morphs smoothly
 * into a compact glass header bar as the LazyColumn scrolls.
 */
@Composable
fun IosCollapsibleTopBar(
    title: String,
    listState: LazyListState,
    trailing: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val liquid = LocalLiquidColors.current
    val isCollapsed by remember(listState) {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 70
        }
    }
    val barAlpha by animateFloatAsState(
        targetValue = if (isCollapsed) 1f else 0f,
        animationSpec = tween(220),
        label = "ios_bar_collapse_alpha"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                liquid.glassFillStrong.copy(alpha = barAlpha * (if (liquid.isDark) 0.88f else 0.92f))
            )
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            AnimatedVisibility(
                visible = isCollapsed,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(160))
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = liquid.textPrimary,
                    fontWeight = FontWeight.Bold
                )
            }
            if (!isCollapsed) {
                Spacer(modifier = Modifier.width(1.dp))
            }
            trailing?.invoke()
        }
        if (isCollapsed) {
            HorizontalDivider(
                modifier = Modifier.align(Alignment.BottomCenter),
                thickness = 0.5.dp,
                color = liquid.divider
            )
        }
    }
}

/**
 * Authentic Apple-style rounded pill toggle switch with spring thumb glide and light haptic click.
 */
@Composable
fun IosToggleSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val liquid = LocalLiquidColors.current
    val haptic = LocalHapticFeedback.current

    val trackColor by animateColorAsState(
        targetValue = if (checked) liquid.activeGreen else liquid.textMuted.copy(alpha = 0.32f),
        animationSpec = tween(220),
        label = "ios_switch_track"
    )
    // In RTL, start is right; keep thumb visually sliding cleanly across track
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 20.dp else 0.dp,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 500f),
        label = "ios_switch_thumb"
    )

    Box(
        modifier = modifier
            .size(width = 51.dp, height = 31.dp)
            .clip(CircleShape)
            .background(trackColor)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onCheckedChange(!checked)
            }
            .padding(2.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(27.dp)
                .clip(CircleShape)
                .background(Color.White)
                .border(0.5.dp, Color.Black.copy(alpha = 0.08f), CircleShape)
        )
    }
}

/**
 * iOS Segmented Control with spring-animated selection capsule.
 */
@Composable
fun <T> IosSegmentedControl(
    items: List<T>,
    selectedItem: T,
    labelProvider: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    val liquid = LocalLiquidColors.current
    val haptic = LocalHapticFeedback.current
    val shape = RoundedCornerShape(14.dp)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(liquid.textMuted.copy(alpha = if (liquid.isDark) 0.16f else 0.12f))
            .border(0.5.dp, liquid.hairlineBorder, shape)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        items.forEach { item ->
            val selected = item == selectedItem
            val bg by animateColorAsState(
                targetValue = if (selected) {
                    if (liquid.isDark) Color(0xCC2C3347) else Color.White
                } else {
                    Color.Transparent
                },
                animationSpec = tween(200),
                label = "seg_bg"
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(bg)
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelect(item)
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = labelProvider(item),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (selected) liquid.textPrimary else liquid.textSecondary,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                )
            }
        }
    }
}

/**
 * iPhone-style Liquid Glass Translucent Notification Banner:
 * Custom app icon badge, title, one-line subtitle, "الآن", optional CTA button,
 * spring slide-down, swipe up to dismiss, auto-hide after ~2.5s.
 */
@Composable
fun IosInAppBannerHost(
    event: HudOverlayEvent?,
    onDismiss: () -> Unit,
    onActionClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val liquid = LocalLiquidColors.current
    var dragOffsetY by remember(event?.id) { mutableFloatStateOf(0f) }

    LaunchedEffect(event?.id) {
        if (event != null && !event.isListening && event.actionLabel == null) {
            delay(2500L)
            onDismiss()
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        AnimatedVisibility(
            visible = event != null,
            enter = slideInVertically(
                initialOffsetY = { -it - 40 },
                animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f)
            ) + fadeIn(tween(180)),
            exit = slideOutVertically(
                targetOffsetY = { -it - 40 },
                animationSpec = spring(dampingRatio = 0.9f, stiffness = 500f)
            ) + fadeOut(tween(160))
        ) {
            if (event != null) {
                LiquidGlassCard(
                    cornerRadius = 24.dp,
                    highlightAccent = if (event.actionLabel != null) liquid.accentPrimary else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .offset { IntOffset(0, dragOffsetY.roundToInt().coerceAtMost(0)) }
                        .pointerInput(event.id) {
                            detectVerticalDragGestures(
                                onDragEnd = {
                                    if (dragOffsetY < -42f) {
                                        onDismiss()
                                    }
                                    dragOffsetY = 0f
                                },
                                onVerticalDrag = { _, dragAmount ->
                                    if (dragAmount < 0 || dragOffsetY < 0) {
                                        dragOffsetY = (dragOffsetY + dragAmount).coerceAtMost(0f)
                                    }
                                }
                            )
                        }
                        .testTag("ios_in_app_banner")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Custom Emaa App Icon Badge
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        Brush.linearGradient(
                                            listOf(liquid.accentPrimary, liquid.accentViolet)
                                        )
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                EmaaIcon(
                                    type = event.icon,
                                    size = 22.dp,
                                    tint = Color.White
                                )
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = event.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = liquid.textPrimary,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(R.string.now_label),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = liquid.textMuted
                                    )
                                }
                                if (!event.subtitle.isNullOrBlank()) {
                                    Text(
                                        text = event.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = liquid.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        if (!event.actionLabel.isNullOrBlank() && onActionClick != null) {
                            Button(
                                onClick = onActionClick,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                                    .testTag("ios_banner_action_button"),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = liquid.accentPrimary,
                                    contentColor = Color.White
                                )
                            ) {
                                Text(
                                    text = event.actionLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Liquid Glass circular Power Orb with soft concentric waves and reactive custom hand/face icon.
 */
@Composable
fun LiquidPowerOrb(
    status: EngineStatus,
    liveFeedback: LiveGestureFeedback,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val liquid = LocalLiquidColors.current
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val isRunning = status == EngineStatus.ACTIVE || status == EngineStatus.WAITING_FOR_APP

    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium),
        label = "liquid_orb_press"
    )
    val reactScale by animateFloatAsState(
        targetValue = if (liveFeedback.handDetected && isRunning) 1.12f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessLow),
        label = "liquid_orb_react"
    )

    val primaryGlow by animateColorAsState(
        targetValue = when (status) {
            EngineStatus.ACTIVE -> liquid.accentSecondary
            EngineStatus.WAITING_FOR_APP -> liquid.accentViolet
            EngineStatus.PAUSED -> liquid.warningAmber
            EngineStatus.STOPPED -> liquid.accentPrimary
        },
        animationSpec = tween(380),
        label = "liquid_orb_primary"
    )

    val secondaryGlow by animateColorAsState(
        targetValue = when (status) {
            EngineStatus.ACTIVE -> liquid.accentPrimary
            EngineStatus.WAITING_FOR_APP -> liquid.accentSecondary
            EngineStatus.PAUSED -> liquid.dangerRed
            EngineStatus.STOPPED -> liquid.accentViolet
        },
        animationSpec = tween(380),
        label = "liquid_orb_secondary"
    )

    val infinite = rememberInfiniteTransition(label = "liquid_orb_pulse")
    val pulse by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (isRunning) 2000 else 3400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orb_ring_pulse"
    )

    Box(
        modifier = modifier
            .size(226.dp)
            .scale(pressScale),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val innerR = size.minDimension * 0.34f
            val outerR = size.minDimension * 0.49f

            drawCircle(
                brush = Brush.radialGradient(
                    listOf(
                        primaryGlow.copy(alpha = if (isRunning) 0.32f else 0.14f),
                        secondaryGlow.copy(alpha = if (isRunning) 0.12f else 0.04f),
                        Color.Transparent
                    ),
                    center,
                    outerR
                ),
                radius = outerR,
                center = center
            )

            val r1 = innerR + (outerR - innerR) * pulse
            drawCircle(
                color = primaryGlow.copy(alpha = (1f - pulse) * if (isRunning) 0.55f else 0.22f),
                radius = r1,
                center = center,
                style = Stroke(width = 2.dp.toPx())
            )
            val p2 = (pulse + 0.5f) % 1f
            val r2 = innerR + (outerR - innerR) * p2
            drawCircle(
                color = secondaryGlow.copy(alpha = (1f - p2) * if (isRunning) 0.45f else 0.16f),
                radius = r2,
                center = center,
                style = Stroke(width = 1.5.dp.toPx())
            )
        }

        Box(
            modifier = Modifier
                .size(162.dp)
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            liquid.glassFillStrong,
                            liquid.glassFill
                        )
                    )
                )
                .border(
                    width = 1.5.dp,
                    brush = Brush.linearGradient(listOf(primaryGlow, secondaryGlow)),
                    shape = CircleShape
                )
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onClick()
                    }
                )
                .testTag("main_power_orb_button"),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                val activeIcon = if (isRunning && liveFeedback.handDetected) {
                    liveFeedback.icon
                } else if (isRunning) {
                    EmaaIconType.HAND_GENERIC
                } else {
                    EmaaIconType.POWER
                }

                AnimatedContent(
                    targetState = activeIcon,
                    transitionSpec = {
                        (scaleIn(spring(dampingRatio = 0.7f)) + fadeIn()) togetherWith
                            (scaleOut() + fadeOut())
                    },
                    label = "orb_icon_transition"
                ) { iconType ->
                    EmaaIcon(
                        type = iconType,
                        size = 46.dp,
                        tint = primaryGlow,
                        useGradientAccent = isRunning,
                        modifier = Modifier.scale(reactScale)
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = when (status) {
                        EngineStatus.ACTIVE -> stringResource(R.string.status_active)
                        EngineStatus.WAITING_FOR_APP -> stringResource(R.string.status_waiting_app)
                        EngineStatus.PAUSED -> stringResource(R.string.status_paused)
                        EngineStatus.STOPPED -> stringResource(R.string.status_stopped)
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = liquid.textPrimary,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
fun LiquidStatusPill(
    text: String,
    color: Color,
    icon: EmaaIconType? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.15f))
            .border(0.75.dp, color.copy(alpha = 0.42f), CircleShape)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (icon != null) {
            EmaaIcon(type = icon, size = 15.dp, tint = color)
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = color,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccessibilityGuideSheet(
    isEnabled: Boolean,
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val liquid = LocalLiquidColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = liquid.textPrimary,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            (if (isEnabled) liquid.activeGreen else liquid.accentPrimary).copy(alpha = 0.16f)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    EmaaIcon(
                        type = if (isEnabled) EmaaIconType.CHECK else EmaaIconType.ACCESSIBILITY,
                        size = 26.dp,
                        tint = if (isEnabled) liquid.activeGreen else liquid.accentPrimary
                    )
                }
                Column {
                    Text(
                        text = stringResource(R.string.accessibility_guide_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(R.string.accessibility_guide_sub),
                        style = MaterialTheme.typography.bodySmall,
                        color = liquid.textSecondary
                    )
                }
            }

            LiquidGlassCard(cornerRadius = 20.dp) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    GuideStepRow("1", stringResource(R.string.accessibility_step_1))
                    GuideStepRow("2", stringResource(R.string.accessibility_step_2))
                    GuideStepRow("3", stringResource(R.string.accessibility_step_3))
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(liquid.activeGreen.copy(alpha = 0.12f))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                EmaaIcon(
                    type = EmaaIconType.SHIELD,
                    size = 20.dp,
                    tint = liquid.activeGreen
                )
                Text(
                    text = stringResource(R.string.accessibility_privacy_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = liquid.textPrimary
                )
            }

            Button(
                onClick = {
                    onOpenSettings()
                    onDismiss()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("accessibility_guide_open_settings_button"),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = liquid.accentPrimary,
                    contentColor = Color.White
                )
            ) {
                Text(
                    text = if (isEnabled) {
                        stringResource(R.string.review_accessibility_settings)
                    } else {
                        stringResource(R.string.open_accessibility_settings)
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun GuideStepRow(number: String, text: String) {
    val liquid = LocalLiquidColors.current
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(liquid.accentPrimary, liquid.accentViolet))),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = number,
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = liquid.textPrimary,
            modifier = Modifier.weight(1f)
        )
    }
}
