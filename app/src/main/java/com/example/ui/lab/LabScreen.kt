package com.example.ui.lab

import android.Manifest
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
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
import com.example.engine.CustomGestureMatcher
import com.example.engine.DualVisionAnalyzer
import com.example.engine.GestureProcessor
import com.example.model.ActionBinding
import com.example.model.CustomGesture
import com.example.model.EmaaAction
import com.example.model.EmaaIconType
import com.example.model.EmaaSettings
import com.example.model.FaceLiveState
import com.example.model.HandLandmarkPoint
import com.example.model.LiveGestureFeedback
import com.example.ui.PermissionsSnapshot
import com.example.ui.components.IosCollapsibleTopBar
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.LiquidStatusPill
import com.example.ui.icons.EmaaIcon
import com.example.ui.theme.LocalLiquidColors
import java.util.concurrent.Executors
import kotlin.math.roundToInt

private val HAND_BONE_CONNECTIONS = listOf(
    0 to 1, 1 to 2, 2 to 3, 3 to 4,
    0 to 5, 5 to 6, 6 to 7, 7 to 8,
    5 to 9, 9 to 10, 10 to 11, 11 to 12,
    9 to 13, 13 to 14, 14 to 15, 15 to 16,
    13 to 17, 17 to 18, 18 to 19, 19 to 20,
    0 to 17
)

