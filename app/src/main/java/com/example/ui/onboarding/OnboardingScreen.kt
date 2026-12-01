package com.example.ui.onboarding

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.EmaaIconType
import com.example.ui.PermissionsSnapshot
import com.example.ui.components.AccessibilityGuideSheet
import com.example.ui.components.AnimatedLiquidBackground
import com.example.ui.components.LiquidGlassCard
import com.example.ui.icons.AnimatedGestureIllustration
import com.example.ui.icons.EmaaIcon
import com.example.ui.theme.LocalLiquidColors
import kotlinx.coroutines.launch

@Composable
fun OnboardingScreen(
    permissions: PermissionsSnapshot,
    onRefreshPermissions: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onFinish: () -> Unit
) {
    val liquid = LocalLiquidColors.current
    val pagerState = rememberPagerState(pageCount = { 3 })
    val scope = rememberCoroutineScope()
    var showA11yGuide by remember { mutableStateOf(false) }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { onRefreshPermissions() }

    val micLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { onRefreshPermissions() }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { onRefreshPermissions() }

    AnimatedLiquidBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .widthIn(max = 600.dp)
                .align(Alignment.Center)
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                Brush.linearGradient(listOf(liquid.accentPrimary, liquid.accentViolet))
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        EmaaIcon(EmaaIconType.APP_EMBLEM, size = 20.dp, tint = Color.White)
                    }
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleLarge,
                        color = liquid.textPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (pagerState.currentPage < 2) {
                    TextButton(
                        onClick = { scope.launch { pagerState.animateScrollToPage(2) } },
                        modifier = Modifier.testTag("onboarding_skip_button")
                    ) {
                        Text(
                            text = stringResource(R.string.onboarding_skip),
                            color = liquid.accentPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) { page ->
                when (page) {
                    0 -> OnboardingHandsAndFacePage()
                    1 -> OnboardingVoicePage()
                    else -> OnboardingPermissionsPage(
                        permissions = permissions,
                        onRequestCamera = { cameraLauncher.launch(Manifest.permission.CAMERA) },
                        onRequestMic = { micLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                        onRequestNotif = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                onRefreshPermissions()
                            }
                        },
                        onOpenA11yGuide = { showA11yGuide = true }
                    )
                }
            }

            // Spring-animated page dots
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(vertical = 12.dp)
            ) {
                repeat(3) { idx ->
                    val selected = pagerState.currentPage == idx
                    val width by animateDpAsState(
                        targetValue = if (selected) 28.dp else 8.dp,
                        animationSpec = spring(dampingRatio = 0.7f),
                        label = "onboarding_dot_$idx"
                    )
                    Box(
                        modifier = Modifier
                            .height(8.dp)
                            .width(width)
                            .clip(CircleShape)
                            .background(
                                if (selected) liquid.accentPrimary
                                else liquid.textMuted.copy(alpha = 0.35f)
                            )
                    )
                }
            }

            Button(
                onClick = {
                    if (pagerState.currentPage < 2) {
                        scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                    } else {
                        onFinish()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag(if (pagerState.currentPage < 2) "onboarding_next_button" else "onboarding_finish_button"),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = liquid.accentPrimary,
                    contentColor = Color.White
                )
            ) {
                Text(
                    text = if (pagerState.currentPage < 2) {
                        stringResource(R.string.next)
                    } else {
                        stringResource(R.string.onboarding_start)
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }

    if (showA11yGuide) {
        AccessibilityGuideSheet(
            isEnabled = permissions.hasAccessibility,
            onDismiss = { showA11yGuide = false },
            onOpenSettings = onOpenAccessibilitySettings
        )
    }
}

@Composable
private fun OnboardingHandsAndFacePage() {
    val liquid = LocalLiquidColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AnimatedGestureIllustration(EmaaIconType.PALM_SWIPE_UP, containerSize = 68.dp)
            AnimatedGestureIllustration(EmaaIconType.WINK, containerSize = 78.dp)
            AnimatedGestureIllustration(EmaaIconType.THUMB_UP, containerSize = 68.dp)
        }

        Spacer(modifier = Modifier.height(22.dp))

        Text(
            text = stringResource(R.string.onboarding_page1_title),
            style = MaterialTheme.typography.headlineLarge,
            color = liquid.textPrimary,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.onboarding_page1_desc),
            style = MaterialTheme.typography.bodyLarge,
            color = liquid.textSecondary,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(20.dp))

        LiquidGlassCard(cornerRadius = 24.dp, modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OnboardingHighlightRow(EmaaIconType.PALM_SWIPE_UP, stringResource(R.string.gesture_palm_up_title), stringResource(R.string.action_next_video))
                OnboardingHighlightRow(EmaaIconType.THUMB_UP, stringResource(R.string.gesture_thumb_up_title), stringResource(R.string.action_volume_up))
                OnboardingHighlightRow(EmaaIconType.VICTORY, stringResource(R.string.gesture_victory_title), stringResource(R.string.action_like))
                OnboardingHighlightRow(EmaaIconType.EYEBROW_RAISE, stringResource(R.string.nav_my_gestures), stringResource(R.string.my_gestures_subtitle))
            }
        }
    }
}

