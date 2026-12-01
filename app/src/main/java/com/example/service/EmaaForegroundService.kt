package com.example.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import android.util.Size
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import com.example.MainActivity
import com.example.R
import com.example.data.CustomGestureStorage
import com.example.data.EmaaPreferencesRepository
import com.example.data.EmaaRuntimeState
import com.example.engine.ActionExecutor
import com.example.engine.CustomGestureMatcher
import com.example.engine.GestureProcessor
import com.example.engine.SelectiveRuntimeVisionAnalyzer
import com.example.engine.VoiceController
import com.example.model.CustomGesture
import com.example.model.EmaaIconType
import com.example.model.EmaaSettings
import com.example.model.EngineStatus
import com.example.model.HudOverlayEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Foreground Service (foregroundServiceType="camera|microphone") running SelectiveRuntimeVisionAnalyzer
 * (runs ONLY the lightweight trackers needed by enabled gestures: hands, pose lite, face, or free motion —
 * NEVER runs Holistic in the background) and Arabic VoiceController.
 * Keeps its persistent notification minimal: custom icon, short text, Pause and Stop.
 */
class EmaaForegroundService : Service(), LifecycleOwner {

    private lateinit var lifecycleRegistry: LifecycleRegistry
    override val lifecycle: Lifecycle get() = lifecycleRegistry

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var repository: EmaaPreferencesRepository
    private lateinit var customGestureStorage: CustomGestureStorage
    private lateinit var cameraExecutor: ExecutorService
    private lateinit var gestureProcessor: GestureProcessor
    private lateinit var customGestureMatcher: CustomGestureMatcher
    private lateinit var voiceController: VoiceController
    private lateinit var actionExecutor: ActionExecutor

    private var cameraProvider: ProcessCameraProvider? = null
    private var visionAnalyzer: SelectiveRuntimeVisionAnalyzer? = null
    private var currentSettings: EmaaSettings = EmaaSettings()
    private var currentCustomGestures: List<CustomGesture> = emptyList()
    private var isPaused: Boolean = false
    private var isCameraBound: Boolean = false

    companion object {
        private const val TAG = "EmaaForegroundService"
        private const val CHANNEL_ID = "emaa_gesture_control_channel"
        private const val NOTIFICATION_ID = 4091

        const val ACTION_START = "com.example.action.START"
        const val ACTION_PAUSE = "com.example.action.PAUSE"
        const val ACTION_RESUME = "com.example.action.RESUME"
        const val ACTION_TOGGLE_PAUSE = "com.example.action.TOGGLE_PAUSE"
        const val ACTION_STOP = "com.example.action.STOP"
        const val ACTION_TRIGGER_VOICE = "com.example.action.TRIGGER_VOICE"

        fun startFromVisibleUi(context: Context) {
            val intent = Intent(context, EmaaForegroundService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun sendAction(context: Context, actionName: String) {
            val intent = Intent(context, EmaaForegroundService::class.java).apply {
                action = actionName
            }
            try {
                context.startService(intent)
            } catch (e: Exception) {
                Log.w(TAG, "Unable to deliver action $actionName: ${e.message}")
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        lifecycleRegistry = LifecycleRegistry(this)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)

        repository = EmaaPreferencesRepository(this)
        customGestureStorage = CustomGestureStorage(this)
        cameraExecutor = Executors.newSingleThreadExecutor()
        gestureProcessor = GestureProcessor()
        customGestureMatcher = CustomGestureMatcher()

        voiceController = VoiceController(this) { command, rawText ->
            actionExecutor.executeVoiceCommand(command, rawText, currentSettings)
        }
        actionExecutor = ActionExecutor(
            context = this,
            onStartVoice = { voiceController.startListening() },
            onSpeak = { text -> voiceController.speak(text) }
        )

        createNotificationChannel()
        serviceScope.launch {
            val loaded = customGestureStorage.loadAll()
            if (EmaaRuntimeState.customGestures.value.isEmpty() && loaded.isNotEmpty()) {
                EmaaRuntimeState.updateCustomGestures(loaded)
            }
        }
        observeState()
    }

    private fun observeState() {
        serviceScope.launch {
            combine(
                repository.settingsFlow,
                EmaaRuntimeState.currentForegroundPackage,
                EmaaRuntimeState.isCameraForegroundUiActive,
                EmaaRuntimeState.customGestures
            ) { settings, fgPkg, cameraUiActive, customList ->
                QuadState(settings, fgPkg, cameraUiActive, customList)
            }.collect { state ->
                currentSettings = state.settings
                currentCustomGestures = state.customGestures
                syncCameraAndStatus(state.fgPkg, state.cameraUiActive)
            }
        }
    }

    private data class QuadState(
        val settings: EmaaSettings,
        val fgPkg: String?,
        val cameraUiActive: Boolean,
        val customGestures: List<CustomGesture>
    )

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                EmaaRuntimeState.emitHudEvent(
                    HudOverlayEvent(
                        icon = EmaaIconType.POWER,
                        title = getString(R.string.banner_service_stopped),
                        subtitle = getString(R.string.banner_service_stopped_sub)
                    )
                )
                stopEngineAndSelf()
                return START_NOT_STICKY
            }
            ACTION_PAUSE -> {
                isPaused = true
                unbindCamera()
                updateStatusAndNotification(EngineStatus.PAUSED)
                EmaaRuntimeState.emitHudEvent(
                    HudOverlayEvent(
                        icon = EmaaIconType.PAUSE,
                        title = getString(R.string.banner_service_paused),
                        subtitle = getString(R.string.banner_service_paused_sub)
                    )
                )
                return START_STICKY
            }
            ACTION_RESUME -> {
                isPaused = false
                syncCameraAndStatus(
                    EmaaRuntimeState.currentForegroundPackage.value,
                    EmaaRuntimeState.isCameraForegroundUiActive.value
                )
                EmaaRuntimeState.emitHudEvent(
                    HudOverlayEvent(
                        icon = EmaaIconType.PLAY,
                        title = getString(R.string.banner_service_started),
                        subtitle = getString(R.string.banner_service_started_sub)
                    )
                )
                return START_STICKY
            }
            ACTION_TOGGLE_PAUSE -> {
                isPaused = !isPaused
                if (isPaused) {
                    unbindCamera()
                    updateStatusAndNotification(EngineStatus.PAUSED)
                } else {
                    syncCameraAndStatus(
                        EmaaRuntimeState.currentForegroundPackage.value,
                        EmaaRuntimeState.isCameraForegroundUiActive.value
                    )
                }
                return START_STICKY
            }
            ACTION_TRIGGER_VOICE -> {
                voiceController.startListening()
                return START_STICKY
            }
            else -> {
                isPaused = false
                if (!promoteToForeground()) {
                    EmaaRuntimeState.emitHudEvent(
                        HudOverlayEvent(
                            icon = EmaaIconType.WARNING,
                            title = getString(R.string.banner_permission_needed),
                            subtitle = getString(R.string.banner_cam_or_mic_required_sub)
                        )
                    )
                    stopEngineAndSelf()
                    return START_NOT_STICKY
                }
                syncCameraAndStatus(
                    EmaaRuntimeState.currentForegroundPackage.value,
                    EmaaRuntimeState.isCameraForegroundUiActive.value
                )
                EmaaRuntimeState.emitHudEvent(
                    HudOverlayEvent(
                        icon = EmaaIconType.APP_EMBLEM,
                        title = getString(R.string.banner_service_started),
                        subtitle = getString(R.string.banner_service_started_sub)
                    )
                )
                return START_STICKY
            }
        }
    }

