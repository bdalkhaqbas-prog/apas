package com.example.ui.home

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.CommandLogItem
import com.example.model.EmaaIconType
import com.example.model.EmaaSettings
import com.example.model.EngineStatus
import com.example.model.GestureType
import com.example.model.LiveGestureFeedback
import com.example.ui.PermissionsSnapshot
import com.example.ui.components.AccessibilityGuideSheet
import com.example.ui.components.IosCollapsibleTopBar
import com.example.ui.components.IosGroupedSection
import com.example.ui.components.IosInsetDivider
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.LiquidPowerOrb
import com.example.ui.components.LiquidStatusPill
import com.example.ui.components.formatBindingLabel
import com.example.ui.components.iosPressable
import com.example.ui.icons.AnimatedGestureIllustration
import com.example.ui.icons.EmaaIcon
import com.example.ui.theme.LocalLiquidColors

@Composable
fun HomeScreen(
    settings: EmaaSettings,
    engineStatus: EngineStatus,
    permissions: PermissionsSnapshot,
    liveFeedback: LiveGestureFeedback,
    customGesturesCount: Int,
    isVoiceListening: Boolean,
    lastVoiceTranscript: String,
    lastVoiceResponse: String,
    commandHistory: List<CommandLogItem>,
    onToggleEngine: () -> Unit,
    onTogglePause: () -> Unit,
    onTriggerVoice: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onRefreshPermissions: () -> Unit,
    onNavigateToGestures: () -> Unit,
    onNavigateToMyGestures: () -> Unit,
    onNavigateToLab: () -> Unit,
    modifier: Modifier = Modifier
) {
    val liquid = LocalLiquidColors.current
    val listState = rememberLazyListState()
    var showA11ySheet by remember { mutableStateOf(false) }

    val permissionsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { onRefreshPermissions() }

    val requestCorePermissions: () -> Unit = {
        val toRequest = mutableListOf(
            Manifest.permission.CAMERA,
            Manifest.permission.RECORD_AUDIO
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            toRequest.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        permissionsLauncher.launch(toRequest.toTypedArray())
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 66.dp, bottom = 124.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // iOS Large Bold Title Header + Accessibility Status Pill
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.displayLarge,
                            color = liquid.textPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.home_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = liquid.textSecondary
                        )
                    }
                    LiquidStatusPill(
                        text = if (permissions.hasAccessibility) {
                            stringResource(R.string.home_a11y_enabled)
                        } else {
                            stringResource(R.string.home_a11y_disabled)
                        },
                        color = if (permissions.hasAccessibility) liquid.activeGreen else liquid.warningAmber,
                        icon = if (permissions.hasAccessibility) EmaaIconType.CHECK else EmaaIconType.ACCESSIBILITY,
                        modifier = Modifier
                            .iosPressable { showA11ySheet = true }
                            .testTag("home_accessibility_pill")
                    )
                }
            }

            // Missing core permissions card
            item {
                AnimatedVisibility(
                    visible = !permissions.hasCamera || !permissions.hasMicrophone,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    LiquidGlassCard(
                        cornerRadius = 24.dp,
                        highlightAccent = liquid.warningAmber,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(liquid.warningAmber.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                EmaaIcon(
                                    type = EmaaIconType.CAMERA,
                                    size = 22.dp,
                                    tint = liquid.warningAmber
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.home_perm_banner_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = liquid.textPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = stringResource(R.string.home_perm_banner_sub),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = liquid.textSecondary
                                )
                            }
                            Button(
                                onClick = requestCorePermissions,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = liquid.warningAmber,
                                    contentColor = Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                modifier = Modifier.testTag("home_grant_permissions_button")
                            ) {
                                Text(
                                    text = stringResource(R.string.grant),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // Hero Liquid Glass Power Orb Card
            item {
                LiquidGlassCard(
                    cornerRadius = 28.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 22.dp, horizontal = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        LiquidPowerOrb(
                            status = engineStatus,
                            liveFeedback = liveFeedback,
                            onClick = {
                                if (!permissions.hasCamera && !permissions.hasMicrophone) {
                                    requestCorePermissions()
                                } else {
                                    onToggleEngine()
                                }
                            }
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        val liveHint = when {
                            isVoiceListening -> stringResource(R.string.status_listening)
                            engineStatus == EngineStatus.ACTIVE && liveFeedback.detectedCustomGestureName != null ->
                                liveFeedback.detectedCustomGestureName
                            engineStatus == EngineStatus.ACTIVE && liveFeedback.detectedGesture != null ->
                                stringResource(liveFeedback.detectedGesture.titleRes)
                            engineStatus == EngineStatus.ACTIVE -> stringResource(R.string.home_hint_active)
                            engineStatus == EngineStatus.WAITING_FOR_APP -> stringResource(R.string.home_hint_waiting)
                            engineStatus == EngineStatus.PAUSED -> stringResource(R.string.home_hint_paused)
                            else -> stringResource(R.string.home_hint_stopped)
                        }

                        Text(
                            text = liveHint,
                            style = MaterialTheme.typography.bodyMedium,
                            color = liquid.textSecondary,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(18.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // Voice Trigger Pill
                            HomeActionPillButton(
                                icon = EmaaIconType.MIC,
                                label = if (isVoiceListening) {
                                    stringResource(R.string.home_voice_listening)
                                } else {
                                    stringResource(R.string.home_voice_btn)
                                },
                                accent = if (isVoiceListening) liquid.accentViolet else liquid.accentPrimary,
                                highlighted = isVoiceListening,
                                onClick = {
                                    if (!permissions.hasMicrophone) {
                                        requestCorePermissions()
                                    } else {
                                        onTriggerVoice()
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("home_voice_button")
                            )

                            if (engineStatus != EngineStatus.STOPPED) {
                                val isPaused = engineStatus == EngineStatus.PAUSED
                                HomeActionPillButton(
                                    icon = if (isPaused) EmaaIconType.PLAY else EmaaIconType.PAUSE,
                                    label = if (isPaused) {
                                        stringResource(R.string.home_resume_btn)
                                    } else {
                                        stringResource(R.string.home_pause_btn)
                                    },
                                    accent = if (isPaused) liquid.activeGreen else liquid.warningAmber,
                                    highlighted = isPaused,
                                    onClick = onTogglePause,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("home_pause_resume_button")
                                )
                            } else {
                                HomeActionPillButton(
                                    icon = EmaaIconType.MY_GESTURES,
                                    label = stringResource(R.string.nav_my_gestures),
                                    accent = liquid.accentViolet,
                                    highlighted = false,
                                    onClick = onNavigateToMyGestures,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("home_my_gestures_button")
                                )
                            }
                        }

                        if (lastVoiceTranscript.isNotBlank() || lastVoiceResponse.isNotBlank()) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(liquid.accentViolet.copy(alpha = 0.12f))
                                    .border(0.75.dp, liquid.accentViolet.copy(alpha = 0.28f), RoundedCornerShape(16.dp))
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (lastVoiceTranscript.isNotBlank()) {
                                    Text(
                                        text = stringResource(R.string.home_you_said, lastVoiceTranscript),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = liquid.textPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                if (lastVoiceResponse.isNotBlank()) {
                                    Text(
                                        text = stringResource(R.string.home_reply_prefix, lastVoiceResponse),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = liquid.accentSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Two Liquid Glass Info Tiles: Privacy + Scope/Custom count
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    LiquidGlassCard(
                        cornerRadius = 22.dp,
                        onClick = onNavigateToLab,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("home_privacy_tile")
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(liquid.activeGreen.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                EmaaIcon(EmaaIconType.SHIELD, size = 18.dp, tint = liquid.activeGreen)
                            }
                            Text(
                                text = stringResource(R.string.home_privacy_card_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = liquid.textPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = stringResource(R.string.home_privacy_card_sub),
                                style = MaterialTheme.typography.bodySmall,
                                color = liquid.textSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    LiquidGlassCard(
                        cornerRadius = 22.dp,
                        onClick = onNavigateToMyGestures,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("home_scope_tile")
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(liquid.accentViolet.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                EmaaIcon(EmaaIconType.APPS, size = 18.dp, tint = liquid.accentViolet)
                            }
                            Text(
                                text = if (settings.appFilterEnabled) {
                                    stringResource(R.string.home_scope_filtered_title)
                                } else {
                                    stringResource(R.string.home_scope_all_title)
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = liquid.textPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (settings.appFilterEnabled) {
                                    stringResource(R.string.home_scope_filtered_sub, settings.allowedPackages.size)
                                } else if (customGesturesCount > 0) {
                                    "${stringResource(R.string.nav_my_gestures)} ($customGesturesCount)"
                                } else {
                                    stringResource(R.string.home_scope_all_sub)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = liquid.textSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Quick Gestures Strip (Animated Custom Illustrations, zero emoji)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.home_quick_gestures_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = liquid.textPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        TextButton(onClick = onNavigateToGestures) {
                            Text(
                                text = stringResource(R.string.home_customize_all),
                                color = liquid.accentPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(GestureType.entries) { gesture ->
                            val binding = settings.bindingFor(gesture)
                            LiquidGlassCard(
                                cornerRadius = 22.dp,
                                onClick = onNavigateToGestures,
                                modifier = Modifier.width(142.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    AnimatedGestureIllustration(
                                        iconType = gesture.icon,
                                        containerSize = 46.dp
                                    )
                                    Text(
                                        text = stringResource(gesture.titleRes),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = liquid.textPrimary,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = formatBindingLabel(binding),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = liquid.accentPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Recent Activity iOS Grouped Inset List
            item {
                IosGroupedSection(title = stringResource(R.string.home_recent_title)) {
                    if (commandHistory.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 22.dp, horizontal = 18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            EmaaIcon(
                                type = EmaaIconType.SPARKLES,
                                size = 28.dp,
                                tint = liquid.textMuted
                            )
                            Text(
                                text = stringResource(R.string.home_recent_empty_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = liquid.textPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = stringResource(R.string.home_recent_empty_sub),
                                style = MaterialTheme.typography.bodySmall,
                                color = liquid.textSecondary,
                                textAlign = TextAlign.Center
                            )
                        }
                    } else {
                        val visible = commandHistory.take(6)
                        visible.forEachIndexed { idx, item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(11.dp))
                                        .background(
                                            Brush.linearGradient(
                                                listOf(
                                                    liquid.accentPrimary.copy(alpha = 0.16f),
                                                    liquid.accentViolet.copy(alpha = 0.16f)
                                                )
                                            )
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    EmaaIcon(item.icon, size = 18.dp, tint = liquid.accentPrimary)
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = liquid.textPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = item.source,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = liquid.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = item.timeFormatted,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = liquid.textMuted
                                )
                            }
                            if (idx < visible.lastIndex) {
                                IosInsetDivider()
                            }
                        }
                    }
                }
            }
        }

        IosCollapsibleTopBar(
            title = stringResource(R.string.app_name),
            listState = listState,
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }

    if (showA11ySheet) {
        AccessibilityGuideSheet(
            isEnabled = permissions.hasAccessibility,
            onDismiss = { showA11ySheet = false },
            onOpenSettings = onOpenAccessibilitySettings
        )
    }
}

@Composable
private fun HomeActionPillButton(
    icon: EmaaIconType,
    label: String,
    accent: Color,
    highlighted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val liquid = LocalLiquidColors.current
    Row(
        modifier = modifier
            .height(48.dp)
            .iosPressable(onClick = onClick)
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (highlighted) accent.copy(alpha = 0.24f) else liquid.glassFillStrong
            )
            .border(
                width = 0.75.dp,
                color = if (highlighted) accent else liquid.hairlineBorder,
                shape = RoundedCornerShape(16.dp)
            )
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        EmaaIcon(type = icon, size = 19.dp, tint = accent)
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (highlighted) accent else liquid.textPrimary,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
