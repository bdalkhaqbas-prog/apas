package com.example.ui.mygestures

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.engine.BodyFeatureExtractor
import com.example.model.BodyFrameData
import com.example.model.BodyPartGroup
import com.example.model.HandLandmarkPoint
import com.example.ui.theme.LocalLiquidColors

private val HAND_BONES = listOf(
    0 to 1, 1 to 2, 2 to 3, 3 to 4,
    0 to 5, 5 to 6, 6 to 7, 7 to 8,
    5 to 9, 9 to 10, 10 to 11, 11 to 12,
    9 to 13, 13 to 14, 14 to 15, 15 to 16,
    13 to 17, 17 to 18, 18 to 19, 19 to 20,
    0 to 17
)

private val FINGERTIP_INDICES = listOf(4, 8, 12, 16, 20)

/**
 * Live glowing full-body, dual-hand, face contour, and 8x8 free-motion overlay rendered
 * directly on top of the front-camera preview during custom gesture creation & testing.
 * Moving parts glow dynamically with luminous halos; disabled parts dim gracefully.
 */
@Composable
fun BodySkeletonOverlay(
    bodyFrame: BodyFrameData,
    glowMap: Map<BodyPartGroup, Float>,
    selectedParts: Set<BodyPartGroup>,
    modifier: Modifier = Modifier
) {
    val liquid = LocalLiquidColors.current

    fun colorForPart(part: BodyPartGroup): Color = when (part) {
        BodyPartGroup.RIGHT_HAND, BodyPartGroup.RIGHT_ARM -> liquid.accentSecondary
        BodyPartGroup.LEFT_HAND, BodyPartGroup.LEFT_ARM -> liquid.accentViolet
        BodyPartGroup.FINGERS -> liquid.activeGreen
        BodyPartGroup.HEAD, BodyPartGroup.FACE_EXPRESSION -> liquid.accentPrimary
        BodyPartGroup.SHOULDERS_TORSO -> Color(0xFF64D2FF)
        BodyPartGroup.LEGS -> liquid.warningAmber
        BodyPartGroup.FREE_MOTION -> liquid.warningAmber
    }

    fun visualIntensity(part: BodyPartGroup): Float {
        val liveGlow = (glowMap[part] ?: 0f).coerceIn(0f, 1f)
        return if (selectedParts.isEmpty()) {
            liveGlow
        } else if (part in selectedParts) {
            maxOf(liveGlow, 0.55f)
        } else {
            liveGlow * 0.25f
        }
    }

    fun isDimmed(part: BodyPartGroup): Boolean =
        selectedParts.isNotEmpty() && part !in selectedParts

    Canvas(modifier = modifier.fillMaxSize()) {
        // 1) Free-motion 8x8 energy grid & centroid halo (bottle/paper/object motion)
        val freeIntensity = visualIntensity(BodyPartGroup.FREE_MOTION)
        val showFreeMotion = bodyFrame.freeMotionGrid8x8.size == 64 &&
            (BodyPartGroup.FREE_MOTION in selectedParts || bodyFrame.freeMotionEnergy >= 0.16f)
        if (showFreeMotion) {
            val cellW = size.width / 8f
            val cellH = size.height / 8f
            val freeColor = colorForPart(BodyPartGroup.FREE_MOTION)
            for (r in 0 until 8) {
                for (c in 0 until 8) {
                    val v = bodyFrame.freeMotionGrid8x8[r * 8 + c]
                    if (v > 0.16f) {
                        drawRoundRect(
                            color = freeColor.copy(alpha = (v * 0.42f).coerceIn(0.08f, 0.48f)),
                            topLeft = Offset(c * cellW + 3f, r * cellH + 3f),
                            size = Size(cellW - 6f, cellH - 6f),
                            cornerRadius = CornerRadius(10f, 10f)
                        )
                    }
                }
            }
            val centroid = bodyFrame.freeMotionCentroid
            if (centroid != null && bodyFrame.freeMotionEnergy >= 0.12f) {
                val center = Offset(centroid.x * size.width, centroid.y * size.height)
                val haloR = (18.dp.toPx() + freeIntensity * 14.dp.toPx())
                drawCircle(
                    color = freeColor.copy(alpha = 0.28f),
                    radius = haloR,
                    center = center
                )
                drawCircle(
                    color = freeColor.copy(alpha = 0.92f),
                    radius = 9.dp.toPx(),
                    center = center,
                    style = Stroke(width = 2.5.dp.toPx())
                )
                drawCircle(
                    color = Color.White,
                    radius = 3.5.dp.toPx(),
                    center = center
                )
            }
        }

        // 2) Full-body Pose 33 landmarks grouped by anatomical region (front-camera mirrored)
        val pose = bodyFrame.poseLandmarks
        if (pose.size >= 29) {
            // Shoulders & Torso
            drawPoseSegmentGroup(
                pose = pose,
                connections = listOf(
                    BodyFeatureExtractor.POSE_LEFT_SHOULDER to BodyFeatureExtractor.POSE_RIGHT_SHOULDER,
                    BodyFeatureExtractor.POSE_LEFT_SHOULDER to BodyFeatureExtractor.POSE_LEFT_HIP,
                    BodyFeatureExtractor.POSE_RIGHT_SHOULDER to BodyFeatureExtractor.POSE_RIGHT_HIP,
                    BodyFeatureExtractor.POSE_LEFT_HIP to BodyFeatureExtractor.POSE_RIGHT_HIP
                ),
                joints = listOf(
                    BodyFeatureExtractor.POSE_LEFT_SHOULDER,
                    BodyFeatureExtractor.POSE_RIGHT_SHOULDER,
                    BodyFeatureExtractor.POSE_LEFT_HIP,
                    BodyFeatureExtractor.POSE_RIGHT_HIP
                ),
                color = colorForPart(BodyPartGroup.SHOULDERS_TORSO),
                glow = visualIntensity(BodyPartGroup.SHOULDERS_TORSO),
                dimmed = isDimmed(BodyPartGroup.SHOULDERS_TORSO)
            )

            // Head (nose + ears)
            val headGlow = visualIntensity(BodyPartGroup.HEAD)
            val headColor = colorForPart(BodyPartGroup.HEAD)
            drawPoseSegmentGroup(
                pose = pose,
                connections = listOf(
                    BodyFeatureExtractor.POSE_NOSE to BodyFeatureExtractor.POSE_LEFT_EAR,
                    BodyFeatureExtractor.POSE_NOSE to BodyFeatureExtractor.POSE_RIGHT_EAR
                ),
                joints = listOf(
                    BodyFeatureExtractor.POSE_NOSE,
                    BodyFeatureExtractor.POSE_LEFT_EAR,
                    BodyFeatureExtractor.POSE_RIGHT_EAR
                ),
                color = headColor,
                glow = headGlow,
                dimmed = isDimmed(BodyPartGroup.HEAD)
            )
            if (headGlow > 0.25f) {
                val nose = pose[BodyFeatureExtractor.POSE_NOSE]
                drawCircle(
                    color = headColor.copy(alpha = (headGlow * 0.30f).coerceIn(0f, 0.35f)),
                    radius = (16.dp.toPx() + headGlow * 14.dp.toPx()),
                    center = Offset(nose.x * size.width, nose.y * size.height)
                )
            }

            // Person's Right Arm (MediaPipe Pose LEFT shoulder/elbow/wrist on mirrored front frame)
            drawPoseSegmentGroup(
                pose = pose,
                connections = listOf(
                    BodyFeatureExtractor.POSE_LEFT_SHOULDER to BodyFeatureExtractor.POSE_LEFT_ELBOW,
                    BodyFeatureExtractor.POSE_LEFT_ELBOW to BodyFeatureExtractor.POSE_LEFT_WRIST
                ),
                joints = listOf(
                    BodyFeatureExtractor.POSE_LEFT_ELBOW,
                    BodyFeatureExtractor.POSE_LEFT_WRIST
                ),
                color = colorForPart(BodyPartGroup.RIGHT_ARM),
                glow = visualIntensity(BodyPartGroup.RIGHT_ARM),
                dimmed = isDimmed(BodyPartGroup.RIGHT_ARM)
            )

            // Person's Left Arm (MediaPipe Pose RIGHT shoulder/elbow/wrist on mirrored front frame)
            drawPoseSegmentGroup(
                pose = pose,
                connections = listOf(
                    BodyFeatureExtractor.POSE_RIGHT_SHOULDER to BodyFeatureExtractor.POSE_RIGHT_ELBOW,
                    BodyFeatureExtractor.POSE_RIGHT_ELBOW to BodyFeatureExtractor.POSE_RIGHT_WRIST
                ),
                joints = listOf(
                    BodyFeatureExtractor.POSE_RIGHT_ELBOW,
                    BodyFeatureExtractor.POSE_RIGHT_WRIST
                ),
                color = colorForPart(BodyPartGroup.LEFT_ARM),
                glow = visualIntensity(BodyPartGroup.LEFT_ARM),
                dimmed = isDimmed(BodyPartGroup.LEFT_ARM)
            )

            // Legs (hips -> knees -> ankles)
            drawPoseSegmentGroup(
                pose = pose,
                connections = listOf(
                    BodyFeatureExtractor.POSE_LEFT_HIP to BodyFeatureExtractor.POSE_LEFT_KNEE,
                    BodyFeatureExtractor.POSE_LEFT_KNEE to BodyFeatureExtractor.POSE_LEFT_ANKLE,
                    BodyFeatureExtractor.POSE_RIGHT_HIP to BodyFeatureExtractor.POSE_RIGHT_KNEE,
                    BodyFeatureExtractor.POSE_RIGHT_KNEE to BodyFeatureExtractor.POSE_RIGHT_ANKLE
                ),
                joints = listOf(
                    BodyFeatureExtractor.POSE_LEFT_KNEE,
                    BodyFeatureExtractor.POSE_LEFT_ANKLE,
                    BodyFeatureExtractor.POSE_RIGHT_KNEE,
                    BodyFeatureExtractor.POSE_RIGHT_ANKLE
                ),
                color = colorForPart(BodyPartGroup.LEGS),
                glow = visualIntensity(BodyPartGroup.LEGS),
                dimmed = isDimmed(BodyPartGroup.LEGS)
            )
        }

        // 3) Face contour points glowing on facial expressions
        if (bodyFrame.faceContour.isNotEmpty()) {
            val faceGlow = visualIntensity(BodyPartGroup.FACE_EXPRESSION)
            val faceDim = isDimmed(BodyPartGroup.FACE_EXPRESSION)
            val faceColor = colorForPart(BodyPartGroup.FACE_EXPRESSION)
            val dotAlpha = if (faceDim) 0.16f else (0.35f + faceGlow * 0.60f).coerceIn(0.25f, 0.95f)
            val dotRadius = (2.1f + faceGlow * 1.6f).dp.toPx()

            for (pt in bodyFrame.faceContour) {
                val c = Offset(pt.x * size.width, pt.y * size.height)
                if (faceGlow > 0.30f && !faceDim) {
                    drawCircle(
                        color = faceColor.copy(alpha = faceGlow * 0.28f),
                        radius = dotRadius * 2.4f,
                        center = c
                    )
                }
                drawCircle(
                    color = faceColor.copy(alpha = dotAlpha),
                    radius = dotRadius,
                    center = c
                )
            }
        }

        // 4) Both 21-landmark hands + fingertip highlights
        val fingerGlow = visualIntensity(BodyPartGroup.FINGERS)
        val fingerColor = colorForPart(BodyPartGroup.FINGERS)
        val fingerDim = isDimmed(BodyPartGroup.FINGERS)

        if (bodyFrame.personRightHand.size >= 21) {
            drawHandSkeleton(
                hand = bodyFrame.personRightHand,
                handColor = colorForPart(BodyPartGroup.RIGHT_HAND),
                handGlow = visualIntensity(BodyPartGroup.RIGHT_HAND),
                handDimmed = isDimmed(BodyPartGroup.RIGHT_HAND),
                fingerColor = fingerColor,
                fingerGlow = fingerGlow,
                fingerDimmed = fingerDim
            )
        }
        if (bodyFrame.personLeftHand.size >= 21) {
            drawHandSkeleton(
                hand = bodyFrame.personLeftHand,
                handColor = colorForPart(BodyPartGroup.LEFT_HAND),
                handGlow = visualIntensity(BodyPartGroup.LEFT_HAND),
                handDimmed = isDimmed(BodyPartGroup.LEFT_HAND),
                fingerColor = fingerColor,
                fingerGlow = fingerGlow,
                fingerDimmed = fingerDim
            )
        }
    }
}

