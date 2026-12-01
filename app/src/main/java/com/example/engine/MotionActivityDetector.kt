package com.example.engine

import com.example.model.BodyFrameData
import com.example.model.BodyPartGroup
import com.example.model.CustomGesture
import com.example.model.CustomGestureModality
import com.example.model.FaceTriggerKind
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Snapshot of an automatically detected real movement (or held pose) during recording.
 */
data class DetectedBodyMovement(
    val activeParts: Set<BodyPartGroup>,
    val primaryPart: BodyPartGroup,
    val faceTriggerKind: FaceTriggerKind?,
    val isStaticPose: Boolean,
    val partSequences: Map<BodyPartGroup, List<FloatArray>>,
    val partEnergies: Map<BodyPartGroup, Float>
)

data class ConsistencyReport(
    val scorePercent: Int,
    val isTooInconsistent: Boolean,
    val similarExistingGesture: CustomGesture?
)

/**
 * Watches full-body Holistic frames during Create Gesture recording:
 * 1) Computes live glow intensity (0..1) for every BodyPartGroup so moving parts glow on the skeleton.
 * 2) Detects automatically WHICH body part(s) moved (landmark displacement / shoulderWidth)
 *    or held a distinct pose, selecting groups above a relative threshold of the strongest mover.
 * 3) Falls back to FREE_MOTION (64x48 luma frame diff) if nothing tracked moved (e.g. bottle/paper).
 * 4) Evaluates 3-repeat consistency score and warns if too similar to an existing saved gesture.
 */
class MotionActivityDetector {

    private val frameWindow = ArrayDeque<BodyFrameData>()
    private var baselineFrame: BodyFrameData? = null
    private var lastCaptureMs: Long = 0L
    private var staticHoldCount: Int = 0
    private var lastStaticPart: BodyPartGroup? = null

    private val smoothedGlow = HashMap<BodyPartGroup, Float>()

    companion object {
        private const val WINDOW_FRAMES = 20 // ~1.3 seconds at 15 FPS
        private const val MIN_CAPTURE_GAP_MS = 1250L
        private const val RELATIVE_PART_RATIO = 0.44f
        private const val FREE_MOTION_ENERGY_THRESHOLD = 0.22f
    }

    fun reset() {
        frameWindow.clear()
        baselineFrame = null
        lastCaptureMs = 0L
        staticHoldCount = 0
        lastStaticPart = null
        smoothedGlow.clear()
    }

    fun updateBaseline(frame: BodyFrameData) {
        baselineFrame = frame
    }

