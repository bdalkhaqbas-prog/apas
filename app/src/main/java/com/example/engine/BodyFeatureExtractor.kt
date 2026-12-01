package com.example.engine

import com.example.model.BodyFrameData
import com.example.model.BodyPartGroup
import com.example.model.FaceLiveState
import com.example.model.FaceTriggerKind
import com.example.model.HandLandmarkPoint
import com.google.mediapipe.tasks.components.containers.Category
import com.google.mediapipe.tasks.components.containers.NormalizedLandmark
import com.google.mediapipe.tasks.vision.holisticlandmarker.HolisticLandmarkerResult
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Extracts shoulder-midpoint and shoulder-width normalized numeric feature vectors per BodyPartGroup
 * from either HolisticLandmarkerResult (recording) or selective lightweight trackers (live matching).
 *
 * Mirroring contract:
 * Camera frames from the front camera are horizontally mirrored prior to inference so landmarks
 * align directly with the mirrored PreviewView. MediaPipe therefore labels the person's anatomical
 * right side as "left" and vice versa; this class swaps them back so BodyPartGroup.RIGHT_* always
 * belongs to the user's true right side and LEFT_* to the user's true left side.
 */
class BodyFeatureExtractor(
    private val isFrontMirroredInput: Boolean = true
) {
    private var wasBothBlinking = false
    private var lastBlinkCompletedMs = 0L
    private var doubleBlinkWindowUntilMs = 0L

    companion object {
        // MediaPipe Pose 33-landmark indices
        const val POSE_NOSE = 0
        const val POSE_LEFT_EAR = 7
        const val POSE_RIGHT_EAR = 8
        const val POSE_LEFT_SHOULDER = 11
        const val POSE_RIGHT_SHOULDER = 12
        const val POSE_LEFT_ELBOW = 13
        const val POSE_RIGHT_ELBOW = 14
        const val POSE_LEFT_WRIST = 15
        const val POSE_RIGHT_WRIST = 16
        const val POSE_LEFT_HIP = 23
        const val POSE_RIGHT_HIP = 24
        const val POSE_LEFT_KNEE = 25
        const val POSE_RIGHT_KNEE = 26
        const val POSE_LEFT_ANKLE = 27
        const val POSE_RIGHT_ANKLE = 28

        /**
         * Horizontally mirrors a hand or arm feature vector (negates dx components)
         * so left and right hands/arms can be matched interchangeably when treatBothHandsSame is enabled.
         */
        fun mirrorHorizontalFeature(part: BodyPartGroup, vec: FloatArray): FloatArray {
            if (vec.isEmpty()) return vec
            val out = vec.copyOf()
            when (part) {
                BodyPartGroup.RIGHT_HAND,
                BodyPartGroup.LEFT_HAND,
                BodyPartGroup.RIGHT_ARM,
                BodyPartGroup.LEFT_ARM -> {
                    // Pairs of (dx, dy) -> negate every even index (dx)
                    var i = 0
                    while (i < out.size) {
                        out[i] = -out[i]
                        i += 2
                    }
                }
                BodyPartGroup.FINGERS -> {
                    // HandFeatureExtractor layout: first 20 floats are 10x(dx, dy); 20..24 extensions; 25 wristY
                    var i = 0
                    while (i < minOf(20, out.size)) {
                        out[i] = -out[i]
                        i += 2
                    }
                }
                else -> Unit
            }
            return out
        }

        fun oppositeSide(part: BodyPartGroup): BodyPartGroup? = when (part) {
            BodyPartGroup.RIGHT_HAND -> BodyPartGroup.LEFT_HAND
            BodyPartGroup.LEFT_HAND -> BodyPartGroup.RIGHT_HAND
            BodyPartGroup.RIGHT_ARM -> BodyPartGroup.LEFT_ARM
            BodyPartGroup.LEFT_ARM -> BodyPartGroup.RIGHT_ARM
            else -> null
        }
    }

    fun reset() {
        wasBothBlinking = false
        lastBlinkCompletedMs = 0L
        doubleBlinkWindowUntilMs = 0L
    }

    fun extractFromHolistic(
        result: HolisticLandmarkerResult,
        freeMotion: FreeMotionFrame?,
        timestampMs: Long
    ): BodyFrameData {
        val posePoints = result.poseLandmarks().map {
            HandLandmarkPoint(it.x().coerceIn(0f, 1f), it.y().coerceIn(0f, 1f))
        }

        val mpLeftHand = result.leftHandLandmarks().map {
            HandLandmarkPoint(it.x().coerceIn(0f, 1f), it.y().coerceIn(0f, 1f))
        }
        val mpRightHand = result.rightHandLandmarks().map {
            HandLandmarkPoint(it.x().coerceIn(0f, 1f), it.y().coerceIn(0f, 1f))
        }

        // Swap left/right hands when input bitmap is horizontally mirrored
        val personRightHand = if (isFrontMirroredInput) mpLeftHand else mpRightHand
        val personLeftHand = if (isFrontMirroredInput) mpRightHand else mpLeftHand

        val faceLandmarks = result.faceLandmarks()
        val blendshapes: List<Category> = if (result.faceBlendshapes().isPresent) {
            result.faceBlendshapes().get()
        } else {
            emptyList()
        }

        val faceState = extractFaceFromHolistic(faceLandmarks, blendshapes, posePoints, timestampMs)

        return buildBodyFrame(
            poseLandmarks = posePoints,
            personLeftHand = personLeftHand,
            personRightHand = personRightHand,
            faceState = faceState,
            freeMotion = freeMotion,
            timestampMs = timestampMs
        )
    }

    /**
     * Builds a BodyFrameData from selective runtime trackers (Pose Lite, 2-hand GestureRecognizer,
     * FaceLandmarker, FreeMotionAnalyzer). Any absent tracker simply omits its groups.
     */
    fun buildBodyFrame(
        poseLandmarks: List<HandLandmarkPoint>,
        personLeftHand: List<HandLandmarkPoint>,
        personRightHand: List<HandLandmarkPoint>,
        faceState: FaceLiveState,
        freeMotion: FreeMotionFrame?,
        timestampMs: Long
    ): BodyFrameData {
        val hasPose = poseLandmarks.size >= 29
        val (mid, shoulderWidth) = computeShoulderReference(poseLandmarks, faceState, personRightHand, personLeftHand)

        fun norm(pt: HandLandmarkPoint): Pair<Float, Float> {
            val dx = ((pt.x - mid.x) / shoulderWidth).coerceIn(-3f, 3f) / 3f
            val dy = ((pt.y - mid.y) / shoulderWidth).coerceIn(-3f, 3f) / 3f
            return dx to dy
        }

        // Map MediaPipe Pose left/right indices to the person's true anatomical right/left
        val pRightShoulderIdx = if (isFrontMirroredInput) POSE_LEFT_SHOULDER else POSE_RIGHT_SHOULDER
        val pLeftShoulderIdx = if (isFrontMirroredInput) POSE_RIGHT_SHOULDER else POSE_LEFT_SHOULDER
        val pRightElbowIdx = if (isFrontMirroredInput) POSE_LEFT_ELBOW else POSE_RIGHT_ELBOW
        val pLeftElbowIdx = if (isFrontMirroredInput) POSE_RIGHT_ELBOW else POSE_LEFT_ELBOW
        val pRightWristIdx = if (isFrontMirroredInput) POSE_LEFT_WRIST else POSE_RIGHT_WRIST
        val pLeftWristIdx = if (isFrontMirroredInput) POSE_RIGHT_WRIST else POSE_LEFT_WRIST
        val pRightHipIdx = if (isFrontMirroredInput) POSE_LEFT_HIP else POSE_RIGHT_HIP
        val pLeftHipIdx = if (isFrontMirroredInput) POSE_RIGHT_HIP else POSE_LEFT_HIP
        val pRightKneeIdx = if (isFrontMirroredInput) POSE_LEFT_KNEE else POSE_RIGHT_KNEE
        val pLeftKneeIdx = if (isFrontMirroredInput) POSE_RIGHT_KNEE else POSE_LEFT_KNEE
        val pRightAnkleIdx = if (isFrontMirroredInput) POSE_LEFT_ANKLE else POSE_RIGHT_ANKLE
        val pLeftAnkleIdx = if (isFrontMirroredInput) POSE_RIGHT_ANKLE else POSE_LEFT_ANKLE

        val partFeatures = mutableMapOf<BodyPartGroup, FloatArray>()

        // 1. RIGHT HAND (8 floats: wrist, middle MCP, index tip, thumb tip relative to shoulder mid / width)
        if (personRightHand.size >= 21) {
            partFeatures[BodyPartGroup.RIGHT_HAND] = buildHandPositionVector(personRightHand, ::norm)
        } else if (hasPose) {
            val w = norm(poseLandmarks[pRightWristIdx])
            val e = norm(poseLandmarks[pRightElbowIdx])
            partFeatures[BodyPartGroup.RIGHT_HAND] = floatArrayOf(w.first, w.second, w.first, w.second, e.first, e.second, w.first, w.second)
        }

        // 2. LEFT HAND (8 floats)
        if (personLeftHand.size >= 21) {
            partFeatures[BodyPartGroup.LEFT_HAND] = buildHandPositionVector(personLeftHand, ::norm)
        } else if (hasPose) {
            val w = norm(poseLandmarks[pLeftWristIdx])
            val e = norm(poseLandmarks[pLeftElbowIdx])
            partFeatures[BodyPartGroup.LEFT_HAND] = floatArrayOf(w.first, w.second, w.first, w.second, e.first, e.second, w.first, w.second)
        }

        // 3. FINGERS (26 floats from whichever hand is present, combining right preferred or averaged)
        val primaryHandForFingers = when {
            personRightHand.size >= 21 -> personRightHand
            personLeftHand.size >= 21 -> personLeftHand
            else -> emptyList()
        }
        if (primaryHandForFingers.size >= 21) {
            partFeatures[BodyPartGroup.FINGERS] = HandFeatureExtractor.extract(primaryHandForFingers)
        }

        // 4. RIGHT ARM & LEFT ARM (6 floats each: shoulder, elbow, wrist normalized by shoulder mid/width)
        if (hasPose) {
            val rs = norm(poseLandmarks[pRightShoulderIdx])
            val re = norm(poseLandmarks[pRightElbowIdx])
            val rw = norm(poseLandmarks[pRightWristIdx])
            partFeatures[BodyPartGroup.RIGHT_ARM] = floatArrayOf(rs.first, rs.second, re.first, re.second, rw.first, rw.second)

            val ls = norm(poseLandmarks[pLeftShoulderIdx])
            val le = norm(poseLandmarks[pLeftElbowIdx])
            val lw = norm(poseLandmarks[pLeftWristIdx])
            partFeatures[BodyPartGroup.LEFT_ARM] = floatArrayOf(ls.first, ls.second, le.first, le.second, lw.first, lw.second)

            // 5. HEAD (8 floats: nose, left ear, right ear normalized + yaw/pitch estimate)
            val nose = norm(poseLandmarks[POSE_NOSE])
            val earR = norm(poseLandmarks[if (isFrontMirroredInput) POSE_LEFT_EAR else POSE_RIGHT_EAR])
            val earL = norm(poseLandmarks[if (isFrontMirroredInput) POSE_RIGHT_EAR else POSE_LEFT_EAR])
            val yawNorm = (faceState.headYawDeg / 45f).coerceIn(-1f, 1f)
            val pitchNorm = (faceState.headPitchDeg / 35f).coerceIn(-1f, 1f)
            partFeatures[BodyPartGroup.HEAD] = floatArrayOf(
                nose.first, nose.second,
                earR.first, earR.second,
                earL.first, earL.second,
                yawNorm, pitchNorm
            )

            // 6. SHOULDERS & TORSO (8 floats: right/left shoulder + right/left hip)
            val rh = norm(poseLandmarks[pRightHipIdx])
            val lh = norm(poseLandmarks[pLeftHipIdx])
            partFeatures[BodyPartGroup.SHOULDERS_TORSO] = floatArrayOf(
                rs.first, rs.second,
                ls.first, ls.second,
                rh.first, rh.second,
                lh.first, lh.second
            )

            // 7. LEGS (8 floats: right/left knee + right/left ankle)
            val rk = norm(poseLandmarks[pRightKneeIdx])
            val lk = norm(poseLandmarks[pLeftKneeIdx])
            val ra = norm(poseLandmarks[pRightAnkleIdx])
            val la = norm(poseLandmarks[pLeftAnkleIdx])
            partFeatures[BodyPartGroup.LEGS] = floatArrayOf(
                rk.first, rk.second,
                lk.first, lk.second,
                ra.first, ra.second,
                la.first, la.second
            )
        } else if (faceState.faceDetected && faceState.featureVector.size >= 16) {
            // Head tracking fallback from FaceLandmarker when pose isn't active
            val yawNorm = faceState.featureVector[13]
            val pitchNorm = faceState.featureVector[14]
            val rollNorm = faceState.featureVector[15]
            partFeatures[BodyPartGroup.HEAD] = floatArrayOf(0f, -0.35f, -0.15f, -0.35f, 0.15f, -0.35f, yawNorm, pitchNorm + rollNorm * 0.2f)
        }

        // 8. FACE EXPRESSION (13 floats: pure mirror-corrected blendshapes)
        if (faceState.faceDetected && faceState.featureVector.size >= 13) {
            partFeatures[BodyPartGroup.FACE_EXPRESSION] = faceState.featureVector.copyOfRange(0, 13)
        }

        // 9. FREE MOTION (67 floats: 64x48 luma frame diff centroid + energy + 8x8 grid)
        if (freeMotion != null && freeMotion.featureVector.size == FreeMotionAnalyzer.FEATURE_SIZE) {
            partFeatures[BodyPartGroup.FREE_MOTION] = freeMotion.featureVector
        }

        return BodyFrameData(
            poseLandmarks = poseLandmarks,
            faceContour = faceState.contourPoints,
            personLeftHand = personLeftHand,
            personRightHand = personRightHand,
            faceState = faceState,
            shoulderMidpoint = mid,
            shoulderWidth = shoulderWidth,
            hasPose = hasPose,
            partFeatures = partFeatures,
            freeMotionCentroid = freeMotion?.centroid,
            freeMotionGrid8x8 = freeMotion?.grid8x8 ?: FloatArray(0),
            freeMotionEnergy = freeMotion?.energy ?: 0f,
            timestampMs = timestampMs
        )
    }

    private fun buildHandPositionVector(
        hand: List<HandLandmarkPoint>,
        norm: (HandLandmarkPoint) -> Pair<Float, Float>
    ): FloatArray {
        val wrist = norm(hand[0])
        val midMcp = norm(hand[9])
        val idxTip = norm(hand[8])
        val thumbTip = norm(hand[4])
        return floatArrayOf(
            wrist.first, wrist.second,
            midMcp.first, midMcp.second,
            idxTip.first, idxTip.second,
            thumbTip.first, thumbTip.second
        )
    }

    private fun computeShoulderReference(
        pose: List<HandLandmarkPoint>,
        face: FaceLiveState,
        rightHand: List<HandLandmarkPoint>,
        leftHand: List<HandLandmarkPoint>
    ): Pair<HandLandmarkPoint, Float> {
        if (pose.size > POSE_RIGHT_SHOULDER) {
            val s1 = pose[POSE_LEFT_SHOULDER]
            val s2 = pose[POSE_RIGHT_SHOULDER]
            val mid = HandLandmarkPoint((s1.x + s2.x) * 0.5f, (s1.y + s2.y) * 0.5f)
            val width = hypot((s2.x - s1.x).toDouble(), (s2.y - s1.y).toDouble()).toFloat()
            if (width >= 0.06f) {
                return mid to width.coerceIn(0.08f, 0.95f)
            }
        }
        // Fallback if user is close to camera and shoulders are out of frame
        if (face.contourPoints.size >= 4) {
            var minX = 1f
            var maxX = 0f
            var minY = 1f
            var maxY = 0f
            for (pt in face.contourPoints) {
                if (pt.x < minX) minX = pt.x
                if (pt.x > maxX) maxX = pt.x
                if (pt.y < minY) minY = pt.y
                if (pt.y > maxY) maxY = pt.y
            }
            val faceW = (maxX - minX).coerceAtLeast(0.08f)
            val estMid = HandLandmarkPoint((minX + maxX) * 0.5f, (maxY + faceW * 0.65f).coerceAtMost(0.95f))
            return estMid to (faceW * 2.1f).coerceIn(0.14f, 0.95f)
        }
        val anyHand = rightHand.ifEmpty { leftHand }
        if (anyHand.size >= 21) {
            val palmScale = hypot(
                (anyHand[9].x - anyHand[0].x).toDouble(),
                (anyHand[9].y - anyHand[0].y).toDouble()
            ).toFloat().coerceAtLeast(0.05f)
            return HandLandmarkPoint(0.5f, 0.55f) to (palmScale * 2.8f).coerceIn(0.16f, 0.9f)
        }
        return HandLandmarkPoint(0.5f, 0.55f) to 0.32f
    }

    private fun extractFaceFromHolistic(
        landmarks: List<NormalizedLandmark>,
        blendshapes: List<Category>,
        posePoints: List<HandLandmarkPoint>,
        timestampMs: Long
    ): FaceLiveState {
        if (landmarks.isEmpty() && blendshapes.isEmpty()) {
            return FaceLiveState(faceDetected = false, timestampMs = timestampMs)
        }

        val map = HashMap<String, Float>(blendshapes.size)
        for (cat in blendshapes) {
            map[cat.categoryName()] = cat.score()
        }
        fun bs(name: String): Float = map[name] ?: 0f

        val personBlinkLeft = if (isFrontMirroredInput) bs("eyeBlinkRight") else bs("eyeBlinkLeft")
        val personBlinkRight = if (isFrontMirroredInput) bs("eyeBlinkLeft") else bs("eyeBlinkRight")
        val personSmileLeft = if (isFrontMirroredInput) bs("mouthSmileRight") else bs("mouthSmileLeft")
        val personSmileRight = if (isFrontMirroredInput) bs("mouthSmileLeft") else bs("mouthSmileRight")
        val personBrowOuterLeft = if (isFrontMirroredInput) bs("browOuterUpRight") else bs("browOuterUpLeft")
        val personBrowOuterRight = if (isFrontMirroredInput) bs("browOuterUpLeft") else bs("browOuterUpRight")
        val personJawLeft = if (isFrontMirroredInput) bs("jawRight") else bs("jawLeft")
        val personJawRight = if (isFrontMirroredInput) bs("jawLeft") else bs("jawRight")

        val jawOpen = bs("jawOpen")
        val smileAvg = (personSmileLeft + personSmileRight) * 0.5f
        val browRaise = maxOf(bs("browInnerUp"), (personBrowOuterLeft + personBrowOuterRight) * 0.5f)
        val kiss = maxOf(bs("mouthPucker"), bs("mouthFunnel") * 0.85f)
        val cheekPuff = bs("cheekPuff")
        val tongueOut = bs("tongueOut")
        val mouthFrown = (bs("mouthFrownLeft") + bs("mouthFrownRight")) * 0.5f
        val noseSneer = (bs("noseSneerLeft") + bs("noseSneerRight")) * 0.5f
        val eyeWide = (bs("eyeWideLeft") + bs("eyeWideRight")) * 0.5f

        // Estimate head yaw & pitch from face landmarks (nose tip 1, left cheek 234, right cheek 454, forehead 10, chin 152)
        var yawDeg = 0f
        var pitchDeg = 0f
        if (landmarks.size > 454) {
            val nose = landmarks[1]
            val cLeft = landmarks[234]
            val cRight = landmarks[454]
            val top = landmarks[10]
            val bottom = landmarks[152]
            val faceW = abs(cRight.x() - cLeft.x()).coerceAtLeast(0.05f)
            val faceH = abs(bottom.y() - top.y()).coerceAtLeast(0.05f)
            val midX = (cLeft.x() + cRight.x()) * 0.5f
            val midY = (top.y() + bottom.y()) * 0.5f
            val rawYaw = ((nose.x() - midX) / faceW) * 90f
            yawDeg = if (isFrontMirroredInput) -rawYaw else rawYaw
            pitchDeg = ((nose.y() - midY) / faceH) * 75f
        } else if (posePoints.size > POSE_RIGHT_EAR) {
            val nose = posePoints[POSE_NOSE]
            val earMidX = (posePoints[POSE_LEFT_EAR].x + posePoints[POSE_RIGHT_EAR].x) * 0.5f
            val earSpan = abs(posePoints[POSE_RIGHT_EAR].x - posePoints[POSE_LEFT_EAR].x).coerceAtLeast(0.04f)
            val rawYaw = ((nose.x - earMidX) / earSpan) * 70f
            yawDeg = if (isFrontMirroredInput) -rawYaw else rawYaw
        }

        // Track double blink
        val bothEyesClosed = personBlinkLeft > 0.56f && personBlinkRight > 0.56f
        if (bothEyesClosed && !wasBothBlinking) {
            wasBothBlinking = true
        } else if (!bothEyesClosed && wasBothBlinking) {
            wasBothBlinking = false
            if (timestampMs - lastBlinkCompletedMs in 90L..680L) {
                doubleBlinkWindowUntilMs = timestampMs + 420L
                lastBlinkCompletedMs = 0L
            } else {
                lastBlinkCompletedMs = timestampMs
            }
        }
        val isDoubleBlink = timestampMs <= doubleBlinkWindowUntilMs

        val (dominantTrigger, dominantScore) = classifyFaceTrigger(
            blinkLeft = personBlinkLeft,
            blinkRight = personBlinkRight,
            doubleBlink = isDoubleBlink,
            jawOpen = jawOpen,
            smile = smileAvg,
            browRaise = browRaise,
            kiss = kiss,
            cheekPuff = cheekPuff,
            tongueOut = tongueOut,
            yawDeg = yawDeg,
            pitchDeg = pitchDeg
        )

        val featureVector = floatArrayOf(
            personBlinkLeft.coerceIn(0f, 1f),
            personBlinkRight.coerceIn(0f, 1f),
            jawOpen.coerceIn(0f, 1f),
            smileAvg.coerceIn(0f, 1f),
            browRaise.coerceIn(0f, 1f),
            kiss.coerceIn(0f, 1f),
            cheekPuff.coerceIn(0f, 1f),
            tongueOut.coerceIn(0f, 1f),
            mouthFrown.coerceIn(0f, 1f),
            noseSneer.coerceIn(0f, 1f),
            eyeWide.coerceIn(0f, 1f),
            personJawLeft.coerceIn(0f, 1f),
            personJawRight.coerceIn(0f, 1f),
            (yawDeg / 45f).coerceIn(-1f, 1f),
            (pitchDeg / 35f).coerceIn(-1f, 1f),
            0f
        )

        val contour = ArrayList<HandLandmarkPoint>(FaceFeatureExtractor.FACE_CONTOUR_INDICES.size)
        for (idx in FaceFeatureExtractor.FACE_CONTOUR_INDICES) {
            val lm = landmarks.getOrNull(idx) ?: continue
            contour.add(HandLandmarkPoint(lm.x().coerceIn(0f, 1f), lm.y().coerceIn(0f, 1f)))
        }

        return FaceLiveState(
            faceDetected = true,
            dominantTrigger = dominantTrigger,
            dominantScore = dominantScore,
            featureVector = featureVector,
            contourPoints = contour,
            headYawDeg = yawDeg,
            headPitchDeg = pitchDeg,
            blinkLeft = personBlinkLeft,
            blinkRight = personBlinkRight,
            jawOpen = jawOpen,
            smile = smileAvg,
            browRaise = browRaise,
            kiss = kiss,
            cheekPuff = cheekPuff,
            tongueOut = tongueOut,
            timestampMs = timestampMs
        )
    }

    private fun classifyFaceTrigger(
        blinkLeft: Float,
        blinkRight: Float,
        doubleBlink: Boolean,
        jawOpen: Float,
        smile: Float,
        browRaise: Float,
        kiss: Float,
        cheekPuff: Float,
        tongueOut: Float,
        yawDeg: Float,
        pitchDeg: Float
    ): Pair<FaceTriggerKind?, Float> {
        if (doubleBlink) return FaceTriggerKind.DOUBLE_BLINK to 0.95f
        val candidates = mutableListOf<Pair<FaceTriggerKind, Float>>()
        if (tongueOut > 0.42f) candidates += FaceTriggerKind.TONGUE_OUT to tongueOut
        if (cheekPuff > 0.46f) candidates += FaceTriggerKind.CHEEK_PUFF to cheekPuff
        if (kiss > 0.56f) candidates += FaceTriggerKind.KISS to kiss
        if (jawOpen > 0.45f) candidates += FaceTriggerKind.MOUTH_OPEN to jawOpen
        if (browRaise > 0.50f) candidates += FaceTriggerKind.EYEBROW_RAISE to browRaise
        if (smile > 0.55f) candidates += FaceTriggerKind.SMILE to smile

        val winkDiff = blinkLeft - blinkRight
        if (blinkLeft > 0.55f && blinkRight < 0.28f && winkDiff > 0.30f) {
            candidates += FaceTriggerKind.WINK_LEFT to blinkLeft
        } else if (blinkRight > 0.55f && blinkLeft < 0.28f && -winkDiff > 0.30f) {
            candidates += FaceTriggerKind.WINK_RIGHT to blinkRight
        } else if (blinkLeft > 0.58f && blinkRight > 0.58f) {
            candidates += FaceTriggerKind.BLINK to ((blinkLeft + blinkRight) * 0.5f)
        }

        if (yawDeg < -18f) candidates += FaceTriggerKind.HEAD_TURN_LEFT to (abs(yawDeg) / 35f).coerceIn(0f, 1f)
        else if (yawDeg > 18f) candidates += FaceTriggerKind.HEAD_TURN_RIGHT to (abs(yawDeg) / 35f).coerceIn(0f, 1f)
        if (pitchDeg > 15f) candidates += FaceTriggerKind.HEAD_NOD to (pitchDeg / 30f).coerceIn(0f, 1f)

        val best = candidates.maxByOrNull { it.second }
        return if (best != null) best.first to best.second else null to 0f
    }
}
