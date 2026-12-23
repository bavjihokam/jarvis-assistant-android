package com.myjarvis.assistant.automation

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import android.provider.AlarmClock
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.view.KeyEvent
import com.myjarvis.assistant.JarvisApp
import com.myjarvis.assistant.automation.accessibility.JarvisAccessibilityService
import com.myjarvis.assistant.data.prefs.JarvisPreferences
import com.myjarvis.assistant.data.routines.RoutineRepository
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class LocalFastPathRouter(
    private val context: Context,
    private val prefs: JarvisPreferences
) {
    private var tts: TextToSpeech? = null
    @Volatile
    private var ttsReady = false

    init {
        try {
            tts = TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    tts?.language = Locale.getDefault()
                    ttsReady = true
                }
            }
        } catch (_: Exception) {
        }
    }

    fun speakLocal(text: String) {
        if (prefs.silentExecutionMode || !ttsReady || text.isBlank()) return
        try {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jarvis_fastpath_${System.currentTimeMillis()}")
        } catch (_: Exception) {
        }
    }

    fun shutdown() {
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {
        }
    }

    /**
     * Tries to execute instant offline commands (< 100ms, zero API cost).
     * Returns reply string if handled locally, or null to let Gemini handle it.
     */
    fun tryExecuteLocally(rawInput: String): String? {
        if (!prefs.offlineFastPathEnabled) return null
        val q = rawInput.trim().lowercase()
        if (q.isEmpty()) return null

        // 0. Direct voice reply to last incoming notification
        val replyMatch = Regex("^(?:jarvis\\s+)?reply\\s+(?:saying\\s+|that\\s+)?(.+)$").find(q)
        if (replyMatch != null && JarvisNotificationListenerService.lastIncoming != null) {
            val msg = rawInput.trim().substring(replyMatch.range.first).replace(Regex("(?i)^(?:jarvis\\s+)?reply\\s+(?:saying\\s+|that\\s+)?"), "").trim()
            val (ok, res) = JarvisNotificationListenerService.replyToLast(msg)
            if (ok) return res
        }

        // 1. Custom Voice Routines / Macros
        RoutineRepository.findMatchingRoutine(prefs, q)?.let { routine ->
            return RoutineRepository.executeRoutine(context, prefs, routine)
        }

        // 1b. Universal Offline Media Controls (0.1s across Spotify/YouTube/Reels/Music)
        if (Regex("\\b(next song|next track|agla gaana|agla gana|skip song|skip track)\\b").containsMatchIn(q)) {
            dispatchMediaKey(context, KeyEvent.KEYCODE_MEDIA_NEXT)
            return "Skipped to next track."
        }
        if (Regex("\\b(previous song|previous track|pichla gaana|pichla gana|prev song)\\b").containsMatchIn(q)) {
            dispatchMediaKey(context, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            return "Playing previous track."
        }
        if (Regex("\\b(pause music|pause song|resume music|play music|gaana roko|music roko|gaana chalao|play pause)\\b").containsMatchIn(q)) {
            dispatchMediaKey(context, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            return "Toggled media playback."
        }

        // 1c. Quick Voice Expense Logging ("spent 250 on chai" / "300 rupaye petrol par kharch")
        val expEn = Regex("(?:spent|paid|expense|kharch)\\s*(?:rs\\.?|₹|inr)?\\s*(\\d+(?:\\.\\d+)?)\\s*(?:rs|rupees|rupaye|₹)?\\s*(?:on|for|pe|par)?\\s*(.+)").find(q)
        val expHi = Regex("(\\d+(?:\\.\\d+)?)\\s*(?:rs|rupees|rupaye|₹)\\s+(.+?)\\s*(?:par|pe|ka|ke)?\\s*(?:kharch|spend|diye|lage)").find(q)
        if (expEn != null || expHi != null) {
            val amt = (expEn?.groupValues?.get(1) ?: expHi?.groupValues?.get(1))?.toDoubleOrNull()
            val note = (expEn?.groupValues?.get(2) ?: expHi?.groupValues?.get(2))?.trim().orEmpty()
            if (amt != null && amt > 0) {
                val cat = when {
                    note.contains("chai") || note.contains("food") || note.contains("lunch") || note.contains("dinner") || note.contains("khana") -> "Food"
                    note.contains("petrol") || note.contains("uber") || note.contains("auto") || note.contains("bus") || note.contains("travel") -> "Travel"
                    note.contains("bill") || note.contains("rent") || note.contains("recharge") -> "Bills"
                    else -> "General"
                }
                JarvisApp.instance.memoryDb.addExpense(amt, cat, note.ifBlank { cat })
                return "Logged ₹${"%.0f".format(amt)} under $cat ($note). Today's total: ₹${"%.0f".format(JarvisApp.instance.memoryDb.getTodayExpenseTotal())}."
            }
        }
        if (Regex("\\b(aaj ka kharcha|today'?s expense|total expense|kitna kharch)\\b").containsMatchIn(q)) {
            val today = JarvisApp.instance.memoryDb.getTodayExpenseTotal()
            val all = JarvisApp.instance.memoryDb.getExpenses().sumOf { it.amount }
            return "Today's expenses: ₹${"%.0f".format(today)} (All-time logged: ₹${"%.0f".format(all)})."
        }

        // 1d. Quick Voice Reminder ("remind me in 10 minutes to drink water")
        val remMatch = Regex("remind\\s+me\\s+in\\s+(\\d+)\\s*(minute|min|hour|hr)s?\\s*(?:to|about)?\\s*(.+)").find(q)
        if (remMatch != null) {
            val n = remMatch.groupValues[1].toLongOrNull() ?: 5L
            val isHr = remMatch.groupValues[2].startsWith("h")
            val title = remMatch.groupValues[3].trim().ifEmpty { "JARVIS Reminder" }
            val triggerAt = System.currentTimeMillis() + (if (isHr) n * 3600_000L else n * 60_000L)
            val id = JarvisApp.instance.memoryDb.addReminder(title, triggerAt)
            ReminderReceiver.schedule(context, id, title, triggerAt)
            return "Reminder set in $n ${if (isHr) "hour(s)" else "minute(s)"}: \"$title\"."
        }

        // 2. Flashlight / Torch
        if (Regex("\\b(torch|flashlight|flash\\s*light)\\b").containsMatchIn(q)) {
            val turnOff = Regex("\\b(off|band|disable|close|stop)\\b").containsMatchIn(q)
            val turnOn = Regex("\\b(on|chalu|jalao|enable|start|open)\\b").containsMatchIn(q)
            if (turnOn || turnOff) {
                val enable = turnOn && !turnOff
                val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
                val id = cm.cameraIdList.firstOrNull {
                    cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                } ?: return "No flashlight found on this device."
                cm.setTorchMode(id, enable)
                return if (enable) "Flashlight turned ON." else "Flashlight turned OFF."
            }
        }

        // 3. Volume Control
        if (Regex("\\b(volume|awaaz|sound)\\b").containsMatchIn(q)) {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            val num = Regex("(\\d{1,3})").find(q)?.groupValues?.get(1)?.toIntOrNull()
            when {
                num != null -> {
                    val pct = num.coerceIn(0, 100)
                    am.setStreamVolume(AudioManager.STREAM_MUSIC, (pct * max) / 100, AudioManager.FLAG_SHOW_UI)
                    return "Volume set to $pct%."
                }
                Regex("\\b(mute|zero|silent|band)\\b").containsMatchIn(q) -> {
                    am.setStreamVolume(AudioManager.STREAM_MUSIC, 0, AudioManager.FLAG_SHOW_UI)
                    return "Media volume muted."
                }
                Regex("\\b(full|max|100)\\b").containsMatchIn(q) -> {
                    am.setStreamVolume(AudioManager.STREAM_MUSIC, max, AudioManager.FLAG_SHOW_UI)
                    return "Media volume set to maximum."
                }
                Regex("\\b(up|increase|badhao|zyada)\\b").containsMatchIn(q) -> {
                    am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                    return "Volume increased."
                }
                Regex("\\b(down|decrease|kam|low)\\b").containsMatchIn(q) -> {
                    am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
                    return "Volume decreased."
                }
            }
        }

        // 4. Brightness Control
        if (Regex("\\b(brightness|roshni)\\b").containsMatchIn(q)) {
            val num = Regex("(\\d{1,3})").find(q)?.groupValues?.get(1)?.toIntOrNull()
            val pct = when {
                num != null -> num.coerceIn(5, 100)
                Regex("\\b(full|max|high)\\b").containsMatchIn(q) -> 95
                Regex("\\b(low|dim|min|kam)\\b").containsMatchIn(q) -> 15
                else -> null
            }
            if (pct != null) {
                if (!Settings.System.canWrite(context)) {
                    return "Grant Write Settings permission to adjust brightness."
                }
                Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, 0)
                Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, (pct * 255) / 100)
                return "Brightness set to $pct%."
            }
        }

        // 5. Battery Status
        if (Regex("\\b(battery|charge|charging)\\b").containsMatchIn(q) &&
            Regex("\\b(status|kitni|how much|percent|level|check|hai|left)\\b").containsMatchIn(q)
        ) {
            return getBatterySummary(context)
        }

        // 6. Storage Status
        if (Regex("\\b(storage|space|memory space)\\b").containsMatchIn(q) &&
            Regex("\\b(check|kitni|free|left|available|status)\\b").containsMatchIn(q)
        ) {
            return getStorageSummary()
        }

        // 7. Time & Date
        if (Regex("\\b(what time|current time|time kya|samay|kitne baje)\\b").containsMatchIn(q)) {
            val t = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())
            return "It is $t right now."
        }
        if (Regex("\\b(today'?s date|what date|aaj ki date|aaj kya tarikh|tarikh)\\b").containsMatchIn(q)) {
            val d = SimpleDateFormat("EEEE, dd MMMM yyyy", Locale.getDefault()).format(Date())
            return "Today is $d."
        }

        // 8. Screenshot
        if (Regex("\\b(screenshot|screen shot)\\b").containsMatchIn(q)) {
            val ok = JarvisAccessibilityService.instance?.takeScreenshotAction() == true
            return if (ok) "Screenshot captured." else "Enable Accessibility Service to capture screenshots."
        }

        // 9. Quick Timer ("set timer for 5 minutes" / "5 minute ka timer")
        if (Regex("\\b(timer)\\b").containsMatchIn(q)) {
            val m = Regex("(\\d+)\\s*(second|sec|minute|min|hour|hr)").find(q)
            if (m != null) {
                val n = m.groupValues[1].toIntOrNull() ?: 1
                val unit = m.groupValues[2]
                val secs = when {
                    unit.startsWith("sec") -> n
                    unit.startsWith("h") -> n * 3600
                    else -> n * 60
                }
                val i = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                    putExtra(AlarmClock.EXTRA_LENGTH, secs)
                    putExtra(AlarmClock.EXTRA_MESSAGE, "JARVIS Timer")
                    putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(i)
                return "Timer set for $n $unit."
            }
        }

        // 10. Quick Alarm ("set alarm for 7:30 am" / "set alarm at 6 am")
        if (Regex("\\b(alarm)\\b").containsMatchIn(q)) {
            val m = Regex("(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)?").find(q)
            if (m != null) {
                var hr = m.groupValues[1].toIntOrNull() ?: 7
                val min = m.groupValues[2].toIntOrNull() ?: 0
                val ampm = m.groupValues[3]
                if (ampm == "pm" && hr in 1..11) hr += 12
                if (ampm == "am" && hr == 12) hr = 0
                hr = hr.coerceIn(0, 23)
                val i = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                    putExtra(AlarmClock.EXTRA_HOUR, hr)
                    putExtra(AlarmClock.EXTRA_MINUTES, min.coerceIn(0, 59))
                    putExtra(AlarmClock.EXTRA_MESSAGE, "JARVIS Alarm")
                    putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(i)
                return "Alarm set for %02d:%02d.".format(hr, min)
            }
        }

        // 11. Instant Open App ("open whatsapp" / "youtube kholo")
        val openEn = Regex("^(?:hey jarvis\\s+|jarvis\\s+)?(?:open|launch)\\s+([a-z0-9\\s]{2,24})$").find(q)
        val openHi = Regex("^(?:hey jarvis\\s+|jarvis\\s+)?([a-z0-9\\s]{2,24})\\s+(?:kholo|open karo|chalu karo)$").find(q)
        val appName = (openEn?.groupValues?.get(1) ?: openHi?.groupValues?.get(1))?.trim()
        if (!appName.isNullOrBlank() && !appName.contains(" and ") && !appName.contains(" aur ")) {
            val pm = context.packageManager
            val apps = pm.queryIntentActivities(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0
            )
            val match = apps.firstOrNull { it.loadLabel(pm).toString().lowercase() == appName }
                ?: apps.firstOrNull { it.loadLabel(pm).toString().lowercase().contains(appName) }
            if (match != null) {
                pm.getLaunchIntentForPackage(match.activityInfo.packageName)
                    ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    ?.let {
                        context.startActivity(it)
                        return "Opened ${match.loadLabel(pm)}."
                    }
            }
        }

        return null
    }

    companion object {
        fun dispatchMediaKey(context: Context, keyCode: Int) {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
        }

        fun getBatterySummary(context: Context): String {
            val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
            val pct = if (level >= 0 && scale > 0) (level * 100) / scale else -1
            val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
            val tempC = (intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f
            return "Battery is at $pct%${if (charging) " (Charging)" else ""}, temperature ${"%.1f".format(tempC)}°C."
        }

        fun getStorageSummary(): String {
            val stat = StatFs(Environment.getDataDirectory().path)
            val freeGb = stat.availableBytes / (1024.0 * 1024.0 * 1024.0)
            val totalGb = stat.totalBytes / (1024.0 * 1024.0 * 1024.0)
            return "Storage: ${"%.1f".format(freeGb)} GB free out of ${"%.1f".format(totalGb)} GB."
        }
    }
}
