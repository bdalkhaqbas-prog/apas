package com.example.ui

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.CustomGestureStorage
import com.example.data.EmaaPreferencesRepository
import com.example.data.EmaaRuntimeState
import com.example.engine.ActionExecutor
import com.example.engine.VoiceController
import com.example.model.ActionBinding
import com.example.model.CustomGesture
import com.example.model.EmaaAction
import com.example.model.EmaaIconType
import com.example.model.EmaaSettings
import com.example.model.EngineStatus
import com.example.model.GestureType
import com.example.model.HudOverlayEvent
import com.example.model.InstalledAppInfo
import com.example.model.ThemeMode
import com.example.service.EmaaAccessibilityService
import com.example.service.EmaaForegroundService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class PermissionsSnapshot(
    val hasCamera: Boolean = false,
    val hasMicrophone: Boolean = false,
    val hasNotifications: Boolean = true,
    val hasAccessibility: Boolean = false
)

class EmaaViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val repository = EmaaPreferencesRepository(appContext)
    private val customGestureStorage = CustomGestureStorage(appContext)

    val settings: StateFlow<EmaaSettings> = repository.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = EmaaSettings()
    )

    val engineStatus = EmaaRuntimeState.engineStatus
    val isAccessibilityConnected = EmaaRuntimeState.isAccessibilityConnected
    val liveFeedback = EmaaRuntimeState.liveFeedback
    val faceLiveState = EmaaRuntimeState.faceLiveState
    val customGestures = EmaaRuntimeState.customGestures
    val isVoiceListening = EmaaRuntimeState.isVoiceListening
    val lastVoiceTranscript = EmaaRuntimeState.lastVoiceTranscript
    val lastVoiceResponse = EmaaRuntimeState.lastVoiceResponse
    val commandHistory = EmaaRuntimeState.commandHistory
    val activeInAppBanner = EmaaRuntimeState.activeInAppBanner

    private val _permissions = MutableStateFlow(PermissionsSnapshot())
    val permissions: StateFlow<PermissionsSnapshot> = _permissions.asStateFlow()

    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()

    private val _isLoadingApps = MutableStateFlow(false)
    val isLoadingApps: StateFlow<Boolean> = _isLoadingApps.asStateFlow()

    private val localVoiceController: VoiceController by lazy {
        VoiceController(appContext) { command, raw ->
            localActionExecutor.executeVoiceCommand(command, raw, settings.value)
        }
    }

    private val localActionExecutor: ActionExecutor by lazy {
        ActionExecutor(
            context = appContext,
            onStartVoice = { localVoiceController.startListening() },
            onSpeak = { text -> localVoiceController.speak(text) }
        )
    }

    init {
        refreshPermissionsAndAccessibility()
        loadInstalledApps()
        loadCustomGestures()
    }

    private fun loadCustomGestures() {
        viewModelScope.launch {
            val loaded = customGestureStorage.loadAll()
            EmaaRuntimeState.updateCustomGestures(loaded)
        }
    }

    fun refreshPermissionsAndAccessibility() {
        val hasCam = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED

        val hasMic = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        val hasNotif = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        val hasA11y = EmaaAccessibilityService.isEnabledInSettings(appContext)
        EmaaRuntimeState.updateAccessibilityConnected(hasA11y)

        _permissions.value = PermissionsSnapshot(
            hasCamera = hasCam,
            hasMicrophone = hasMic,
            hasNotifications = hasNotif,
            hasAccessibility = hasA11y
        )
    }

    fun loadInstalledApps() {
        if (_isLoadingApps.value) return
        viewModelScope.launch {
            _isLoadingApps.value = true
            val apps = withContext(Dispatchers.IO) {
                val pm = appContext.packageManager
                val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                val popularKeywords = listOf(
                    "musically", "trill", "instagram", "youtube",
                    "snapchat", "facebook", "netflix", "twitter", "twitch", "reddit"
                )
                pm.queryIntentActivities(intent, 0)
                    .asSequence()
                    .mapNotNull { info ->
                        val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                        if (pkg == appContext.packageName) return@mapNotNull null
                        val label = info.loadLabel(pm)?.toString()?.takeIf { it.isNotBlank() } ?: pkg
                        val isPopular = popularKeywords.any { pkg.contains(it, ignoreCase = true) }
                        InstalledAppInfo(
                            packageName = pkg,
                            appName = label,
                            isPopularVideoApp = isPopular
                        )
                    }
                    .distinctBy { it.packageName }
                    .sortedWith(
                        compareByDescending<InstalledAppInfo> { it.isPopularVideoApp }
                            .thenBy { it.appName.lowercase() }
                    )
                    .toList()
            }
            _installedApps.value = apps
            _isLoadingApps.value = false
        }
    }

    fun startEngineFromVisibleUi() {
        refreshPermissionsAndAccessibility()
        if (_permissions.value.hasCamera || _permissions.value.hasMicrophone) {
            EmaaForegroundService.startFromVisibleUi(appContext)
        } else {
            EmaaRuntimeState.emitHudEvent(
                HudOverlayEvent(
                    icon = EmaaIconType.WARNING,
                    title = appContext.getString(R.string.banner_permission_needed),
                    subtitle = appContext.getString(R.string.banner_cam_or_mic_required_sub),
                    showSystemOverlay = false
                )
            )
        }
    }

    fun toggleEngineFromHome() {
        when (engineStatus.value) {
            EngineStatus.STOPPED -> startEngineFromVisibleUi()
            EngineStatus.ACTIVE, EngineStatus.WAITING_FOR_APP, EngineStatus.PAUSED -> {
                EmaaForegroundService.sendAction(appContext, EmaaForegroundService.ACTION_STOP)
            }
        }
    }

    fun togglePauseEngine() {
        when (engineStatus.value) {
            EngineStatus.ACTIVE, EngineStatus.WAITING_FOR_APP -> {
                EmaaForegroundService.sendAction(appContext, EmaaForegroundService.ACTION_PAUSE)
            }
            EngineStatus.PAUSED -> {
                EmaaForegroundService.sendAction(appContext, EmaaForegroundService.ACTION_RESUME)
            }
            EngineStatus.STOPPED -> Unit
        }
    }

    fun triggerVoiceCommand() {
        if (engineStatus.value != EngineStatus.STOPPED) {
            EmaaForegroundService.sendAction(appContext, EmaaForegroundService.ACTION_TRIGGER_VOICE)
        } else {
            localVoiceController.startListening()
        }
    }

    fun executeSampleActionInLab(binding: ActionBinding, sourceLabel: String) {
        if (binding.action == EmaaAction.VOLUME_UP ||
            binding.action == EmaaAction.VOLUME_DOWN ||
            binding.action == EmaaAction.MUTE_TOGGLE ||
            binding.action == EmaaAction.START_VOICE
        ) {
            localActionExecutor.executeActionBinding(binding, settings.value, sourceLabel)
        } else {
            val actionTitle = appContext.getString(binding.action.labelRes)
            EmaaRuntimeState.recordCommand(binding.action.icon, actionTitle, sourceLabel)
            EmaaRuntimeState.emitHudEvent(
                HudOverlayEvent(
                    icon = binding.action.icon,
                    title = actionTitle,
                    subtitle = sourceLabel,
                    showSystemOverlay = false
                )
            )
        }
    }

    fun openAccessibilitySettings() {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            appContext.startActivity(intent)
        } catch (_: Exception) {
        }
    }

    fun setCameraForegroundUiActive(active: Boolean) {
        EmaaRuntimeState.setCameraForegroundUiActive(active)
    }

    fun dismissBanner() {
        EmaaRuntimeState.dismissInAppBanner()
    }

    // Custom Gestures CRUD (numeric sequences only, stored locally)
    fun saveCustomGesture(gesture: CustomGesture) {
        viewModelScope.launch {
            val updated = listOf(gesture) + customGestures.value.filterNot { it.id == gesture.id }
            EmaaRuntimeState.updateCustomGestures(updated)
            customGestureStorage.saveAll(updated)
            EmaaRuntimeState.emitHudEvent(
                HudOverlayEvent(
                    icon = EmaaIconType.CHECK,
                    title = appContext.getString(R.string.banner_gesture_saved),
                    subtitle = gesture.name,
                    showSystemOverlay = false
                )
            )
        }
    }

    fun toggleCustomGesture(id: String, enabled: Boolean) {
        viewModelScope.launch {
            val updated = customGestures.value.map {
                if (it.id == id) it.copy(enabled = enabled) else it
            }
            EmaaRuntimeState.updateCustomGestures(updated)
            customGestureStorage.saveAll(updated)
        }
    }

    fun renameCustomGesture(id: String, newName: String) {
        if (newName.isBlank()) return
        viewModelScope.launch {
            val updated = customGestures.value.map {
                if (it.id == id) it.copy(name = newName.trim()) else it
            }
            EmaaRuntimeState.updateCustomGestures(updated)
            customGestureStorage.saveAll(updated)
        }
    }

    fun updateCustomGestureBinding(id: String, binding: ActionBinding) {
        viewModelScope.launch {
            val updated = customGestures.value.map {
                if (it.id == id) it.copy(binding = binding) else it
            }
            EmaaRuntimeState.updateCustomGestures(updated)
            customGestureStorage.saveAll(updated)
        }
    }

    fun deleteCustomGesture(id: String) {
        viewModelScope.launch {
            val updated = customGestures.value.filterNot { it.id == id }
            EmaaRuntimeState.updateCustomGestures(updated)
            customGestureStorage.saveAll(updated)
        }
    }

    // Settings mutations
    fun completeOnboarding() = viewModelScope.launch { repository.setOnboardingCompleted(true) }
    fun replayOnboarding() = viewModelScope.launch { repository.setOnboardingCompleted(false) }
    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { repository.setThemeMode(mode) }
    fun setSensitivity(v: Float) = viewModelScope.launch { repository.setSensitivity(v) }
    fun setCooldownMs(ms: Long) = viewModelScope.launch { repository.setCooldownMs(ms) }
    fun setHapticEnabled(enabled: Boolean) = viewModelScope.launch { repository.setHapticEnabled(enabled) }
    fun setSoundFeedbackEnabled(enabled: Boolean) = viewModelScope.launch { repository.setSoundFeedbackEnabled(enabled) }
    fun setAmoledTheme(enabled: Boolean) = viewModelScope.launch { repository.setAmoledTheme(enabled) }
    fun setAppFilterEnabled(enabled: Boolean) = viewModelScope.launch { repository.setAppFilterEnabled(enabled) }
    fun toggleAllowedPackage(pkg: String) = viewModelScope.launch { repository.toggleAllowedPackage(pkg) }
    fun setGestureBinding(gesture: GestureType, binding: ActionBinding) =
        viewModelScope.launch { repository.setGestureBinding(gesture, binding) }
    fun resetGestureMappings() = viewModelScope.launch { repository.resetGestureMappings() }

    override fun onCleared() {
        try {
            localVoiceController.release()
        } catch (_: Exception) {
        }
        super.onCleared()
    }
}
