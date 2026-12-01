package com.example.engine

import com.example.model.BodyFrameData
import com.example.model.BodyPartGroup
import com.example.model.CustomGesture
import com.example.model.CustomGestureModality
import com.example.model.FaceLiveState
import com.example.model.FaceTriggerKind
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Matches live normalized whole-body, face, hand, and free-motion numeric feature sequences
 * against user-saved CustomGestures over a ~2-second sliding window using:
 * - Sakoe-Chiba banded Dynamic Time Warping (DTW) for dynamic movements
 * - Static pose similarity for hold-a-pose gestures
 * - Horizontal mirroring when treatBothHandsSame is enabled
 * - Multi-frame stability gating and cooldown protection.
 */
class CustomGestureMatcher {

    private val partWindows = HashMap<BodyPartGroup, ArrayDeque<FloatArray>>()
    private val faceWindow = ArrayDeque<FloatArray>()
    private val handWindow = ArrayDeque<FloatArray>()

    private var candidateGestureId: String? = null
    private var stableMatches: Int = 0
    private var lastTriggerMs: Long = 0L

    companion object {
        private const val MAX_WINDOW_FRAMES = 30 // ~2.0 seconds at 15 FPS
        private const val SAKOE_CHIBA_BAND = 6
        private const val STATIC_RECENT_FRAMES = 5
    }

    fun reset() {
        partWindows.clear()
        faceWindow.clear()
        handWindow.clear()
        candidateGestureId = null
        stableMatches = 0
    }

    /**
     * Unified whole-body + face + hand + free-motion matcher operating on BodyFrameData.
     */
    fun matchBodyFrame(
        frame: BodyFrameData,
        customGestures: List<CustomGesture>,
        globalSensitivity: Float,
        cooldownMs: Long
    ): CustomGesture? {
        val timestampMs = frame.timestampMs

        // Push current frame numeric vectors into each present body part's ~2s sliding window
        for ((part, vec) in frame.partFeatures) {
            if (vec.isEmpty()) continue
            val window = partWindows.getOrPut(part) { ArrayDeque() }
            window.addLast(vec)
            while (window.size > MAX_WINDOW_FRAMES) {
                window.removeFirst()
            }
        }
        // Clear windows for parts that are no longer tracked in this frame (except free motion)
        for (part in BodyPartGroup.entries) {
            if (part != BodyPartGroup.FREE_MOTION && part !in frame.partFeatures) {
                partWindows[part]?.clear()
            }
        }

        val enabled = customGestures.filter { it.enabled }
        if (enabled.isEmpty()) return null
        if (timestampMs - lastTriggerMs < cooldownMs) return null

        var bestGesture: CustomGesture? = null
        var bestDist = Float.MAX_VALUE

        for (gesture in enabled) {
            val effSensitivity = ((gesture.sensitivity + globalSensitivity) * 0.5f).coerceIn(0.1f, 1.0f)

            // 1) Multi-part body / hand / face / free-motion gestures with partTemplates
            if (gesture.partTemplates.isNotEmpty()) {
                val activeParts = gesture.activeParts.ifEmpty { gesture.partTemplates.keys }
                val dist = scoreMultiPartGesture(gesture, activeParts, frame, effSensitivity)
                val threshold = thresholdForGesture(gesture, activeParts, effSensitivity)
                if (dist <= threshold && dist < bestDist) {
                    bestDist = dist
                    bestGesture = gesture
                }
                continue
            }

            // 2) Legacy FACE / HAND gestures created before whole-body upgrade
            if (gesture.modality == CustomGestureModality.FACE && frame.faceState.faceDetected) {
                if (gesture.faceTriggerKind != null &&
                    gesture.faceTriggerKind != FaceTriggerKind.CUSTOM_FREEFORM &&
                    frame.faceState.dominantTrigger == gesture.faceTriggerKind
                ) {
                    val reqConf = (0.72f - effSensitivity * 0.30f).coerceIn(0.38f, 0.72f)
                    if (frame.faceState.dominantScore >= reqConf) {
                        val synthetic = (1f - frame.faceState.dominantScore) * 0.40f
                        if (synthetic < bestDist) {
                            bestDist = synthetic
                            bestGesture = gesture
                        }
                        continue
                    }
                }
                val liveSeq = partWindows[BodyPartGroup.FACE_EXPRESSION]?.toList().orEmpty()
                if (gesture.templates.isNotEmpty() && liveSeq.size >= 4) {
                    val threshold = (0.16f + effSensitivity * 0.24f).coerceIn(0.14f, 0.42f)
                    val d = bestTemplateDtwDistance(liveSeq, gesture.templates)
                    if (d <= threshold && d < bestDist) {
                        bestDist = d
                        bestGesture = gesture
                    }
                }
            } else if (gesture.modality == CustomGestureModality.HAND) {
                val liveSeq = partWindows[BodyPartGroup.FINGERS]?.toList().orEmpty()
                if (gesture.templates.isNotEmpty() && liveSeq.size >= 4) {
                    val threshold = (0.18f + effSensitivity * 0.26f).coerceIn(0.16f, 0.46f)
                    val d = bestTemplateDtwDistance(liveSeq, gesture.templates)
                    if (d <= threshold && d < bestDist) {
                        bestDist = d
                        bestGesture = gesture
                    }
                }
            }
        }

        return applyStabilityGate(bestGesture, globalSensitivity, timestampMs)
    }

