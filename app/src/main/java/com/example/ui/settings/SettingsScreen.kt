package com.example.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.EmaaIconType
import com.example.model.EmaaSettings
import com.example.model.InstalledAppInfo
import com.example.model.ThemeMode
import com.example.ui.PermissionsSnapshot
import com.example.ui.components.AccessibilityGuideSheet
import com.example.ui.components.IosCollapsibleTopBar
import com.example.ui.components.IosGroupedSection
import com.example.ui.components.IosInsetDivider
import com.example.ui.components.IosSegmentedControl
import com.example.ui.components.IosToggleSwitch
import com.example.ui.components.LiquidStatusPill
import com.example.ui.icons.EmaaIcon
import com.example.ui.theme.LocalLiquidColors
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    settings: EmaaSettings,
    permissions: PermissionsSnapshot,
    installedApps: List<InstalledAppInfo>,
    isLoadingApps: Boolean,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetSensitivity: (Float) -> Unit,
    onSetCooldownMs: (Long) -> Unit,
    onSetHapticEnabled: (Boolean) -> Unit,
    onSetSoundFeedbackEnabled: (Boolean) -> Unit,
    onSetAmoledTheme: (Boolean) -> Unit,
    onSetAppFilterEnabled: (Boolean) -> Unit,
    onToggleAllowedPackage: (String) -> Unit,
    onRefreshApps: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onReplayOnboarding: () -> Unit,
    modifier: Modifier = Modifier
) {
    val liquid = LocalLiquidColors.current
    val listState = rememberLazyListState()
    var showAppPicker by remember { mutableStateOf(false) }
    var showA11ySheet by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 66.dp, bottom = 124.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            item {
                Column {
                    Text(
                        text = stringResource(R.string.settings_title),
                        style = MaterialTheme.typography.displayLarge,
                        color = liquid.textPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(R.string.settings_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = liquid.textSecondary
                    )
                }
            }

            // Section 1: Appearance (Dark / Light / Auto + AMOLED)
            item {
                IosGroupedSection(title = stringResource(R.string.settings_section_appearance)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            IosIconBadge(EmaaIconType.SUN_MOON, liquid.accentViolet)
                            Text(
                                text = stringResource(R.string.settings_theme_mode),
                                style = MaterialTheme.typography.titleSmall,
                                color = liquid.textPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        IosSegmentedControl(
                            items = ThemeMode.entries,
                            selectedItem = settings.themeMode,
                            labelProvider = { stringResource(it.labelRes) },
                            onSelect = onSetThemeMode,
                            modifier = Modifier.testTag("settings_theme_segmented_control")
                        )
                    }

                    IosInsetDivider()

                    IosToggleRow(
                        icon = EmaaIconType.SPARKLES,
                        accent = liquid.accentPrimary,
                        title = stringResource(R.string.settings_amoled_title),
                        subtitle = stringResource(R.string.settings_amoled_sub),
                        checked = settings.amoledTheme,
                        onCheckedChange = onSetAmoledTheme,
                        testTag = "settings_amoled_switch"
                    )
                }
            }

            // Section 2: Per-App Filtering
            item {
                IosGroupedSection(title = stringResource(R.string.settings_section_apps)) {
                    IosToggleRow(
                        icon = EmaaIconType.APPS,
                        accent = liquid.accentSecondary,
                        title = stringResource(R.string.settings_app_filter_title),
                        subtitle = if (settings.appFilterEnabled) {
                            stringResource(R.string.settings_app_filter_count, settings.allowedPackages.size)
                        } else {
                            stringResource(R.string.settings_app_filter_all)
                        },
                        checked = settings.appFilterEnabled,
                        onCheckedChange = onSetAppFilterEnabled,
                        testTag = "settings_app_filter_switch"
                    )

                    if (settings.appFilterEnabled) {
                        IosInsetDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (installedApps.isEmpty()) onRefreshApps()
                                    showAppPicker = true
                                }
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                                .testTag("settings_choose_apps_button"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            IosIconBadge(EmaaIconType.OPEN_APP, liquid.accentPrimary)
                            Text(
                                text = stringResource(R.string.settings_choose_apps, settings.allowedPackages.size),
                                style = MaterialTheme.typography.titleSmall,
                                color = liquid.accentPrimary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            EmaaIcon(EmaaIconType.CHEVRON, size = 18.dp, tint = liquid.textMuted)
                        }
                    }
                }
            }

            // Section 3: Detection Sensitivity & Cooldown
            item {
                IosGroupedSection(title = stringResource(R.string.settings_section_detection)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                IosIconBadge(EmaaIconType.SLIDERS, liquid.accentPrimary)
                                Text(
                                    text = stringResource(R.string.settings_sensitivity),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = when {
                                    settings.sensitivity < 0.35f -> stringResource(R.string.settings_sens_low)
                                    settings.sensitivity < 0.72f -> stringResource(R.string.settings_sens_balanced)
                                    else -> stringResource(R.string.settings_sens_high)
                                } + " (${(settings.sensitivity * 100).roundToInt()}%)",
                                style = MaterialTheme.typography.labelMedium,
                                color = liquid.accentPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Slider(
                            value = settings.sensitivity,
                            onValueChange = onSetSensitivity,
                            valueRange = 0.1f..1.0f,
                            colors = SliderDefaults.colors(
                                thumbColor = liquid.accentPrimary,
                                activeTrackColor = liquid.accentPrimary
                            ),
                            modifier = Modifier.testTag("settings_sensitivity_slider")
                        )
                    }

                    IosInsetDivider()

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                IosIconBadge(EmaaIconType.TIMER, liquid.accentViolet)
                                Text(
                                    text = stringResource(R.string.settings_cooldown),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = "${String.format("%.1f", settings.cooldownMs / 1000f)} ث",
                                style = MaterialTheme.typography.labelMedium,
                                color = liquid.accentViolet,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Slider(
                            value = settings.cooldownMs.toFloat(),
                            onValueChange = { onSetCooldownMs(it.toLong()) },
                            valueRange = 400f..2500f,
                            colors = SliderDefaults.colors(
                                thumbColor = liquid.accentViolet,
                                activeTrackColor = liquid.accentViolet
                            ),
                            modifier = Modifier.testTag("settings_cooldown_slider")
                        )
                    }
                }
            }

            // Section 4: Haptics & Audio Feedback
            item {
                IosGroupedSection(title = stringResource(R.string.settings_section_feedback)) {
                    IosToggleRow(
                        icon = EmaaIconType.VIBRATE,
                        accent = liquid.activeGreen,
                        title = stringResource(R.string.settings_haptic_title),
                        subtitle = stringResource(R.string.settings_haptic_sub),
                        checked = settings.hapticEnabled,
                        onCheckedChange = onSetHapticEnabled,
                        testTag = "settings_haptic_switch"
                    )
                    IosInsetDivider()
                    IosToggleRow(
                        icon = EmaaIconType.BELL,
                        accent = liquid.warningAmber,
                        title = stringResource(R.string.settings_sound_title),
                        subtitle = stringResource(R.string.settings_sound_sub),
                        checked = settings.soundFeedbackEnabled,
                        onCheckedChange = onSetSoundFeedbackEnabled,
                        testTag = "settings_sound_switch"
                    )
                }
            }

            // Section 5: System & Privacy
            item {
                IosGroupedSection(
                    title = stringResource(R.string.settings_section_system),
                    footer = stringResource(R.string.settings_privacy_full)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showA11ySheet = true }
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                            .testTag("settings_accessibility_row"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        IosIconBadge(
                            icon = EmaaIconType.ACCESSIBILITY,
                            accent = if (permissions.hasAccessibility) liquid.activeGreen else liquid.warningAmber
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_a11y_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (permissions.hasAccessibility) {
                                    stringResource(R.string.settings_a11y_active)
                                } else {
                                    stringResource(R.string.settings_a11y_inactive)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = liquid.textSecondary
                            )
                        }
                        LiquidStatusPill(
                            text = if (permissions.hasAccessibility) {
                                stringResource(R.string.enabled)
                            } else {
                                stringResource(R.string.disabled)
                            },
                            color = if (permissions.hasAccessibility) liquid.activeGreen else liquid.warningAmber
                        )
                    }

                    IosInsetDivider()

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        IosIconBadge(EmaaIconType.SPARKLES, liquid.accentSecondary)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_qs_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = stringResource(R.string.settings_qs_sub),
                                style = MaterialTheme.typography.bodySmall,
                                color = liquid.textSecondary
                            )
                        }
                    }

                    IosInsetDivider()

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onReplayOnboarding)
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                            .testTag("settings_replay_onboarding_row"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        IosIconBadge(EmaaIconType.REPLAY, liquid.accentPrimary)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_replay_onboarding),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = stringResource(R.string.settings_replay_sub),
                                style = MaterialTheme.typography.bodySmall,
                                color = liquid.textSecondary
                            )
                        }
                        EmaaIcon(EmaaIconType.CHEVRON, size = 18.dp, tint = liquid.textMuted)
                    }
                }
            }
        }

        IosCollapsibleTopBar(
            title = stringResource(R.string.settings_title),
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

    if (showAppPicker) {
        AppPickerModalSheet(
            installedApps = installedApps,
            isLoading = isLoadingApps,
            allowedPackages = settings.allowedPackages,
            onTogglePackage = onToggleAllowedPackage,
            onDismiss = { showAppPicker = false }
        )
    }
}

