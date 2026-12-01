package com.example.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ComponentName
import android.content.Context
import android.graphics.Path
import android.os.Build
import android.provider.Settings
import android.util.DisplayMetrics
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import com.example.data.EmaaRuntimeState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * AccessibilityService powering touchless swipes, custom tap/swipe points, double-tap likes,
 * screenshots (Android 9+), per-app foreground tracking, and iOS-style translucent HUD overlays.
 */
class EmaaAccessibilityService : AccessibilityService() {

    private var hudOverlay: HudOverlayController? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    companion object {
        @Volatile
        var instance: EmaaAccessibilityService? = null
            private set

        private val IGNORED_SYSTEM_PACKAGES = setOf(
            "com.android.systemui",
            "com.google.android.inputmethod.latin",
            "com.samsung.android.honeyboard"
        )

        fun isEnabledInSettings(context: Context): Boolean {
            if (instance != null) return true
            return try {
                val enabledServices = Settings.Secure.getString(
                    context.contentResolver,
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
                ) ?: return false
                val expectedComponent = ComponentName(context, EmaaAccessibilityService::class.java)
                val flatShort = expectedComponent.flattenToShortString()
                val flatFull = expectedComponent.flattenToString()
                enabledServices.split(':').any { entry ->
                    entry.equals(flatShort, ignoreCase = true) ||
                        entry.equals(flatFull, ignoreCase = true)
                }
            } catch (_: Exception) {
                false
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        EmaaRuntimeState.updateAccessibilityConnected(true)

        hudOverlay = HudOverlayController(this)
        serviceScope.launch {
            EmaaRuntimeState.hudEvents.collectLatest { event ->
                hudOverlay?.show(event)
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val pkg = event.packageName?.toString()
            if (!pkg.isNullOrBlank() && pkg !in IGNORED_SYSTEM_PACKAGES) {
                EmaaRuntimeState.updateCurrentForegroundPackage(pkg)
            }
        }
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        hudOverlay?.destroy()
        hudOverlay = null
        serviceScope.cancel()
        if (instance === this) {
            instance = null
        }
        EmaaRuntimeState.updateAccessibilityConnected(false)
        super.onDestroy()
    }

    private fun getScreenSize(): Pair<Float, Float> {
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.currentWindowMetrics.bounds
            bounds.width().toFloat() to bounds.height().toFloat()
        } else {
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(metrics)
            metrics.widthPixels.toFloat() to metrics.heightPixels.toFloat()
        }
    }

    fun performSwipeUp() {
        performSwipeNormalized(0.52f, 0.78f, 0.52f, 0.22f)
    }

    fun performSwipeDown() {
        performSwipeNormalized(0.52f, 0.24f, 0.52f, 0.80f)
    }

    fun performSingleTapCenter() {
        performTapAtNormalized(0.5f, 0.48f)
    }

    fun performTapAtNormalized(normX: Float, normY: Float) {
        val (width, height) = getScreenSize()
        val x = (normX.coerceIn(0.02f, 0.98f) * width)
        val y = (normY.coerceIn(0.02f, 0.98f) * height)
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 48L)
        dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    fun performSwipeNormalized(startX: Float, startY: Float, endX: Float, endY: Float) {
        val (width, height) = getScreenSize()
        val x1 = startX.coerceIn(0.02f, 0.98f) * width
        val y1 = startY.coerceIn(0.02f, 0.98f) * height
        val x2 = endX.coerceIn(0.02f, 0.98f) * width
        val y2 = endY.coerceIn(0.02f, 0.98f) * height
        val path = Path().apply {
            moveTo(x1, y1)
            lineTo(x2, y2)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 250L)
        dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    fun performDoubleTapCenter() {
        val (width, height) = getScreenSize()
        val cx = width * 0.5f
        val cy = height * 0.48f
        val tap1Path = Path().apply { moveTo(cx, cy) }
        val tap2Path = Path().apply { moveTo(cx + 4f, cy + 4f) }

        val stroke1 = GestureDescription.StrokeDescription(tap1Path, 0L, 45L)
        val stroke2 = GestureDescription.StrokeDescription(tap2Path, 115L, 45L)
        val gesture = GestureDescription.Builder()
            .addStroke(stroke1)
            .addStroke(stroke2)
            .build()
        dispatchGesture(gesture, null, null)
    }

    fun performScreenshot() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)
        }
    }

    fun performBackAction() {
        performGlobalAction(GLOBAL_ACTION_BACK)
    }

    fun performHomeAction() {
        performGlobalAction(GLOBAL_ACTION_HOME)
    }
}
