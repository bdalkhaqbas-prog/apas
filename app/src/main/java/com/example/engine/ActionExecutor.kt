package com.example.engine

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import android.view.KeyEvent
import com.example.R
import com.example.data.EmaaRuntimeState
import com.example.model.ActionBinding
import com.example.model.EmaaAction
import com.example.model.EmaaIconType
import com.example.model.EmaaSettings
import com.example.model.HudOverlayEvent
import com.example.service.EmaaAccessibilityService
import java.util.Calendar

/**
 * Central dispatcher executing built-in gesture actions, custom gesture ActionBindings
 * (including targeted app launch & custom tap/swipe screen points), and Arabic voice commands.
 */
class ActionExecutor(
    private val context: Context,
    private val onStartVoice: () -> Unit,
    private val onSpeak: (String) -> Unit
) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var isMutedManually = false

    companion object {
        private const val TAG = "ActionExecutor"

        private val ARABIC_APP_ALIASES = mapOf(
            "تيك توك" to listOf("tiktok", "musically", "trill"),
            "تيكتوك" to listOf("tiktok", "musically", "trill"),
            "انستغرام" to listOf("instagram"),
            "انستقرام" to listOf("instagram"),
            "انستا" to listOf("instagram"),
            "يوتيوب" to listOf("youtube"),
            "واتساب" to listOf("whatsapp"),
            "واتس اب" to listOf("whatsapp"),
            "واتس" to listOf("whatsapp"),
            "سناب شات" to listOf("snapchat"),
            "سناب" to listOf("snapchat"),
            "فيسبوك" to listOf("facebook", "katana"),
            "فيس بوك" to listOf("facebook", "katana"),
            "تيليجرام" to listOf("telegram"),
            "تليجرام" to listOf("telegram"),
            "تويتر" to listOf("twitter", "x"),
            "اكس" to listOf("twitter", "x"),
            "كروم" to listOf("chrome"),
            "جوجل" to listOf("google", "chrome"),
            "قوقل" to listOf("google", "chrome"),
            "خرائط" to listOf("maps"),
            "سبوتيفاي" to listOf("spotify"),
            "نتفليكس" to listOf("netflix"),
            "الكاميرا" to listOf("camera"),
            "كاميرا" to listOf("camera"),
            "الاعدادات" to listOf("settings"),
            "اعدادات" to listOf("settings"),
            "المعرض" to listOf("gallery", "photos"),
            "الصور" to listOf("photos", "gallery"),
            "الساعه" to listOf("clock", "deskclock"),
            "الحاسبه" to listOf("calculator")
        )
    }

    fun executeActionBinding(
        binding: ActionBinding,
        settings: EmaaSettings,
        sourceLabel: String = context.getString(R.string.source_hand_gesture)
    ) {
        if (binding.action == EmaaAction.NONE) return
        provideFeedback(settings)

        when (binding.action) {
            EmaaAction.NEXT_VIDEO -> {
                val label = context.getString(R.string.action_next_video)
                performAccessibilityOrWarn(EmaaIconType.NEXT_VIDEO, label, sourceLabel) { it.performSwipeUp() }
                EmaaRuntimeState.recordCommand(EmaaIconType.NEXT_VIDEO, label, sourceLabel)
            }
            EmaaAction.PREV_VIDEO -> {
                val label = context.getString(R.string.action_prev_video)
                performAccessibilityOrWarn(EmaaIconType.PREV_VIDEO, label, sourceLabel) { it.performSwipeDown() }
                EmaaRuntimeState.recordCommand(EmaaIconType.PREV_VIDEO, label, sourceLabel)
            }
            EmaaAction.VOLUME_UP -> {
                val pct = adjustVolume(AudioManager.ADJUST_RAISE, steps = 1)
                val title = context.getString(R.string.banner_volume_raised)
                EmaaRuntimeState.emitHudEvent(
                    HudOverlayEvent(
                        icon = EmaaIconType.VOLUME_UP,
                        title = title,
                        subtitle = "$pct%",
                        volumePercent = pct
                    )
                )
                EmaaRuntimeState.recordCommand(EmaaIconType.VOLUME_UP, "$title ($pct%)", sourceLabel)
            }
            EmaaAction.VOLUME_DOWN -> {
                val pct = adjustVolume(AudioManager.ADJUST_LOWER, steps = 1)
                val title = context.getString(R.string.banner_volume_lowered)
                EmaaRuntimeState.emitHudEvent(
                    HudOverlayEvent(
                        icon = EmaaIconType.VOLUME_DOWN,
                        title = title,
                        subtitle = "$pct%",
                        volumePercent = pct
                    )
                )
                EmaaRuntimeState.recordCommand(EmaaIconType.VOLUME_DOWN, "$title ($pct%)", sourceLabel)
            }
            EmaaAction.MUTE_TOGGLE -> {
                val muted = toggleMute()
                val pct = getVolumePercent()
                val title = context.getString(
                    if (muted) R.string.banner_volume_muted else R.string.banner_volume_unmuted
                )
                val icon = if (muted) EmaaIconType.VOLUME_MUTE else EmaaIconType.VOLUME_UP
                EmaaRuntimeState.emitHudEvent(
                    HudOverlayEvent(
                        icon = icon,
                        title = title,
                        subtitle = "$pct%",
                        volumePercent = pct
                    )
                )
                EmaaRuntimeState.recordCommand(icon, title, sourceLabel)
            }
            EmaaAction.PLAY_PAUSE -> {
                performPlayPause()
                val label = context.getString(R.string.action_play_pause)
                EmaaRuntimeState.emitHudEvent(
                    HudOverlayEvent(icon = EmaaIconType.PLAY_PAUSE, title = label, subtitle = sourceLabel)
                )
                EmaaRuntimeState.recordCommand(EmaaIconType.PLAY_PAUSE, label, sourceLabel)
            }
            EmaaAction.LIKE_DOUBLE_TAP -> {
                val label = context.getString(R.string.action_like)
                performAccessibilityOrWarn(EmaaIconType.HEART_LIKE, label, sourceLabel) { it.performDoubleTapCenter() }
                EmaaRuntimeState.recordCommand(EmaaIconType.HEART_LIKE, label, sourceLabel)
            }
            EmaaAction.SCREENSHOT -> {
                val label = context.getString(R.string.action_screenshot)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    performAccessibilityOrWarn(EmaaIconType.SCREENSHOT, label, sourceLabel) { it.performScreenshot() }
                    EmaaRuntimeState.recordCommand(EmaaIconType.SCREENSHOT, label, sourceLabel)
                } else {
                    EmaaRuntimeState.emitHudEvent(
                        HudOverlayEvent(icon = EmaaIconType.SCREENSHOT, title = label)
                    )
                }
            }
            EmaaAction.START_VOICE -> {
                val label = context.getString(R.string.action_start_voice)
                EmaaRuntimeState.recordCommand(EmaaIconType.MIC, label, sourceLabel)
                onStartVoice()
            }
            EmaaAction.NAV_BACK -> {
                val label = context.getString(R.string.action_nav_back)
                performAccessibilityOrWarn(EmaaIconType.BACK, label, sourceLabel) { it.performBackAction() }
                EmaaRuntimeState.recordCommand(EmaaIconType.BACK, label, sourceLabel)
            }
            EmaaAction.NAV_HOME -> {
                val label = context.getString(R.string.action_nav_home)
                performAccessibilityOrWarn(EmaaIconType.HOME, label, sourceLabel) { it.performHomeAction() }
                EmaaRuntimeState.recordCommand(EmaaIconType.HOME, label, sourceLabel)
            }
            EmaaAction.OPEN_APP -> {
                val pkg = binding.targetPackageName
                val appLabel = binding.targetAppName ?: context.getString(R.string.action_open_app)
                if (!pkg.isNullOrBlank() && launchPackage(pkg)) {
                    EmaaRuntimeState.emitHudEvent(
                        HudOverlayEvent(
                            icon = EmaaIconType.OPEN_APP,
                            title = appLabel,
                            subtitle = sourceLabel
                        )
                    )
                    EmaaRuntimeState.recordCommand(EmaaIconType.OPEN_APP, appLabel, sourceLabel)
                }
            }
            EmaaAction.TAP_POINT -> {
                val label = context.getString(R.string.action_tap_point)
                performAccessibilityOrWarn(EmaaIconType.TAP_POINT, label, sourceLabel) {
                    it.performTapAtNormalized(binding.startX, binding.startY)
                }
                EmaaRuntimeState.recordCommand(EmaaIconType.TAP_POINT, label, sourceLabel)
            }
            EmaaAction.SWIPE_POINT -> {
                val label = context.getString(R.string.action_swipe_point)
                performAccessibilityOrWarn(EmaaIconType.SWIPE_POINT, label, sourceLabel) {
                    it.performSwipeNormalized(binding.startX, binding.startY, binding.endX, binding.endY)
                }
                EmaaRuntimeState.recordCommand(EmaaIconType.SWIPE_POINT, label, sourceLabel)
            }
            EmaaAction.NONE -> Unit
        }
    }

    fun executeVoiceCommand(command: VoiceCommand, rawText: String, settings: EmaaSettings) {
        val source = context.getString(R.string.source_voice)
        when (command) {
            is VoiceCommand.VolumeUp -> {
                provideFeedback(settings)
                val pct = adjustVolume(AudioManager.ADJUST_RAISE, steps = 2)
                val title = context.getString(R.string.banner_volume_raised)
                EmaaRuntimeState.emitHudEvent(
                    HudOverlayEvent(icon = EmaaIconType.VOLUME_UP, title = title, subtitle = "$pct%", volumePercent = pct)
                )
                EmaaRuntimeState.recordCommand(EmaaIconType.VOLUME_UP, "$title ($pct%)", source)
            }
            is VoiceCommand.VolumeDown -> {
                provideFeedback(settings)
                val pct = adjustVolume(AudioManager.ADJUST_LOWER, steps = 2)
                val title = context.getString(R.string.banner_volume_lowered)
                EmaaRuntimeState.emitHudEvent(
                    HudOverlayEvent(icon = EmaaIconType.VOLUME_DOWN, title = title, subtitle = "$pct%", volumePercent = pct)
                )
                EmaaRuntimeState.recordCommand(EmaaIconType.VOLUME_DOWN, "$title ($pct%)", source)
            }
            is VoiceCommand.Mute -> {
                provideFeedback(settings)
                val muted = toggleMute()
                val pct = getVolumePercent()
                val title = context.getString(
                    if (muted) R.string.banner_volume_muted else R.string.banner_volume_unmuted
                )
                val icon = if (muted) EmaaIconType.VOLUME_MUTE else EmaaIconType.VOLUME_UP
                EmaaRuntimeState.emitHudEvent(
                    HudOverlayEvent(icon = icon, title = title, subtitle = "$pct%", volumePercent = pct)
                )
                EmaaRuntimeState.recordCommand(icon, title, source)
            }
            is VoiceCommand.Next -> {
                executeActionBinding(ActionBinding(EmaaAction.NEXT_VIDEO), settings, source)
            }
            is VoiceCommand.Previous -> {
                executeActionBinding(ActionBinding(EmaaAction.PREV_VIDEO), settings, source)
            }
            is VoiceCommand.Pause -> {
                provideFeedback(settings)
                dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE)
                val fg = EmaaRuntimeState.currentForegroundPackage.value.orEmpty()
                if (isShortFormTapApp(fg)) {
                    EmaaAccessibilityService.instance?.performSingleTapCenter()
                }
                val title = context.getString(R.string.notification_action_pause)
                EmaaRuntimeState.emitHudEvent(HudOverlayEvent(icon = EmaaIconType.PAUSE, title = title, subtitle = source))
                EmaaRuntimeState.recordCommand(EmaaIconType.PAUSE, title, source)
            }
            is VoiceCommand.Play -> {
                provideFeedback(settings)
                dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY)
                val fg = EmaaRuntimeState.currentForegroundPackage.value.orEmpty()
                if (isShortFormTapApp(fg)) {
                    EmaaAccessibilityService.instance?.performSingleTapCenter()
                }
                val title = context.getString(R.string.notification_action_resume)
                EmaaRuntimeState.emitHudEvent(HudOverlayEvent(icon = EmaaIconType.PLAY, title = title, subtitle = source))
                EmaaRuntimeState.recordCommand(EmaaIconType.PLAY, title, source)
            }
            is VoiceCommand.WebSearch -> {
                provideFeedback(settings)
                openGoogleSearch(command.query)
                EmaaRuntimeState.emitHudEvent(
                    HudOverlayEvent(icon = EmaaIconType.SEARCH, title = command.query, subtitle = source)
                )
                EmaaRuntimeState.recordCommand(EmaaIconType.SEARCH, command.query, source)
                onSpeak("جارٍ البحث عن ${command.query}")
            }
            is VoiceCommand.OpenApp -> {
                provideFeedback(settings)
                val openedName = openAppByName(command.appQuery)
                if (openedName != null) {
                    EmaaRuntimeState.emitHudEvent(
                        HudOverlayEvent(icon = EmaaIconType.OPEN_APP, title = openedName, subtitle = source)
                    )
                    EmaaRuntimeState.recordCommand(EmaaIconType.OPEN_APP, openedName, source)
                    onSpeak("تم فتح $openedName")
                } else {
                    val msg = "لم أجد تطبيقاً باسم ${command.appQuery}"
                    EmaaRuntimeState.emitHudEvent(HudOverlayEvent(icon = EmaaIconType.WARNING, title = msg))
                    onSpeak(msg)
                }
            }
            is VoiceCommand.AskTime -> {
                provideFeedback(settings)
                val spoken = formatArabicTime()
                EmaaRuntimeState.emitHudEvent(
                    HudOverlayEvent(icon = EmaaIconType.CLOCK, title = spoken, subtitle = source)
                )
                EmaaRuntimeState.recordCommand(EmaaIconType.CLOCK, spoken, source)
                onSpeak(spoken)
            }
            is VoiceCommand.AskBattery -> {
                provideFeedback(settings)
                val spoken = formatArabicBattery()
                EmaaRuntimeState.emitHudEvent(
                    HudOverlayEvent(icon = EmaaIconType.BATTERY, title = spoken, subtitle = source)
                )
                EmaaRuntimeState.recordCommand(EmaaIconType.BATTERY, spoken, source)
                onSpeak(spoken)
            }
            is VoiceCommand.Unknown -> {
                EmaaRuntimeState.emitHudEvent(
                    HudOverlayEvent(
                        icon = EmaaIconType.MIC,
                        title = context.getString(R.string.voice_error_no_match),
                        subtitle = rawText
                    )
                )
            }
        }
    }

    private fun performPlayPause() {
        val fg = EmaaRuntimeState.currentForegroundPackage.value.orEmpty()
        if (isShortFormTapApp(fg) && EmaaAccessibilityService.instance != null) {
            EmaaAccessibilityService.instance?.performSingleTapCenter()
        } else {
            dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
        }
    }

    private fun isShortFormTapApp(packageName: String): Boolean {
        return packageName.contains("musically") ||
            packageName.contains("trill") ||
            packageName.contains("instagram")
    }

    private fun dispatchMediaKey(keyCode: Int) {
        try {
            audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
            audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
        } catch (e: Exception) {
            Log.w(TAG, "Media key dispatch failed: ${e.message}")
        }
    }

    private fun performAccessibilityOrWarn(
        icon: EmaaIconType,
        label: String,
        source: String,
        block: (EmaaAccessibilityService) -> Unit
    ) {
        val service = EmaaAccessibilityService.instance
        if (service != null) {
            block(service)
            EmaaRuntimeState.emitHudEvent(
                HudOverlayEvent(icon = icon, title = label, subtitle = source)
            )
        } else {
            EmaaRuntimeState.emitHudEvent(
                HudOverlayEvent(
                    icon = EmaaIconType.ACCESSIBILITY,
                    title = context.getString(R.string.banner_permission_needed),
                    subtitle = context.getString(R.string.banner_a11y_required_sub)
                )
            )
        }
    }

    private fun adjustVolume(direction: Int, steps: Int): Int {
        repeat(steps) {
            audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, 0)
        }
        return getVolumePercent()
    }

    private fun toggleMute(): Boolean {
        isMutedManually = !isMutedManually
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val dir = if (isMutedManually) AudioManager.ADJUST_MUTE else AudioManager.ADJUST_UNMUTE
            audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, dir, 0)
        } else {
            @Suppress("DEPRECATION")
            audioManager.setStreamMute(AudioManager.STREAM_MUSIC, isMutedManually)
        }
        return isMutedManually
    }

    fun getVolumePercent(): Int {
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        return ((current * 100f) / max).toInt().coerceIn(0, 100)
    }

    private fun launchPackage(packageName: String): Boolean {
        return try {
            val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            Log.w(TAG, "Unable to launch package $packageName: ${e.message}")
            false
        }
    }

    private fun openGoogleSearch(query: String) {
        try {
            val webSearchIntent = Intent(Intent.ACTION_WEB_SEARCH).apply {
                putExtra(SearchManager.QUERY, query)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(webSearchIntent)
        } catch (_: Exception) {
            try {
                val url = "https://www.google.com/search?q=${Uri.encode(query)}"
                val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(browserIntent)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to open search", e)
            }
        }
    }

    private fun openAppByName(rawQuery: String): String? {
        val normalizedQuery = ArabicVoiceCommandParser.normalizeArabic(rawQuery)
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val activities = pm.queryIntentActivities(mainIntent, 0)

        val aliasKeywords = ARABIC_APP_ALIASES.entries
            .firstOrNull { (arabicAlias, _) ->
                normalizedQuery.contains(arabicAlias) || arabicAlias.contains(normalizedQuery)
            }?.value.orEmpty()

        val matched = activities.firstOrNull { resolveInfo ->
            val label = resolveInfo.loadLabel(pm)?.toString().orEmpty()
            val normalizedLabel = ArabicVoiceCommandParser.normalizeArabic(label)
            val pkg = resolveInfo.activityInfo.packageName.lowercase()

            normalizedLabel.contains(normalizedQuery) ||
                (normalizedQuery.contains(normalizedLabel) && normalizedLabel.length >= 2) ||
                pkg.contains(normalizedQuery) ||
                aliasKeywords.any { kw -> normalizedLabel.contains(kw) || pkg.contains(kw) }
        }

        if (matched != null) {
            if (launchPackage(matched.activityInfo.packageName)) {
                return matched.loadLabel(pm)?.toString() ?: rawQuery
            }
        }
        return null
    }

    private fun formatArabicTime(): String {
        val cal = Calendar.getInstance()
        val hour12 = cal.get(Calendar.HOUR).let { if (it == 0) 12 else it }
        val minute = cal.get(Calendar.MINUTE)
        val period = if (cal.get(Calendar.AM_PM) == Calendar.AM) "صباحاً" else "مساءً"
        val minutePart = if (minute == 0) "تماماً" else "و$minute دقيقة"
        return "الساعة الآن $hour12 $minutePart $period"
    }

    private fun formatArabicBattery(): String {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val level = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0, 100)
        val isCharging = bm.isCharging
        val chargeNote = if (isCharging) "والجهاز قيد الشحن" else "غير موصول بالشاحن"
        return "نسبة البطارية $level بالمئة، $chargeNote"
    }

    private fun provideFeedback(settings: EmaaSettings) {
        if (settings.hapticEnabled) triggerHaptic()
        if (settings.soundFeedbackEnabled) playAlertTone()
    }

    private fun triggerHaptic() {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(24L, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(24L)
            }
        } catch (_: Exception) {
        }
    }

    private fun playAlertTone() {
        try {
            val tg = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 42)
            tg.startTone(ToneGenerator.TONE_PROP_ACK, 65)
        } catch (_: Exception) {
        }
    }
}
