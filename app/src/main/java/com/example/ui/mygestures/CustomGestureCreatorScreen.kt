package com.example.ui.mygestures

import android.Manifest
import android.util.Size
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.engine.ConsistencyReport
import com.example.engine.CustomGestureMatcher
import com.example.engine.DetectedBodyMovement
import com.example.engine.HolisticRecordingAnalyzer
import com.example.engine.MotionActivityDetector
import com.example.engine.SelectiveRuntimeVisionAnalyzer
import com.example.model.ActionBinding
import com.example.model.BodyFrameData
import com.example.model.BodyPartGroup
import com.example.model.CustomGesture
import com.example.model.CustomGestureModality
import com.example.model.EmaaAction
import com.example.model.EmaaIconType
import com.example.model.FaceTriggerKind
import com.example.model.HudOverlayEvent
import com.example.model.InstalledAppInfo
import com.example.ui.PermissionsSnapshot
import com.example.ui.components.ActionBindingPickerSheet
import com.example.ui.components.IosInAppBannerHost
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.iosPressable
import com.example.ui.icons.EmaaIcon
import com.example.ui.theme.LocalLiquidColors
import java.util.UUID
import java.util.concurrent.Executors

private enum class CreatorStep {
    LIVE_CAPTURE,
    REPEAT_THREE_TIMES,
    CONFIGURE_AND_SAVE,
    TEST_EXISTING
}

/**
 * Full-screen front-camera flow for creating ANY whole-body, hand, face, or free-motion custom gesture:
 * 1) Runs HolisticLandmarker (~15 FPS) + 64x48 FreeMotionAnalyzer during recording.
 * 2) Auto-detects WHICH body part(s) moved, glows them live on BodySkeletonOverlay, and displays the
 *    iPhone-style banner: "تم التقاط حركة" + detected part + button "تحويل إلى إيماءة".
 * 3) Provides an 8-part switch panel so the user can toggle any body part ON/OFF.
 * 4) Records 3 repeats with animated progress rings, computes consistency score (asking to retry if
 *    inconsistent), and warns if too similar to an existing saved gesture.
 * 5) Saves ONLY normalized numeric sequences for the active parts locally.
 *    Live testing uses SelectiveRuntimeVisionAnalyzer (never Holistic).
 */
