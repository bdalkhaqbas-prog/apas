package com.example.model

import androidx.annotation.StringRes
import com.example.R

enum class ThemeMode(@StringRes val labelRes: Int) {
    DARK(R.string.settings_theme_dark),
    LIGHT(R.string.settings_theme_light),
    AUTO(R.string.settings_theme_auto)
}

/**
 * Custom icon identifiers drawn exclusively via EmaaIcon (rounded-line 24dp Canvas icons).
 * Zero emoji and zero stock Material icons needed.
 */
enum class EmaaIconType {
    // App & Status
    APP_EMBLEM,
    POWER,
    PAUSE,
    PLAY,
    PLAY_PAUSE,
    CHECK,
    CLOSE,
    PLUS,
    CHEVRON,
    SHIELD,
    WARNING,
    SPARKLES,

    // Hands & Built-in Gestures
    PALM_SWIPE_UP,
    PALM_SWIPE_DOWN,
    THUMB_UP,
    THUMB_DOWN,
    CLOSED_FIST,
    VICTORY,
    ILOVEYOU,
    POINTING_UP,
    HAND_GENERIC,

    // Face Triggers
    FACE_GENERIC,
    EYE_BLINK,
    DOUBLE_BLINK,
    WINK,
    MOUTH_OPEN,
    SMILE,
    EYEBROW_RAISE,
    KISS,
    CHEEK_PUFF,
    TONGUE_OUT,
    HEAD_TURN,
    HEAD_NOD,

    // Full-Body Parts & Free Motion
    FINGERS,
    ARM,
    SHOULDERS_TORSO,
    LEGS,
    FREE_MOTION,

    // Actions & Navigation
    NEXT_VIDEO,
    PREV_VIDEO,
    VOLUME_UP,
    VOLUME_DOWN,
    VOLUME_MUTE,
    HEART_LIKE,
    SCREENSHOT,
    MIC,
    SEARCH,
    CAMERA,
    SETTINGS,
    HOME,
    BACK,
    OPEN_APP,
    TAP_POINT,
    SWIPE_POINT,
    LAB,
    MY_GESTURES,
    ACCESSIBILITY,
    APPS,
    SUN_MOON,
    VIBRATE,
    BELL,
    SLIDERS,
    TIMER,
    REPLAY,
    EDIT,
    TRASH,
    CLOCK,
    BATTERY
}

enum class EmaaAction(
    @StringRes val labelRes: Int,
    val icon: EmaaIconType,
    val requiresAccessibility: Boolean,
    val isContinuous: Boolean = false
) {
    NEXT_VIDEO(R.string.action_next_video, EmaaIconType.NEXT_VIDEO, requiresAccessibility = true),
    PREV_VIDEO(R.string.action_prev_video, EmaaIconType.PREV_VIDEO, requiresAccessibility = true),
    VOLUME_UP(R.string.action_volume_up, EmaaIconType.VOLUME_UP, requiresAccessibility = false, isContinuous = true),
    VOLUME_DOWN(R.string.action_volume_down, EmaaIconType.VOLUME_DOWN, requiresAccessibility = false, isContinuous = true),
    MUTE_TOGGLE(R.string.action_mute_toggle, EmaaIconType.VOLUME_MUTE, requiresAccessibility = false),
    PLAY_PAUSE(R.string.action_play_pause, EmaaIconType.PLAY_PAUSE, requiresAccessibility = true),
    LIKE_DOUBLE_TAP(R.string.action_like, EmaaIconType.HEART_LIKE, requiresAccessibility = true),
    SCREENSHOT(R.string.action_screenshot, EmaaIconType.SCREENSHOT, requiresAccessibility = true),
    START_VOICE(R.string.action_start_voice, EmaaIconType.MIC, requiresAccessibility = false),
    NAV_BACK(R.string.action_nav_back, EmaaIconType.BACK, requiresAccessibility = true),
    NAV_HOME(R.string.action_nav_home, EmaaIconType.HOME, requiresAccessibility = true),
    OPEN_APP(R.string.action_open_app, EmaaIconType.OPEN_APP, requiresAccessibility = false),
    TAP_POINT(R.string.action_tap_point, EmaaIconType.TAP_POINT, requiresAccessibility = true),
    SWIPE_POINT(R.string.action_swipe_point, EmaaIconType.SWIPE_POINT, requiresAccessibility = true),
    NONE(R.string.action_none, EmaaIconType.CLOSE, requiresAccessibility = false)
}

