package com.myjarvis.assistant.data.routines

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.provider.AlarmClock
import android.provider.Settings
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.myjarvis.assistant.data.prefs.JarvisPreferences

data class RoutineAction(
    val type: String, // "brightness", "volume", "flashlight", "dnd", "timer", "silent_mode", "open_app"
    val value: String
)

data class VoiceRoutine(
    val id: String,
    val name: String,
    val triggerPhrase: String,
    val enabled: Boolean = true,
    val actions: List<RoutineAction>,
    val scheduleTime: String? = null, // "HH:mm" 24h format e.g. "23:00"
    val triggerOnLowBattery: Boolean = false
)

object RoutineRepository {
    private val gson = Gson()

    fun getRoutines(prefs: JarvisPreferences): List<VoiceRoutine> {
        val raw = prefs.routinesJson
        if (raw.isNullOrBlank()) {
            val defaults = defaultRoutines()
            saveRoutines(prefs, defaults)
            return defaults
        }
        return try {
            val type = object : TypeToken<List<VoiceRoutine>>() {}.type
            gson.fromJson<List<VoiceRoutine>>(raw, type) ?: defaultRoutines()
        } catch (_: Exception) {
            defaultRoutines()
        }
    }

    fun saveRoutines(prefs: JarvisPreferences, list: List<VoiceRoutine>) {
        prefs.routinesJson = gson.toJson(list)
    }

    fun findMatchingRoutine(prefs: JarvisPreferences, utterance: String): VoiceRoutine? {
        val q = utterance.trim().lowercase()
        if (q.length < 3) return null
        return getRoutines(prefs).firstOrNull { r ->
            r.enabled && (q.contains(r.triggerPhrase.lowercase()) || q.contains(r.name.lowercase()))
        }
    }

    fun executeRoutine(context: Context, prefs: JarvisPreferences, routine: VoiceRoutine): String {
        val log = mutableListOf<String>()
        for (act in routine.actions) {
            try {
                when (act.type) {
                    "brightness" -> {
                        val pct = act.value.toIntOrNull()?.coerceIn(5, 100) ?: 50
                        if (Settings.System.canWrite(context)) {
                            Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, 0)
                            Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, (pct * 255) / 100)
                            log.add("Brightness $pct%")
                        } else {
                            log.add("Brightness skipped (Write Settings needed)")
                        }
                    }
                    "volume" -> {
                        val pct = act.value.toIntOrNull()?.coerceIn(0, 100) ?: 50
                        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                        am.setStreamVolume(AudioManager.STREAM_MUSIC, (pct * max) / 100, 0)
                        log.add("Volume $pct%")
                    }
                    "flashlight" -> {
                        val on = act.value.equals("on", ignoreCase = true) || act.value == "true"
                        val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
                        val id = cm.cameraIdList.firstOrNull {
                            cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                        }
                        if (id != null) {
                            cm.setTorchMode(id, on)
                            log.add("Torch ${if (on) "ON" else "OFF"}")
                        }
                    }
                    "dnd" -> {
                        val on = act.value.equals("on", ignoreCase = true) || act.value == "true"
                        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                        if (nm.isNotificationPolicyAccessGranted) {
                            nm.setInterruptionFilter(
                                if (on) NotificationManager.INTERRUPTION_FILTER_PRIORITY
                                else NotificationManager.INTERRUPTION_FILTER_ALL
                            )
                            log.add("DND ${if (on) "ON" else "OFF"}")
                        } else {
                            log.add("DND skipped (grant DND access)")
                        }
                    }
                    "silent_mode" -> {
                        val on = act.value.equals("on", ignoreCase = true) || act.value == "true"
                        prefs.silentExecutionMode = on
                        log.add("Silent Execution ${if (on) "ON" else "OFF"}")
                    }
                    "timer" -> {
                        val mins = act.value.toIntOrNull()?.coerceAtLeast(1) ?: 10
                        val i = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                            putExtra(AlarmClock.EXTRA_LENGTH, mins * 60)
                            putExtra(AlarmClock.EXTRA_MESSAGE, routine.name)
                            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(i)
                        log.add("${mins}m timer set")
                    }
                    "open_app" -> {
                        val pm = context.packageManager
                        val target = act.value.trim().lowercase()
                        val apps = pm.queryIntentActivities(
                            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0
                        )
                        val match = apps.firstOrNull { it.loadLabel(pm).toString().lowercase().contains(target) }
                        if (match != null) {
                            pm.getLaunchIntentForPackage(match.activityInfo.packageName)
                                ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                ?.let { context.startActivity(it) }
                            log.add("Opened ${match.loadLabel(pm)}")
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }
        return "Routine '${routine.name}' executed: ${log.joinToString(" • ").ifBlank { "Done" }}"
    }

    private fun defaultRoutines(): List<VoiceRoutine> = listOf(
        VoiceRoutine(
            id = "good_night",
            name = "Good Night Mode",
            triggerPhrase = "good night jarvis",
            actions = listOf(
                RoutineAction("brightness", "12"),
                RoutineAction("volume", "0"),
                RoutineAction("flashlight", "off"),
                RoutineAction("dnd", "on")
            )
        ),
        VoiceRoutine(
            id = "study_focus",
            name = "Study Focus",
            triggerPhrase = "study mode",
            actions = listOf(
                RoutineAction("dnd", "on"),
                RoutineAction("silent_mode", "on"),
                RoutineAction("timer", "25")
            )
        ),
        VoiceRoutine(
            id = "morning_boost",
            name = "Morning Boost",
            triggerPhrase = "morning mode",
            actions = listOf(
                RoutineAction("dnd", "off"),
                RoutineAction("brightness", "75"),
                RoutineAction("volume", "65"),
                RoutineAction("silent_mode", "off")
            )
        )
    )
}
