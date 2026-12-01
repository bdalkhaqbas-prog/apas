package com.example.ui.mygestures

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import com.example.model.ActionBinding
import com.example.model.BodyPartGroup
import com.example.model.CustomGesture
import com.example.model.CustomGestureModality
import com.example.model.EmaaIconType
import com.example.model.FaceTriggerKind
import com.example.model.InstalledAppInfo
import com.example.ui.components.ActionBindingPickerSheet
import com.example.ui.components.IosCollapsibleTopBar
import com.example.ui.components.IosToggleSwitch
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.LiquidStatusPill
import com.example.ui.components.formatBindingLabel
import com.example.ui.components.iosPressable
import com.example.ui.icons.AnimatedGestureIllustration
import com.example.ui.icons.EmaaIcon
import com.example.ui.theme.LocalLiquidColors

/**
 * "إيماءاتي" screen: displays user-created face & hand custom gestures with toggle,
 * rename, delete, action remap, live test, and a prominent "+" creator button.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MyGesturesScreen(
    customGestures: List<CustomGesture>,
    installedApps: List<InstalledAppInfo>,
    onOpenCreator: () -> Unit,
    onTestGesture: (CustomGesture) -> Unit,
    onToggleGesture: (String, Boolean) -> Unit,
    onRenameGesture: (String, String) -> Unit,
    onUpdateBinding: (String, ActionBinding) -> Unit,
    onDeleteGesture: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val liquid = LocalLiquidColors.current
    val listState = rememberLazyListState()
    var renamingGesture by remember { mutableStateOf<CustomGesture?>(null) }
    var renameText by remember { mutableStateOf("") }
    var remappingGesture by remember { mutableStateOf<CustomGesture?>(null) }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 66.dp, bottom = 124.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.my_gestures_title),
                            style = MaterialTheme.typography.displayLarge,
                            color = liquid.textPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.my_gestures_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = liquid.textSecondary
                        )
                    }
                    // Big Liquid Glass Plus Button
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .iosPressable(onClick = onOpenCreator)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(liquid.accentPrimary, liquid.accentViolet)
                                )
                            )
                            .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                            .testTag("my_gestures_add_plus_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        EmaaIcon(
                            type = EmaaIconType.PLUS,
                            size = 26.dp,
                            tint = Color.White,
                            contentDescription = stringResource(R.string.my_gestures_add_cta)
                        )
                    }
                }
            }

            // Local-only numeric storage badge
            item {
                LiquidStatusPill(
                    text = stringResource(R.string.my_gestures_only_numbers_note),
                    color = liquid.activeGreen,
                    icon = EmaaIconType.SHIELD
                )
            }

            if (customGestures.isEmpty()) {
                item {
                    LiquidGlassCard(
                        cornerRadius = 26.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                AnimatedGestureIllustration(EmaaIconType.WINK, containerSize = 54.dp)
                                AnimatedGestureIllustration(EmaaIconType.EYEBROW_RAISE, containerSize = 54.dp)
                                AnimatedGestureIllustration(EmaaIconType.HAND_GENERIC, containerSize = 54.dp)
                            }
                            Text(
                                text = stringResource(R.string.my_gestures_empty_title),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = stringResource(R.string.my_gestures_empty_sub),
                                style = MaterialTheme.typography.bodyMedium,
                                color = liquid.textSecondary,
                                textAlign = TextAlign.Center
                            )
                            Button(
                                onClick = onOpenCreator,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("my_gestures_empty_add_button"),
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = liquid.accentPrimary,
                                    contentColor = Color.White
                                )
                            ) {
                                EmaaIcon(EmaaIconType.PLUS, size = 20.dp, tint = Color.White)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.my_gestures_add_cta),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            } else {
                items(customGestures, key = { it.id }) { gesture ->
                    val iconType = gesture.primaryIcon()
                    val activeParts = gesture.effectiveParts()
                    val primaryPartLabel = activeParts.firstOrNull()?.let { stringResource(it.labelRes) }
                        ?: stringResource(gesture.modality.labelRes)

                    LiquidGlassCard(
                        cornerRadius = 24.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_gesture_card_${gesture.id}")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                AnimatedGestureIllustration(
                                    iconType = iconType,
                                    isActive = gesture.enabled
                                )

                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = gesture.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        LiquidStatusPill(
                                            text = primaryPartLabel,
                                            color = when (gesture.modality) {
                                                CustomGestureModality.FACE -> liquid.accentViolet
                                                CustomGestureModality.FREE_MOTION -> liquid.warningAmber
                                                else -> liquid.accentSecondary
                                            }
                                        )
                                        if (gesture.isStaticPose) {
                                            LiquidStatusPill(
                                                text = stringResource(R.string.creator_static_pose_badge),
                                                color = liquid.activeGreen
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(liquid.accentPrimary.copy(alpha = 0.14f))
                                                .clickable { remappingGesture = gesture }
                                                .padding(horizontal = 10.dp, vertical = 5.dp)
                                        ) {
                                            Text(
                                                text = formatBindingLabel(gesture.binding),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = liquid.accentPrimary,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }

                                IosToggleSwitch(
                                    checked = gesture.enabled,
                                    onCheckedChange = { onToggleGesture(gesture.id, it) }
                                )
                            }

                            // Action row: Test, Rename, Delete
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CustomActionChip(
                                    icon = EmaaIconType.CAMERA,
                                    label = stringResource(R.string.test),
                                    accent = liquid.accentPrimary,
                                    onClick = { onTestGesture(gesture) },
                                    modifier = Modifier.weight(1f)
                                )
                                CustomActionChip(
                                    icon = EmaaIconType.EDIT,
                                    label = stringResource(R.string.rename),
                                    accent = liquid.textPrimary,
                                    onClick = {
                                        renamingGesture = gesture
                                        renameText = gesture.name
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                CustomActionChip(
                                    icon = EmaaIconType.TRASH,
                                    label = stringResource(R.string.delete),
                                    accent = liquid.dangerRed,
                                    onClick = { onDeleteGesture(gesture.id) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            // Supported Whole-Body, Hand, Face & Free-Motion showcase
            item {
                LiquidGlassCard(cornerRadius = 24.dp, modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.my_gestures_supported_body_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            BodyPartGroup.entries.forEach { part ->
                                Row(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(liquid.glassFillStrong)
                                        .border(0.75.dp, liquid.hairlineBorder, CircleShape)
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    EmaaIcon(part.icon, size = 15.dp, tint = liquid.accentPrimary)
                                    Text(
                                        text = stringResource(part.labelRes),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = liquid.textPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        IosCollapsibleTopBar(
            title = stringResource(R.string.my_gestures_title),
            listState = listState,
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }

    // Rename Dialog
    val toRename = renamingGesture
    if (toRename != null) {
        AlertDialog(
            onDismissRequest = { renamingGesture = null },
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(24.dp),
            title = { Text(stringResource(R.string.my_gestures_rename_title), fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    placeholder = { Text(stringResource(R.string.my_gestures_name_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRenameGesture(toRename.id, renameText)
                        renamingGesture = null
                    }
                ) {
                    Text(stringResource(R.string.save), color = liquid.accentPrimary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { renamingGesture = null }) {
                    Text(stringResource(R.string.cancel), color = liquid.textSecondary)
                }
            }
        )
    }

    // Action Remap Bottom Sheet
    val toRemap = remappingGesture
    if (toRemap != null) {
        ActionBindingPickerSheet(
            title = stringResource(R.string.gestures_map_sheet_title, toRemap.name),
            currentBinding = toRemap.binding,
            installedApps = installedApps,
            onSelectBinding = { newBinding -> onUpdateBinding(toRemap.id, newBinding) },
            onDismiss = { remappingGesture = null }
        )
    }
}

@Composable
private fun CustomActionChip(
    icon: EmaaIconType,
    label: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val liquid = LocalLiquidColors.current
    Row(
        modifier = modifier
            .height(40.dp)
            .iosPressable(onClick = onClick)
            .clip(RoundedCornerShape(12.dp))
            .background(accent.copy(alpha = 0.11f))
            .border(0.75.dp, liquid.hairlineBorder, RoundedCornerShape(12.dp)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        EmaaIcon(icon, size = 16.dp, tint = accent)
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = accent,
            fontWeight = FontWeight.SemiBold
        )
    }
}