/**
 * Rich action binding supporting standard actions as well as targeted app launch
 * and user-chosen normalized screen coordinates (0f..1f) for custom tap/swipe points.
 */
data class ActionBinding(
    val action: EmaaAction,
    val targetPackageName: String? = null,
    val targetAppName: String? = null,
    val startX: Float = 0.5f,
    val startY: Float = 0.5f,
    val endX: Float = 0.5f,
    val endY: Float = 0.25f
)

enum class GestureType(
    @StringRes val titleRes: Int,
    @StringRes val descRes: Int,
    val icon: EmaaIconType,
    val mediaPipeCategory: String,
    val defaultAction: EmaaAction
) {
    PALM_SWIPE_UP(
        titleRes = R.string.gesture_palm_up_title,
        descRes = R.string.gesture_palm_up_desc,
        icon = EmaaIconType.PALM_SWIPE_UP,
        mediaPipeCategory = "Open_Palm",
        defaultAction = EmaaAction.NEXT_VIDEO
    ),
    PALM_SWIPE_DOWN(
        titleRes = R.string.gesture_palm_down_title,
        descRes = R.string.gesture_palm_down_desc,
        icon = EmaaIconType.PALM_SWIPE_DOWN,
        mediaPipeCategory = "Open_Palm",
        defaultAction = EmaaAction.PREV_VIDEO
    ),
    THUMB_UP(
        titleRes = R.string.gesture_thumb_up_title,
        descRes = R.string.gesture_thumb_up_desc,
        icon = EmaaIconType.THUMB_UP,
        mediaPipeCategory = "Thumb_Up",
        defaultAction = EmaaAction.VOLUME_UP
    ),
    THUMB_DOWN(
        titleRes = R.string.gesture_thumb_down_title,
        descRes = R.string.gesture_thumb_down_desc,
        icon = EmaaIconType.THUMB_DOWN,
        mediaPipeCategory = "Thumb_Down",
        defaultAction = EmaaAction.VOLUME_DOWN
    ),
    CLOSED_FIST(
        titleRes = R.string.gesture_fist_title,
        descRes = R.string.gesture_fist_desc,
        icon = EmaaIconType.CLOSED_FIST,
        mediaPipeCategory = "Closed_Fist",
        defaultAction = EmaaAction.PLAY_PAUSE
    ),
    VICTORY(
        titleRes = R.string.gesture_victory_title,
        descRes = R.string.gesture_victory_desc,
        icon = EmaaIconType.VICTORY,
        mediaPipeCategory = "Victory",
        defaultAction = EmaaAction.LIKE_DOUBLE_TAP
    ),
    ILOVEYOU(
        titleRes = R.string.gesture_iloveyou_title,
        descRes = R.string.gesture_iloveyou_desc,
        icon = EmaaIconType.ILOVEYOU,
        mediaPipeCategory = "ILoveYou",
        defaultAction = EmaaAction.SCREENSHOT
    ),
    POINTING_UP(
        titleRes = R.string.gesture_pointing_up_title,
        descRes = R.string.gesture_pointing_up_desc,
        icon = EmaaIconType.POINTING_UP,
        mediaPipeCategory = "Pointing_Up",
        defaultAction = EmaaAction.START_VOICE
    );

    companion object {
        fun defaultBindings(): Map<GestureType, ActionBinding> =
            entries.associateWith { ActionBinding(it.defaultAction) }
    }
}

