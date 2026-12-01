package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.ActionBinding
import com.example.model.EmaaAction
import com.example.model.EmaaSettings
import com.example.model.GestureType
import com.example.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONObject

private val Context.emaaDataStore: DataStore<Preferences> by preferencesDataStore(name = "emaa_settings")

class EmaaPreferencesRepository(private val context: Context) {

    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val SENSITIVITY = floatPreferencesKey("sensitivity")
        val COOLDOWN_MS = longPreferencesKey("cooldown_ms")
        val HAPTIC_ENABLED = booleanPreferencesKey("haptic_enabled")
        val SOUND_FEEDBACK_ENABLED = booleanPreferencesKey("sound_feedback_enabled")
        val AMOLED_THEME = booleanPreferencesKey("amoled_theme")
        val APP_FILTER_ENABLED = booleanPreferencesKey("app_filter_enabled")
        val ALLOWED_PACKAGES = stringSetPreferencesKey("allowed_packages")
        fun gestureKey(gesture: GestureType) = stringPreferencesKey("mapping_${gesture.name}")
        fun bindingJsonKey(gesture: GestureType) = stringPreferencesKey("binding_json_${gesture.name}")
    }

    val settingsFlow: Flow<EmaaSettings> = context.emaaDataStore.data.map { prefs ->
        val bindings = GestureType.entries.associateWith { gesture ->
            val rawJson = prefs[Keys.bindingJsonKey(gesture)]
            if (!rawJson.isNullOrBlank()) {
                parseBinding(rawJson) ?: ActionBinding(gesture.defaultAction)
            } else {
                val legacyAction = prefs[Keys.gestureKey(gesture)]?.let { name ->
                    EmaaAction.entries.firstOrNull { it.name == name }
                } ?: gesture.defaultAction
                ActionBinding(legacyAction)
            }
        }
        val themeMode = prefs[Keys.THEME_MODE]?.let { name ->
            ThemeMode.entries.firstOrNull { it.name == name }
        } ?: ThemeMode.DARK

        EmaaSettings(
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            themeMode = themeMode,
            amoledTheme = prefs[Keys.AMOLED_THEME] ?: false,
            sensitivity = prefs[Keys.SENSITIVITY] ?: 0.55f,
            cooldownMs = prefs[Keys.COOLDOWN_MS] ?: 1000L,
            hapticEnabled = prefs[Keys.HAPTIC_ENABLED] ?: true,
            soundFeedbackEnabled = prefs[Keys.SOUND_FEEDBACK_ENABLED] ?: false,
            appFilterEnabled = prefs[Keys.APP_FILTER_ENABLED] ?: false,
            allowedPackages = prefs[Keys.ALLOWED_PACKAGES] ?: EmaaSettings.DEFAULT_MEDIA_PACKAGES,
            gestureBindings = bindings
        )
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.emaaDataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.emaaDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setSensitivity(value: Float) {
        context.emaaDataStore.edit { it[Keys.SENSITIVITY] = value.coerceIn(0.1f, 1.0f) }
    }

    suspend fun setCooldownMs(value: Long) {
        context.emaaDataStore.edit { it[Keys.COOLDOWN_MS] = value.coerceIn(400L, 2500L) }
    }

    suspend fun setHapticEnabled(enabled: Boolean) {
        context.emaaDataStore.edit { it[Keys.HAPTIC_ENABLED] = enabled }
    }

    suspend fun setSoundFeedbackEnabled(enabled: Boolean) {
        context.emaaDataStore.edit { it[Keys.SOUND_FEEDBACK_ENABLED] = enabled }
    }

    suspend fun setAmoledTheme(enabled: Boolean) {
        context.emaaDataStore.edit { it[Keys.AMOLED_THEME] = enabled }
    }

    suspend fun setAppFilterEnabled(enabled: Boolean) {
        context.emaaDataStore.edit { it[Keys.APP_FILTER_ENABLED] = enabled }
    }

    suspend fun toggleAllowedPackage(packageName: String) {
        context.emaaDataStore.edit { prefs ->
            val current = prefs[Keys.ALLOWED_PACKAGES]?.toMutableSet()
                ?: EmaaSettings.DEFAULT_MEDIA_PACKAGES.toMutableSet()
            if (!current.add(packageName)) {
                current.remove(packageName)
            }
            prefs[Keys.ALLOWED_PACKAGES] = current
        }
    }

    suspend fun setGestureBinding(gesture: GestureType, binding: ActionBinding) {
        context.emaaDataStore.edit { prefs ->
            prefs[Keys.gestureKey(gesture)] = binding.action.name
            prefs[Keys.bindingJsonKey(gesture)] = encodeBinding(binding)
        }
    }

    suspend fun resetGestureMappings() {
        context.emaaDataStore.edit { prefs ->
            GestureType.entries.forEach { gesture ->
                val defaultBinding = ActionBinding(gesture.defaultAction)
                prefs[Keys.gestureKey(gesture)] = defaultBinding.action.name
                prefs[Keys.bindingJsonKey(gesture)] = encodeBinding(defaultBinding)
            }
        }
    }

    private fun encodeBinding(binding: ActionBinding): String {
        return JSONObject().apply {
            put("action", binding.action.name)
            put("targetPackageName", binding.targetPackageName ?: JSONObject.NULL)
            put("targetAppName", binding.targetAppName ?: JSONObject.NULL)
            put("startX", binding.startX.toDouble())
            put("startY", binding.startY.toDouble())
            put("endX", binding.endX.toDouble())
            put("endY", binding.endY.toDouble())
        }.toString()
    }

    private fun parseBinding(raw: String): ActionBinding? {
        return try {
            val obj = JSONObject(raw)
            val action = EmaaAction.entries.firstOrNull { it.name == obj.optString("action") }
                ?: return null
            ActionBinding(
                action = action,
                targetPackageName = obj.optString("targetPackageName").takeIf { it.isNotBlank() && it != "null" },
                targetAppName = obj.optString("targetAppName").takeIf { it.isNotBlank() && it != "null" },
                startX = obj.optDouble("startX", 0.5).toFloat(),
                startY = obj.optDouble("startY", 0.5).toFloat(),
                endX = obj.optDouble("endX", 0.5).toFloat(),
                endY = obj.optDouble("endY", 0.25).toFloat()
            )
        } catch (_: Exception) {
            null
        }
    }
}