private fun DrawScope.drawPoseSegmentGroup(
    pose: List<HandLandmarkPoint>,
    connections: List<Pair<Int, Int>>,
    joints: List<Int>,
    color: Color,
    glow: Float,
    dimmed: Boolean
) {
    val baseAlpha = if (dimmed) 0.18f else (0.42f + glow * 0.56f).coerceIn(0.30f, 0.98f)
    val coreStroke = (2.4f + glow * 2.2f).dp.toPx()
    val haloStroke = (7.5f + glow * 8.5f).dp.toPx()

    for ((aIdx, bIdx) in connections) {
        val a = pose.getOrNull(aIdx) ?: continue
        val b = pose.getOrNull(bIdx) ?: continue
        val start = Offset(a.x * size.width, a.y * size.height)
        val end = Offset(b.x * size.width, b.y * size.height)

        if (glow > 0.18f && !dimmed) {
            drawLine(
                color = color.copy(alpha = (glow * 0.36f).coerceIn(0.08f, 0.42f)),
                start = start,
                end = end,
                strokeWidth = haloStroke,
                cap = StrokeCap.Round
            )
        }
        drawLine(
            color = color.copy(alpha = baseAlpha),
            start = start,
            end = end,
            strokeWidth = coreStroke,
            cap = StrokeCap.Round
        )
    }

    val jointRadius = (4.0f + glow * 2.6f).dp.toPx()
    for (idx in joints) {
        val pt = pose.getOrNull(idx) ?: continue
        val center = Offset(pt.x * size.width, pt.y * size.height)
        if (glow > 0.20f && !dimmed) {
            drawCircle(
                color = color.copy(alpha = glow * 0.34f),
                radius = jointRadius * 2.3f,
                center = center
            )
        }
        drawCircle(
            color = color.copy(alpha = baseAlpha),
            radius = jointRadius,
            center = center
        )
        if (!dimmed && glow > 0.35f) {
            drawCircle(
                color = Color.White.copy(alpha = 0.85f),
                radius = jointRadius * 0.42f,
                center = center
            )
        }
    }
}