    private fun scoreMultiPartGesture(
        gesture: CustomGesture,
        activeParts: Set<BodyPartGroup>,
        frame: BodyFrameData,
        effSensitivity: Float
    ): Float {
        // Guard free-motion gestures against firing when the camera scene is still
        if (BodyPartGroup.FREE_MOTION in activeParts && frame.freeMotionEnergy < 0.14f) {
            return Float.MAX_VALUE
        }

        // Fast blendshape boost when gesture is solely a known FaceTriggerKind
        if (activeParts.size == 1 &&
            BodyPartGroup.FACE_EXPRESSION in activeParts &&
            gesture.faceTriggerKind != null &&
            gesture.faceTriggerKind != FaceTriggerKind.CUSTOM_FREEFORM &&
            frame.faceState.faceDetected &&
            frame.faceState.dominantTrigger == gesture.faceTriggerKind
        ) {
            val reqConf = (0.72f - effSensitivity * 0.30f).coerceIn(0.38f, 0.72f)
            if (frame.faceState.dominantScore >= reqConf) {
                return (1f - frame.faceState.dominantScore) * 0.35f
            }
        }

        var sumDist = 0f
        var matchedParts = 0

        for (part in activeParts) {
            val templates = gesture.partTemplates[part]
            if (templates.isNullOrEmpty()) continue

            val directDist = scoreSinglePart(part, templates, gesture.isStaticPose, mirrorLive = false)
            var partDist = directDist

            // Option: treat both hands as the same (horizontally mirror opposite hand/arm)
            if (gesture.treatBothHandsSame) {
                val opposite = BodyFeatureExtractor.oppositeSide(part)
                if (opposite != null) {
                    val oppDist = scoreSinglePart(opposite, templates, gesture.isStaticPose, mirrorLive = true)
                    if (oppDist < partDist) partDist = oppDist
                }
            }

            if (!partDist.isFinite() || partDist >= Float.MAX_VALUE / 2f) {
                return Float.MAX_VALUE
            }
            sumDist += partDist
            matchedParts++
        }

        return if (matchedParts > 0) sumDist / matchedParts else Float.MAX_VALUE
    }

