package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.SystemClock
import android.util.Log
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.example.model.BodyFrameData
import com.example.model.FaceLiveState
import com.example.model.HandLandmarkPoint
import com.example.model.RequiredTrackers
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarkerResult
import com.google.mediapipe.tasks.vision.gesturerecognizer.GestureRecognizer
import com.google.mediapipe.tasks.vision.gesturerecognizer.GestureRecognizerResult
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarkerResult

/**
 * Battery-aware selective CameraX ImageAnalysis.Analyzer for live background operation.
 *
 * Dynamically initializes and runs ONLY the lightweight trackers required by currently enabled
 * gestures (GestureRecognizer for hands, PoseLandmarker Lite for body/arms/head/legs,
 * FaceLandmarker for face expressions, FreeMotionAnalyzer for free-motion fallback).
 * NEVER runs HolisticLandmarker during normal live matching.
 */
class SelectiveRuntimeVisionAnalyzer(
    context: Context,
    private val isFrontCamera: Boolean = true,
    private val requiredTrackersProvider: () -> RequiredTrackers,
    private val onBuiltInHandResult: (
        categoryName: String?,
        confidence: Float,
        landmarks: List<HandLandmarkPoint>,
        handFeatures: FloatArray,
        timestampMs: Long
    ) -> Unit,
    private val onBodyFrameResult: (BodyFrameData) -> Unit,
    private val onError: (String) -> Unit
) : ImageAnalysis.Analyzer {

    private val appContext = context.applicationContext
    private val trackerLock = Any()

    private var gestureRecognizer: GestureRecognizer? = null
    private var faceLandmarker: FaceLandmarker? = null
    private var poseLandmarker: PoseLandmarker? = null

    private val faceExtractor = FaceFeatureExtractor(isFrontMirroredInput = isFrontCamera)
    private val bodyExtractor = BodyFeatureExtractor(isFrontMirroredInput = isFrontCamera)
    private val freeMotionAnalyzer = FreeMotionAnalyzer()

    @Volatile private var latestPose: List<HandLandmarkPoint> = emptyList()
    @Volatile private var latestLeftHand: List<HandLandmarkPoint> = emptyList()
    @Volatile private var latestRightHand: List<HandLandmarkPoint> = emptyList()
    @Volatile private var latestFace: FaceLiveState = FaceLiveState()
    @Volatile private var latestFreeMotion: FreeMotionFrame? = null

    private var lastAnalyzedTimestampMs: Long = 0L
    @Volatile private var isClosed: Boolean = false

    companion object {
        private const val TAG = "SelectiveVision"
        private const val HAND_MODEL_PATH = "gesture_recognizer.task"
        private const val FACE_MODEL_PATH = "face_landmarker.task"
        private const val POSE_LITE_MODEL_PATH = "pose_landmarker_lite.task"
        private const val MIN_FRAME_INTERVAL_MS = 66L // ~15 FPS
    }

    private fun ensureTrackers(req: RequiredTrackers) {
        synchronized(trackerLock) {
            if (isClosed) return

            // Hands (GestureRecognizer with up to 2 hands + handedness)
            if (req.needsHands && gestureRecognizer == null) {
                initHandRecognizer()
            } else if (!req.needsHands && gestureRecognizer != null) {
                try { gestureRecognizer?.close() } catch (_: Exception) {}
                gestureRecognizer = null
                latestLeftHand = emptyList()
                latestRightHand = emptyList()
            }

            // Face (FaceLandmarker with blendshapes + transform matrix)
            if (req.needsFace && faceLandmarker == null) {
                initFaceLandmarker()
            } else if (!req.needsFace && faceLandmarker != null) {
                try { faceLandmarker?.close() } catch (_: Exception) {}
                faceLandmarker = null
                faceExtractor.reset()
                latestFace = FaceLiveState()
            }

            // Pose Lite (33 pose landmarks)
            if (req.needsPose && poseLandmarker == null) {
                initPoseLandmarker()
            } else if (!req.needsPose && poseLandmarker != null) {
                try { poseLandmarker?.close() } catch (_: Exception) {}
                poseLandmarker = null
                latestPose = emptyList()
            }

            if (!req.needsFreeMotion) {
                freeMotionAnalyzer.reset()
                latestFreeMotion = null
            }
        }
    }

    private fun initHandRecognizer() {
        try {
            val baseOptions = BaseOptions.builder()
                .setDelegate(Delegate.CPU)
                .setModelAssetPath(HAND_MODEL_PATH)
                .build()
            val options = GestureRecognizer.GestureRecognizerOptions.builder()
                .setBaseOptions(baseOptions)
                .setRunningMode(RunningMode.LIVE_STREAM)
                .setNumHands(2)
                .setMinHandDetectionConfidence(0.5f)
                .setMinHandPresenceConfidence(0.5f)
                .setMinTrackingConfidence(0.5f)
                .setResultListener { result, _ -> handleHandResult(result) }
                .setErrorListener { e ->
                    Log.e(TAG, "Hand tracker error", e)
                    onError(e.message ?: "خطأ في تتبع اليد")
                }
                .build()
            gestureRecognizer = GestureRecognizer.createFromOptions(appContext, options)
        } catch (e: Exception) {
            Log.e(TAG, "Failed init GestureRecognizer", e)
        }
    }

    private fun initFaceLandmarker() {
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
                .setErrorListener { e -> Log.e(TAG, "Face tracker error", e) }
                .build()
            faceLandmarker = FaceLandmarker.createFromOptions(appContext, options)
        } catch (e: Exception) {
            Log.e(TAG, "Failed init FaceLandmarker", e)
        }
    }

    private fun initPoseLandmarker() {
        try {
            val baseOptions = BaseOptions.builder()
                .setDelegate(Delegate.CPU)
                .setModelAssetPath(POSE_LITE_MODEL_PATH)
                .build()
            val options = PoseLandmarker.PoseLandmarkerOptions.builder()
                .setBaseOptions(baseOptions)
                .setRunningMode(RunningMode.LIVE_STREAM)
                .setNumPoses(1)
                .setMinPoseDetectionConfidence(0.5f)
                .setMinPosePresenceConfidence(0.5f)
                .setMinTrackingConfidence(0.5f)
                .setOutputSegmentationMasks(false)
                .setResultListener { result, _ -> handlePoseResult(result) }
                .setErrorListener { e -> Log.e(TAG, "Pose Lite tracker error", e) }
                .build()
            poseLandmarker = PoseLandmarker.createFromOptions(appContext, options)
        } catch (e: Exception) {
            Log.e(TAG, "Failed init PoseLandmarker Lite", e)
        }
    }

    private fun handleHandResult(result: GestureRecognizerResult) {
        if (isClosed) return

        val topGesture = result.gestures().firstOrNull()?.firstOrNull()
        val categoryName = topGesture?.categoryName()
        val score = topGesture?.score() ?: 0f

        var pLeft: List<HandLandmarkPoint> = emptyList()
        var pRight: List<HandLandmarkPoint> = emptyList()
        var primaryLandmarks: List<HandLandmarkPoint> = emptyList()

        val allHands = result.landmarks()
        val allHandedness = result.handedness()

        for (i in allHands.indices) {
            val pts = allHands[i].map { lm ->
                HandLandmarkPoint(lm.x().coerceIn(0f, 1f), lm.y().coerceIn(0f, 1f))
            }
            if (i == 0) primaryLandmarks = pts

            val mpLabel = allHandedness.getOrNull(i)?.firstOrNull()?.categoryName() ?: "Right"
            // On horizontally mirrored front-camera input, MediaPipe "Left" is person's anatomical Right
            val isPersonRight = if (isFrontCamera) {
                mpLabel.equals("Left", ignoreCase = true)
            } else {
                mpLabel.equals("Right", ignoreCase = true)
            }
            if (isPersonRight) pRight = pts else pLeft = pts
        }

        latestLeftHand = pLeft
        latestRightHand = pRight

        val handFeatures = HandFeatureExtractor.extract(primaryLandmarks)
        onBuiltInHandResult(categoryName, score, primaryLandmarks, handFeatures, result.timestampMs())
        emitUnifiedBodyFrame(result.timestampMs())
    }

    private fun handleFaceResult(result: FaceLandmarkerResult) {
        if (isClosed) return
        latestFace = faceExtractor.extract(result, result.timestampMs())
        emitUnifiedBodyFrame(result.timestampMs())
    }

    private fun handlePoseResult(result: PoseLandmarkerResult) {
        if (isClosed) return
        latestPose = result.landmarks().firstOrNull().orEmpty().map { lm ->
            HandLandmarkPoint(lm.x().coerceIn(0f, 1f), lm.y().coerceIn(0f, 1f))
        }
        emitUnifiedBodyFrame(result.timestampMs())
    }

    private fun emitUnifiedBodyFrame(timestampMs: Long) {
        if (isClosed) return
        val frame = bodyExtractor.buildBodyFrame(
            poseLandmarks = latestPose,
            personLeftHand = latestLeftHand,
            personRightHand = latestRightHand,
            faceState = latestFace,
            freeMotion = latestFreeMotion,
            timestampMs = timestampMs
        )
        onBodyFrameResult(frame)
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
            val req = requiredTrackersProvider()
            ensureTrackers(req)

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

            if (req.needsFreeMotion) {
                latestFreeMotion = freeMotionAnalyzer.analyzeBitmap(transformed)
            }

            val mpImage = BitmapImageBuilder(transformed).build()
            var dispatchedMediaPipe = false
            synchronized(trackerLock) {
                if (!isClosed) {
                    if (req.needsHands) {
                        gestureRecognizer?.recognizeAsync(mpImage, nowMs)
                        dispatchedMediaPipe = true
                    }
                    if (req.needsFace) {
                        faceLandmarker?.detectAsync(mpImage, nowMs)
                        dispatchedMediaPipe = true
                    }
                    if (req.needsPose) {
                        poseLandmarker?.detectAsync(mpImage, nowMs)
                        dispatchedMediaPipe = true
                    }
                }
            }
            if (!dispatchedMediaPipe && req.needsFreeMotion) {
                emitUnifiedBodyFrame(nowMs)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Selective frame skipped: ${e.message}")
        } finally {
            imageProxy.close()
        }
    }

    fun close() {
        isClosed = true
        synchronized(trackerLock) {
            try { gestureRecognizer?.close() } catch (_: Exception) {}
            try { faceLandmarker?.close() } catch (_: Exception) {}
            try { poseLandmarker?.close() } catch (_: Exception) {}
            gestureRecognizer = null
            faceLandmarker = null
            poseLandmarker = null
        }
        faceExtractor.reset()
        bodyExtractor.reset()
        freeMotionAnalyzer.reset()
    }
}
