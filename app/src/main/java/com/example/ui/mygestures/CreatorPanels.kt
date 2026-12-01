package com.example.ui.mygestures

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.engine.ConsistencyReport
import com.example.model.ActionBinding
import com.example.model.BodyPartGroup
import com.example.model.EmaaIconType
import com.example.ui.components.IosToggleSwitch
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.LiquidStatusPill
import com.example.ui.components.formatBindingLabel
import com.example.ui.icons.EmaaIcon
import com.example.ui.theme.LocalLiquidColors
import kotlin.math.roundToInt

/**
 * The 8 user-toggleable body-part rows displayed in the Create Gesture body-part switch panel.
 * ("الذراعان" controls both RIGHT_ARM and LEFT_ARM together for clean UX.)
 */
internal data class BodyPartToggleRow(
    val id: String,
    @StringRes val labelRes: Int,
    val icon: EmaaIconType,
    val groups: Set<BodyPartGroup>
)

internal val CREATOR_BODY_PART_ROWS = listOf(
    BodyPartToggleRow("right_hand", R.string.part_right_hand, EmaaIconType.HAND_GENERIC, setOf(BodyPartGroup.RIGHT_HAND)),
    BodyPartToggleRow("left_hand", R.string.part_left_hand, EmaaIconType.HAND_GENERIC, setOf(BodyPartGroup.LEFT_HAND)),
    BodyPartToggleRow("fingers", R.string.part_fingers, EmaaIconType.FINGERS, setOf(BodyPartGroup.FINGERS)),
    BodyPartToggleRow("arms", R.string.part_arms, EmaaIconType.ARM, setOf(BodyPartGroup.RIGHT_ARM, BodyPartGroup.LEFT_ARM)),
    BodyPartToggleRow("head", R.string.part_head, EmaaIconType.HEAD_TURN, setOf(BodyPartGroup.HEAD)),
    BodyPartToggleRow("face_expression", R.string.part_face_expression, EmaaIconType.FACE_GENERIC, setOf(BodyPartGroup.FACE_EXPRESSION)),
    BodyPartToggleRow("shoulders_torso", R.string.part_shoulders_torso, EmaaIconType.SHOULDERS_TORSO, setOf(BodyPartGroup.SHOULDERS_TORSO)),
    BodyPartToggleRow("legs", R.string.part_legs, EmaaIconType.LEGS, setOf(BodyPartGroup.LEGS))
)

/**
 * iPhone Liquid Glass card listing all 8 body parts with switches so the user can turn
 * any body part ON or OFF for the custom gesture while seeing live glow activity.
 */
