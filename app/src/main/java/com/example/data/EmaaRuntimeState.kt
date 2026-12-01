package com.example.data

import com.example.model.CommandLogItem
import com.example.model.CustomGesture
import com.example.model.EmaaIconType
import com.example.model.EngineStatus
import com.example.model.FaceLiveState
import com.example.model.HudOverlayEvent
import com.example.model.LiveGestureFeedback
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Shared reactive state bus connecting EmaaForegroundService, EmaaAccessibilityService,
 * EmaaTileService, CustomGestureStorage, and Compose screens.
 */
object EmaaRuntimeState {

    private val _engineStatus = MutableStateFlow(EngineStatus.STOPPED)
    val engineStatus: StateFlow<EngineStatus> = _engineStatus.asStateFlow()

    private val _isAccessibilityConnected = MutableStateFlow(false)
    val isAccessibilityConnected: StateFlow<Boolean> = _isAccessibilityConnected.asStateFlow()

    private val _currentForegroundPackage = MutableStateFlow<String?>(null)
    val currentForegroundPackage: StateFlow<String?> = _currentForegroundPackage.asStateFlow()

    private val _isCameraForegroundUiActive = MutableStateFlow(false)
    val isCameraForegroundUiActive: StateFlow<Boolean> = _isCameraForegroundUiActive.asStateFlow()

    private val _liveFeedback = MutableStateFlow(LiveGestureFeedback())
    val liveFeedback: StateFlow<LiveGestureFeedback> = _liveFeedback.asStateFlow()

    private val _faceLiveState = MutableStateFlow(FaceLiveState())
    val faceLiveState: StateFlow<FaceLiveState> = _faceLiveState.asStateFlow()

    private val _customGestures = MutableStateFlow<List<CustomGesture>>(emptyList())
    val customGestures: StateFlow<List<CustomGesture>> = _customGestures.asStateFlow()

    private val _isVoiceListening = MutableStateFlow(false)
    val isVoiceListening: StateFlow<Boolean> = _isVoiceListening.asStateFlow()

    private val _lastVoiceTranscript = MutableStateFlow("")
    val lastVoiceTranscript: StateFlow<String> = _lastVoiceTranscript.asStateFlow()

    private val _lastVoiceResponse = MutableStateFlow("")
    val lastVoiceResponse: StateFlow<String> = _lastVoiceResponse.asStateFlow()

    private val _commandHistory = MutableStateFlow<List<CommandLogItem>>(emptyList())
    val commandHistory: StateFlow<List<CommandLogItem>> = _commandHistory.asStateFlow()

    private val _activeInAppBanner = MutableStateFlow<HudOverlayEvent?>(null)
    val activeInAppBanner: StateFlow<HudOverlayEvent?> = _activeInAppBanner.asStateFlow()

    private val _hudEvents = MutableSharedFlow<HudOverlayEvent>(extraBufferCapacity = 24)
    val hudEvents: SharedFlow<HudOverlayEvent> = _hudEvents.asSharedFlow()

    private val timeFormat = SimpleDateFormat("hh:mm a", Locale("ar"))

    fun updateEngineStatus(status: EngineStatus) {
        _engineStatus.value = status
    }

    fun updateAccessibilityConnected(connected: Boolean) {
        _isAccessibilityConnected.value = connected
    }

    fun updateCurrentForegroundPackage(packageName: String?) {
        _currentForegroundPackage.value = packageName
    }

    /** Called when Lab or Custom Gesture Creator opens its own full-screen camera preview. */
    fun setCameraForegroundUiActive(active: Boolean) {
        _isCameraForegroundUiActive.value = active
    }

    fun updateLiveFeedback(feedback: LiveGestureFeedback) {
        _liveFeedback.value = feedback
    }

    fun updateFaceLiveState(state: FaceLiveState) {
        _faceLiveState.value = state
    }

    fun updateCustomGestures(list: List<CustomGesture>) {
        _customGestures.value = list
    }

    fun setVoiceListening(listening: Boolean) {
        _isVoiceListening.value = listening
    }

    fun updateVoiceTranscript(transcript: String) {
        _lastVoiceTranscript.value = transcript
    }

    fun updateVoiceResponse(response: String) {
        _lastVoiceResponse.value = response
    }

    fun emitHudEvent(event: HudOverlayEvent) {
        _activeInAppBanner.value = event
        if (event.showSystemOverlay) {
            _hudEvents.tryEmit(event)
        }
    }

    fun dismissInAppBanner() {
        _activeInAppBanner.value = null
    }

    fun recordCommand(icon: EmaaIconType, title: String, source: String) {
        val now = Date()
        val formatted = try {
            timeFormat.format(now)
        } catch (_: Exception) {
            ""
        }
        val item = CommandLogItem(
            id = now.time + (0..999).random(),
            icon = icon,
            title = title,
            source = source,
            timeFormatted = formatted
        )
        _commandHistory.update { list -> (listOf(item) + list).take(25) }
    }
}