private fun DrawScope.drawHandSkeleton(
    hand: List<HandLandmarkPoint>,
    handColor: Color,
    handGlow: Float,
    handDimmed: Boolean,
    fingerColor: Color,
    fingerGlow: Float,
    fingerDimmed: Boolean
) {
    val effGlow = maxOf(handGlow, fingerGlow * 0.6f)
    val baseAlpha = if (handDimmed && fingerDimmed) 0.20f else (0.48f + effGlow * 0.50f).coerceIn(0.35f, 0.98f)
    val coreWidth = (2.1f + effGlow * 1.8f).dp.toPx()
    val haloWidth = (6.5f + effGlow * 6.5f).dp.toPx()

    for ((aIdx, bIdx) in HAND_BONES) {
        val a = hand[aIdx]
        val b = hand[bIdx]
        val start = Offset(a.x * size.width, a.y * size.height)
        val end = Offset(b.x * size.width, b.y * size.height)

        if (effGlow > 0.20f && !handDimmed) {
            drawLine(
                color = handColor.copy(alpha = (effGlow * 0.36f).coerceIn(0.08f, 0.40f)),
                start = start,
                end = end,
                strokeWidth = haloWidth,
                cap = StrokeCap.Round
            )
        }
        drawLine(
            color = handColor.copy(alpha = baseAlpha),
            start = start,
            end = end,
            strokeWidth = coreWidth,
            cap = StrokeCap.Round
        )
    }

    for (i in hand.indices) {
        val pt = hand[i]
        val c = Offset(pt.x * size.width, pt.y * size.height)
        val isTip = i in FINGERTIP_INDICES
        val ptColor = if (isTip && !fingerDimmed) fingerColor else handColor
        val ptGlow = if (isTip) maxOf(fingerGlow, handGlow) else handGlow
        val r = (if (isTip) 4.4f else 2.8f).dp.toPx() + ptGlow * 1.8.dp.toPx()

        if (ptGlow > 0.22f && !(handDimmed && fingerDimmed)) {
            drawCircle(
                color = ptColor.copy(alpha = ptGlow * 0.38f),
                radius = r * 2.2f,
                center = c
            )
        }
        drawCircle(
            color = ptColor.copy(alpha = baseAlpha),
            radius = r,
            center = c
        )
    }
}