@Composable
fun LabScreen(
    settings: EmaaSettings,
    permissions: PermissionsSnapshot,
    customGestures: List<CustomGesture>,
    isVoiceListening: Boolean,
    lastVoiceTranscript: String,
    lastVoiceResponse: String,
    onSetCameraUiActive: (Boolean) -> Unit,
    onRefreshPermissions: () -> Unit,
    onTriggerVoice: () -> Unit,
    onSampleActionTriggered: (ActionBinding, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val liquid = LocalLiquidColors.current
    val haptic = LocalHapticFeedback.current
    val listState = rememberLazyListState()

    val latestSettings by rememberUpdatedState(settings)
    val latestCustomGestures by rememberUpdatedState(customGestures)
    val gestureProcessor = remember { GestureProcessor() }
    val customMatcher = remember { CustomGestureMatcher() }

    var liveFeedback by remember { mutableStateOf(LiveGestureFeedback()) }
    var liveFaceState by remember { mutableStateOf(FaceLiveState()) }
    var lastTriggeredLabel by remember { mutableStateOf("") }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { onRefreshPermissions() }

    DisposableEffect(Unit) {
        onSetCameraUiActive(true)
        onDispose { onSetCameraUiActive(false) }
    }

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
                Column {
                    Text(
                        text = stringResource(R.string.lab_title),
                        style = MaterialTheme.typography.displayLarge,
                        color = liquid.textPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(R.string.lab_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = liquid.textSecondary
                    )
                }
            }

            // Live Camera Viewport with Hand Skeleton + Face Contour Overlay
            item {
                LiquidGlassCard(
                    cornerRadius = 26.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(0.82f)
                ) {
                    if (!permissions.hasCamera) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            EmaaIcon(
                                type = EmaaIconType.CAMERA,
                                size = 48.dp,
                                tint = liquid.accentPrimary
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = stringResource(R.string.lab_camera_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.lab_camera_sub),
                                style = MaterialTheme.typography.bodySmall,
                                color = liquid.textSecondary,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Button(
                                onClick = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = liquid.accentPrimary,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier.testTag("lab_grant_camera_button")
                            ) {
                                Text(
                                    text = stringResource(R.string.lab_enable_camera),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    } else {
                        Box(modifier = Modifier.fillMaxSize()) {
                            LabDualCameraPreview(
                                onHandResult = { category, score, landmarks, handFeatures, ts ->
                                    val processed = gestureProcessor.process(
                                        categoryName = category,
                                        confidence = score,
                                        landmarks = landmarks,
                                        timestampMs = ts,
                                        settings = latestSettings,
                                        handFeatures = handFeatures
                                    )
                                    liveFeedback = processed.feedback
                                    val triggered = processed.triggeredGesture
                                    if (triggered != null) {
                                        val binding = latestSettings.bindingFor(triggered)
                                        val title = context.getString(triggered.titleRes)
                                        lastTriggeredLabel = title
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        if (binding.action != EmaaAction.NONE) {
                                            onSampleActionTriggered(binding, title)
                                        }
                                    } else {
                                        val customHit = customMatcher.matchHand(
                                            handFeatureVector = handFeatures,
                                            customGestures = latestCustomGestures,
                                            globalSensitivity = latestSettings.sensitivity,
                                            cooldownMs = latestSettings.cooldownMs,
                                            timestampMs = ts
                                        )
                                        if (customHit != null) {
                                            lastTriggeredLabel = customHit.name
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            onSampleActionTriggered(customHit.binding, customHit.name)
                                        }
                                    }
                                },
                                onFaceResult = { face ->
                                    liveFaceState = face
                                    val customHit = customMatcher.matchFace(
                                        faceState = face,
                                        customGestures = latestCustomGestures,
                                        globalSensitivity = latestSettings.sensitivity,
                                        cooldownMs = latestSettings.cooldownMs,
                                        timestampMs = face.timestampMs
                                    )
                                    if (customHit != null) {
                                        lastTriggeredLabel = customHit.name
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onSampleActionTriggered(customHit.binding, customHit.name)
                                    }
                                }
                            )

                            DualVisionOverlayCanvas(
                                handLandmarks = liveFeedback.landmarks,
                                faceContour = liveFaceState.contourPoints,
                                modifier = Modifier.fillMaxSize()
                            )

                            // Status Pills Top Row
                            Row(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                LiquidStatusPill(
                                    text = if (liveFeedback.handDetected) {
                                        stringResource(R.string.lab_hand_detected)
                                    } else {
                                        stringResource(R.string.lab_waiting)
                                    },
                                    color = if (liveFeedback.handDetected) liquid.activeGreen else liquid.textSecondary,
                                    icon = EmaaIconType.HAND_GENERIC
                                )
                                if (liveFaceState.faceDetected) {
                                    LiquidStatusPill(
                                        text = stringResource(R.string.lab_face_detected),
                                        color = liquid.accentSecondary,
                                        icon = EmaaIconType.FACE_GENERIC
                                    )
                                }
                            }

                            // Bottom Live Gesture / Face Expression HUD Pill
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .padding(12.dp)
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(Color(0xC20D1324))
                                    .border(0.75.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(20.dp))
                                    .padding(horizontal = 14.dp, vertical = 12.dp)
                            ) {
                                val detectedTitle = when {
                                    liveFeedback.detectedGesture != null ->
                                        stringResource(liveFeedback.detectedGesture!!.titleRes)
                                    liveFaceState.dominantTrigger != null ->
                                        stringResource(liveFaceState.dominantTrigger!!.labelRes)
                                    liveFeedback.rawCategoryName == "Open_Palm" ->
                                        stringResource(R.string.open_palm_hint)
                                    liveFeedback.handDetected ->
                                        stringResource(R.string.hand_detected_label)
                                    else -> stringResource(R.string.waiting_for_movement)
                                }
                                val detectedIcon = liveFeedback.detectedGesture?.icon
                                    ?: liveFaceState.dominantTrigger?.icon
                                    ?: liveFeedback.icon

                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(RoundedCornerShape(11.dp))
                                                .background(liquid.accentPrimary.copy(alpha = 0.25f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            EmaaIcon(detectedIcon, size = 20.dp, tint = Color.White)
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = detectedTitle,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold
                                            )
                                            if (lastTriggeredLabel.isNotBlank()) {
                                                Text(
                                                    text = stringResource(R.string.creator_detected_prefix, lastTriggeredLabel),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = liquid.accentSecondary
                                                )
                                            }
                                        }
                                        val conf = maxOf(liveFeedback.confidence, liveFaceState.dominantScore)
                                        if (conf > 0.05f) {
                                            Text(
                                                text = "${(conf * 100).roundToInt()}%",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = liquid.accentSecondary,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }

                                    if (liveFeedback.stabilityProgress > 0.02f) {
                                        LinearProgressIndicator(
                                            progress = { liveFeedback.stabilityProgress },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(5.dp)
                                                .clip(CircleShape),
                                            color = liquid.accentSecondary,
                                            trackColor = Color.White.copy(alpha = 0.16f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Live Face Blendshape Metrics Card
            item {
                LiquidGlassCard(cornerRadius = 24.dp, modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            EmaaIcon(EmaaIconType.FACE_GENERIC, size = 20.dp, tint = liquid.accentSecondary)
                            Text(
                                text = stringResource(R.string.lab_face_metrics_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        FaceMetricBar(stringResource(R.string.face_blink), maxOf(liveFaceState.blinkLeft, liveFaceState.blinkRight), liquid.accentPrimary)
                        FaceMetricBar(stringResource(R.string.face_smile), liveFaceState.smile, liquid.activeGreen)
                        FaceMetricBar(stringResource(R.string.face_eyebrow_raise), liveFaceState.browRaise, liquid.accentViolet)
                        FaceMetricBar(stringResource(R.string.face_mouth_open), liveFaceState.jawOpen, liquid.accentSecondary)
                    }
                }
            }

            // Voice Test Card
            item {
                LiquidGlassCard(cornerRadius = 24.dp, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(liquid.accentViolet.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            EmaaIcon(EmaaIconType.MIC, size = 22.dp, tint = liquid.accentViolet)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isVoiceListening) {
                                    stringResource(R.string.status_listening)
                                } else {
                                    stringResource(R.string.lab_voice_title)
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = lastVoiceResponse.ifBlank {
                                    lastVoiceTranscript.ifBlank { stringResource(R.string.lab_voice_hint) }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = liquid.textSecondary
                            )
                        }
                        Button(
                            onClick = onTriggerVoice,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = liquid.accentViolet,
                                contentColor = Color.White
                            ),
                            modifier = Modifier.testTag("lab_test_voice_button")
                        ) {
                            Text(stringResource(R.string.lab_try_btn), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        IosCollapsibleTopBar(
            title = stringResource(R.string.lab_title),
            listState = listState,
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }
}

@Composable
private fun FaceMetricBar(label: String, value: Float, color: Color) {
    val liquid = LocalLiquidColors.current
    val clamped = value.coerceIn(0f, 1f)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = label, style = MaterialTheme.typography.bodySmall, color = liquid.textSecondary)
            Text(
                text = "${(clamped * 100).roundToInt()}%",
                style = MaterialTheme.typography.labelSmall,
                color = color,
                fontWeight = FontWeight.Bold
            )
        }
        LinearProgressIndicator(
            progress = { clamped },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape),
            color = color,
            trackColor = liquid.hairlineBorder
        )
    }
}

@Composable
private fun LabDualCameraPreview(
    onHandResult: (String?, Float, List<HandLandmarkPoint>, FloatArray, Long) -> Unit,
    onFaceResult: (FaceLiveState) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }

    DisposableEffect(lifecycleOwner, previewViewRef) {
        val pv = previewViewRef
        var cameraProvider: ProcessCameraProvider? = null
        var analyzer: DualVisionAnalyzer? = null

        if (pv != null) {
            val future = ProcessCameraProvider.getInstance(context)
            future.addListener({
                try {
                    val provider = future.get()
                    cameraProvider = provider

                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = pv.surfaceProvider
                    }

                    val dualAnalyzer = DualVisionAnalyzer(
                        context = context,
                        isFrontCamera = true,
                        enableFaceTrackingProvider = { true },
                        onHandResult = onHandResult,
                        onFaceResult = onFaceResult,
                        onError = {}
                    )
                    analyzer = dualAnalyzer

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
                        .also { it.setAnalyzer(cameraExecutor, dualAnalyzer) }

                    provider.unbindAll()
                    provider.bindToLifecycle(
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
                cameraProvider?.unbindAll()
            } catch (_: Exception) {
            }
            analyzer?.close()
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

@Composable
private fun DualVisionOverlayCanvas(
    handLandmarks: List<HandLandmarkPoint>,
    faceContour: List<HandLandmarkPoint>,
    modifier: Modifier = Modifier
) {
    val liquid = LocalLiquidColors.current
    Canvas(modifier = modifier) {
        // Subtle face contour dots
        for (pt in faceContour) {
            drawCircle(
                color = liquid.accentSecondary.copy(alpha = 0.65f),
                radius = 2.4.dp.toPx(),
                center = Offset(pt.x * size.width, pt.y * size.height)
            )
        }

        // 21-point hand skeleton
        if (handLandmarks.size >= 21) {
            val boneBrush = Brush.linearGradient(listOf(liquid.accentSecondary, liquid.accentViolet))
            for ((sIdx, eIdx) in HAND_BONE_CONNECTIONS) {
                val start = handLandmarks[sIdx]
                val end = handLandmarks[eIdx]
                drawLine(
                    brush = boneBrush,
                    start = Offset(start.x * size.width, start.y * size.height),
                    end = Offset(end.x * size.width, end.y * size.height),
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
            handLandmarks.forEachIndexed { idx, lm ->
                val pt = Offset(lm.x * size.width, lm.y * size.height)
                val isTip = idx == 4 || idx == 8 || idx == 12 || idx == 16 || idx == 20
                drawCircle(
                    color = if (isTip) Color.White else liquid.accentPrimary,
                    radius = if (isTip) 5.dp.toPx() else 3.5.dp.toPx(),
                    center = pt
                )
            }
        }
    }
}
