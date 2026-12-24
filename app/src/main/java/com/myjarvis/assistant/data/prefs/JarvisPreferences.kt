package com.myjarvis.assistant.data.prefs

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.myjarvis.assistant.data.model.GeminiConstants
import com.myjarvis.assistant.data.model.GeminiVoice
import com.myjarvis.assistant.data.model.JarvisPersona
import com.myjarvis.assistant.data.model.OverlayAvatarType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class JarvisPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("jarvis_prefs", Context.MODE_PRIVATE)

    private val securePrefs: SharedPreferences = try {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "jarvis_secure_api_prefs",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    } catch (_: Exception) {
        context.getSharedPreferences("jarvis_secure_fallback_prefs", Context.MODE_PRIVATE)
    }

    private val _themeFlow = MutableStateFlow(prefs.getString(KEY_APP_THEME, "sunset") ?: "sunset")
    val themeFlow: StateFlow<String> = _themeFlow.asStateFlow()

    private val _customBgFlow = MutableStateFlow(prefs.getString(KEY_CUSTOM_BG_HEX, "#FDF4EE") ?: "#FDF4EE")
    val customBgFlow: StateFlow<String> = _customBgFlow.asStateFlow()

    var appTheme: String
        get() = prefs.getString(KEY_APP_THEME, "sunset") ?: "sunset"
        set(value) {
            prefs.edit().putString(KEY_APP_THEME, value).apply()
            _themeFlow.value = value
        }

    var customBgHex: String
        get() = prefs.getString(KEY_CUSTOM_BG_HEX, "#FDF4EE") ?: "#FDF4EE"
        set(value) {
            prefs.edit().putString(KEY_CUSTOM_BG_HEX, value.trim()).apply()
            _customBgFlow.value = value.trim()
        }

    var geminiApiKey: String
        get() = securePrefs.getString(KEY_API_KEY, "")?.trim().orEmpty()
        set(value) = securePrefs.edit().putString(KEY_API_KEY, value.trim()).apply()

    var customGatewayUrl: String
        get() = prefs.getString(KEY_CUSTOM_GATEWAY, "")?.trim().orEmpty()
        set(value) = prefs.edit().putString(KEY_CUSTOM_GATEWAY, value.trim()).apply()

    var geminiModel: String
        get() {
            val saved = prefs.getString(KEY_MODEL, GeminiConstants.DEFAULT_MODEL)
                ?: GeminiConstants.DEFAULT_MODEL
            // Auto-migrate legacy 09-2025 preview to faster 12-2025 native audio model once
            return if (saved == "models/gemini-2.5-flash-native-audio-preview-09-2025" && !prefs.getBoolean("migrated_12_2025", false)) {
                prefs.edit().putString(KEY_MODEL, GeminiConstants.DEFAULT_MODEL).putBoolean("migrated_12_2025", true).apply()
                GeminiConstants.DEFAULT_MODEL
            } else saved
        }
        set(value) = prefs.edit().putString(KEY_MODEL, value.trim()).putBoolean("migrated_12_2025", true).apply()

    var voiceName: String
        get() = prefs.getString(KEY_VOICE, GeminiVoice.AOEDE.id) ?: GeminiVoice.AOEDE.id
        set(value) = prefs.edit().putString(KEY_VOICE, value).apply()

    var personaId: String
        get() = prefs.getString(KEY_PERSONA, JarvisPersona.JARVIS_PRO.id)
            ?: JarvisPersona.JARVIS_PRO.id
        set(value) = prefs.edit().putString(KEY_PERSONA, value).apply()

    var preferredUserName: String
        get() = prefs.getString(KEY_USER_NAME, "Sir") ?: "Sir"
        set(value) = prefs.edit().putString(KEY_USER_NAME, value.trim().ifEmpty { "Sir" }).apply()

    var spokenLanguage: String
        get() = prefs.getString(KEY_LANGUAGE, "English") ?: "English"
        set(value) = prefs.edit().putString(KEY_LANGUAGE, value).apply()

    // Owner Voice Biometrics
    var enforceOwnerVoice: Boolean
        get() = prefs.getBoolean(KEY_ENFORCE_OWNER_VOICE, false)
        set(value) = prefs.edit().putBoolean(KEY_ENFORCE_OWNER_VOICE, value).apply()

    var voiceStrictness: String
        get() = prefs.getString(KEY_VOICE_STRICTNESS, "balanced") ?: "balanced"
        set(value) {
            prefs.edit().putString(KEY_VOICE_STRICTNESS, value).apply()
            voiceMatchThreshold = when (value) {
                "strict" -> 0.44f
                "relaxed" -> 0.72f
                else -> 0.58f
            }
        }

    var voiceMatchThreshold: Float
        get() = prefs.getFloat(KEY_VOICE_THRESHOLD, 0.58f)
        set(value) = prefs.edit().putFloat(KEY_VOICE_THRESHOLD, value.coerceIn(0.30f, 0.90f)).apply()

    var ownerVoiceVector: FloatArray?
        get() {
            val raw = prefs.getString(KEY_OWNER_VECTOR, null) ?: return null
            val parts = raw.split(",").mapNotNull { it.toFloatOrNull() }
            return if (parts.size >= 16) parts.toFloatArray() else null
        }
        set(value) {
            if (value == null) prefs.edit().remove(KEY_OWNER_VECTOR).apply()
            else prefs.edit().putString(KEY_OWNER_VECTOR, value.joinToString(",")).apply()
        }

    // Hands-Free & Automations
    var wakeWordEnabled: Boolean
        get() = prefs.getBoolean(KEY_WAKE_WORD, true)
        set(value) = prefs.edit().putBoolean(KEY_WAKE_WORD, value).apply()

    var youtubeAutomationEnabled: Boolean
        get() = prefs.getBoolean(KEY_YOUTUBE_AUTO, true)
        set(value) = prefs.edit().putBoolean(KEY_YOUTUBE_AUTO, value).apply()

    var whatsappAutomationEnabled: Boolean
        get() = prefs.getBoolean(KEY_WHATSAPP_AUTO, true)
        set(value) = prefs.edit().putBoolean(KEY_WHATSAPP_AUTO, value).apply()

    var webResearchEnabled: Boolean
        get() = prefs.getBoolean(KEY_WEB_RESEARCH, true)
        set(value) = prefs.edit().putBoolean(KEY_WEB_RESEARCH, value).apply()

    var silentExecutionMode: Boolean
        get() = prefs.getBoolean(KEY_SILENT_EXECUTION, false)
        set(value) = prefs.edit().putBoolean(KEY_SILENT_EXECUTION, value).apply()

    // Floating Overlay Avatar
    var overlayEnabled: Boolean
        get() = prefs.getBoolean(KEY_OVERLAY_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_OVERLAY_ENABLED, value).apply()

    var avatarVisibilityMode: String
        get() = prefs.getString(KEY_AVATAR_VISIBILITY, "always") ?: "always"
        set(value) = prefs.edit().putString(KEY_AVATAR_VISIBILITY, value).apply()

    var overlayAvatarId: String
        get() = prefs.getString(KEY_OVERLAY_AVATAR, OverlayAvatarType.GHOST.id)
            ?: OverlayAvatarType.GHOST.id
        set(value) = prefs.edit().putString(KEY_OVERLAY_AVATAR, value).apply()

    var overlayDockEdge: String
        get() = prefs.getString(KEY_OVERLAY_DOCK, "right") ?: "right"
        set(value) = prefs.edit().putString(KEY_OVERLAY_DOCK, value).apply()

    var overlayOpacity: Float
        get() = prefs.getFloat(KEY_OVERLAY_OPACITY, 0.96f)
        set(value) = prefs.edit().putFloat(KEY_OVERLAY_OPACITY, value.coerceIn(0.4f, 1.0f)).apply()

    // Privacy Shield
    var privacyShieldEnabled: Boolean
        get() = prefs.getBoolean(KEY_PRIVACY_SHIELD, true)
        set(value) = prefs.edit().putBoolean(KEY_PRIVACY_SHIELD, value).apply()

    var pauseScreenShareOnBanking: Boolean
        get() = prefs.getBoolean(KEY_PAUSE_BANKING, true)
        set(value) = prefs.edit().putBoolean(KEY_PAUSE_BANKING, value).apply()

    var otpAutoDetectEnabled: Boolean
        get() = prefs.getBoolean(KEY_OTP_DETECT, false)
        set(value) = prefs.edit().putBoolean(KEY_OTP_DETECT, value).apply()

    // v2.0 Upgrades: Fast-Path, Notification Announcer, Routines
    var offlineFastPathEnabled: Boolean
        get() = prefs.getBoolean(KEY_OFFLINE_FAST_PATH, true)
        set(value) = prefs.edit().putBoolean(KEY_OFFLINE_FAST_PATH, value).apply()

    var notificationReaderEnabled: Boolean
        get() = prefs.getBoolean(KEY_NOTIF_READER, false)
        set(value) = prefs.edit().putBoolean(KEY_NOTIF_READER, value).apply()

    var routinesJson: String?
        get() = prefs.getString(KEY_ROUTINES_JSON, null)
        set(value) = prefs.edit().putString(KEY_ROUTINES_JSON, value).apply()

    var focusSessionsCount: Int
        get() = prefs.getInt(KEY_FOCUS_SESSIONS, 0)
        set(value) = prefs.edit().putInt(KEY_FOCUS_SESSIONS, value).apply()

    var focusTotalMinutes: Int
        get() = prefs.getInt(KEY_FOCUS_MINUTES, 0)
        set(value) = prefs.edit().putInt(KEY_FOCUS_MINUTES, value).apply()

    // v5.0 Upgrades: Private Vault, SOS Guardian, Driving HUD, Battery Guardian
    var vaultPinHash: String
        get() = securePrefs.getString(KEY_VAULT_PIN_HASH, "")?.trim().orEmpty()
        set(value) = securePrefs.edit().putString(KEY_VAULT_PIN_HASH, value.trim()).apply()

    var vaultAesKeyB64: String
        get() = securePrefs.getString(KEY_VAULT_AES_KEY, "")?.trim().orEmpty()
        set(value) = securePrefs.edit().putString(KEY_VAULT_AES_KEY, value.trim()).apply()

    var vaultBiometricEnabled: Boolean
        get() = prefs.getBoolean(KEY_VAULT_BIOMETRIC, true)
        set(value) = prefs.edit().putBoolean(KEY_VAULT_BIOMETRIC, value).apply()

    var sosCustomMessage: String
        get() = prefs.getString(
            KEY_SOS_MESSAGE,
            "EMERGENCY! I need immediate help. Please check my live GPS location:"
        ) ?: "EMERGENCY! I need immediate help. Please check my live GPS location:"
        set(value) = prefs.edit().putString(KEY_SOS_MESSAGE, value.trim()).apply()

    var sosAutoSiren: Boolean
        get() = prefs.getBoolean(KEY_SOS_SIREN, true)
        set(value) = prefs.edit().putBoolean(KEY_SOS_SIREN, value).apply()

    var sosAutoStrobe: Boolean
        get() = prefs.getBoolean(KEY_SOS_STROBE, true)
        set(value) = prefs.edit().putBoolean(KEY_SOS_STROBE, value).apply()

    var drivingHomeAddress: String
        get() = prefs.getString(KEY_DRIVING_HOME, "")?.trim().orEmpty()
        set(value) = prefs.edit().putString(KEY_DRIVING_HOME, value.trim()).apply()

    var drivingWorkAddress: String
        get() = prefs.getString(KEY_DRIVING_WORK, "")?.trim().orEmpty()
        set(value) = prefs.edit().putString(KEY_DRIVING_WORK, value.trim()).apply()

    var drivingAutoReplyText: String
        get() = prefs.getString(KEY_DRIVING_REPLY, "I'm driving right now, will call you back shortly.")
            ?: "I'm driving right now, will call you back shortly."
        set(value) = prefs.edit().putString(KEY_DRIVING_REPLY, value.trim()).apply()

    var batteryGuardianEnabled: Boolean
        get() = prefs.getBoolean(KEY_BATT_GUARD_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_BATT_GUARD_ENABLED, value).apply()

    var batteryChargeLimitPct: Int
        get() = prefs.getInt(KEY_BATT_CHARGE_LIMIT, 85)
        set(value) = prefs.edit().putInt(KEY_BATT_CHARGE_LIMIT, value.coerceIn(70, 100)).apply()

    var batteryLowAlertPct: Int
        get() = prefs.getInt(KEY_BATT_LOW_LIMIT, 20)
        set(value) = prefs.edit().putInt(KEY_BATT_LOW_LIMIT, value.coerceIn(10, 35)).apply()

    // v6.0 Upgrades: Telemetry HUD, Air Gestures, Anti-Theft, Caller Guardian
    var telemetryHudEnabled: Boolean
        get() = prefs.getBoolean(KEY_TELEMETRY_HUD, false)
        set(value) = prefs.edit().putBoolean(KEY_TELEMETRY_HUD, value).apply()

    var shakeWakeEnabled: Boolean
        get() = prefs.getBoolean(KEY_SHAKE_WAKE, false)
        set(value) = prefs.edit().putBoolean(KEY_SHAKE_WAKE, value).apply()

    var proximityWaveEnabled: Boolean
        get() = prefs.getBoolean(KEY_PROXIMITY_WAVE, false)
        set(value) = prefs.edit().putBoolean(KEY_PROXIMITY_WAVE, value).apply()

    var flipSilenceEnabled: Boolean
        get() = prefs.getBoolean(KEY_FLIP_SILENCE, false)
        set(value) = prefs.edit().putBoolean(KEY_FLIP_SILENCE, value).apply()

    var antiTheftArmed: Boolean
        get() = prefs.getBoolean(KEY_ANTI_THEFT_ARMED, false)
        set(value) = prefs.edit().putBoolean(KEY_ANTI_THEFT_ARMED, value).apply()

    var callerGuardianEnabled: Boolean
        get() = prefs.getBoolean(KEY_CALLER_GUARDIAN, true)
        set(value) = prefs.edit().putBoolean(KEY_CALLER_GUARDIAN, value).apply()

    fun clearAllSettings() {
        prefs.edit().clear().apply()
        securePrefs.edit().clear().apply()
        _themeFlow.value = "sunset"
        _customBgFlow.value = "#FDF4EE"
    }

    companion object {
        private const val KEY_APP_THEME = "app_theme"
        private const val KEY_CUSTOM_BG_HEX = "custom_bg_hex"
        private const val KEY_API_KEY = "gemini_api_key"
        private const val KEY_CUSTOM_GATEWAY = "custom_gateway_url"
        private const val KEY_MODEL = "gemini_model"
        private const val KEY_VOICE = "gemini_voice"
        private const val KEY_PERSONA = "persona_id"
        private const val KEY_USER_NAME = "preferred_user_name"
        private const val KEY_LANGUAGE = "spoken_language"
        private const val KEY_ENFORCE_OWNER_VOICE = "enforce_owner_voice"
        private const val KEY_VOICE_STRICTNESS = "voice_strictness"
        private const val KEY_VOICE_THRESHOLD = "voice_threshold"
        private const val KEY_OWNER_VECTOR = "owner_voice_vector"
        private const val KEY_WAKE_WORD = "wake_word_enabled"
        private const val KEY_YOUTUBE_AUTO = "youtube_auto"
        private const val KEY_WHATSAPP_AUTO = "whatsapp_auto"
        private const val KEY_WEB_RESEARCH = "web_research"
        private const val KEY_SILENT_EXECUTION = "silent_execution_mode"
        private const val KEY_OVERLAY_ENABLED = "overlay_enabled"
        private const val KEY_AVATAR_VISIBILITY = "avatar_visibility_mode"
        private const val KEY_OVERLAY_AVATAR = "key_task_overlay_avatar"
        private const val KEY_OVERLAY_DOCK = "overlay_dock_edge"
        private const val KEY_OVERLAY_OPACITY = "overlay_opacity"
        private const val KEY_PRIVACY_SHIELD = "privacy_shield_enabled"
        private const val KEY_PAUSE_BANKING = "pause_screen_share_banking"
        private const val KEY_OTP_DETECT = "otp_auto_detect"
        private const val KEY_OFFLINE_FAST_PATH = "offline_fast_path_enabled"
        private const val KEY_NOTIF_READER = "notification_reader_enabled"
        private const val KEY_ROUTINES_JSON = "custom_routines_json"
        private const val KEY_FOCUS_SESSIONS = "focus_sessions_count"
        private const val KEY_FOCUS_MINUTES = "focus_total_minutes"
        private const val KEY_VAULT_PIN_HASH = "vault_pin_hash"
        private const val KEY_VAULT_AES_KEY = "vault_aes_key_b64"
        private const val KEY_VAULT_BIOMETRIC = "vault_biometric_enabled"
        private const val KEY_SOS_MESSAGE = "sos_custom_message"
        private const val KEY_SOS_SIREN = "sos_auto_siren"
        private const val KEY_SOS_STROBE = "sos_auto_strobe"
        private const val KEY_DRIVING_HOME = "driving_home_address"
        private const val KEY_DRIVING_WORK = "driving_work_address"
        private const val KEY_DRIVING_REPLY = "driving_auto_reply_text"
        private const val KEY_BATT_GUARD_ENABLED = "battery_guardian_enabled"
        private const val KEY_BATT_CHARGE_LIMIT = "battery_charge_limit_pct"
        private const val KEY_BATT_LOW_LIMIT = "battery_low_alert_pct"
        private const val KEY_TELEMETRY_HUD = "v6_telemetry_hud_enabled"
        private const val KEY_SHAKE_WAKE = "v6_shake_wake_enabled"
        private const val KEY_PROXIMITY_WAVE = "v6_proximity_wave_enabled"
        private const val KEY_FLIP_SILENCE = "v6_flip_silence_enabled"
        private const val KEY_ANTI_THEFT_ARMED = "v6_anti_theft_armed"
        private const val KEY_CALLER_GUARDIAN = "v6_caller_guardian_enabled"
    }
}