    private fun scoreSinglePart(
        sourcePart: BodyPartGroup,
        templates: List<List<FloatArray>>,
        isStaticPose: Boolean,
        mirrorLive: Boolean
    ): Float {
        val rawWindow = partWindows[sourcePart] ?: return Float.MAX_VALUE
        val minFrames = if (isStaticPose) STATIC_RECENT_FRAMES else 4
        if (rawWindow.size < minFrames) return Float.MAX_VALUE

        val liveSeq = if (mirrorLive) {
            rawWindow.map { BodyFeatureExtractor.mirrorHorizontalFeature(sourcePart, it) }
        } else {
            rawWindow.toList()
        }

        return if (isStaticPose) {
            val recentAvg = averageVector(liveSeq.takeLast(STATIC_RECENT_FRAMES))
            var minPoseDist = Float.MAX_VALUE
            for (tpl in templates) {
                if (tpl.isEmpty()) continue
                val tplAvg = averageVector(tpl)
                val d = rmsVectorDistance(recentAvg, tplAvg)
                if (d < minPoseDist) minPoseDist = d
            }
            minPoseDist
        } else {
            bestTemplateDtwDistance(liveSeq, templates)
        }
    }

    private fun thresholdForGesture(
        gesture: CustomGesture,
        activeParts: Set<BodyPartGroup>,
        effSensitivity: Float
    ): Float {
        return when {
            BodyPartGroup.FREE_MOTION in activeParts -> (0.18f + effSensitivity * 0.22f).coerceIn(0.16f, 0.42f)
            gesture.isStaticPose -> (0.10f + effSensitivity * 0.16f).coerceIn(0.09f, 0.28f)
            else -> (0.14f + effSensitivity * 0.22f).coerceIn(0.12f, 0.38f)
        }
    }

    // Legacy face matcher kept for backward compatibility and LabScreen/unit tests
    fun matchFace(
        faceState: FaceLiveState,
        customGestures: List<CustomGesture>,
        globalSensitivity: Float,
        cooldownMs: Long,
        timestampMs: Long
    ): CustomGesture? {
        if (!faceState.faceDetected || faceState.featureVector.isEmpty()) {
            faceWindow.clear()
            return null
        }

        faceWindow.addLast(faceState.featureVector)
        while (faceWindow.size > MAX_WINDOW_FRAMES) {
            faceWindow.removeFirst()
        }

        val enabledFaceGestures = customGestures.filter {
            it.enabled && it.modality == CustomGestureModality.FACE
        }
        if (enabledFaceGestures.isEmpty()) return null
        if (timestampMs - lastTriggerMs < cooldownMs) return null

        val liveSeq = faceWindow.toList()
        var bestGesture: CustomGesture? = null
        var bestScore = Float.MAX_VALUE

        for (gesture in enabledFaceGestures) {
            val effSensitivity = ((gesture.sensitivity + globalSensitivity) * 0.5f).coerceIn(0.1f, 1.0f)

            if (gesture.faceTriggerKind != null &&
                gesture.faceTriggerKind != FaceTriggerKind.CUSTOM_FREEFORM &&
                faceState.dominantTrigger == gesture.faceTriggerKind
            ) {
                val requiredConf = (0.72f - effSensitivity * 0.30f).coerceIn(0.38f, 0.72f)
                if (faceState.dominantScore >= requiredConf) {
                    val syntheticDist = (1f - faceState.dominantScore) * 0.45f
                    if (syntheticDist < bestScore) {
                        bestScore = syntheticDist
                        bestGesture = gesture
                    }
                    continue
                }
            }

            if (gesture.templates.isNotEmpty() && liveSeq.size >= 4) {
                val threshold = (0.16f + effSensitivity * 0.24f).coerceIn(0.14f, 0.42f)
                val dist = bestTemplateDtwDistance(liveSeq, gesture.templates)
                if (dist <= threshold && dist < bestScore) {
                    bestScore = dist
                    bestGesture = gesture
                }
            }
        }

        return applyStabilityGate(bestGesture, globalSensitivity, timestampMs)
    }