enum class CustomGestureModality(@StringRes val labelRes: Int, val icon: EmaaIconType) {
    FACE(R.string.modality_face, EmaaIconType.FACE_GENERIC),
    HAND(R.string.modality_hand, EmaaIconType.HAND_GENERIC),
    BODY(R.string.modality_body, EmaaIconType.SHOULDERS_TORSO),
    FREE_MOTION(R.string.modality_free_motion, EmaaIconType.FREE_MOTION)
}

/**
 * Distinct anatomical body-part groups tracked automatically during Create Gesture
 * and selectively matched at runtime to save battery.
 */
enum class BodyPartGroup(
    @StringRes val labelRes: Int,
    val icon: EmaaIconType
) {
    RIGHT_HAND(R.string.part_right_hand, EmaaIconType.HAND_GENERIC),
    LEFT_HAND(R.string.part_left_hand, EmaaIconType.HAND_GENERIC),
    FINGERS(R.string.part_fingers, EmaaIconType.FINGERS),
    RIGHT_ARM(R.string.part_right_arm, EmaaIconType.ARM),
    LEFT_ARM(R.string.part_left_arm, EmaaIconType.ARM),
    HEAD(R.string.part_head, EmaaIconType.HEAD_TURN),
    FACE_EXPRESSION(R.string.part_face_expression, EmaaIconType.FACE_GENERIC),
    SHOULDERS_TORSO(R.string.part_shoulders_torso, EmaaIconType.SHOULDERS_TORSO),
    LEGS(R.string.part_legs, EmaaIconType.LEGS),
    FREE_MOTION(R.string.part_free_motion, EmaaIconType.FREE_MOTION);

    fun requiresPoseTracker(): Boolean = when (this) {
        RIGHT_ARM, LEFT_ARM, HEAD, SHOULDERS_TORSO, LEGS -> true
        else -> false
    }

    fun requiresHandTracker(): Boolean = when (this) {
        RIGHT_HAND, LEFT_HAND, FINGERS -> true
        else -> false
    }

    fun requiresFaceTracker(): Boolean = this == FACE_EXPRESSION

    fun isHandOrArm(): Boolean =
        this == RIGHT_HAND || this == LEFT_HAND || this == RIGHT_ARM || this == LEFT_ARM || this == FINGERS
}

/**
 * Declares which lightweight runtime trackers are needed by currently enabled custom gestures
 * so HolisticLandmarker is NEVER left running in the background.
 */
data class RequiredTrackers(
    val needsHands: Boolean = true,
    val needsFace: Boolean = false,
    val needsPose: Boolean = false,
    val needsFreeMotion: Boolean = false
)

enum class FaceTriggerKind(
    @StringRes val labelRes: Int,
    val icon: EmaaIconType
) {
    BLINK(R.string.face_blink, EmaaIconType.EYE_BLINK),
    DOUBLE_BLINK(R.string.face_double_blink, EmaaIconType.DOUBLE_BLINK),
    WINK_LEFT(R.string.face_wink_left, EmaaIconType.WINK),
    WINK_RIGHT(R.string.face_wink_right, EmaaIconType.WINK),
    MOUTH_OPEN(R.string.face_mouth_open, EmaaIconType.MOUTH_OPEN),
    SMILE(R.string.face_smile, EmaaIconType.SMILE),
    EYEBROW_RAISE(R.string.face_eyebrow_raise, EmaaIconType.EYEBROW_RAISE),
    KISS(R.string.face_kiss, EmaaIconType.KISS),
    CHEEK_PUFF(R.string.face_cheek_puff, EmaaIconType.CHEEK_PUFF),
    TONGUE_OUT(R.string.face_tongue_out, EmaaIconType.TONGUE_OUT),
    HEAD_TURN_LEFT(R.string.face_head_turn_left, EmaaIconType.HEAD_TURN),
    HEAD_TURN_RIGHT(R.string.face_head_turn_right, EmaaIconType.HEAD_TURN),
    HEAD_NOD(R.string.face_head_nod, EmaaIconType.HEAD_NOD),
    CUSTOM_FREEFORM(R.string.face_custom_freeform, EmaaIconType.SPARKLES)
}

