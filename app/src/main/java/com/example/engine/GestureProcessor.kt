package com.example.engine

import com.example.model.EmaaIconType
import com.example.model.EmaaSettings
import com.example.model.GestureType
import com.example.model.HandLandmarkPoint
import com.example.model.LiveGestureFeedback
import kotlin.math.abs

data class ProcessedGestureResult(
    val feedback: LiveGestureFeedback,
    val triggeredGesture: GestureType? = null
)

/**
 * Stateful gesture processor that:
 * - Tracks wrist (landmark 0) trajectory over the last 400ms during Open_Palm for quick swipe up/down.
 * - Requires multi-frame stability for static gestures to eliminate false positives.
 * - Supports continuous repeat ticks for volume hold gestures.
 * - Enforces configurable cooldown between discrete commands.
 */
class GestureProcessor {

    private data class WristSample(val y: Float, val timestampMs: Long)

    private val wristHistory = ArrayDeque<WristSample>()
    private var stableCategory: String? = null
    private var stableFrameCount: Int = 0
    private var lastDiscreteTriggerMs: Long = 0L
    private var lastContinuousTriggerMs: Long = 0L

    companion object {
        private const val WRIST_WINDOW_MS = 400L
        private const val CONTINUOUS_REPEAT_MS = 320L
        private const val WRIST_LANDMARK_INDEX = 0
    }

    fun reset() {
        wristHistory.clear()
        stableCategory = null
        stableFrameCount = 0
    }

    fun process(
        categoryName: String?,
        confidence: Float,
        landmarks: List<HandLandmarkPoint>,
        timestampMs: Long,
        settings: EmaaSettings,
        handFeatures: FloatArray = FloatArray(0)
    ): ProcessedGestureResult {
        if (landmarks.isEmpty()) {
            wristHistory.clear()
            stableCategory = null
            stableFrameCount = 0
            return ProcessedGestureResult(
                feedback = LiveGestureFeedback(
                    handDetected = false,
                    icon = EmaaIconType.HAND_GENERIC,
                    timestampMs = timestampMs
                )
            )
        }

        val minConfidence = (0.72f - settings.sensitivity * 0.28f).coerceIn(0.42f, 0.72f)
        val requiredStableFrames = (7 - (settings.sensitivity * 4f).toInt()).coerceIn(3, 6)
        val swipeDeltaThreshold = (0.28f - settings.sensitivity * 0.16f).coerceIn(0.11f, 0.27f)

        val validCategory = if (categoryName != null && confidence >= minConfidence) categoryName else "None"
        var wristVelocityY = 0f
        var triggeredGesture: GestureType? = null

        val wrist = landmarks.getOrNull(WRIST_LANDMARK_INDEX)
        if (wrist != null && validCategory == "Open_Palm") {
            wristHistory.addLast(WristSample(wrist.y, timestampMs))
            while (wristHistory.isNotEmpty() && timestampMs - wristHistory.first().timestampMs > WRIST_WINDOW_MS) {
                wristHistory.removeFirst()
            }
            if (wristHistory.size >= 3) {
                val oldest = wristHistory.first()
                val newest = wristHistory.last()
                val deltaY = newest.y - oldest.y
                val dtSec = ((newest.timestampMs - oldest.timestampMs).coerceAtLeast(50L)) / 1000f
                wristVelocityY = deltaY / dtSec

                val cooldownElapsed = timestampMs - lastDiscreteTriggerMs >= settings.cooldownMs
                if (cooldownElapsed && abs(deltaY) >= swipeDeltaThreshold) {
                    triggeredGesture = if (deltaY < 0f) {
                        GestureType.PALM_SWIPE_UP
                    } else {
                        GestureType.PALM_SWIPE_DOWN
                    }
                    lastDiscreteTriggerMs = timestampMs
                    wristHistory.clear()
                    stableCategory = null
                    stableFrameCount = 0
                }
            }
        } else {
            wristHistory.clear()
        }

        val staticGesture = mapStaticCategory(validCategory)
        var stabilityProgress = 0f

        if (triggeredGesture == null && staticGesture != null) {
            if (stableCategory == validCategory) {
                stableFrameCount++
            } else {
                stableCategory = validCategory
                stableFrameCount = 1
            }

            stabilityProgress = (stableFrameCount.toFloat() / requiredStableFrames.toFloat()).coerceIn(0f, 1f)

            if (stableFrameCount >= requiredStableFrames) {
                val mappedAction = settings.actionFor(staticGesture)
                if (mappedAction.isContinuous) {
                    if (timestampMs - lastContinuousTriggerMs >= CONTINUOUS_REPEAT_MS) {
                        triggeredGesture = staticGesture
                        lastContinuousTriggerMs = timestampMs
                    }
                } else {
                    if (timestampMs - lastDiscreteTriggerMs >= settings.cooldownMs) {
                        triggeredGesture = staticGesture
                        lastDiscreteTriggerMs = timestampMs
                        stableFrameCount = 0
                    }
                }
            }
        } else if (validCategory != "Open_Palm") {
            stableCategory = null
            stableFrameCount = 0
        }

        val displayGesture = triggeredGesture ?: staticGesture
        val displayIcon = when {
            triggeredGesture != null -> triggeredGesture.icon
            staticGesture != null -> staticGesture.icon
            else -> EmaaIconType.HAND_GENERIC
        }

        return ProcessedGestureResult(
            feedback = LiveGestureFeedback(
                detectedGesture = displayGesture,
                rawCategoryName = validCategory,
                icon = displayIcon,
                confidence = confidence,
                stabilityProgress = if (validCategory == "Open_Palm") {
                    (abs(wristVelocityY) / 1.5f).coerceIn(0f, 1f)
                } else {
                    stabilityProgress
                },
                wristVelocityY = wristVelocityY,
                landmarks = landmarks,
                handFeatureVector = handFeatures,
                handDetected = true,
                timestampMs = timestampMs
            ),
            triggeredGesture = triggeredGesture
        )
    }

    private fun mapStaticCategory(categoryName: String): GestureType? = when (categoryName) {
        "Thumb_Up" -> GestureType.THUMB_UP
        "Thumb_Down" -> GestureType.THUMB_DOWN
        "Closed_Fist" -> GestureType.CLOSED_FIST
        "Victory" -> GestureType.VICTORY
        "ILoveYou" -> GestureType.ILOVEYOU
        "Pointing_Up" -> GestureType.POINTING_UP
        else -> null
    }
}
