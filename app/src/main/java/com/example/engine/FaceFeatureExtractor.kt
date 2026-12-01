package com.example.engine

import com.example.model.FaceLiveState
import com.example.model.FaceTriggerKind
import com.example.model.HandLandmarkPoint
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarkerResult
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2

/**
 * Extracts normalized numeric blendshape + head-pose features from MediaPipe FaceLandmarkerResult.
 * Handles front-camera horizontal mirroring so left/right eye winks and head turns
 * accurately belong to the user's anatomical left and right.
 */
class FaceFeatureExtractor(
    private val isFrontMirroredInput: Boolean = true
) {
    private var wasBothBlinking = false
    private var lastBlinkCompletedMs = 0L
    private var doubleBlinkWindowUntilMs = 0L

    companion object {
        // Key facial contour landmark indices for subtle minimalist face mesh overlay
        val FACE_CONTOUR_INDICES = intArrayOf(
            // Face oval subset
            10, 338, 297, 332, 284, 251, 389, 356, 454, 323, 361, 288,
            397, 365, 379, 378, 400, 377, 152, 148, 176, 149, 150, 136,
            172, 58, 132, 93, 234, 127, 162, 21, 54, 103, 67, 109,
            // Left & right eyebrows + eyes + lips key points
            33, 133, 159, 145, 362, 263, 386, 374,
            61, 291, 13, 14, 70, 105, 300, 334
        )
    }

    fun reset() {
        wasBothBlinking = false
        lastBlinkCompletedMs = 0L
        doubleBlinkWindowUntilMs = 0L
    }

    fun extract(result: FaceLandmarkerResult, timestampMs: Long): FaceLiveState {
        val landmarks = result.faceLandmarks().firstOrNull()
        if (landmarks.isNullOrEmpty()) {
            return FaceLiveState(faceDetected = false, timestampMs = timestampMs)
        }

        val blendshapesMap = mutableMapOf<String, Float>()
        val optBlendshapes = result.faceBlendshapes()
        if (optBlendshapes.isPresent && optBlendshapes.get().isNotEmpty()) {
            for (cat in optBlendshapes.get()[0]) {
                blendshapesMap[cat.categoryName()] = cat.score()
            }
        }

        fun bs(name: String): Float = blendshapesMap[name] ?: 0f

        // Because the front-camera bitmap is horizontally mirrored before inference,
        // MediaPipe's *Left and *Right blendshapes swap relative to the person's body.
        // Swap them back so Left = person's left eye/side, Right = person's right eye/side.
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

        // Extract head rotation (yaw, pitch, roll in degrees) from 4x4 facial transformation matrix
        var yawDeg = 0f
        var pitchDeg = 0f
        var rollDeg = 0f
        val optMatrix = result.facialTransformationMatrixes()
        if (optMatrix.isPresent && optMatrix.get().isNotEmpty()) {
            val m = optMatrix.get()[0]
            if (m.size >= 16) {
                // Column-major or row-major rotation submatrix extraction
                val r00 = m[0]
                val r10 = m[1]
                val r20 = m[2]
                val r21 = m[6]
                val r22 = m[10]
                val rawPitch = Math.toDegrees(atan2(r21.toDouble(), r22.toDouble())).toFloat()
                val rawYaw = Math.toDegrees(asin((-r20).coerceIn(-1f, 1f).toDouble())).toFloat()
                val rawRoll = Math.toDegrees(atan2(r10.toDouble(), r00.toDouble())).toFloat()

                // Flip yaw sign for mirrored front-camera input so +yaw = person turning right, -yaw = left
                yawDeg = if (isFrontMirroredInput) -rawYaw else rawYaw
                pitchDeg = rawPitch
                rollDeg = if (isFrontMirroredInput) -rawRoll else rawRoll
            }
        }

        // Track double blink timing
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
        val isDoubleBlinkActive = timestampMs <= doubleBlinkWindowUntilMs

        // Classify dominant face trigger for real-time feedback & preset capture
        val (dominantTrigger, dominantScore) = detectDominantTrigger(
            blinkLeft = personBlinkLeft,
            blinkRight = personBlinkRight,
            doubleBlink = isDoubleBlinkActive,
            jawOpen = jawOpen,
            smile = smileAvg,
            browRaise = browRaise,
            kiss = kiss,
            cheekPuff = cheekPuff,
            tongueOut = tongueOut,
            yawDeg = yawDeg,
            pitchDeg = pitchDeg
        )

        // Build compact 16-float normalized numeric feature vector (strictly numbers, zero pixels)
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
            (rollDeg / 45f).coerceIn(-1f, 1f)
        )

        val contourPoints = ArrayList<HandLandmarkPoint>(FACE_CONTOUR_INDICES.size)
        for (idx in FACE_CONTOUR_INDICES) {
            val lm = landmarks.getOrNull(idx) ?: continue
            contourPoints.add(HandLandmarkPoint(lm.x().coerceIn(0f, 1f), lm.y().coerceIn(0f, 1f)))
        }

        return FaceLiveState(
            faceDetected = true,
            dominantTrigger = dominantTrigger,
            dominantScore = dominantScore,
            featureVector = featureVector,
            contourPoints = contourPoints,
            headYawDeg = yawDeg,
            headPitchDeg = pitchDeg,
            headRollDeg = rollDeg,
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

    private fun detectDominantTrigger(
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

        // Wink vs Blink
        val winkDiff = blinkLeft - blinkRight
        if (blinkLeft > 0.55f && blinkRight < 0.28f && winkDiff > 0.30f) {
            candidates += FaceTriggerKind.WINK_LEFT to blinkLeft
        } else if (blinkRight > 0.55f && blinkLeft < 0.28f && -winkDiff > 0.30f) {
            candidates += FaceTriggerKind.WINK_RIGHT to blinkRight
        } else if (blinkLeft > 0.58f && blinkRight > 0.58f) {
            candidates += FaceTriggerKind.BLINK to ((blinkLeft + blinkRight) * 0.5f)
        }

        // Head pose turns & nod
        if (yawDeg < -18f) {
            candidates += FaceTriggerKind.HEAD_TURN_LEFT to (abs(yawDeg) / 35f).coerceIn(0f, 1f)
        } else if (yawDeg > 18f) {
            candidates += FaceTriggerKind.HEAD_TURN_RIGHT to (abs(yawDeg) / 35f).coerceIn(0f, 1f)
        }
        if (pitchDeg > 15f) {
            candidates += FaceTriggerKind.HEAD_NOD to (pitchDeg / 30f).coerceIn(0f, 1f)
        }

        val best = candidates.maxByOrNull { it.second }
        return if (best != null) best.first to best.second else null to 0f
    }
}
