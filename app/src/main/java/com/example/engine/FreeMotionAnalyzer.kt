package com.example.engine

import android.graphics.Bitmap
import com.example.model.HandLandmarkPoint
import kotlin.math.abs

data class FreeMotionFrame(
    val featureVector: FloatArray,
    val centroid: HandLandmarkPoint?,
    val grid8x8: FloatArray,
    val energy: Float
)

/**
 * Free-motion fallback detector for non-body objects (e.g., bottle, paper, prop):
 * Downscales each mirrored camera frame to a 64x48 luma plane and computes frame differencing
 * to extract a numeric-only 67-float vector:
 *   [centroidX, centroidY, normalizedEnergy, ...64 coarse 8x8 grid cells].
 * Never retains or saves any image.
 */
class FreeMotionAnalyzer {

    private var prevLuma: FloatArray? = null

    companion object {
        const val WIDTH = 64
        const val HEIGHT = 48
        const val GRID_COLS = 8
        const val GRID_ROWS = 8
        const val FEATURE_SIZE = 3 + GRID_COLS * GRID_ROWS // 67 floats
        private const val PIXEL_DIFF_THRESHOLD = 0.085f
    }

    fun reset() {
        prevLuma = null
    }

    /**
     * Extracts 64x48 luma from a mirrored Bitmap without allocating a full-size copy.
     */
    fun analyzeBitmap(bitmap: Bitmap): FreeMotionFrame {
        val bw = bitmap.width
        val bh = bitmap.height
        if (bw <= 0 || bh <= 0) {
            return FreeMotionFrame(FloatArray(FEATURE_SIZE), null, FloatArray(64), 0f)
        }

        val currentLuma = FloatArray(WIDTH * HEIGHT)
        for (y in 0 until HEIGHT) {
            val srcY = ((y + 0.5f) * bh / HEIGHT).toInt().coerceIn(0, bh - 1)
            val rowOffset = y * WIDTH
            for (x in 0 until WIDTH) {
                val srcX = ((x + 0.5f) * bw / WIDTH).toInt().coerceIn(0, bw - 1)
                val px = bitmap.getPixel(srcX, srcY)
                val r = (px shr 16) and 0xFF
                val g = (px shr 8) and 0xFF
                val b = px and 0xFF
                // Standard Rec.601 luma normalized to [0, 1]
                currentLuma[rowOffset + x] = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
            }
        }
        return analyzeLumaPlane(currentLuma)
    }

    /**
     * Pure JVM-testable luma differencing core on a 64x48 normalized [0..1] luma plane.
     */
    fun analyzeLumaPlane(currentLuma: FloatArray): FreeMotionFrame {
        require(currentLuma.size == WIDTH * HEIGHT)
        val prev = prevLuma
        prevLuma = currentLuma

        if (prev == null) {
            return FreeMotionFrame(FloatArray(FEATURE_SIZE), null, FloatArray(64), 0f)
        }

        val grid = FloatArray(GRID_COLS * GRID_ROWS)
        val cellW = WIDTH / GRID_COLS // 8
        val cellH = HEIGHT / GRID_ROWS // 6
        val cellPixels = (cellW * cellH).toFloat()

        var totalWeight = 0f
        var weightedX = 0f
        var weightedY = 0f
        var activePixels = 0

        for (y in 0 until HEIGHT) {
            val rowOffset = y * WIDTH
            val gy = (y / cellH).coerceAtMost(GRID_ROWS - 1)
            for (x in 0 until WIDTH) {
                val diff = abs(currentLuma[rowOffset + x] - prev[rowOffset + x])
                if (diff > PIXEL_DIFF_THRESHOLD) {
                    val excess = diff - PIXEL_DIFF_THRESHOLD
                    val gx = (x / cellW).coerceAtMost(GRID_COLS - 1)
                    grid[gy * GRID_COLS + gx] += excess
                    totalWeight += excess
                    weightedX += excess * (x.toFloat() / (WIDTH - 1))
                    weightedY += excess * (y.toFloat() / (HEIGHT - 1))
                    activePixels++
                }
            }
        }

        for (i in grid.indices) {
            grid[i] = (grid[i] / (cellPixels * 0.25f)).coerceIn(0f, 1f)
        }

        val energy = (activePixels.toFloat() / (WIDTH * HEIGHT * 0.18f)).coerceIn(0f, 1f)
        val centroid = if (totalWeight > 0.4f && activePixels >= 12) {
            HandLandmarkPoint(
                x = (weightedX / totalWeight).coerceIn(0f, 1f),
                y = (weightedY / totalWeight).coerceIn(0f, 1f)
            )
        } else {
            null
        }

        val feature = FloatArray(FEATURE_SIZE)
        feature[0] = centroid?.x ?: 0.5f
        feature[1] = centroid?.y ?: 0.5f
        feature[2] = energy
        System.arraycopy(grid, 0, feature, 3, grid.size)

        return FreeMotionFrame(
            featureVector = feature,
            centroid = centroid,
            grid8x8 = grid,
            energy = energy
        )
    }
}