/**
 * User-created whole-body, face, hand, or free-motion gesture stored strictly as normalized
 * numeric feature sequences for only the active parts. Never contains any image or video data.
 */
data class CustomGesture(
    val id: String,
    val name: String,
    val modality: CustomGestureModality,
    val faceTriggerKind: FaceTriggerKind? = null,
    val enabled: Boolean = true,
    val binding: ActionBinding = ActionBinding(EmaaAction.NEXT_VIDEO),
    val templates: List<List<FloatArray>> = emptyList(),
    val activeParts: Set<BodyPartGroup> = emptySet(),
    val partTemplates: Map<BodyPartGroup, List<List<FloatArray>>> = emptyMap(),
    val isStaticPose: Boolean = false,
    val treatBothHandsSame: Boolean = false,
    val consistencyScore: Int = 100,
    val sensitivity: Float = 0.6f,
    val createdAtMs: Long = System.currentTimeMillis()
) {
    fun primaryIcon(): EmaaIconType {
        if (faceTriggerKind != null && faceTriggerKind != FaceTriggerKind.CUSTOM_FREEFORM) {
            return faceTriggerKind.icon
        }
        val firstPart = activeParts.firstOrNull()
        if (firstPart != null) return firstPart.icon
        return modality.icon
    }

    fun effectiveParts(): Set<BodyPartGroup> {
        if (activeParts.isNotEmpty()) return activeParts
        return when (modality) {
            CustomGestureModality.FACE -> setOf(BodyPartGroup.FACE_EXPRESSION)
            CustomGestureModality.HAND -> setOf(BodyPartGroup.FINGERS)
            CustomGestureModality.FREE_MOTION -> setOf(BodyPartGroup.FREE_MOTION)
            CustomGestureModality.BODY -> setOf(BodyPartGroup.SHOULDERS_TORSO)
        }
    }

    companion object {
        fun computeRequiredTrackers(gestures: List<CustomGesture>, includeBuiltInHands: Boolean = true): RequiredTrackers {
            val enabled = gestures.filter { it.enabled }
            var hands = includeBuiltInHands
            var face = false
            var pose = false
            var freeMotion = false

            for (g in enabled) {
                val parts = g.effectiveParts()
                if (parts.any { it.requiresHandTracker() } || g.modality == CustomGestureModality.HAND) {
                    hands = true
                }
                if (parts.any { it.requiresFaceTracker() } || g.modality == CustomGestureModality.FACE) {
                    face = true
                }
                if (parts.any { it.requiresPoseTracker() }) {
                    pose = true
                }
                if (parts.contains(BodyPartGroup.FREE_MOTION) || g.modality == CustomGestureModality.FREE_MOTION) {
                    freeMotion = true
                }
            }
            return RequiredTrackers(
                needsHands = hands,
                needsFace = face,
                needsPose = pose,
                needsFreeMotion = freeMotion
            )
        }
    }
}

enum class EngineStatus {
    STOPPED,
    ACTIVE,
    PAUSED,
    WAITING_FOR_APP
}

data class HandLandmarkPoint(
    val x: Float,
    val y: Float
)

data class FaceLiveState(
    val faceDetected: Boolean = false,
    val dominantTrigger: FaceTriggerKind? = null,
    val dominantScore: Float = 0f,
    val featureVector: FloatArray = FloatArray(0),
    val contourPoints: List<HandLandmarkPoint> = emptyList(),
    val headYawDeg: Float = 0f,
    val headPitchDeg: Float = 0f,
    val headRollDeg: Float = 0f,
    val blinkLeft: Float = 0f,
    val blinkRight: Float = 0f,
    val jawOpen: Float = 0f,
    val smile: Float = 0f,
    val browRaise: Float = 0f,
    val kiss: Float = 0f,
    val cheekPuff: Float = 0f,
    val tongueOut: Float = 0f,
    val timestampMs: Long = 0L
)

