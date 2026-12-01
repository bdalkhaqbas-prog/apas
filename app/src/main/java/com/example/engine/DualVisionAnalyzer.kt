package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.SystemClock
import android.util.Log
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.example.model.FaceLiveState
import com.example.model.HandLandmarkPoint
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarkerResult
import com.google.mediapipe.tasks.vision.gesturerecognizer.GestureRecognizer
import com.google.mediapipe.tasks.vision.gesturerecognizer.GestureRecognizerResult

/**
 * Unified CameraX ImageAnalysis.Analyzer running MediaPipe GestureRecognizer (hands)
 * AND MediaPipe FaceLandmarker (blendshapes + transformation matrix) in LIVE_STREAM mode.
 * - Throttled to ~15 FPS, front-camera horizontally mirrored.
 * - Runs 100% locally using bundled assets; never saves or uploads any camera image.
 */
class DualVisionAnalyzer(
    context: Context,
    private val isFrontCamera: Boolean = true,
    private val enableFaceTrackingProvider: () -> Boolean = { true },
    private val onHandResult: (categoryName: String?, confidence: Float, landmarks: List<HandLandmarkPoint>, handFeatures: FloatArray, timestampMs: Long) -> Unit,
    private val onFaceResult: (FaceLiveState) -> Unit,
    private val onError: (String) -> Unit
) : ImageAnalysis.Analyzer {

    private var gestureRecognizer: GestureRecognizer? = null
    private var faceLandmarker: FaceLandmarker? = null
    private val faceExtractor = FaceFeatureExtractor(isFrontMirroredInput = isFrontCamera)

    private var lastAnalyzedTimestampMs: Long = 0L
    @Volatile
    private var isClosed: Boolean = false

    companion object {
        private const val TAG = "DualVisionAnalyzer"
        private const val HAND_MODEL_PATH = "gesture_recognizer.task"
        private const val FACE_MODEL_PATH = "face_landmarker.task"
        private const val MIN_FRAME_INTERVAL_MS = 66L // ~15 FPS
    }

    init {
        val appContext = context.applicationContext
        initHandRecognizer(appContext)
        initFaceLandmarker(appContext)
    }

    private fun initHandRecognizer(appContext: Context) {
        try {
            val baseOptions = BaseOptions.builder()
                .setDelegate(Delegate.CPU)
                .setModelAssetPath(HAND_MODEL_PATH)
                .build()

            val options = GestureRecognizer.GestureRecognizerOptions.builder()
                .setBaseOptions(baseOptions)
                .setRunningMode(RunningMode.LIVE_STREAM)
                .setNumHands(1)
                .setMinHandDetectionConfidence(0.5f)
                .setMinHandPresenceConfidence(0.5f)
                .setMinTrackingConfidence(0.5f)
                .setResultListener { result, _ -> handleHandResult(result) }
                .setErrorListener { e ->
                    Log.e(TAG, "Hand MediaPipe error", e)
                    onError(e.message ?: "خطأ في تتبع اليد")
                }
                .build()

            gestureRecognizer = GestureRecognizer.createFromOptions(appContext, options)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to init GestureRecognizer", e)
            onError("تعذّر تهيئة نموذج اليد")
        }
    }

    private fun initFaceLandmarker(appContext: Context) {
        try {
            val baseOptions = BaseOptions.builder()
                .setDelegate(Delegate.CPU)
                .setModelAssetPath(FACE_MODEL_PATH)
                .build()

            val options = FaceLandmarker.FaceLandmarkerOptions.builder()
                .setBaseOptions(baseOptions)
                .setRunningMode(RunningMode.LIVE_STREAM)
                .setNumFaces(1)
                .setMinFaceDetectionConfidence(0.5f)
                .setMinFacePresenceConfidence(0.5f)
                .setMinTrackingConfidence(0.5f)
                .setOutputFaceBlendshapes(true)
                .setOutputFacialTransformationMatrixes(true)
                .setResultListener { result, _ -> handleFaceResult(result) }
                .setErrorListener { e ->
                    Log.e(TAG, "Face MediaPipe error", e)
                }
                .build()

            faceLandmarker = FaceLandmarker.createFromOptions(appContext, options)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to init FaceLandmarker", e)
        }
    }

    private fun handleHandResult(result: GestureRecognizerResult) {
        if (isClosed) return
        val topGesture = result.gestures().firstOrNull()?.firstOrNull()
        val categoryName = topGesture?.categoryName()
        val score = topGesture?.score() ?: 0f

        val landmarks = result.landmarks().firstOrNull().orEmpty().map { lm ->
            HandLandmarkPoint(
                x = lm.x().coerceIn(0f, 1f),
                y = lm.y().coerceIn(0f, 1f)
            )
        }
        val handFeatures = HandFeatureExtractor.extract(landmarks)
        onHandResult(categoryName, score, landmarks, handFeatures, result.timestampMs())
    }

    private fun handleFaceResult(result: FaceLandmarkerResult) {
        if (isClosed) return
        val state = faceExtractor.extract(result, result.timestampMs())
        onFaceResult(state)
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

            val mpImage = BitmapImageBuilder(transformed).build()
            gestureRecognizer?.recognizeAsync(mpImage, nowMs)

            if (enableFaceTrackingProvider()) {
                faceLandmarker?.detectAsync(mpImage, nowMs)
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
            gestureRecognizer?.close()
        } catch (_: Exception) {
        }
        try {
            faceLandmarker?.close()
        } catch (_: Exception) {
        }
        gestureRecognizer = null
        faceLandmarker = null
        faceExtractor.reset()
    }
}