@Composable
fun CustomGestureCreatorScreen(
    permissions: PermissionsSnapshot,
    installedApps: List<InstalledAppInfo>,
    existingGestures: List<CustomGesture> = emptyList(),
    testingGesture: CustomGesture? = null,
    onSetCameraUiActive: (Boolean) -> Unit,
    onRefreshPermissions: () -> Unit,
    onSaveGesture: (CustomGesture) -> Unit,
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)

    val context = LocalContext.current
    val liquid = LocalLiquidColors.current
    val haptic = LocalHapticFeedback.current

    var step by remember(testingGesture) {
        mutableStateOf(if (testingGesture != null) CreatorStep.TEST_EXISTING else CreatorStep.LIVE_CAPTURE)
    }

    var latestBodyFrame by remember { mutableStateOf(BodyFrameData()) }
    var liveGlowMap by remember { mutableStateOf<Map<BodyPartGroup, Float>>(emptyMap()) }

    var pendingCapture by remember { mutableStateOf<DetectedBodyMovement?>(null) }
    var selectedParts by remember { mutableStateOf<Set<BodyPartGroup>>(emptySet()) }
    var primaryPart by remember { mutableStateOf(BodyPartGroup.RIGHT_HAND) }
    var targetFaceTrigger by remember { mutableStateOf<FaceTriggerKind?>(null) }
    var isStaticPose by remember { mutableStateOf(false) }

    val recordedSamples = remember { mutableStateListOf<Map<BodyPartGroup, List<FloatArray>>>() }
    var consistencyReport by remember { mutableStateOf<ConsistencyReport?>(null) }

    var showPartsSheet by remember { mutableStateOf(false) }
    var gestureName by remember { mutableStateOf("") }
    var treatBothHandsSame by remember { mutableStateOf(false) }
    var selectedBinding by remember { mutableStateOf(ActionBinding(EmaaAction.NEXT_VIDEO)) }
    var gestureSensitivity by remember { mutableFloatStateOf(0.62f) }
    var showActionPicker by remember { mutableStateOf(false) }

    var testMatchedCount by remember { mutableIntStateOf(0) }
    var localBanner by remember { mutableStateOf<HudOverlayEvent?>(null) }

    val motionDetector = remember { MotionActivityDetector() }
    val testMatcher = remember { CustomGestureMatcher() }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { onRefreshPermissions() }

    DisposableEffect(Unit) {
        onSetCameraUiActive(true)
        onDispose { onSetCameraUiActive(false) }
    }

    val ringProgress by animateFloatAsState(
        targetValue = recordedSamples.size / 3f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "repeat_ring_progress"
    )

    fun formatDetectedPartsLabel(detected: DetectedBodyMovement): String {
        val primaryLabel = context.getString(detected.primaryPart.labelRes)
        val secondary = detected.activeParts
            .filter { it != detected.primaryPart }
            .take(1)
            .map { context.getString(it.labelRes) }
        return if (secondary.isEmpty()) primaryLabel else "$primaryLabel و${secondary.first()}"
    }

    fun finalizeThreeSamples() {
        val effectiveParts = selectedParts.ifEmpty { setOf(primaryPart) }
        consistencyReport = motionDetector.evaluateConsistencyAndConflicts(
            activeParts = effectiveParts,
            samples = recordedSamples.toList(),
            isStaticPose = isStaticPose,
            existingGestures = existingGestures,
            matcher = testMatcher
        )
        step = CreatorStep.CONFIGURE_AND_SAVE
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    fun startRepeatFlow(captured: DetectedBodyMovement) {
        val chosenParts = selectedParts.ifEmpty { captured.activeParts }.ifEmpty { setOf(captured.primaryPart) }
        selectedParts = chosenParts
        primaryPart = captured.primaryPart
        targetFaceTrigger = captured.faceTriggerKind
        isStaticPose = captured.isStaticPose

        recordedSamples.clear()
        val filteredFirst = captured.partSequences.filterKeys { it in chosenParts }
        if (filteredFirst.isNotEmpty()) {
            recordedSamples.add(filteredFirst)
        } else if (captured.partSequences.isNotEmpty()) {
            recordedSamples.add(captured.partSequences)
        }

        gestureName = when {
            captured.faceTriggerKind != null && captured.faceTriggerKind != FaceTriggerKind.CUSTOM_FREEFORM ->
                context.getString(captured.faceTriggerKind.labelRes)
            else -> context.getString(
                R.string.creator_default_name_template,
                context.getString(captured.primaryPart.labelRes)
            )
        }
        treatBothHandsSame = false
        consistencyReport = null
        pendingCapture = null
        localBanner = null
        showPartsSheet = false
        motionDetector.reset()
        step = CreatorStep.REPEAT_THREE_TIMES
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    fun resetToRetryRecording() {
        recordedSamples.clear()
        consistencyReport = null
        localBanner = null
        motionDetector.reset()
        step = CreatorStep.REPEAT_THREE_TIMES
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun onBodyFrameReceived(frame: BodyFrameData) {
        latestBodyFrame = frame
        when (step) {
            CreatorStep.LIVE_CAPTURE -> {
                val filterParts = selectedParts.takeIf { it.isNotEmpty() }
                val (glow, detected) = motionDetector.onFrame(frame, restrictedParts = filterParts)
                liveGlowMap = glow
                if (detected != null && pendingCapture == null) {
                    pendingCapture = detected
                    if (selectedParts.isEmpty()) {
                        selectedParts = detected.activeParts
                    }
                    primaryPart = detected.primaryPart
                    localBanner = HudOverlayEvent(
                        icon = detected.faceTriggerKind?.icon ?: detected.primaryPart.icon,
                        title = context.getString(R.string.banner_movement_captured),
                        subtitle = formatDetectedPartsLabel(detected),
                        actionLabel = context.getString(R.string.banner_convert_to_gesture),
                        showSystemOverlay = false
                    )
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
            }
            CreatorStep.REPEAT_THREE_TIMES -> {
                val active = selectedParts.ifEmpty { setOf(primaryPart) }
                val (glow, rep) = motionDetector.onFrame(frame, restrictedParts = active)
                liveGlowMap = glow
                if (rep != null && recordedSamples.size < 3) {
                    val sampleMap = rep.partSequences.filterKeys { it in active }.ifEmpty { rep.partSequences }
                    if (sampleMap.isNotEmpty()) {
                        recordedSamples.add(sampleMap)
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (recordedSamples.size >= 3) {
                            finalizeThreeSamples()
                        }
                    }
                }
            }
            CreatorStep.TEST_EXISTING -> {
                val target = testingGesture ?: return
                val (glow, _) = motionDetector.onFrame(frame, restrictedParts = target.effectiveParts())
                liveGlowMap = glow
                val hit = testMatcher.matchBodyFrame(
                    frame = frame,
                    customGestures = listOf(target.copy(enabled = true)),
                    globalSensitivity = target.sensitivity,
                    cooldownMs = 950L
                )
                if (hit != null) {
                    testMatchedCount++
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    localBanner = HudOverlayEvent(
                        icon = EmaaIconType.CHECK,
                        title = context.getString(R.string.my_gestures_test_matched),
                        subtitle = hit.name,
                        showSystemOverlay = false
                    )
                }
            }
            CreatorStep.CONFIGURE_AND_SAVE -> Unit
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        if (!permissions.hasCamera) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                EmaaIcon(EmaaIconType.CAMERA, size = 54.dp, tint = liquid.accentPrimary)
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = stringResource(R.string.creator_camera_needed),
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(18.dp))
                Button(
                    onClick = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = liquid.accentPrimary)
                ) {
                    Text(stringResource(R.string.lab_enable_camera), color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        } else {
            // Full-screen front CameraX preview:
            // Recording uses HolisticLandmarker (~15 FPS); Live Test uses SelectiveRuntimeVisionAnalyzer.
            CreatorCameraFeed(
                testingGesture = testingGesture,
                onBodyFrame = ::onBodyFrameReceived
            )

            // Live glowing whole-body, dual-hand, face contour & free-motion skeleton overlay
            BodySkeletonOverlay(
                bodyFrame = latestBodyFrame,
                glowMap = liveGlowMap,
                selectedParts = if (step == CreatorStep.TEST_EXISTING) {
                    testingGesture?.effectiveParts().orEmpty()
                } else {
                    selectedParts
                }
            )
        }

        // Top Bar: Body-parts switch button (top-start) + Close button (top-end)
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (step == CreatorStep.LIVE_CAPTURE || step == CreatorStep.REPEAT_THREE_TIMES) {
                Row(
                    modifier = Modifier
                        .height(48.dp)
                        .iosPressable { showPartsSheet = !showPartsSheet }
                        .clip(CircleShape)
                        .background(Color(0xA6121622))
                        .border(0.75.dp, Color.White.copy(alpha = 0.28f), CircleShape)
                        .padding(horizontal = 14.dp)
                        .testTag("creator_parts_toggle_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    EmaaIcon(EmaaIconType.SLIDERS, size = 18.dp, tint = liquid.accentSecondary)
                    Text(
                        text = stringResource(R.string.creator_parts_toggle_btn, selectedParts.size),
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            } else {
                Spacer(modifier = Modifier.width(48.dp))
            }

            Box(
                modifier = Modifier
                    .size(48.dp)
                    .iosPressable(onClick = onClose)
                    .clip(CircleShape)
                    .background(Color(0xA6121622))
                    .border(0.75.dp, Color.White.copy(alpha = 0.28f), CircleShape)
                    .testTag("creator_close_button"),
                contentAlignment = Alignment.Center
            ) {
                EmaaIcon(
                    type = EmaaIconType.CLOSE,
                    size = 20.dp,
                    tint = Color.White,
                    contentDescription = stringResource(R.string.cancel)
                )
            }
        }

        // iPhone-style translucent banner: exact "تم التقاط حركة" + detected part + "تحويل إلى إيماءة"
        IosInAppBannerHost(
            event = localBanner,
            onDismiss = {
                localBanner = null
                pendingCapture = null
            },
            onActionClick = pendingCapture?.let { captured ->
                { startRepeatFlow(captured) }
            },
            modifier = Modifier.align(Alignment.TopCenter)
        )

        // Expandable 8-body-part switch panel
        AnimatedVisibility(
            visible = showPartsSheet,
            enter = slideInVertically(initialOffsetY = { -it / 3 }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { -it / 3 }) + fadeOut(),
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 16.dp)
        ) {
            BodyPartsToggleSheetCard(
                selectedParts = selectedParts,
                glowMap = liveGlowMap,
                onToggleRow = { row, enabled ->
                    selectedParts = if (enabled) {
                        (selectedParts - BodyPartGroup.FREE_MOTION) + row.groups
                    } else {
                        selectedParts - row.groups
                    }
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                },
                onClose = { showPartsSheet = false }
            )
        }

        // Bottom Liquid Glass Step Panel
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(16.dp)
        ) {
            AnimatedContent(targetState = step, label = "creator_step_panel") { activeStep ->
                when (activeStep) {
                    CreatorStep.LIVE_CAPTURE -> {
                        LiquidGlassCard(cornerRadius = 26.dp, modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.creator_step_capture_title),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = stringResource(R.string.creator_step_capture_sub),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = liquid.textSecondary
                                )

                                // Quick body-part focus chips (tap to toggle or inspect active glowing parts)
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(CREATOR_BODY_PART_ROWS, key = { it.id }) { row ->
                                        val isOn = row.groups.any { it in selectedParts }
                                        val glowing = (row.groups.maxOfOrNull { liveGlowMap[it] ?: 0f } ?: 0f) > 0.28f
                                        Row(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(
                                                    when {
                                                        isOn -> liquid.accentPrimary.copy(alpha = 0.24f)
                                                        glowing -> liquid.activeGreen.copy(alpha = 0.18f)
                                                        else -> liquid.glassFillStrong
                                                    }
                                                )
                                                .border(
                                                    width = 0.75.dp,
                                                    color = when {
                                                        isOn -> liquid.accentPrimary
                                                        glowing -> liquid.activeGreen
                                                        else -> liquid.hairlineBorder
                                                    },
                                                    shape = CircleShape
                                                )
                                                .clickable {
                                                    selectedParts = if (isOn) {
                                                        selectedParts - row.groups
                                                    } else {
                                                        (selectedParts - BodyPartGroup.FREE_MOTION) + row.groups
                                                    }
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }
                                                .padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            EmaaIcon(
                                                type = row.icon,
                                                size = 15.dp,
                                                tint = if (isOn) liquid.accentPrimary else if (glowing) liquid.activeGreen else liquid.textSecondary
                                            )
                                            Text(
                                                text = stringResource(row.labelRes),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = liquid.textPrimary,
                                                fontWeight = if (isOn || glowing) FontWeight.SemiBold else FontWeight.Normal
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    CreatorStep.REPEAT_THREE_TIMES -> {
                        CreatorRepeatStepCard(
                            sampleCount = recordedSamples.size,
                            ringProgress = ringProgress,
                            selectedParts = selectedParts.ifEmpty { setOf(primaryPart) },
                            isStaticPose = isStaticPose,
                            onOpenPartsPanel = { showPartsSheet = true },
                            onManualCapture = {
                                val active = selectedParts.ifEmpty { setOf(primaryPart) }
                                val snap = motionDetector.captureSnapshotForParts(active)
                                val nonEmptySnap = snap.ifEmpty {
                                    active.mapNotNull { p ->
                                        latestBodyFrame.partFeatures[p]?.let { vec -> p to List(6) { vec.copyOf() } }
                                    }.toMap()
                                }
                                if (nonEmptySnap.isNotEmpty()) {
                                    recordedSamples.add(nonEmptySnap)
                                } else {
                                    recordedSamples.add(mapOf(primaryPart to List(6) { FloatArray(8) }))
                                }
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (recordedSamples.size >= 3) {
                                    finalizeThreeSamples()
                                }
                            }
                        )
                    }

                    CreatorStep.CONFIGURE_AND_SAVE -> {
                        val effectiveParts = selectedParts.ifEmpty { setOf(primaryPart) }
                        CreatorConfigureStepCard(
                            gestureName = gestureName,
                            onNameChange = { gestureName = it },
                            selectedParts = effectiveParts,
                            isStaticPose = isStaticPose,
                            consistencyReport = consistencyReport,
                            treatBothHandsSame = treatBothHandsSame,
                            onTreatBothHandsSameChange = { treatBothHandsSame = it },
                            selectedBinding = selectedBinding,
                            onOpenActionPicker = { showActionPicker = true },
                            gestureSensitivity = gestureSensitivity,
                            onSensitivityChange = { gestureSensitivity = it },
                            onRetryRecording = ::resetToRetryRecording,
                            onSave = {
                                val finalName = gestureName.trim().ifBlank {
                                    context.getString(
                                        R.string.creator_default_name_template,
                                        context.getString(primaryPart.labelRes)
                                    )
                                }
                                // Persist strictly normalized numeric sequences for active parts only
                                val perPartTemplates = LinkedHashMap<BodyPartGroup, List<List<FloatArray>>>()
                                for (part in effectiveParts) {
                                    val seqs = recordedSamples.mapNotNull { it[part] }.filter { it.isNotEmpty() }
                                    if (seqs.isNotEmpty()) {
                                        perPartTemplates[part] = seqs
                                    }
                                }
                                val finalModality = when {
                                    BodyPartGroup.FREE_MOTION in effectiveParts -> CustomGestureModality.FREE_MOTION
                                    effectiveParts == setOf(BodyPartGroup.FACE_EXPRESSION) -> CustomGestureModality.FACE
                                    effectiveParts.all { it.requiresHandTracker() } -> CustomGestureModality.HAND
                                    else -> CustomGestureModality.BODY
                                }
                                val saved = CustomGesture(
                                    id = UUID.randomUUID().toString(),
                                    name = finalName,
                                    modality = finalModality,
                                    faceTriggerKind = if (BodyPartGroup.FACE_EXPRESSION in effectiveParts) targetFaceTrigger else null,
                                    enabled = true,
                                    binding = selectedBinding,
                                    templates = perPartTemplates.values.firstOrNull().orEmpty(),
                                    activeParts = effectiveParts,
                                    partTemplates = perPartTemplates,
                                    isStaticPose = isStaticPose,
                                    treatBothHandsSame = treatBothHandsSame && effectiveParts.any { it.isHandOrArm() },
                                    consistencyScore = consistencyReport?.scorePercent ?: 100,
                                    sensitivity = gestureSensitivity
                                )
                                onSaveGesture(saved)
                                onClose()
                            }
                        )
                    }

                    CreatorStep.TEST_EXISTING -> {
                        LiquidGlassCard(cornerRadius = 26.dp, modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(CircleShape)
                                        .background(liquid.activeGreen.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    EmaaIcon(
                                        type = testingGesture?.primaryIcon() ?: EmaaIconType.SPARKLES,
                                        size = 24.dp,
                                        tint = liquid.activeGreen
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(
                                            R.string.my_gestures_test_active,
                                            testingGesture?.name.orEmpty()
                                        ),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = if (testMatchedCount > 0) {
                                            "${stringResource(R.string.my_gestures_test_matched)} ($testMatchedCount)"
                                        } else {
                                            stringResource(R.string.creator_hold_or_move_hint)
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (testMatchedCount > 0) liquid.activeGreen else liquid.textSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showActionPicker) {
        ActionBindingPickerSheet(
            title = stringResource(R.string.creator_step_configure_title),
            currentBinding = selectedBinding,
            installedApps = installedApps,
            onSelectBinding = { selectedBinding = it },
            onDismiss = { showActionPicker = false }
        )
    }
}

@Composable
private fun CreatorCameraFeed(
    testingGesture: CustomGesture?,
    onBodyFrame: (BodyFrameData) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }

    DisposableEffect(lifecycleOwner, previewViewRef, testingGesture?.id) {
        val pv = previewViewRef
        var provider: ProcessCameraProvider? = null
        var holisticAnalyzer: HolisticRecordingAnalyzer? = null
        var selectiveAnalyzer: SelectiveRuntimeVisionAnalyzer? = null

        if (pv != null) {
            val future = ProcessCameraProvider.getInstance(context)
            future.addListener({
                try {
                    val camProvider = future.get()
                    provider = camProvider

                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = pv.surfaceProvider
                    }

                    val imageAnalyzer: ImageAnalysis.Analyzer = if (testingGesture != null) {
                        val req = CustomGesture.computeRequiredTrackers(
                            gestures = listOf(testingGesture.copy(enabled = true)),
                            includeBuiltInHands = false
                        )
                        SelectiveRuntimeVisionAnalyzer(
                            context = context,
                            isFrontCamera = true,
                            requiredTrackersProvider = { req },
                            onBuiltInHandResult = { _, _, _, _, _ -> },
                            onBodyFrameResult = onBodyFrame,
                            onError = {}
                        ).also { selectiveAnalyzer = it }
                    } else {
                        HolisticRecordingAnalyzer(
                            context = context,
                            isFrontCamera = true,
                            onBodyFrame = onBodyFrame,
                            onError = {}
                        ).also { holisticAnalyzer = it }
                    }

                    val resSelector = ResolutionSelector.Builder()
                        .setResolutionStrategy(
                            ResolutionStrategy(
                                Size(320, 240),
                                ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                            )
                        )
                        .build()

                    val analysis = ImageAnalysis.Builder()
                        .setResolutionSelector(resSelector)
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                        .build()
                        .also { it.setAnalyzer(cameraExecutor, imageAnalyzer) }

                    camProvider.unbindAll()
                    camProvider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_FRONT_CAMERA,
                        preview,
                        analysis
                    )
                } catch (_: Exception) {
                }
            }, ContextCompat.getMainExecutor(context))
        }

        onDispose {
            try {
                provider?.unbindAll()
            } catch (_: Exception) {
            }
            holisticAnalyzer?.close()
            selectiveAnalyzer?.close()
        }
    }

    DisposableEffect(Unit) {
        onDispose { cameraExecutor.shutdown() }
    }

    AndroidView(
        factory = { ctx ->
            PreviewView(ctx).apply {
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                scaleType = PreviewView.ScaleType.FILL_CENTER
                previewViewRef = this
            }
        },
        modifier = Modifier.fillMaxSize()
    )
}
