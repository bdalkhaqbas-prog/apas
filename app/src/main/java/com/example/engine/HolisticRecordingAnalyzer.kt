package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.SystemClock
import android.util.Log
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.example.model.BodyFrameData
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.holisticlandmarker.HolisticLandmarker
import com.google.mediapipe.tasks.vision.holisticlandmarker.HolisticLandmarkerResult

/**
 * Recording-only CameraX ImageAnalysis.Analyzer running MediaPipe HolisticLandmarker
 * (478 face landmarks + blendshapes, 33 pose landmarks, 21+21 both-hand landmarks)
 * plus 64x48 luma FreeMotionAnalyzer at ~15 FPS low resolution.
 *
 * Used strictly on CustomGestureCreatorScreen during gesture capture & training;
 * NEVER run continuously in the background service.
 */
class HolisticRecordingAnalyzer(
    context: Context,
    private val isFrontCamera: Boolean = true,
    private val onBodyFrame: (BodyFrameData) -> Unit,
    private val onError: (String) -> Unit
) : ImageAnalysis.Analyzer {

    private var holisticLandmarker: HolisticLandmarker? = null
    private val bodyExtractor = BodyFeatureExtractor(isFrontMirroredInput = isFrontCamera)
    private val freeMotionAnalyzer = FreeMotionAnalyzer()

    @Volatile
    private var latestFreeMotion: FreeMotionFrame? = null
    private var lastAnalyzedTimestampMs: Long = 0L

    @Volatile
    private var isClosed: Boolean = false

    companion object {
        private const val TAG = "HolisticRecording"
        private const val HOLISTIC_MODEL_PATH = "holistic_landmarker.task"
        private const val MIN_FRAME_INTERVAL_MS = 66L // ~15 FPS
    }

    init {
        initHolistic(context.applicationContext)
    }

    private fun initHolistic(appContext: Context) {
        try {
            val baseOptions = BaseOptions.builder()
                .setDelegate(Delegate.CPU)
                .setModelAssetPath(HOLISTIC_MODEL_PATH)
                .build()

            val options = HolisticLandmarker.HolisticLandmarkerOptions.builder()
                .setBaseOptions(baseOptions)
                .setRunningMode(RunningMode.LIVE_STREAM)
                .setMinFaceDetectionConfidence(0.45f)
                .setMinFacePresenceConfidence(0.45f)
                .setMinPoseDetectionConfidence(0.45f)
                .setMinPosePresenceConfidence(0.45f)
                .setMinHandLandmarksConfidence(0.45f)
                .setOutputFaceBlendshapes(true)
                .setOutputPoseSegmentationMasks(false)
                .setResultListener { result, _ -> handleResult(result) }
                .setErrorListener { e ->
                    Log.e(TAG, "Holistic MediaPipe error", e)
                    onError(e.message ?: "خطأ في التتبع الكامل")
                }
                .build()

            holisticLandmarker = HolisticLandmarker.createFromOptions(appContext, options)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to init HolisticLandmarker", e)
            onError("تعذّر تهيئة نموذج تتبع الجسم الكامل")
        }
    }

    private fun handleResult(result: HolisticLandmarkerResult) {
        if (isClosed) return
        val frame = bodyExtractor.extractFromHolistic(
            result = result,
            freeMotion = latestFreeMotion,
            timestampMs = result.timestampMs()
        )
        onBodyFrame(frame)
    }

    override fun analyze(imageProxy: ImageProxy) {
        if (isClosed) {
            imageProxy.close()
            return
        }

        val nowMs = SystemClock.uptimeMillis()
        if (nowMs - lastAnalyzedTimestampMs < MIN_FRAME_INTERVAL_MS) {
            imageProxy.close()
            return
        }
        lastAnalyzedTimestampMs = nowMs

        try {
            val rgbaBuffer = imageProxy.planes[0].buffer
            rgbaBuffer.rewind()
            val rawBitmap = Bitmap.createBitmap(
                imageProxy.width,
                imageProxy.height,
                Bitmap.Config.ARGB_8888
            )
            rawBitmap.copyPixelsFromBuffer(rgbaBuffer)

            val matrix = Matrix().apply {
                postRotate(imageProxy.imageInfo.rotationDegrees.toFloat())
                if (isFrontCamera) {
                    postScale(-1f, 1f, imageProxy.width / 2f, imageProxy.height / 2f)
                }
            }

            val transformed = Bitmap.createBitmap(
                rawBitmap,
                0,
                0,
                rawBitmap.width,
                rawBitmap.height,
                matrix,
                true
            )
            if (transformed != rawBitmap) {
                rawBitmap.recycle()
            }

            // Compute 64x48 luma frame-differencing for free-motion fallback
            latestFreeMotion = freeMotionAnalyzer.analyzeBitmap(transformed)

            val mpImage = BitmapImageBuilder(transformed).build()
            val landmarker = holisticLandmarker
            if (landmarker != null) {
                landmarker.detectAsync(mpImage, nowMs)
            } else {
                // Fallback emit free-motion-only frame if model failed to load
                val fm = latestFreeMotion
                onBodyFrame(
                    bodyExtractor.buildBodyFrame(
                        poseLandmarks = emptyList(),
                        personLeftHand = emptyList(),
                        personRightHand = emptyList(),
                        faceState = com.example.model.FaceLiveState(),
                        freeMotion = fm,
                        timestampMs = nowMs
                    )
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "Frame skipped: ${e.message}")
        } finally {
            imageProxy.close()
        }
    }

    fun close() {
        isClosed = true
        try {
            holisticLandmarker?.close()
        } catch (_: Exception) {
        }
        holisticLandmarker = null
        bodyExtractor.reset()
        freeMotionAnalyzer.reset()
    }
}