    // Legacy hand matcher kept for backward compatibility
    fun matchHand(
        handFeatureVector: FloatArray,
        customGestures: List<CustomGesture>,
        globalSensitivity: Float,
        cooldownMs: Long,
        timestampMs: Long
    ): CustomGesture? {
        if (handFeatureVector.isEmpty()) {
            handWindow.clear()
            return null
        }

        handWindow.addLast(handFeatureVector)
        while (handWindow.size > MAX_WINDOW_FRAMES) {
            handWindow.removeFirst()
        }

        val enabledHandGestures = customGestures.filter {
            it.enabled && it.modality == CustomGestureModality.HAND && it.templates.isNotEmpty()
        }
        if (enabledHandGestures.isEmpty()) return null
        if (timestampMs - lastTriggerMs < cooldownMs) return null

        val liveSeq = handWindow.toList()
        if (liveSeq.size < 4) return null

        var bestGesture: CustomGesture? = null
        var bestDist = Float.MAX_VALUE

        for (gesture in enabledHandGestures) {
            val effSensitivity = ((gesture.sensitivity + globalSensitivity) * 0.5f).coerceIn(0.1f, 1.0f)
            val threshold = (0.18f + effSensitivity * 0.26f).coerceIn(0.16f, 0.46f)
            val dist = bestTemplateDtwDistance(liveSeq, gesture.templates)
            if (dist <= threshold && dist < bestDist) {
                bestDist = dist
                bestGesture = gesture
            }
        }

        return applyStabilityGate(bestGesture, globalSensitivity, timestampMs)
    }

    private fun applyStabilityGate(
        matched: CustomGesture?,
        sensitivity: Float,
        timestampMs: Long
    ): CustomGesture? {
        if (matched == null) {
            candidateGestureId = null
            stableMatches = 0
            return null
        }

        val requiredFrames = when {
            matched.faceTriggerKind == FaceTriggerKind.DOUBLE_BLINK -> 1
            matched.isStaticPose -> (6 - (sensitivity * 3f).toInt()).coerceIn(3, 5)
            else -> (5 - (sensitivity * 3f).toInt()).coerceIn(2, 4)
        }

        if (candidateGestureId == matched.id) {
            stableMatches++
        } else {
            candidateGestureId = matched.id
            stableMatches = 1
        }

        return if (stableMatches >= requiredFrames) {
            lastTriggerMs = timestampMs
            candidateGestureId = null
            stableMatches = 0
            matched
        } else {
            null
        }
    }

    fun bestTemplateDtwDistance(
        liveWindow: List<FloatArray>,
        templates: List<List<FloatArray>>
    ): Float {
        var minDist = Float.MAX_VALUE
        for (template in templates) {
            if (template.isEmpty()) continue
            val tailLen = template.size.coerceIn(4, liveWindow.size)
            val subWindow = liveWindow.subList(liveWindow.size - tailLen, liveWindow.size)
            val d = dtwDistance(subWindow, template)
            if (d < minDist) minDist = d
        }
        return minDist
    }

    fun dtwDistance(seqA: List<FloatArray>, seqB: List<FloatArray>): Float {
        val n = seqA.size
        val m = seqB.size
        if (n == 0 || m == 0) return Float.MAX_VALUE

        val band = maxOf(SAKOE_CHIBA_BAND, abs(n - m) + 2)
        val dp = Array(n + 1) { FloatArray(m + 1) { Float.POSITIVE_INFINITY } }
        dp[0][0] = 0f

        for (i in 1..n) {
            val jStart = maxOf(1, i - band)
            val jEnd = minOf(m, i + band)
            for (j in jStart..jEnd) {
                val cost = rmsVectorDistance(seqA[i - 1], seqB[j - 1])
                val prev = min(dp[i - 1][j], min(dp[i][j - 1], dp[i - 1][j - 1]))
                dp[i][j] = cost + prev
            }
        }
        val total = dp[n][m]
        if (!total.isFinite()) return Float.MAX_VALUE
        return total / (n + m)
    }