@Composable
internal fun BodyPartsToggleSheetCard(
    selectedParts: Set<BodyPartGroup>,
    glowMap: Map<BodyPartGroup, Float>,
    onToggleRow: (BodyPartToggleRow, Boolean) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val liquid = LocalLiquidColors.current

    LiquidGlassCard(
        cornerRadius = 26.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("creator_parts_panel")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 360.dp)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.creator_parts_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = liquid.textPrimary
                )
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(liquid.glassFillStrong)
                        .clickable(onClick = onClose),
                    contentAlignment = Alignment.Center
                ) {
                    EmaaIcon(EmaaIconType.CLOSE, size = 16.dp, tint = liquid.textSecondary)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                CREATOR_BODY_PART_ROWS.forEachIndexed { idx, row ->
                    val checked = row.groups.any { it in selectedParts }
                    val rowGlow = row.groups.maxOfOrNull { glowMap[it] ?: 0f } ?: 0f

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp)
                            .testTag("creator_part_row_${row.id}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (checked) liquid.accentPrimary.copy(alpha = 0.18f)
                                    else liquid.glassFillStrong
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            EmaaIcon(
                                type = row.icon,
                                size = 18.dp,
                                tint = if (checked) liquid.accentPrimary else liquid.textSecondary
                            )
                        }

                        Text(
                            text = stringResource(row.labelRes),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Normal,
                            color = liquid.textPrimary,
                            modifier = Modifier.weight(1f)
                        )

                        if (rowGlow > 0.25f) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(liquid.activeGreen)
                            )
                        }

                        IosToggleSwitch(
                            checked = checked,
                            onCheckedChange = { onToggleRow(row, it) },
                            modifier = Modifier.testTag("creator_part_switch_${row.id}")
                        )
                    }

                    if (idx < CREATOR_BODY_PART_ROWS.lastIndex) {
                        HorizontalDivider(color = liquid.divider, thickness = 0.6.dp)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CreatorRepeatStepCard(
    sampleCount: Int,
    ringProgress: Float,
    selectedParts: Set<BodyPartGroup>,
    isStaticPose: Boolean,
    onManualCapture: () -> Unit,
    onOpenPartsPanel: () -> Unit
) {
    val liquid = LocalLiquidColors.current

    LiquidGlassCard(cornerRadius = 26.dp, modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier.size(90.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val stroke = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round)
                    drawCircle(color = liquid.hairlineBorder, style = stroke)
                    drawArc(
                        brush = Brush.sweepGradient(
                            listOf(liquid.accentPrimary, liquid.accentSecondary, liquid.accentViolet)
                        ),
                        startAngle = -90f,
                        sweepAngle = 360f * ringProgress,
                        useCenter = false,
                        style = stroke
                    )
                }
                Text(
                    text = "$sampleCount/3",
                    style = MaterialTheme.typography.headlineMedium,
                    color = liquid.textPrimary,
                    fontWeight = FontWeight.Bold
                )
            }

            Text(
                text = stringResource(R.string.creator_step_repeat_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = stringResource(R.string.creator_step_repeat_sub, sampleCount),
                style = MaterialTheme.typography.bodySmall,
                color = liquid.textSecondary
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                selectedParts.forEach { part ->
                    LiquidStatusPill(
                        text = stringResource(part.labelRes),
                        color = liquid.accentSecondary,
                        icon = part.icon
                    )
                }
                LiquidStatusPill(
                    text = stringResource(
                        when {
                            BodyPartGroup.FREE_MOTION in selectedParts -> R.string.creator_free_motion_badge
                            isStaticPose -> R.string.creator_static_pose_badge
                            else -> R.string.creator_dynamic_move_badge
                        }
                    ),
                    color = liquid.accentViolet
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenPartsPanel,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                ) {
                    EmaaIcon(EmaaIconType.SLIDERS, size = 16.dp, tint = liquid.accentPrimary)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.creator_parts_toggle_btn, selectedParts.size),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedButton(
                    onClick = onManualCapture,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                        .testTag("creator_manual_repeat_button")
                ) {
                    Text(
                        text = stringResource(R.string.creator_record_sample_manual),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CreatorConfigureStepCard(
    gestureName: String,
    onNameChange: (String) -> Unit,
    selectedParts: Set<BodyPartGroup>,
    isStaticPose: Boolean,
    consistencyReport: ConsistencyReport?,
    treatBothHandsSame: Boolean,
    onTreatBothHandsSameChange: (Boolean) -> Unit,
    selectedBinding: ActionBinding,
    onOpenActionPicker: () -> Unit,
    gestureSensitivity: Float,
    onSensitivityChange: (Float) -> Unit,
    onRetryRecording: () -> Unit,
    onSave: () -> Unit
) {
    val liquid = LocalLiquidColors.current
    val hasHandOrArm = selectedParts.any { it.isHandOrArm() }

    LiquidGlassCard(cornerRadius = 26.dp, modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .verticalScroll(rememberScrollState())
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.creator_step_configure_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            // Active parts + static/dynamic/free-motion pills
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                selectedParts.forEach { part ->
                    LiquidStatusPill(
                        text = stringResource(part.labelRes),
                        color = liquid.accentSecondary,
                        icon = part.icon
                    )
                }
                LiquidStatusPill(
                    text = stringResource(
                        when {
                            BodyPartGroup.FREE_MOTION in selectedParts -> R.string.creator_free_motion_badge
                            isStaticPose -> R.string.creator_static_pose_badge
                            else -> R.string.creator_dynamic_move_badge
                        }
                    ),
                    color = liquid.accentViolet
                )
            }

            // Consistency score card (asks to retry when too inconsistent)
            if (consistencyReport != null) {
                if (consistencyReport.isTooInconsistent) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(liquid.dangerRed.copy(alpha = 0.14f))
                            .border(0.75.dp, liquid.dangerRed.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                            .padding(12.dp)
                            .testTag("creator_low_consistency_card"),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            EmaaIcon(EmaaIconType.WARNING, size = 18.dp, tint = liquid.dangerRed)
                            Text(
                                text = stringResource(
                                    R.string.creator_consistency_low_title,
                                    consistencyReport.scorePercent
                                ),
                                style = MaterialTheme.typography.titleSmall,
                                color = liquid.dangerRed,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = stringResource(R.string.creator_consistency_low_sub),
                            style = MaterialTheme.typography.bodySmall,
                            color = liquid.textPrimary
                        )
                        OutlinedButton(
                            onClick = onRetryRecording,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("creator_retry_recording_button")
                        ) {
                            EmaaIcon(EmaaIconType.REPLAY, size = 16.dp, tint = liquid.dangerRed)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.creator_retry_recording),
                                color = liquid.dangerRed,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                } else {
                    LiquidStatusPill(
                        text = stringResource(R.string.creator_consistency_good, consistencyReport.scorePercent),
                        color = liquid.activeGreen,
                        icon = EmaaIconType.CHECK
                    )
                }

                // Duplicate / similar existing gesture warning
                val conflict = consistencyReport.similarExistingGesture
                if (conflict != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(liquid.warningAmber.copy(alpha = 0.16f))
                            .border(0.75.dp, liquid.warningAmber.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                            .padding(12.dp)
                            .testTag("creator_duplicate_warning_card"),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            EmaaIcon(EmaaIconType.WARNING, size = 18.dp, tint = liquid.warningAmber)
                            Text(
                                text = stringResource(R.string.creator_duplicate_warning_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = liquid.warningAmber,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = stringResource(R.string.creator_duplicate_warning_sub, conflict.name),
                            style = MaterialTheme.typography.bodySmall,
                            color = liquid.textPrimary
                        )
                    }
                }
            }

            // Gesture name input
            OutlinedTextField(
                value = gestureName,
                onValueChange = onNameChange,
                placeholder = { Text(stringResource(R.string.my_gestures_name_hint)) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = liquid.accentPrimary,
                    unfocusedBorderColor = liquid.hairlineBorder
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("creator_name_input")
            )

            // Option: treat both hands as the same (shown for hand/arm gestures)
            if (hasHandOrArm) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(liquid.glassFillStrong)
                        .border(0.75.dp, liquid.hairlineBorder, RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.creator_treat_both_hands_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = liquid.textPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = stringResource(R.string.creator_treat_both_hands_sub),
                            style = MaterialTheme.typography.labelSmall,
                            color = liquid.textSecondary
                        )
                    }
                    IosToggleSwitch(
                        checked = treatBothHandsSame,
                        onCheckedChange = onTreatBothHandsSameChange,
                        modifier = Modifier.testTag("creator_treat_both_hands_switch")
                    )
                }
            }

            // Action picker row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(liquid.glassFillStrong)
                    .border(0.75.dp, liquid.hairlineBorder, RoundedCornerShape(16.dp))
                    .clickable(onClick = onOpenActionPicker)
                    .padding(horizontal = 14.dp, vertical = 14.dp)
                    .testTag("creator_pick_action_row"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                EmaaIcon(selectedBinding.action.icon, size = 20.dp, tint = liquid.accentPrimary)
                Text(
                    text = formatBindingLabel(selectedBinding),
                    style = MaterialTheme.typography.titleSmall,
                    color = liquid.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                EmaaIcon(EmaaIconType.CHEVRON, size = 18.dp, tint = liquid.textMuted)
            }

            // Per-gesture sensitivity slider
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.settings_sensitivity),
                    style = MaterialTheme.typography.labelLarge
                )
                Text(
                    text = "${(gestureSensitivity * 100).roundToInt()}%",
                    style = MaterialTheme.typography.labelLarge,
                    color = liquid.accentPrimary,
                    fontWeight = FontWeight.Bold
                )
            }
            Slider(
                value = gestureSensitivity,
                onValueChange = onSensitivityChange,
                valueRange = 0.2f..1.0f,
                colors = SliderDefaults.colors(
                    thumbColor = liquid.accentPrimary,
                    activeTrackColor = liquid.accentPrimary
                )
            )

            // Save Button
            Button(
                onClick = onSave,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("creator_save_button"),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = liquid.accentPrimary,
                    contentColor = Color.White
                )
            ) {
                Text(
                    text = stringResource(R.string.creator_save_gesture),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
