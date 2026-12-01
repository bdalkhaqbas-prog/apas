package com.example

import com.example.engine.ArabicVoiceCommandParser
import com.example.engine.BodyFeatureExtractor
import com.example.engine.CustomGestureMatcher
import com.example.engine.FreeMotionAnalyzer
import com.example.engine.GestureProcessor
import com.example.engine.HandFeatureExtractor
import com.example.engine.LiveMotionCaptureDetector
import com.example.engine.MotionActivityDetector
import com.example.engine.VoiceCommand
import com.example.model.ActionBinding
import com.example.model.BodyFrameData
import com.example.model.BodyPartGroup
import com.example.model.CustomGesture
import com.example.model.CustomGestureModality
import com.example.model.EmaaAction
import com.example.model.EmaaSettings
import com.example.model.FaceLiveState
import com.example.model.FaceTriggerKind
import com.example.model.GestureType
import com.example.model.HandLandmarkPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EmaaEngineUnitTest {

    @Test
    fun arabicVoiceParser_handlesAllRequiredCommands() {
        assertEquals(VoiceCommand.VolumeUp, ArabicVoiceCommandParser.parse("رفع الصوت"))
        assertEquals(VoiceCommand.VolumeUp, ArabicVoiceCommandParser.parse("ارفع الصوت"))
        assertEquals(VoiceCommand.VolumeDown, ArabicVoiceCommandParser.parse("خفض الصوت"))
        assertEquals(VoiceCommand.Mute, ArabicVoiceCommandParser.parse("كتم الصوت"))
        assertEquals(VoiceCommand.Next, ArabicVoiceCommandParser.parse("التالي"))
        assertEquals(VoiceCommand.Previous, ArabicVoiceCommandParser.parse("السابق"))
        assertEquals(VoiceCommand.Pause, ArabicVoiceCommandParser.parse("إيقاف"))
        assertEquals(VoiceCommand.Play, ArabicVoiceCommandParser.parse("تشغيل"))
        assertEquals(VoiceCommand.AskTime, ArabicVoiceCommandParser.parse("كم الساعة؟"))
        assertEquals(VoiceCommand.AskBattery, ArabicVoiceCommandParser.parse("كم البطارية؟"))

        val searchCmd = ArabicVoiceCommandParser.parse("ابحث عن الطقس في الرياض")
        assertTrue(searchCmd is VoiceCommand.WebSearch)
        assertEquals("الطقس في الرياض", (searchCmd as VoiceCommand.WebSearch).query)

        val openCmd = ArabicVoiceCommandParser.parse("افتح يوتيوب")
        assertTrue(openCmd is VoiceCommand.OpenApp)
        assertEquals("يوتيوب", (openCmd as VoiceCommand.OpenApp).appQuery)
    }

    @Test
    fun gestureProcessor_detectsOpenPalmSwipeUpWithin400ms() {
        val processor = GestureProcessor()
        val settings = EmaaSettings(sensitivity = 0.6f, cooldownMs = 1000L)

        val samples = listOf(
            0L to 0.80f,
            80L to 0.72f,
            160L to 0.60f,
            240L to 0.45f
        )

        var triggered: GestureType? = null
        for ((ts, wristY) in samples) {
            val landmarks = List(21) { HandLandmarkPoint(0.5f, wristY) }
            val result = processor.process("Open_Palm", 0.9f, landmarks, ts + 2000L, settings)
            if (result.triggeredGesture != null) {
                triggered = result.triggeredGesture
            }
        }
        assertEquals(GestureType.PALM_SWIPE_UP, triggered)
    }

    @Test
    fun gestureProcessor_requiresMultiFrameStabilityAndCooldown() {
        val processor = GestureProcessor()
        val settings = EmaaSettings(sensitivity = 0.5f, cooldownMs = 1000L)
        val landmarks = List(21) { HandLandmarkPoint(0.5f, 0.5f) }

        assertNull(processor.process("Victory", 0.9f, landmarks, 2000L, settings).triggeredGesture)
        assertNull(processor.process("Victory", 0.9f, landmarks, 2070L, settings).triggeredGesture)

        var fired: GestureType? = null
        var ts = 2140L
        repeat(5) {
            val res = processor.process("Victory", 0.9f, landmarks, ts, settings)
            if (res.triggeredGesture != null) fired = res.triggeredGesture
            ts += 70L
        }
        assertEquals(GestureType.VICTORY, fired)

        var refiredWithinCooldown: GestureType? = null
        repeat(6) {
            val res = processor.process("Victory", 0.9f, landmarks, ts, settings)
            if (res.triggeredGesture != null) refiredWithinCooldown = res.triggeredGesture
            ts += 70L
        }
        assertNull(refiredWithinCooldown)
    }

    @Test
    fun gestureProcessor_allowsContinuousVolumeHold() {
        val processor = GestureProcessor()
        val settings = EmaaSettings(sensitivity = 0.6f, cooldownMs = 1000L)
        val landmarks = List(21) { HandLandmarkPoint(0.5f, 0.5f) }

        var triggerCount = 0
        var ts = 2000L
        repeat(20) {
            val res = processor.process("Thumb_Up", 0.92f, landmarks, ts, settings)
            if (res.triggeredGesture == GestureType.THUMB_UP) {
                triggerCount++
            }
            ts += 100L
        }
        assertTrue("Expected multiple continuous volume ticks, got $triggerCount", triggerCount >= 3)
        assertNotNull(settings.actionFor(GestureType.THUMB_UP))
    }

    @Test
    fun handFeatureExtractor_isTranslationAndScaleInvariant() {
        val baseHand = List(21) { i ->
            HandLandmarkPoint(x = 0.2f + i * 0.01f, y = 0.3f + (i % 5) * 0.02f)
        }
        val shiftedScaledHand = baseHand.map { pt ->
            HandLandmarkPoint(x = (pt.x - 0.2f) * 2.0f + 0.55f, y = (pt.y - 0.3f) * 2.0f + 0.45f)
        }

        val vecA = HandFeatureExtractor.extract(baseHand)
        val vecB = HandFeatureExtractor.extract(shiftedScaledHand)

        assertEquals(26, vecA.size)
        assertEquals(vecA.size, vecB.size)
        val matcher = CustomGestureMatcher()
        val dist = matcher.rmsVectorDistance(vecA.copyOfRange(0, 25), vecB.copyOfRange(0, 25))
        assertTrue("Expected near-zero distance for scaled/shifted hand, got $dist", dist < 0.001f)
    }

    @Test
    fun customGestureMatcher_matchesSlidingWindowDtwAndRespectsCooldown() {
        val matcher = CustomGestureMatcher()
        val templateSeq = List(6) { step ->
            FloatArray(16) { idx -> if (idx == 4) step * 0.15f else 0.05f }
        }
        val customGesture = CustomGesture(
            id = "g1",
            name = "ابتسامة سريعة",
            modality = CustomGestureModality.FACE,
            faceTriggerKind = FaceTriggerKind.CUSTOM_FREEFORM,
            enabled = true,
            binding = ActionBinding(EmaaAction.LIKE_DOUBLE_TAP),
            templates = listOf(templateSeq),
            sensitivity = 0.7f
        )

        var matched: CustomGesture? = null
        var ts = 2000L
        for (cycle in 0 until 2) {
            for (frame in templateSeq) {
                val face = FaceLiveState(
                    faceDetected = true,
                    featureVector = frame,
                    timestampMs = ts
                )
                val hit = matcher.matchFace(face, listOf(customGesture), 0.7f, 1200L, ts)
                if (hit != null) matched = hit
                ts += 70L
            }
        }
        assertNotNull("Expected DTW sliding window match", matched)
        assertEquals("g1", matched?.id)

        val blocked = matcher.matchFace(
            FaceLiveState(faceDetected = true, featureVector = templateSeq.last(), timestampMs = ts),
            listOf(customGesture),
            0.7f,
            1200L,
            ts
        )
        assertNull("Expected cooldown to block immediate re-trigger", blocked)
    }

    @Test
    fun liveMotionCaptureDetector_capturesFaceMovement() {
        val detector = LiveMotionCaptureDetector()
        var captured = false
        var ts = 2000L
        for (i in 0..8) {
            val vec = FloatArray(16) { idx -> if (idx == 3) i * 0.1f else 0f }
            val face = FaceLiveState(
                faceDetected = true,
                dominantTrigger = if (i >= 5) FaceTriggerKind.EYEBROW_RAISE else null,
                dominantScore = if (i >= 5) 0.75f else 0.1f,
                featureVector = vec,
                timestampMs = ts
            )
            val result = detector.onFrame(face, FloatArray(0), ts)
            if (result != null) {
                captured = true
                assertEquals(CustomGestureModality.FACE, result.modality)
                assertEquals(FaceTriggerKind.EYEBROW_RAISE, result.faceTriggerKind)
                assertTrue(result.sequence.isNotEmpty())
                break
            }
            ts += 70L
        }
        assertTrue("Expected LiveMotionCaptureDetector to capture face movement", captured)
    }

    @Test
    fun freeMotionAnalyzer_detectsMovingObjectCentroidAnd8x8Grid() {
        val analyzer = FreeMotionAnalyzer()
        val blank = FloatArray(FreeMotionAnalyzer.WIDTH * FreeMotionAnalyzer.HEIGHT) { 0.2f }
        val first = analyzer.analyzeLumaPlane(blank)
        assertEquals(0f, first.energy, 0.001f)
        assertNull(first.centroid)

        // Simulate a bright bottle/paper moving in the upper-right quadrant (x: 40..58, y: 6..22)
        val moved = blank.copyOf()
        for (y in 6..22) {
            for (x in 40..58) {
                moved[y * FreeMotionAnalyzer.WIDTH + x] = 0.95f
            }
        }
        val second = analyzer.analyzeLumaPlane(moved)
        assertEquals(FreeMotionAnalyzer.FEATURE_SIZE, second.featureVector.size)
        assertEquals(64, second.grid8x8.size)
        assertTrue("Expected non-zero motion energy", second.energy > 0.3f)
        assertNotNull("Expected motion centroid", second.centroid)
        assertTrue("Expected centroid in right half, got ${second.centroid?.x}", (second.centroid?.x ?: 0f) > 0.6f)
        assertTrue("Expected centroid in upper half, got ${second.centroid?.y}", (second.centroid?.y ?: 1f) < 0.4f)
    }

    @Test
    fun bodyFeatureExtractor_shoulderNormalizationIsTranslationAndScaleInvariant() {
        val extractor = BodyFeatureExtractor(isFrontMirroredInput = true)

        fun buildPose(cx: Float, cy: Float, scale: Float): List<HandLandmarkPoint> {
            val pts = MutableList(33) { HandLandmarkPoint(cx, cy) }
            pts[BodyFeatureExtractor.POSE_NOSE] = HandLandmarkPoint(cx, cy - 0.5f * scale)
            pts[BodyFeatureExtractor.POSE_LEFT_EAR] = HandLandmarkPoint(cx - 0.2f * scale, cy - 0.5f * scale)
            pts[BodyFeatureExtractor.POSE_RIGHT_EAR] = HandLandmarkPoint(cx + 0.2f * scale, cy - 0.5f * scale)
            pts[BodyFeatureExtractor.POSE_LEFT_SHOULDER] = HandLandmarkPoint(cx - 0.5f * scale, cy)
            pts[BodyFeatureExtractor.POSE_RIGHT_SHOULDER] = HandLandmarkPoint(cx + 0.5f * scale, cy)
            pts[BodyFeatureExtractor.POSE_LEFT_ELBOW] = HandLandmarkPoint(cx - 0.7f * scale, cy + 0.4f * scale)
            pts[BodyFeatureExtractor.POSE_LEFT_WRIST] = HandLandmarkPoint(cx - 0.8f * scale, cy - 0.2f * scale)
            pts[BodyFeatureExtractor.POSE_RIGHT_ELBOW] = HandLandmarkPoint(cx + 0.6f * scale, cy + 0.5f * scale)
            pts[BodyFeatureExtractor.POSE_RIGHT_WRIST] = HandLandmarkPoint(cx + 0.6f * scale, cy + 0.9f * scale)
            return pts
        }

        val frameNear = extractor.buildBodyFrame(
            poseLandmarks = buildPose(0.50f, 0.50f, 0.30f),
            personLeftHand = emptyList(),
            personRightHand = emptyList(),
            faceState = FaceLiveState(),
            freeMotion = null,
            timestampMs = 1000L
        )
        val frameFarShifted = extractor.buildBodyFrame(
            poseLandmarks = buildPose(0.35f, 0.60f, 0.16f),
            personLeftHand = emptyList(),
            personRightHand = emptyList(),
            faceState = FaceLiveState(),
            freeMotion = null,
            timestampMs = 1066L
        )

        val matcher = CustomGestureMatcher()
        val armA = frameNear.partFeatures[BodyPartGroup.RIGHT_ARM]!!
        val armB = frameFarShifted.partFeatures[BodyPartGroup.RIGHT_ARM]!!
        val dist = matcher.rmsVectorDistance(armA, armB)
        assertTrue("Expected shoulder-normalized arm features to be scale/position invariant, got $dist", dist < 0.001f)
    }

    @Test
    fun motionActivityDetector_autoDetectsMovingBodyPartAndFreeMotionFallback() {
        val detector = MotionActivityDetector()
        var detectedPart: BodyPartGroup? = null
        var ts = 2000L

        // Simulate ONLY RIGHT_ARM moving strongly while HEAD & LEGS stay still
        for (i in 0..10) {
            val frame = BodyFrameData(
                partFeatures = mapOf(
                    BodyPartGroup.HEAD to floatArrayOf(0f, -0.3f, -0.1f, -0.3f, 0.1f, -0.3f, 0f, 0f),
                    BodyPartGroup.LEGS to floatArrayOf(-0.2f, 0.8f, 0.2f, 0.8f, -0.2f, 1.0f, 0.2f, 1.0f),
                    BodyPartGroup.RIGHT_ARM to floatArrayOf(
                        -0.16f, 0f,
                        -0.25f, 0.20f - i * 0.04f,
                        -0.30f, 0.35f - i * 0.08f
                    )
                ),
                timestampMs = ts
            )
            val (_, detected) = detector.onFrame(frame)
            if (detected != null) {
                detectedPart = detected.primaryPart
                assertTrue(BodyPartGroup.RIGHT_ARM in detected.activeParts)
                assertFalse(BodyPartGroup.LEGS in detected.activeParts)
                break
            }
            ts += 66L
        }
        assertEquals(BodyPartGroup.RIGHT_ARM, detectedPart)

        // Now test free-motion fallback when no body landmarks exist (bottle/paper)
        detector.reset()
        var freeDetected = false
        ts = 5000L
        for (i in 0..10) {
            val freeVec = FloatArray(FreeMotionAnalyzer.FEATURE_SIZE) { idx ->
                when (idx) {
                    0 -> 0.2f + i * 0.05f
                    1 -> 0.4f
                    2 -> 0.5f
                    else -> if (idx == 10 + i) 0.8f else 0f
                }
            }
            val frame = BodyFrameData(
                partFeatures = mapOf(BodyPartGroup.FREE_MOTION to freeVec),
                freeMotionEnergy = 0.5f,
                timestampMs = ts
            )
            val (_, detected) = detector.onFrame(frame)
            if (detected != null) {
                freeDetected = detected.primaryPart == BodyPartGroup.FREE_MOTION
                break
            }
            ts += 66L
        }
        assertTrue("Expected free-motion fallback detection when no body parts move", freeDetected)
    }

    @Test
    fun motionActivityDetector_computesConsistencyAndDetectsDuplicateGesture() {
        val detector = MotionActivityDetector()
        val seq1 = List(6) { i -> floatArrayOf(0f, i * 0.1f, 0.1f, i * 0.12f, 0.2f, i * 0.14f) }
        val seq2 = List(6) { i -> floatArrayOf(0.01f, i * 0.105f, 0.11f, i * 0.118f, 0.21f, i * 0.138f) }
        val seq3 = List(6) { i -> floatArrayOf(-0.01f, i * 0.098f, 0.09f, i * 0.122f, 0.19f, i * 0.142f) }

        val existing = CustomGesture(
            id = "existing_arm",
            name = "رفع الذراع",
            modality = CustomGestureModality.BODY,
            activeParts = setOf(BodyPartGroup.RIGHT_ARM),
            partTemplates = mapOf(BodyPartGroup.RIGHT_ARM to listOf(seq1)),
            enabled = true
        )

        val consistentReport = detector.evaluateConsistencyAndConflicts(
            activeParts = setOf(BodyPartGroup.RIGHT_ARM),
            samples = listOf(
                mapOf(BodyPartGroup.RIGHT_ARM to seq1),
                mapOf(BodyPartGroup.RIGHT_ARM to seq2),
                mapOf(BodyPartGroup.RIGHT_ARM to seq3)
            ),
            isStaticPose = false,
            existingGestures = listOf(existing)
        )
        assertTrue("Expected high consistency score, got ${consistentReport.scorePercent}", consistentReport.scorePercent >= 85)
        assertFalse(consistentReport.isTooInconsistent)
        assertEquals("existing_arm", consistentReport.similarExistingGesture?.id)

        // Now feed wildly inconsistent repeats
        val chaotic = List(6) { i -> floatArrayOf(0.9f, -0.8f + i * 0.02f, -0.7f, 0.9f, 0.8f, -0.9f) }
        val inconsistentReport = detector.evaluateConsistencyAndConflicts(
            activeParts = setOf(BodyPartGroup.RIGHT_ARM),
            samples = listOf(
                mapOf(BodyPartGroup.RIGHT_ARM to seq1),
                mapOf(BodyPartGroup.RIGHT_ARM to chaotic),
                mapOf(BodyPartGroup.RIGHT_ARM to List(6) { floatArrayOf(-0.8f, 0.9f, 0.7f, -0.9f, -0.6f, 0.8f) })
            ),
            isStaticPose = false,
            existingGestures = emptyList()
        )
        assertTrue("Expected inconsistent report to flag retry, score=${inconsistentReport.scorePercent}", inconsistentReport.isTooInconsistent)
    }

    @Test
    fun customGestureMatcher_matchesWholeBodyStaticPoseAndBothHandsSame() {
        val matcher = CustomGestureMatcher()
        // Record a RIGHT_HAND static pose with positive dx values, enabling treatBothHandsSame
        val rightHandPose = floatArrayOf(0.30f, -0.20f, 0.34f, -0.25f, 0.38f, -0.32f, 0.26f, -0.26f)
        val gesture = CustomGesture(
            id = "sym_hand",
            name = "يد مرفوعة",
            modality = CustomGestureModality.HAND,
            activeParts = setOf(BodyPartGroup.RIGHT_HAND),
            partTemplates = mapOf(BodyPartGroup.RIGHT_HAND to listOf(List(6) { rightHandPose.copyOf() })),
            isStaticPose = true,
            treatBothHandsSame = true,
            sensitivity = 0.7f,
            enabled = true
        )

        // Perform the EXACT mirrored pose using LEFT_HAND (dx negated)
        val mirroredLeftHandPose = BodyFeatureExtractor.mirrorHorizontalFeature(BodyPartGroup.RIGHT_HAND, rightHandPose)
        var hit: CustomGesture? = null
        var ts = 3000L
        repeat(12) {
            val frame = BodyFrameData(
                partFeatures = mapOf(BodyPartGroup.LEFT_HAND to mirroredLeftHandPose),
                timestampMs = ts
            )
            val res = matcher.matchBodyFrame(frame, listOf(gesture), globalSensitivity = 0.7f, cooldownMs = 1000L)
            if (res != null) hit = res
            ts += 66L
        }
        assertNotNull("Expected LEFT_HAND to match RIGHT_HAND gesture when treatBothHandsSame=true", hit)
        assertEquals("sym_hand", hit?.id)
    }

    @Test
    fun customGesture_computeRequiredTrackers_isSelectiveForBattery() {
        val headOnly = CustomGesture(
            id = "head_1",
            name = "إمالة الرأس",
            modality = CustomGestureModality.BODY,
            activeParts = setOf(BodyPartGroup.HEAD),
            enabled = true
        )
        val faceDisabled = CustomGesture(
            id = "face_off",
            name = "غمزة",
            modality = CustomGestureModality.FACE,
            activeParts = setOf(BodyPartGroup.FACE_EXPRESSION),
            enabled = false
        )
        val req = CustomGesture.computeRequiredTrackers(
            gestures = listOf(headOnly, faceDisabled),
            includeBuiltInHands = false
        )
        assertFalse("Hands tracker should be OFF when not needed", req.needsHands)
        assertFalse("Face tracker should be OFF when face gesture is disabled", req.needsFace)
        assertTrue("Pose Lite tracker should be ON for HEAD gesture", req.needsPose)
        assertFalse("Free-motion should be OFF when no free-motion gesture is enabled", req.needsFreeMotion)
    }
}

