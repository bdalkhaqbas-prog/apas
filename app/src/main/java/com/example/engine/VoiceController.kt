package com.example.engine

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.EmaaRuntimeState
import com.example.model.EmaaIconType
import com.example.model.HudOverlayEvent
import java.util.Locale

/**
 * Handles Arabic speech recognition (SpeechRecognizer) and spoken Arabic replies (TextToSpeech).
 */
class VoiceController(
    private val context: Context,
    private val onCommandRecognized: (VoiceCommand, String) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    @Volatile
    private var ttsReady = false
    private var pendingSpeech: String? = null

    companion object {
        private const val TAG = "VoiceController"
    }

    init {
        initTts()
    }

    private fun initTts() {
        try {
            tts = TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val arabicLocale = Locale("ar", "SA")
                    val res = tts?.setLanguage(arabicLocale)
                    if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                        tts?.setLanguage(Locale("ar"))
                    }
                    tts?.setSpeechRate(1.02f)
                    ttsReady = true
                    pendingSpeech?.let { text ->
                        pendingSpeech = null
                        speak(text)
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "TTS initialization failed: ${e.message}")
        }
    }

    fun speak(arabicText: String) {
        EmaaRuntimeState.updateVoiceResponse(arabicText)
        if (!ttsReady) {
            pendingSpeech = arabicText
            return
        }
        mainHandler.post {
            try {
                tts?.speak(arabicText, TextToSpeech.QUEUE_FLUSH, null, "emaa_tts_${System.currentTimeMillis()}")
            } catch (e: Exception) {
                Log.w(TAG, "TTS speak error: ${e.message}")
            }
        }
    }

    fun startListening() {
        val hasAudioPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasAudioPermission) {
            EmaaRuntimeState.emitHudEvent(
                HudOverlayEvent(
                    icon = EmaaIconType.MIC,
                    title = context.getString(R.string.banner_permission_needed),
                    subtitle = context.getString(R.string.banner_mic_required_sub)
                )
            )
            return
        }

        mainHandler.post {
            if (EmaaRuntimeState.isVoiceListening.value) return@post

            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                EmaaRuntimeState.emitHudEvent(
                    HudOverlayEvent(
                        icon = EmaaIconType.WARNING,
                        title = context.getString(R.string.voice_not_available)
                    )
                )
                return@post
            }

            try {
                speechRecognizer?.destroy()
                speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
                    setRecognitionListener(object : RecognitionListener {
                        override fun onReadyForSpeech(params: Bundle?) {
                            EmaaRuntimeState.setVoiceListening(true)
                            EmaaRuntimeState.emitHudEvent(
                                HudOverlayEvent(
                                    icon = EmaaIconType.MIC,
                                    title = context.getString(R.string.status_listening),
                                    subtitle = context.getString(R.string.voice_speak_hint),
                                    isListening = true
                                )
                            )
                        }

                        override fun onBeginningOfSpeech() {}
                        override fun onRmsChanged(rmsdB: Float) {}
                        override fun onBufferReceived(buffer: ByteArray?) {}

                        override fun onEndOfSpeech() {
                            EmaaRuntimeState.setVoiceListening(false)
                        }

                        override fun onError(error: Int) {
                            EmaaRuntimeState.setVoiceListening(false)
                            val errorMsg = when (error) {
                                SpeechRecognizer.ERROR_NO_MATCH -> context.getString(R.string.voice_error_no_match)
                                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> context.getString(R.string.voice_error_timeout)
                                SpeechRecognizer.ERROR_NETWORK,
                                SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> context.getString(R.string.voice_error_network)
                                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> context.getString(R.string.banner_mic_required_sub)
                                else -> context.getString(R.string.voice_error_generic)
                            }
                            EmaaRuntimeState.emitHudEvent(
                                HudOverlayEvent(icon = EmaaIconType.MIC, title = errorMsg)
                            )
                        }

                        override fun onResults(results: Bundle?) {
                            EmaaRuntimeState.setVoiceListening(false)
                            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            val bestMatch = matches?.firstOrNull().orEmpty()
                            if (bestMatch.isNotBlank()) {
                                EmaaRuntimeState.updateVoiceTranscript(bestMatch)
                                val parsed = ArabicVoiceCommandParser.parse(bestMatch)
                                onCommandRecognized(parsed, bestMatch)
                            }
                        }

                        override fun onPartialResults(partialResults: Bundle?) {
                            val partial = partialResults
                                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                                ?.firstOrNull()
                            if (!partial.isNullOrBlank()) {
                                EmaaRuntimeState.updateVoiceTranscript(partial)
                                EmaaRuntimeState.emitHudEvent(
                                    HudOverlayEvent(
                                        icon = EmaaIconType.MIC,
                                        title = partial,
                                        subtitle = context.getString(R.string.status_listening),
                                        isListening = true
                                    )
                                )
                            }
                        }

                        override fun onEvent(eventType: Int, params: Bundle?) {}
                    })
                }

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-SA")
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ar-SA")
                    putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                }

                speechRecognizer?.startListening(intent)
            } catch (e: Exception) {
                EmaaRuntimeState.setVoiceListening(false)
                Log.e(TAG, "Error starting SpeechRecognizer", e)
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            EmaaRuntimeState.setVoiceListening(false)
            try {
                speechRecognizer?.stopListening()
                speechRecognizer?.cancel()
            } catch (_: Exception) {
            }
        }
    }

    fun release() {
        mainHandler.post {
            EmaaRuntimeState.setVoiceListening(false)
            try {
                speechRecognizer?.destroy()
                speechRecognizer = null
                tts?.stop()
                tts?.shutdown()
                tts = null
            } catch (_: Exception) {
            }
        }
    }
}