    /**
     * Feeds a live BodyFrameData and returns:
     * - liveGlow: normalized 0..1 glow per BodyPartGroup for live skeleton rendering
     * - detectedMovement: non-null when a clear movement or held pose is captured
     */
    fun onFrame(
        frame: BodyFrameData,
        restrictedParts: Set<BodyPartGroup>? = null
    ): Pair<Map<BodyPartGroup, Float>, DetectedBodyMovement?> {
        val prev = frameWindow.lastOrNull()
        frameWindow.addLast(frame)
        while (frameWindow.size > WINDOW_FRAMES) {
            frameWindow.removeFirst()
        }
        if (baselineFrame == null && frameWindow.size == 4) {
            baselineFrame = frame
        }

        // 1) Update instantaneous glow intensities per BodyPartGroup
        val instant = computeInstantGlow(prev, frame)
        for (part in BodyPartGroup.entries) {
            val prevGlow = smoothedGlow[part] ?: 0f
            val target = instant[part] ?: 0f
            smoothedGlow[part] = (prevGlow * 0.58f + target * 0.42f).coerceIn(0f, 1f)
        }
        val glowSnapshot = HashMap(smoothedGlow)

        if (frameWindow.size < 6 || frame.timestampMs - lastCaptureMs < MIN_CAPTURE_GAP_MS) {
            return glowSnapshot to null
        }

        // 2) Compute cumulative normalized motion energy over the recording window for each tracked group
        val trackedParts = BodyPartGroup.entries.filter { it != BodyPartGroup.FREE_MOTION }
        val candidateParts = if (!restrictedParts.isNullOrEmpty()) {
            trackedParts.filter { it in restrictedParts }
        } else {
            trackedParts
        }

        val energies = LinkedHashMap<BodyPartGroup, Float>()
        for (part in candidateParts) {
            energies[part] = computeGroupMotionEnergy(part, frameWindow)
        }

        // Boost face expression energy when a clear blendshape trigger fires
        val faceTrigger = frame.faceState.dominantTrigger
        if (BodyPartGroup.FACE_EXPRESSION in candidateParts &&
            faceTrigger != null &&
            frame.faceState.dominantScore >= 0.54f
        ) {
            val boosted = maxOf(energies[BodyPartGroup.FACE_EXPRESSION] ?: 0f, frame.faceState.dominantScore * 0.45f)
            energies[BodyPartGroup.FACE_EXPRESSION] = boosted
        }

        val strongestTracked = energies.entries.maxByOrNull { it.value }
        val maxEnergy = strongestTracked?.value ?: 0f

        // Dynamic movement threshold
        val minDynamicThreshold = if (strongestTracked?.key == BodyPartGroup.FACE_EXPRESSION) 0.14f else 0.12f
        if (strongestTracked != null && maxEnergy >= minDynamicThreshold) {
            val cutoff = maxOf(minDynamicThreshold * 0.78f, maxEnergy * RELATIVE_PART_RATIO)
            val active = if (!restrictedParts.isNullOrEmpty()) {
                restrictedParts.filter { it != BodyPartGroup.FREE_MOTION }.toSet().ifEmpty { setOf(strongestTracked.key) }
            } else {
                energies.filterValues { it >= cutoff }.keys.toSet().ifEmpty { setOf(strongestTracked.key) }
            }
            val sequences = extractPartSequences(active, frameWindow)
            if (sequences.isNotEmpty()) {
                lastCaptureMs = frame.timestampMs
                staticHoldCount = 0
                return glowSnapshot to DetectedBodyMovement(
                    activeParts = active,
                    primaryPart = strongestTracked.key,
                    faceTriggerKind = if (BodyPartGroup.FACE_EXPRESSION in active) faceTrigger else null,
                    isStaticPose = false,
                    partSequences = sequences,
                    partEnergies = energies
                )
            }
        }

        // 3) Check hold-a-pose (static pose away from neutral baseline with low instantaneous velocity)
        val base = baselineFrame
        if (base != null && maxEnergy < 0.09f) {
            var bestStaticPart: BodyPartGroup? = null
            var bestPoseOffset = 0f
            for (part in candidateParts) {
                val curVec = frame.partFeatures[part] ?: continue
                val baseVec = base.partFeatures[part] ?: continue
                val offset = rmsDistance(curVec, baseVec)
                val threshold = if (part == BodyPartGroup.FACE_EXPRESSION) 0.22f else 0.18f
                if (offset > threshold && offset > bestPoseOffset) {
                    bestPoseOffset = offset
                    bestStaticPart = part
                }
            }
            if (bestStaticPart != null) {
                if (bestStaticPart == lastStaticPart) staticHoldCount++ else {
                    lastStaticPart = bestStaticPart
                    staticHoldCount = 1
                }
                if (staticHoldCount >= 8) {
                    val active = if (!restrictedParts.isNullOrEmpty()) {
                        restrictedParts
                    } else {
                        setOf(bestStaticPart)
                    }
                    val sequences = extractPartSequences(active, frameWindow.takeLast(8))
                    if (sequences.isNotEmpty()) {
                        lastCaptureMs = frame.timestampMs
                        staticHoldCount = 0
                        return glowSnapshot to DetectedBodyMovement(
                            activeParts = active,
                            primaryPart = bestStaticPart,
                            faceTriggerKind = if (BodyPartGroup.FACE_EXPRESSION in active) faceTrigger else null,
                            isStaticPose = true,
                            partSequences = sequences,
                            partEnergies = mapOf(bestStaticPart to bestPoseOffset)
                        )
                    }
                }
            } else {
                staticHoldCount = 0
                lastStaticPart = null
            }
        }

        // 4) Free-motion fallback (when no tracked body group moved, e.g. bottle or paper moved in front of camera)
        val allowFreeMotion = restrictedParts.isNullOrEmpty() || BodyPartGroup.FREE_MOTION in restrictedParts
        if (allowFreeMotion) {
            val recentFreeEnergies = frameWindow.takeLast(8).map { it.freeMotionEnergy }
            val avgFreeEnergy = if (recentFreeEnergies.isNotEmpty()) recentFreeEnergies.average().toFloat() else 0f
            val peakFreeEnergy = recentFreeEnergies.maxOrNull() ?: 0f
            if (avgFreeEnergy >= FREE_MOTION_ENERGY_THRESHOLD || peakFreeEnergy >= 0.36f) {
                val freeSeq = extractPartSequences(setOf(BodyPartGroup.FREE_MOTION), frameWindow.takeLast(12))
                if (freeSeq.isNotEmpty()) {
                    lastCaptureMs = frame.timestampMs
                    return glowSnapshot to DetectedBodyMovement(
                        activeParts = setOf(BodyPartGroup.FREE_MOTION),
                        primaryPart = BodyPartGroup.FREE_MOTION,
                        faceTriggerKind = null,
                        isStaticPose = false,
                        partSequences = freeSeq,
                        partEnergies = mapOf(BodyPartGroup.FREE_MOTION to peakFreeEnergy)
                    )
                }
            }
        }

        return glowSnapshot to null
    }