    private fun promoteToForeground(): Boolean {
        val notification = buildMinimalNotification(EngineStatus.ACTIVE)
        val hasCamera = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        val hasMic = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasCamera && !hasMic) return false

        var serviceType = 0
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (hasCamera) serviceType = serviceType or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
            if (hasMic) serviceType = serviceType or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        }

        return try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, serviceType)
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start foreground service", e)
            false
        }
    }

    private fun syncCameraAndStatus(foregroundPkg: String?, cameraUiActive: Boolean) {
        if (EmaaRuntimeState.engineStatus.value == EngineStatus.STOPPED && !isCameraBound && isPaused) {
            return
        }
        if (isPaused) {
            unbindCamera()
            updateStatusAndNotification(EngineStatus.PAUSED)
            return
        }
        // Yield CameraX while Lab or Custom Gesture Creator preview is active
        if (cameraUiActive) {
            unbindCamera()
            updateStatusAndNotification(EngineStatus.ACTIVE)
            return
        }

        if (!isPackageAllowed(foregroundPkg)) {
            updateStatusAndNotification(EngineStatus.WAITING_FOR_APP)
            unbindCamera()
            return
        }

        updateStatusAndNotification(EngineStatus.ACTIVE)
        bindCameraIfNeeded()
    }

    private fun isPackageAllowed(foregroundPkg: String?): Boolean {
        if (!currentSettings.appFilterEnabled) return true
        if (foregroundPkg == null || foregroundPkg == packageName) return true
        return currentSettings.allowedPackages.contains(foregroundPkg)
    }

    private fun bindCameraIfNeeded() {
        if (isCameraBound) return
        val hasCamera = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasCamera) return

        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            try {
                if (isPaused || EmaaRuntimeState.isCameraForegroundUiActive.value) return@addListener
                val provider = future.get()
                cameraProvider = provider

                visionAnalyzer?.close()
                val analyzer = SelectiveRuntimeVisionAnalyzer(
                    context = this,
                    isFrontCamera = true,
                    requiredTrackersProvider = {
                        CustomGesture.computeRequiredTrackers(
                            gestures = currentCustomGestures,
                            includeBuiltInHands = true
                        )
                    },
                    onBuiltInHandResult = { category, score, landmarks, handFeatures, ts ->
                        val processed = gestureProcessor.process(
                            categoryName = category,
                            confidence = score,
                            landmarks = landmarks,
                            timestampMs = ts,
                            settings = currentSettings,
                            handFeatures = handFeatures
                        )
                        EmaaRuntimeState.updateLiveFeedback(processed.feedback)

                        val canExecute = !isPaused && isPackageAllowed(EmaaRuntimeState.currentForegroundPackage.value)
                        if (canExecute) {
                            val builtIn = processed.triggeredGesture
                            if (builtIn != null) {
                                val binding = currentSettings.bindingFor(builtIn)
                                actionExecutor.executeActionBinding(
                                    binding = binding,
                                    settings = currentSettings,
                                    sourceLabel = getString(builtIn.titleRes)
                                )
                            }
                        }
                    },
                    onBodyFrameResult = { bodyFrame ->
                        if (bodyFrame.faceState.faceDetected) {
                            EmaaRuntimeState.updateFaceLiveState(bodyFrame.faceState)
                        }
                        val canExecute = !isPaused && isPackageAllowed(EmaaRuntimeState.currentForegroundPackage.value)
                        if (canExecute && currentCustomGestures.isNotEmpty()) {
                            val matchedCustom = customGestureMatcher.matchBodyFrame(
                                frame = bodyFrame,
                                customGestures = currentCustomGestures,
                                globalSensitivity = currentSettings.sensitivity,
                                cooldownMs = currentSettings.cooldownMs
                            )
                            if (matchedCustom != null) {
                                actionExecutor.executeActionBinding(
                                    binding = matchedCustom.binding,
                                    settings = currentSettings,
                                    sourceLabel = matchedCustom.name
                                )
                            }
                        }
                    },
                    onError = { err ->
                        EmaaRuntimeState.emitHudEvent(
                            HudOverlayEvent(icon = EmaaIconType.WARNING, title = err, showSystemOverlay = false)
                        )
                    }
                )
                visionAnalyzer = analyzer

                val resolutionSelector = ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            Size(320, 240),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                        )
                    )
                    .build()

                val imageAnalysis = ImageAnalysis.Builder()
                    .setResolutionSelector(resolutionSelector)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .build()
                    .also { it.setAnalyzer(cameraExecutor, analyzer) }

                provider.unbindAll()
                provider.bindToLifecycle(
                    this,
                    CameraSelector.DEFAULT_FRONT_CAMERA,
                    imageAnalysis
                )
                isCameraBound = true
            } catch (e: Exception) {
                Log.e(TAG, "CameraX binding failed in foreground service", e)
                isCameraBound = false
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun unbindCamera() {
        isCameraBound = false
        try {
            cameraProvider?.unbindAll()
        } catch (_: Exception) {
        }
        visionAnalyzer?.close()
        visionAnalyzer = null
        gestureProcessor.reset()
        customGestureMatcher.reset()
    }

    private fun updateStatusAndNotification(status: EngineStatus) {
        EmaaRuntimeState.updateEngineStatus(status)
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildMinimalNotification(status))
        EmaaTileService.requestTileSync(this)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_desc)
                setShowBadge(false)
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildMinimalNotification(status: EngineStatus): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            100,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val pauseResumeAction = if (status == EngineStatus.PAUSED) ACTION_RESUME else ACTION_PAUSE
        val pauseResumeLabel = getString(
            if (status == EngineStatus.PAUSED) R.string.notification_action_resume else R.string.notification_action_pause
        )

        val pauseResumePendingIntent = PendingIntent.getService(
            this,
            101,
            Intent(this, EmaaForegroundService::class.java).apply { action = pauseResumeAction },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopPendingIntent = PendingIntent.getService(
            this,
            102,
            Intent(this, EmaaForegroundService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = getString(
            if (status == EngineStatus.PAUSED) R.string.notification_title_paused else R.string.notification_title_active
        )
        val body = when (status) {
            EngineStatus.PAUSED -> getString(R.string.notification_body_paused)
            EngineStatus.WAITING_FOR_APP -> getString(R.string.notification_body_waiting_app)
            else -> getString(R.string.notification_body_active)
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tile_emaa)
            .setContentTitle(title)
            .setContentText(body)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent)
            .addAction(0, pauseResumeLabel, pauseResumePendingIntent)
            .addAction(0, getString(R.string.notification_action_stop), stopPendingIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun stopEngineAndSelf() {
        unbindCamera()
        voiceController.stopListening()
        EmaaRuntimeState.updateEngineStatus(EngineStatus.STOPPED)
        EmaaTileService.requestTileSync(this)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        unbindCamera()
        voiceController.release()
        cameraExecutor.shutdown()
        serviceScope.cancel()
        EmaaRuntimeState.updateEngineStatus(EngineStatus.STOPPED)
        EmaaTileService.requestTileSync(this)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