/**
 * Unified normalized per-frame body representation produced by HolisticRecordingAnalyzer
 * (during Create Gesture) or SelectiveRuntimeVisionAnalyzer (during live background matching).
 * All Left/Right fields are anatomically the person's left/right (front-camera mirroring handled).
 */
data class BodyFrameData(
    val poseLandmarks: List<HandLandmarkPoint> = emptyList(),
    val faceContour: List<HandLandmarkPoint> = emptyList(),
    val personLeftHand: List<HandLandmarkPoint> = emptyList(),
    val personRightHand: List<HandLandmarkPoint> = emptyList(),
    val faceState: FaceLiveState = FaceLiveState(),
    val shoulderMidpoint: HandLandmarkPoint = HandLandmarkPoint(0.5f, 0.5f),
    val shoulderWidth: Float = 0.30f,
    val hasPose: Boolean = false,
    val partFeatures: Map<BodyPartGroup, FloatArray> = emptyMap(),
    val freeMotionCentroid: HandLandmarkPoint? = null,
    val freeMotionGrid8x8: FloatArray = FloatArray(0),
    val freeMotionEnergy: Float = 0f,
    val timestampMs: Long = 0L
)

data class LiveGestureFeedback(
    val detectedGesture: GestureType? = null,
    val detectedCustomGestureName: String? = null,
    val rawCategoryName: String = "",
    val icon: EmaaIconType = EmaaIconType.HAND_GENERIC,
    val confidence: Float = 0f,
    val stabilityProgress: Float = 0f,
    val wristVelocityY: Float = 0f,
    val landmarks: List<HandLandmarkPoint> = emptyList(),
    val handFeatureVector: FloatArray = FloatArray(0),
    val handDetected: Boolean = false,
    val timestampMs: Long = 0L
)

/**
 * iOS-style translucent notification banner or vertical volume HUD event.
 */
data class HudOverlayEvent(
    val id: Long = System.currentTimeMillis(),
    val icon: EmaaIconType,
    val title: String,
    val subtitle: String? = null,
    val volumePercent: Int? = null,
    val isListening: Boolean = false,
    val actionLabel: String? = null,
    val showSystemOverlay: Boolean = true,
    val timestampMs: Long = System.currentTimeMillis()
)

data class CommandLogItem(
    val id: Long = System.currentTimeMillis(),
    val icon: EmaaIconType,
    val title: String,
    val source: String,
    val timeFormatted: String
)

data class InstalledAppInfo(
    val packageName: String,
    val appName: String,
    val isPopularVideoApp: Boolean
)

data class EmaaSettings(
    val onboardingCompleted: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val amoledTheme: Boolean = false,
    val sensitivity: Float = 0.55f,
    val cooldownMs: Long = 1000L,
    val hapticEnabled: Boolean = true,
    val soundFeedbackEnabled: Boolean = false,
    val appFilterEnabled: Boolean = false,
    val allowedPackages: Set<String> = DEFAULT_MEDIA_PACKAGES,
    val gestureBindings: Map<GestureType, ActionBinding> = GestureType.defaultBindings()
) {
    fun bindingFor(gesture: GestureType): ActionBinding =
        gestureBindings[gesture] ?: ActionBinding(gesture.defaultAction)

    fun actionFor(gesture: GestureType): EmaaAction = bindingFor(gesture).action

    companion object {
        val DEFAULT_MEDIA_PACKAGES = setOf(
            "com.zhiliaoapp.musically",
            "com.ss.android.ugc.trill",
            "com.instagram.android",
            "com.google.android.youtube"
        )
    }
}