    /**
     * Captures the current window immediately for manual repeat button fallback.
     */
    fun captureSnapshotForParts(activeParts: Set<BodyPartGroup>): Map<BodyPartGroup, List<FloatArray>> {
        val slice = frameWindow.takeLast(12)
        return extractPartSequences(activeParts, slice)
    }

    private fun computeInstantGlow(prev: BodyFrameData?, curr: BodyFrameData): Map<BodyPartGroup, Float> {
        val out = HashMap<BodyPartGroup, Float>()
        if (prev == null) return out
        for (part in BodyPartGroup.entries) {
            if (part == BodyPartGroup.FREE_MOTION) {
                out[part] = (curr.freeMotionEnergy * 1.4f).coerceIn(0f, 1f)
                continue
            }
            val a = prev.partFeatures[part]
            val b = curr.partFeatures[part]
            if (a != null && b != null && a.isNotEmpty() && b.isNotEmpty()) {
                val delta = rmsDistance(a, b)
                val gain = when (part) {
                    BodyPartGroup.FACE_EXPRESSION -> 7.5f
                    BodyPartGroup.FINGERS -> 6.5f
                    else -> 9.0f
                }
                out[part] = ((delta - 0.015f) * gain).coerceIn(0f, 1f)
            }
        }
        return out
    }

    /**
     * Computes motion energy of a BodyPartGroup over the recording window:
     * combines path displacement & range of motion (already normalized by shoulder width).
     */
    fun computeGroupMotionEnergy(part: BodyPartGroup, window: Collection<BodyFrameData>): Float {
        val seq = window.mapNotNull { it.partFeatures[part] }.filter { it.isNotEmpty() }
        if (seq.size < 4) return 0f

        val first = seq.first()
        var maxRange = 0f
        var pathLen = 0f
        var prev = first
        for (i in 1 until seq.size) {
            val cur = seq[i]
            val rangeFromStart = rmsDistance(first, cur)
            if (rangeFromStart > maxRange) maxRange = rangeFromStart
            val step = rmsDistance(prev, cur)
            if (step > 0.012f) pathLen += step
            prev = cur
        }
        val avgStep = pathLen / (seq.size - 1)
        // Combine max excursion from starting pose + sustained velocity
        return (maxRange * 0.72f + avgStep * 1.6f)
    }

    private fun extractPartSequences(
        parts: Set<BodyPartGroup>,
        frames: Collection<BodyFrameData>
    ): Map<BodyPartGroup, List<FloatArray>> {
        val map = LinkedHashMap<BodyPartGroup, List<FloatArray>>()
        for (part in parts) {
            val seq = frames.mapNotNull { it.partFeatures[part]?.copyOf() }.filter { it.isNotEmpty() }
            if (seq.isNotEmpty()) {
                map[part] = seq
            }
        }
        return map
    }