@Composable
private fun IosIconBadge(icon: EmaaIconType, accent: Color) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(accent.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center
    ) {
        EmaaIcon(type = icon, size = 18.dp, tint = accent)
    }
}

@Composable
private fun IosToggleRow(
    icon: EmaaIconType,
    accent: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    val liquid = LocalLiquidColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        IosIconBadge(icon, accent)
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
        IosToggleSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppPickerModalSheet(
    installedApps: List<InstalledAppInfo>,
    isLoading: Boolean,
    allowedPackages: Set<String>,
    onTogglePackage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val liquid = LocalLiquidColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }

    val filtered = remember(installedApps, query) {
        if (query.isBlank()) installedApps
        else installedApps.filter {
            it.appName.contains(query, ignoreCase = true) ||
                it.packageName.contains(query, ignoreCase = true)
        }
    }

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
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.settings_app_picker_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = stringResource(R.string.settings_app_picker_sub),
                style = MaterialTheme.typography.bodySmall,
                color = liquid.textSecondary
            )

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(stringResource(R.string.settings_app_search_hint)) },
                leadingIcon = { EmaaIcon(EmaaIconType.SEARCH, size = 18.dp, tint = liquid.textSecondary) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = liquid.accentPrimary,
                    unfocusedBorderColor = liquid.hairlineBorder
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("app_picker_search_input")
            )

            if (isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = liquid.accentPrimary)
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filtered, key = { it.packageName }) { app ->
                        val isSelected = allowedPackages.contains(app.packageName)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    if (isSelected) liquid.accentPrimary.copy(alpha = 0.14f)
                                    else liquid.glassFill
                                )
                                .border(
                                    0.75.dp,
                                    if (isSelected) liquid.accentPrimary else liquid.hairlineBorder,
                                    RoundedCornerShape(16.dp)
                                )
                                .clickable { onTogglePackage(app.packageName) }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = app.appName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    if (app.isPopularVideoApp) {
                                        Text(
                                            text = stringResource(R.string.settings_video_badge),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = liquid.accentViolet,
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(liquid.accentViolet.copy(alpha = 0.14f))
                                                .padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = app.packageName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = liquid.textMuted,
                                    maxLines = 1
                                )
                            }
                            IosToggleSwitch(
                                checked = isSelected,
                                onCheckedChange = { onTogglePackage(app.packageName) }
                            )
                        }
                    }
                }
            }

            Button(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = liquid.accentPrimary,
                    contentColor = Color.White
                )
            ) {
                Text(stringResource(R.string.done), fontWeight = FontWeight.Bold)
            }
        }
    }
}