@Composable
private fun OnboardingVoicePage() {
    val liquid = LocalLiquidColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        AnimatedGestureIllustration(EmaaIconType.MIC, containerSize = 84.dp)

        Spacer(modifier = Modifier.height(22.dp))

        Text(
            text = stringResource(R.string.onboarding_page2_title),
            style = MaterialTheme.typography.headlineLarge,
            color = liquid.textPrimary,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.onboarding_page2_desc),
            style = MaterialTheme.typography.bodyLarge,
            color = liquid.textSecondary,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(20.dp))

        LiquidGlassCard(cornerRadius = 24.dp, modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OnboardingHighlightRow(EmaaIconType.SEARCH, stringResource(R.string.voice_cmd_search), stringResource(R.string.voice_cmd_search_desc))
                OnboardingHighlightRow(EmaaIconType.OPEN_APP, stringResource(R.string.voice_cmd_open), stringResource(R.string.voice_cmd_open_desc))
                OnboardingHighlightRow(EmaaIconType.CLOCK, stringResource(R.string.voice_cmd_time), stringResource(R.string.voice_cmd_time_desc))
                OnboardingHighlightRow(EmaaIconType.BATTERY, stringResource(R.string.voice_cmd_battery), stringResource(R.string.voice_cmd_battery_desc))
            }
        }
    }
}

@Composable
private fun OnboardingPermissionsPage(
    permissions: PermissionsSnapshot,
    onRequestCamera: () -> Unit,
    onRequestMic: () -> Unit,
    onRequestNotif: () -> Unit,
    onOpenA11yGuide: () -> Unit
) {
    val liquid = LocalLiquidColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = stringResource(R.string.onboarding_page3_title),
            style = MaterialTheme.typography.headlineMedium,
            color = liquid.textPrimary,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = stringResource(R.string.onboarding_page3_desc),
            style = MaterialTheme.typography.bodyMedium,
            color = liquid.textSecondary
        )

        PermissionStepCard(
            icon = EmaaIconType.CAMERA,
            title = stringResource(R.string.perm_camera_title),
            reason = stringResource(R.string.perm_camera_reason),
            granted = permissions.hasCamera,
            ctaLabel = stringResource(R.string.perm_camera_cta),
            onClick = onRequestCamera,
            testTag = "onboarding_perm_camera"
        )
        PermissionStepCard(
            icon = EmaaIconType.MIC,
            title = stringResource(R.string.perm_mic_title),
            reason = stringResource(R.string.perm_mic_reason),
            granted = permissions.hasMicrophone,
            ctaLabel = stringResource(R.string.perm_mic_cta),
            onClick = onRequestMic,
            testTag = "onboarding_perm_mic"
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            PermissionStepCard(
                icon = EmaaIconType.BELL,
                title = stringResource(R.string.perm_notif_title),
                reason = stringResource(R.string.perm_notif_reason),
                granted = permissions.hasNotifications,
                ctaLabel = stringResource(R.string.perm_notif_cta),
                onClick = onRequestNotif,
                testTag = "onboarding_perm_notif"
            )
        }
        PermissionStepCard(
            icon = EmaaIconType.ACCESSIBILITY,
            title = stringResource(R.string.perm_a11y_title),
            reason = stringResource(R.string.perm_a11y_reason),
            granted = permissions.hasAccessibility,
            ctaLabel = stringResource(R.string.perm_a11y_cta),
            onClick = onOpenA11yGuide,
            testTag = "onboarding_perm_a11y"
        )
    }
}

@Composable
private fun OnboardingHighlightRow(
    icon: EmaaIconType,
    title: String,
    subtitle: String
) {
    val liquid = LocalLiquidColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(liquid.accentPrimary.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            EmaaIcon(icon, size = 18.dp, tint = liquid.accentPrimary)
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = liquid.textPrimary,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = liquid.textSecondary
            )
        }
    }
}

@Composable
private fun PermissionStepCard(
    icon: EmaaIconType,
    title: String,
    reason: String,
    granted: Boolean,
    ctaLabel: String,
    onClick: () -> Unit,
    testTag: String
) {
    val liquid = LocalLiquidColors.current
    LiquidGlassCard(
        cornerRadius = 22.dp,
        highlightAccent = if (granted) liquid.activeGreen else null,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(15.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            (if (granted) liquid.activeGreen else liquid.accentPrimary).copy(alpha = 0.16f)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    EmaaIcon(
                        type = if (granted) EmaaIconType.CHECK else icon,
                        size = 20.dp,
                        tint = if (granted) liquid.activeGreen else liquid.accentPrimary
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = liquid.textPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = reason,
                        style = MaterialTheme.typography.bodySmall,
                        color = liquid.textSecondary
                    )
                }
            }

            if (granted) {
                Text(
                    text = stringResource(R.string.perm_granted_label),
                    style = MaterialTheme.typography.labelLarge,
                    color = liquid.activeGreen,
                    fontWeight = FontWeight.SemiBold
                )
            } else {
                Button(
                    onClick = onClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .testTag(testTag),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = liquid.accentPrimary,
                        contentColor = Color.White
                    )
                ) {
                    Text(ctaLabel, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