    /**
     * Evaluates consistency across the 3 recorded samples (0..100%) and checks similarity
     * against existing saved gestures to warn the user of potential conflicts.
     */
    fun evaluateConsistencyAndConflicts(
        activeParts: Set<BodyPartGroup>,
        samples: List<Map<BodyPartGroup, List<FloatArray>>>,
        isStaticPose: Boolean,
        existingGestures: List<CustomGesture>,
        matcher: CustomGestureMatcher = CustomGestureMatcher()
    ): ConsistencyReport {
        if (samples.size < 2 || activeParts.isEmpty()) {
            return ConsistencyReport(scorePercent = 100, isTooInconsistent = false, similarExistingGesture = null)
        }

        // Compute mean pairwise distance across samples for active parts
        var pairSum = 0f
        var pairCount = 0
        for (i in 0 until samples.size) {
            for (j in i + 1 until samples.size) {
                val dist = multiPartSequenceDistance(
                    parts = activeParts,
                    seqMapA = samples[i],
                    seqMapB = samples[j],
                    isStaticPose = isStaticPose,
                    matcher = matcher
                )
                if (dist.isFinite() && dist < Float.MAX_VALUE / 2f) {
                    pairSum += dist
                    pairCount++
                }
            }
        }
        val meanPairDist = if (pairCount > 0) pairSum / pairCount else 0f
        // Map distance (0.0 -> 100%, 0.45+ -> 10%)
        val scorePercent = (100f - meanPairDist * 210f).toInt().coerceIn(10, 100)
        val tooInconsistent = scorePercent < 55

        // Check similarity against existing enabled gestures
        var closestExisting: CustomGesture? = null
        var closestDist = Float.MAX_VALUE
        for (existing in existingGestures) {
            val existingParts = existing.effectiveParts()
            val overlap = activeParts.intersect(existingParts)
            if (overlap.isEmpty()) continue

            val existingTemplates = buildExistingSampleMaps(existing)
            if (existingTemplates.isEmpty()) continue

            var minCrossDist = Float.MAX_VALUE
            for (newSample in samples) {
                for (oldSample in existingTemplates) {
                    val d = multiPartSequenceDistance(
                        parts = overlap,
                        seqMapA = newSample,
                        seqMapB = oldSample,
                        isStaticPose = isStaticPose && existing.isStaticPose,
                        matcher = matcher
                    )
                    if (d < minCrossDist) minCrossDist = d
                }
            }
            if (minCrossDist < closestDist) {
                closestDist = minCrossDist
                closestExisting = existing
            }
        }

        val conflictThreshold = 0.14f
        val conflict = if (closestDist <= conflictThreshold) closestExisting else null

        return ConsistencyReport(
            scorePercent = scorePercent,
            isTooInconsistent = tooInconsistent,
            similarExistingGesture = conflict
        )
    }

    private fun buildExistingSampleMaps(gesture: CustomGesture): List<Map<BodyPartGroup, List<FloatArray>>> {
        if (gesture.partTemplates.isNotEmpty()) {
            val sampleCount = gesture.partTemplates.values.maxOfOrNull { it.size } ?: 0
            return (0 until sampleCount).map { idx ->
                val map = LinkedHashMap<BodyPartGroup, List<FloatArray>>()
                for ((part, list) in gesture.partTemplates) {
                    val seq = list.getOrNull(idx)
                    if (!seq.isNullOrEmpty()) map[part] = seq
                }
                map
            }
        }
        // Legacy templates fallback
        val legacyPart = when (gesture.modality) {
            CustomGestureModality.FACE -> BodyPartGroup.FACE_EXPRESSION
            CustomGestureModality.HAND -> BodyPartGroup.FINGERS
            CustomGestureModality.FREE_MOTION -> BodyPartGroup.FREE_MOTION
            CustomGestureModality.BODY -> BodyPartGroup.SHOULDERS_TORSO
        }
        return gesture.templates.map { seq -> mapOf(legacyPart to seq) }
    }

    private fun multiPartSequenceDistance(
        parts: Set<BodyPartGroup>,
        seqMapA: Map<BodyPartGroup, List<FloatArray>>,
        seqMapB: Map<BodyPartGroup, List<FloatArray>>,
        isStaticPose: Boolean,
        matcher: CustomGestureMatcher
    ): Float {
        var total = 0f
        var count = 0
        for (part in parts) {
            val a = seqMapA[part] ?: continue
            val b = seqMapB[part] ?: continue
            if (a.isEmpty() || b.isEmpty()) continue
            val d = if (isStaticPose) {
                matcher.rmsVectorDistance(averageVector(a), averageVector(b))
            } else {
                matcher.dtwDistance(a, b)
            }
            if (d.isFinite() && d < Float.MAX_VALUE / 2f) {
                total += d
                count++
            }
        }
        return if (count > 0) total / count else Float.MAX_VALUE
    }

    private fun averageVector(seq: List<FloatArray>): FloatArray {
        val len = seq.first().size
        val out = FloatArray(len)
        for (frame in seq) {
            val n = min(len, frame.size)
            for (i in 0 until n) out[i] += frame[i]
        }
        for (i in 0 until len) out[i] /= seq.size.toFloat()
        return out
    }

    private fun rmsDistance(a: FloatArray, b: FloatArray): Float {
        val len = min(a.size, b.size)
        if (len == 0) return 0f
        var sumSq = 0f
        for (i in 0 until len) {
            val d = a[i] - b[i]
            sumSq += d * d
        }
        return sqrt(sumSq / len)
    }
}
