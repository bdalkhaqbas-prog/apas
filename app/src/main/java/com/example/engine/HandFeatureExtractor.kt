package com.example.engine

import com.example.model.HandLandmarkPoint
import kotlin.math.hypot

/**
 * Converts 21 MediaPipe hand landmarks into a translation-invariant and scale-normalized
 * 26-float numeric feature vector for custom hand pose & movement matching.
 */
object HandFeatureExtractor {

    private val KEY_INDICES = intArrayOf(
        4, 8, 12, 16, 20,   // Fingertips (thumb..pinky)
        2, 5, 9, 13, 17     // Knuckles / MCP joints
    )

    fun extract(landmarks: List<HandLandmarkPoint>): FloatArray {
        if (landmarks.size < 21) return FloatArray(0)
        val wrist = landmarks[0]
        val middleMcp = landmarks[9]

        // Scale reference = distance from wrist to middle finger knuckle
        val palmScale = hypot(
            (middleMcp.x - wrist.x).toDouble(),
            (middleMcp.y - wrist.y).toDouble()
        ).toFloat().coerceAtLeast(0.05f)

        val features = FloatArray(26)
        var cursor = 0

        // 10 key landmarks x (dx, dy) normalized by palmScale -> 20 floats
        for (idx in KEY_INDICES) {
            val lm = landmarks[idx]
            features[cursor++] = ((lm.x - wrist.x) / palmScale).coerceIn(-2.5f, 2.5f) / 2.5f
            features[cursor++] = ((lm.y - wrist.y) / palmScale).coerceIn(-2.5f, 2.5f) / 2.5f
        }

        // 5 fingertip extension distances from wrist -> 5 floats
        val tips = intArrayOf(4, 8, 12, 16, 20)
        for (tipIdx in tips) {
            val tip = landmarks[tipIdx]
            val dist = hypot((tip.x - wrist.x).toDouble(), (tip.y - wrist.y).toDouble()).toFloat()
            features[cursor++] = (dist / (palmScale * 2.4f)).coerceIn(0f, 1.5f)
        }

        // Normalized wrist vertical position for directional custom hand waves -> 1 float
        features[cursor] = wrist.y.coerceIn(0f, 1f)

        return features
    }
}
