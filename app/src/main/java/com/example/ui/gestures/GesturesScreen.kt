package com.example.ui.gestures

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ActionBinding
import com.example.model.EmaaIconType
import com.example.model.EmaaSettings
import com.example.model.GestureType
import com.example.model.InstalledAppInfo
import com.example.ui.components.ActionBindingPickerSheet
import com.example.ui.components.IosCollapsibleTopBar
import com.example.ui.components.IosGroupedSection
import com.example.ui.components.IosInsetDivider
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.formatBindingLabel
import com.example.ui.icons.AnimatedGestureIllustration
import com.example.ui.icons.EmaaIcon
import com.example.ui.theme.LocalLiquidColors

private data class VoiceShowcaseItem(
    val icon: EmaaIconType,
    val titleRes: Int,
    val descRes: Int
)

@Composable
fun GesturesScreen(
    settings: EmaaSettings,
    installedApps: List<InstalledAppInfo>,
    onBindGesture: (GestureType, ActionBinding) -> Unit,
    onResetDefaults: () -> Unit,
    onTriggerVoice: () -> Unit,
    modifier: Modifier = Modifier
) {
    val liquid = LocalLiquidColors.current
    val listState = rememberLazyListState()
    var editingGesture by remember { mutableStateOf<GestureType?>(null) }

    val voiceItems = remember {
        listOf(
            VoiceShowcaseItem(EmaaIconType.VOLUME_UP, R.string.voice_cmd_volume, R.string.voice_cmd_volume_desc),
            VoiceShowcaseItem(EmaaIconType.NEXT_VIDEO, R.string.voice_cmd_nav, R.string.voice_cmd_nav_desc),
            VoiceShowcaseItem(EmaaIconType.PLAY_PAUSE, R.string.voice_cmd_media, R.string.voice_cmd_media_desc),
            VoiceShowcaseItem(EmaaIconType.SEARCH, R.string.voice_cmd_search, R.string.voice_cmd_search_desc),
            VoiceShowcaseItem(EmaaIconType.OPEN_APP, R.string.voice_cmd_open, R.string.voice_cmd_open_desc),
            VoiceShowcaseItem(EmaaIconType.CLOCK, R.string.voice_cmd_time, R.string.voice_cmd_time_desc),
            VoiceShowcaseItem(EmaaIconType.BATTERY, R.string.voice_cmd_battery, R.string.voice_cmd_battery_desc)
        )
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 66.dp, bottom = 124.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.gestures_title),
                            style = MaterialTheme.typography.displayLarge,
                            color = liquid.textPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.gestures_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = liquid.textSecondary
                        )
                    }
                    TextButton(
                        onClick = onResetDefaults,
                        modifier = Modifier.testTag("gestures_reset_defaults_button")
                    ) {
                        EmaaIcon(EmaaIconType.REPLAY, size = 16.dp, tint = liquid.accentPrimary)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.reset_defaults),
                            color = liquid.accentPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // Built-in Gestures Cards with Animated Custom Illustrations & Remapping to ANY action
            items(GestureType.entries) { gesture ->
                val binding = settings.bindingFor(gesture)
                LiquidGlassCard(
                    cornerRadius = 24.dp,
                    onClick = { editingGesture = gesture },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("gesture_card_${gesture.name.lowercase()}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        AnimatedGestureIllustration(
                            iconType = gesture.icon,
                            containerSize = 56.dp
                        )

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(gesture.titleRes),
                                style = MaterialTheme.typography.titleMedium,
                                color = liquid.textPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = stringResource(gesture.descRes),
                                style = MaterialTheme.typography.bodySmall,
                                color = liquid.textSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(7.dp))
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(liquid.accentPrimary.copy(alpha = 0.14f))
                                    .border(0.75.dp, liquid.accentPrimary.copy(alpha = 0.3f), CircleShape)
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                EmaaIcon(binding.action.icon, size = 13.dp, tint = liquid.accentPrimary)
                                Text(
                                    text = formatBindingLabel(binding),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = liquid.accentPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        EmaaIcon(
                            type = EmaaIconType.CHEVRON,
                            size = 18.dp,
                            tint = liquid.textMuted
                        )
                    }
                }
            }

            // Arabic Voice Commands iOS Grouped Inset Section
            item {
                Spacer(modifier = Modifier.height(6.dp))
                IosGroupedSection(
                    title = stringResource(R.string.voice_section_title),
                    footer = stringResource(R.string.voice_section_sub)
                ) {
                    voiceItems.forEachIndexed { idx, item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(liquid.accentViolet.copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center
                            ) {
                                EmaaIcon(item.icon, size = 18.dp, tint = liquid.accentViolet)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(item.titleRes),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = liquid.textPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = stringResource(item.descRes),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = liquid.textSecondary
                                )
                            }
                        }
                        if (idx < voiceItems.lastIndex) {
                            IosInsetDivider()
                        }
                    }

                    Box(modifier = Modifier.padding(14.dp)) {
                        Button(
                            onClick = onTriggerVoice,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("gestures_try_voice_button"),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = liquid.accentViolet,
                                contentColor = Color.White
                            )
                        ) {
                            EmaaIcon(EmaaIconType.MIC, size = 18.dp, tint = Color.White)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.voice_try_now),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        IosCollapsibleTopBar(
            title = stringResource(R.string.gestures_title),
            listState = listState,
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }

    val targetGesture = editingGesture
    if (targetGesture != null) {
        ActionBindingPickerSheet(
            title = stringResource(
                R.string.gestures_map_sheet_title,
                stringResource(targetGesture.titleRes)
            ),
            currentBinding = settings.bindingFor(targetGesture),
            installedApps = installedApps,
            onSelectBinding = { newBinding -> onBindGesture(targetGesture, newBinding) },
            onDismiss = { editingGesture = null }
        )
    }
}