    fun rmsVectorDistance(a: FloatArray, b: FloatArray): Float {
        val len = min(a.size, b.size)
        if (len == 0) return Float.MAX_VALUE
        var sumSq = 0f
        for (i in 0 until len) {
            val diff = a[i] - b[i]
            sumSq += diff * diff
        }
        return sqrt(sumSq / len)
    }

    private fun averageVector(seq: List<FloatArray>): FloatArray {
        val len = seq.first().size
        val out = FloatArray(len)
        for (f in seq) {
            val n = min(len, f.size)
            for (i in 0 until n) out[i] += f[i]
        }
        for (i in 0 until len) out[i] /= seq.size.toFloat()
        return out
    }
}

/**
 * Legacy helper retained for compatibility with existing unit tests.
 */
data class CapturedMovement(
    val modality: CustomGestureModality,
    val faceTriggerKind: FaceTriggerKind?,
    val sequence: List<FloatArray>
)

class LiveMotionCaptureDetector {
    private val recentFace = ArrayDeque<FloatArray>()
    private val recentHand = ArrayDeque<FloatArray>()
    private var lastCaptureMs = 0L

    companion object {
        private const val SEQUENCE_LEN = 12
        private const val MIN_CAPTURE_GAP_MS = 1100L
    }

    fun reset() {
        recentFace.clear()
        recentHand.clear()
        lastCaptureMs = 0L
    }

    fun onFrame(
        faceState: FaceLiveState,
        handFeatures: FloatArray,
        timestampMs: Long,
        preferredModality: CustomGestureModality? = null
    ): CapturedMovement? {
        if (faceState.faceDetected && faceState.featureVector.isNotEmpty()) {
            recentFace.addLast(faceState.featureVector.copyOf())
            while (recentFace.size > SEQUENCE_LEN) recentFace.removeFirst()
        }
        if (handFeatures.isNotEmpty()) {
            recentHand.addLast(handFeatures.copyOf())
            while (recentHand.size > SEQUENCE_LEN) recentHand.removeFirst()
        }

        if (timestampMs - lastCaptureMs < MIN_CAPTURE_GAP_MS) return null

        if (preferredModality != CustomGestureModality.FACE && recentHand.size >= 6) {
            val energy = sequenceMotionEnergy(recentHand)
            if (energy > 0.14f) {
                lastCaptureMs = timestampMs
                return CapturedMovement(
                    modality = CustomGestureModality.HAND,
                    faceTriggerKind = null,
                    sequence = recentHand.map { it.copyOf() }
                )
            }
        }

        if (preferredModality != CustomGestureModality.HAND && faceState.faceDetected && recentFace.size >= 5) {
            val trigger = faceState.dominantTrigger
            val energy = sequenceMotionEnergy(recentFace)
            if ((trigger != null && faceState.dominantScore >= 0.52f) || energy > 0.11f) {
                lastCaptureMs = timestampMs
                return CapturedMovement(
                    modality = CustomGestureModality.FACE,
                    faceTriggerKind = trigger ?: FaceTriggerKind.CUSTOM_FREEFORM,
                    sequence = recentFace.map { it.copyOf() }
                )
            }
        }

        return null
    }

    private fun sequenceMotionEnergy(window: ArrayDeque<FloatArray>): Float {
        if (window.size < 4) return 0f
        val first = window.first()
        var maxDist = 0f
        for (frame in window) {
            val len = min(first.size, frame.size)
            if (len == 0) continue
            var sumSq = 0f
            for (i in 0 until len) {
                val d = frame[i] - first[i]
                sumSq += d * d
            }
            val rms = sqrt(sumSq / len)
            if (rms > maxDist) maxDist = rms
        }
        return maxDist
    }
}
