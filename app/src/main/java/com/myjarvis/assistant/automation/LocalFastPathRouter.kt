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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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

        // 0. Emergency SOS Offline Voice Trigger
        if (Regex("\\b(stop sos|cancel sos|sos band|siren band)\\b").containsMatchIn(q)) {
            SosEngine.stopSos(context)
            return "Emergency SOS siren and strobe stopped."
        }
        if (Regex("\\b(jarvis sos|emergency sos|trigger sos|sos mode|help me emergency)\\b").containsMatchIn(q)) {
            return SosEngine.triggerSos(context, startAlerts = true)
        }

        // 0b. Driving HUD Mode Launch
        if (Regex("\\b(driving mode|driving hud|car mode|bike mode)\\b").containsMatchIn(q)) {
            val i = Intent(context, com.myjarvis.assistant.ui.driving.DrivingHudActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(i)
            return "Launched JARVIS Driving Hands-Free HUD."
        }

        // 0b2. v6.0 Autonomous OS Fast-Path (Auto-Pilot Stop, Telemetry HUD, Anti-Theft, Macros, Diagnostics, Interpreter)
        if (Regex("\\b(stop autopilot|autopilot band|stop auto pilot|stop agent)\\b").containsMatchIn(q)) {
            return AutonomousAgentEngine.stop()
        }
        if (Regex("\\b(play first video|first video play|pehla video chalao|first video chalao|pehla video play|tap first item|पहला वीडियो|फर्स्ट वीडियो)\\b").containsMatchIn(q)) {
            val acc = JarvisAccessibilityService.instance
                ?: return "Enable Accessibility Service to tap the first video."
            val (_, msg) = acc.tapFirstContentItem()
            return msg
        }
        if (Regex("\\b(telemetry hud on|hud on|show hud|sci fi hud)\\b").containsMatchIn(q)) {
            prefs.telemetryHudEnabled = true
            com.myjarvis.assistant.background.JarvisConversationService.sendAction(
                context, com.myjarvis.assistant.background.JarvisConversationService.ACTION_REFRESH_TELEMETRY_HUD
            )
            return "Iron-Man Telemetry HUD enabled."
        }
        if (Regex("\\b(telemetry hud off|hud off|hide hud|hud band)\\b").containsMatchIn(q)) {
            prefs.telemetryHudEnabled = false
            com.myjarvis.assistant.background.JarvisConversationService.sendAction(
                context, com.myjarvis.assistant.background.JarvisConversationService.ACTION_REFRESH_TELEMETRY_HUD
            )
            return "Telemetry HUD hidden."
        }
        if (Regex("\\b(anti theft on|arm anti theft|pocket guard on|intruder guard on)\\b").containsMatchIn(q)) {
            prefs.antiTheftArmed = true
            com.myjarvis.assistant.background.JarvisConversationService.sendAction(
                context, com.myjarvis.assistant.background.JarvisConversationService.ACTION_REFRESH_SENSORS
            )
            return "Anti-Theft Pocket & Charger Guard ARMED!"
        }
        if (Regex("\\b(anti theft off|disarm anti theft|stop anti theft|pocket guard off)\\b").containsMatchIn(q)) {
            SensorGestureGuardian.disarmAlarm(context)
            com.myjarvis.assistant.background.JarvisConversationService.sendAction(
                context, com.myjarvis.assistant.background.JarvisConversationService.ACTION_REFRESH_SENSORS
            )
            return "Anti-Theft Guard disarmed."
        }
        if (Regex("\\b(start recording macro|record macro|macro record karo)\\b").containsMatchIn(q)) {
            return MacroRecorderManager.startRecording()
        }
        if (Regex("\\b(stop recording macro|stop macro|macro band karo)\\b").containsMatchIn(q)) {
            MacroRecorderManager.stopReplay()
            return if (MacroRecorderManager.isRecording.value) MacroRecorderManager.stopRecording() else "Macro stopped."
        }
        val runMacroMatch = Regex("(?:run macro|play macro|macro chalao)\\s+(.+)").find(q)
        if (runMacroMatch != null) {
            val mName = runMacroMatch.groupValues[1].trim()
            val macro = JarvisApp.instance.memoryDb.findMacroByName(mName)
            return if (macro != null) MacroRecorderManager.replayMacro(context, macro)
            else "No saved macro found matching '$mName'."
        }
        if (Regex("\\b(face to face|dual translator|live interpreter)\\b").containsMatchIn(q)) {
            context.startActivity(
                Intent(context, com.myjarvis.assistant.ui.interpreter.FaceToFaceInterpreterActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return "Opened Face-to-Face Dual-Screen Interpreter."
        }
        if (Regex("\\b(network radar|metal detector|cyber diagnostics|sensor lab|large files)\\b").containsMatchIn(q)) {
            context.startActivity(
                Intent(context, com.myjarvis.assistant.ui.diagnostics.CyberDiagnosticsActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return "Opened JARVIS Cyber Diagnostics & Sensor Radar Lab."
        }
        if (Regex("\\b(open second brain|my documents|second brain)\\b").containsMatchIn(q)) {
            context.startActivity(
                Intent(context, com.myjarvis.assistant.ui.brain.SecondBrainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return "Opened JARVIS Second Brain Document Library."
        }

        // 0c. Voice Habit Logging & Status ("jarvis workout done", "drank water", "aaj ki habits")
        if (Regex("\\b(aaj ki habits|my habits|habit status|habits progress)\\b").containsMatchIn(q)) {
            val today = com.myjarvis.assistant.ui.habits.HabitDateHelper.todayKey()
            return JarvisApp.instance.memoryDb.getTodayHabitsSummary(today)
        }
        val habitDone = Regex("(?:mark\\s+)?(water|paani|workout|exercise|reading|coding|meditation|walk)\\s*(?:done|complete|completed|ho gaya|pi liya|kar liya)").find(q)
            ?: Regex("(?:drank|completed|finished|done)\\s+(water|paani|workout|exercise|reading|coding|meditation|walk)").find(q)
        if (habitDone != null) {
            val rawName = habitDone.groupValues[1].let { if (it == "paani") "water" else it }
            val today = com.myjarvis.assistant.ui.habits.HabitDateHelper.todayKey()
            val (_, msg) = JarvisApp.instance.memoryDb.logHabitByName(rawName, today, 1)
            return msg
        }

        // 0d. Full Device Health / RAM / Battery Temp Check
        if (Regex("\\b(device health|system health|ram status|ram usage|battery temp|battery temperature)\\b").containsMatchIn(q)) {
            return BatteryGuardianMonitor.buildVoiceHealthSummary(context)
        }

        // 0d2. Deep Offline Phone Controls (v5.1.0): Notifications, Lock, Recents, Ringer, Quick Tiles
        if (Regex("\\b(clear notifications?|notification clear|notifications? hatao|saari notifications? clear|dismiss notifications?)\\b").containsMatchIn(q)) {
            val (_, msg) = JarvisNotificationListenerService.clearAllNotifications()
            return msg
        }
        if (Regex("\\b(read notifications?|kya notification|notifications? padho|mere notifications?)\\b").containsMatchIn(q)) {
            return JarvisNotificationListenerService.getActiveNotificationsSummary()
        }
        if (Regex("\\b(lock screen|phone lock|screen lock karo|lock my phone)\\b").containsMatchIn(q)) {
            val ok = JarvisAccessibilityService.instance?.lockScreenAction() == true
            return if (ok) "Locked phone screen." else "Enable Accessibility Service to lock screen."
        }
        if (Regex("\\b(close all apps|clear recents|background apps? band|saare apps? band)\\b").containsMatchIn(q)) {
            val (_, msg) = JarvisAccessibilityService.instance?.clearRecentsApps()
                ?: (false to "Enable Accessibility Service to close background apps.")
            return msg
        }
        if (Regex("\\b(silent mode|phone silent|ring silent)\\b").containsMatchIn(q)) {
            return try {
                (context.getSystemService(Context.AUDIO_SERVICE) as AudioManager).ringerMode = AudioManager.RINGER_MODE_SILENT
                "Phone set to Silent mode."
            } catch (_: Exception) { "Grant DND access for Silent mode." }
        }
        if (Regex("\\b(vibrate mode|phone vibrate)\\b").containsMatchIn(q)) {
            (context.getSystemService(Context.AUDIO_SERVICE) as AudioManager).ringerMode = AudioManager.RINGER_MODE_VIBRATE
            return "Phone set to Vibrate mode."
        }
        if (Regex("\\b(ring mode|normal mode|sound normal|unmute phone)\\b").containsMatchIn(q)) {
            (context.getSystemService(Context.AUDIO_SERVICE) as AudioManager).ringerMode = AudioManager.RINGER_MODE_NORMAL
            return "Phone set to Normal Ring mode."
        }
        if (Regex("\\b(take selfie|selfie lo|selfie kheecho|front camera selfie)\\b").containsMatchIn(q)) {
            val i = Intent(android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                putExtra("android.intent.extras.CAMERA_FACING", 1)
                putExtra("android.intent.extras.LENS_FACING_FRONT", 1)
                putExtra("android.intent.extra.USE_FRONT_CAMERA", true)
            }
            context.startActivity(i)
            val (_, msg) = JarvisAccessibilityService.instance?.triggerCameraCapture(wantFront = true)
                ?: (true to "Opened Front Camera!")
            return msg
        }

        // 0d3. v5.2.0 Deep Controls: Auto-Scroll Reels/Shorts, Sleep Timer / Delayed Action, Offline Math
        if (Regex("\\b(stop auto\\s*scroll|auto\\s*scroll band|auto\\s*scroll off|scroll band)\\b").containsMatchIn(q)) {
            JarvisAccessibilityService.instance?.stopAutoScroll()
            return "Auto-scroll stopped."
        }
        if (Regex("\\b(auto\\s*scroll|reel scroll|shorts? scroll)\\b").containsMatchIn(q)) {
            val sec = Regex("(\\d+)\\s*(?:sec|second)").find(q)?.groupValues?.get(1)?.toIntOrNull() ?: 12
            val acc = JarvisAccessibilityService.instance
                ?: return "Enable Accessibility Service for hands-free auto-scroll."
            return acc.startAutoScroll(sec, "down")
        }
        val sleepMatch = Regex("(?:after|in)\\s+(\\d+)\\s*(min|minute|sec|second)s?\\s+(?:stop music|pause music|band|off|silent|lock)").find(q)
            ?: Regex("(\\d+)\\s*(min|minute|sec|second)s?\\s+(?:baad|ke baad)\\s+(.+)").find(q)
        if (sleepMatch != null) {
            val n = sleepMatch.groupValues[1].toLongOrNull() ?: 5L
            val isMin = sleepMatch.groupValues[2].startsWith("m")
            val delaySec = (if (isMin) n * 60L else n).coerceIn(5L, 7200L)
            val actionTag = when {
                q.contains("torch") || q.contains("flash") -> "flashlight_off"
                q.contains("silent") -> "ring_silent"
                q.contains("lock") -> "lock_screen"
                q.contains("scroll") -> "auto_scroll_stop"
                else -> "media_pause"
            }
            scheduleDelayedSystemAction(context, delaySec, actionTag)
            return "Scheduled '$actionTag' after $n ${if (isMin) "minute(s)" else "second(s)"}."
        }
        tryOfflineMath(q)?.let { return it }

        // 0d4. v5.3.0 Smart Phone Modes, 4-Stream Volume, Audio-Book Screen Reader, Fast Scroll & Checklist
        if (Regex("\\b(cinema mode|movie mode)\\b").containsMatchIn(q)) return applySmartMode(context, "cinema")
        if (Regex("\\b(outdoor mode|sunlight mode|bright mode)\\b").containsMatchIn(q)) return applySmartMode(context, "outdoor")
        if (Regex("\\b(meeting mode|office mode)\\b").containsMatchIn(q)) return applySmartMode(context, "meeting")
        if (Regex("\\b(gaming mode|gaming boost|game boost)\\b").containsMatchIn(q)) return applySmartMode(context, "gaming")
        if (Regex("\\b(ultra battery|battery save mode|power save mode)\\b").containsMatchIn(q)) return applySmartMode(context, "ultra_battery")

        if (Regex("\\b(all sounds? mute|sab mute|mute everything|sabhi sound band)\\b").containsMatchIn(q)) {
            return setStreamVolumePercent(context, "all_mute", 0)
        }
        if (Regex("\\b(alarm volume)\\b").containsMatchIn(q)) {
            val pct = Regex("(\\d{1,3})").find(q)?.groupValues?.get(1)?.toIntOrNull()
                ?: if (q.contains("full") || q.contains("max")) 100 else if (q.contains("low") || q.contains("kam")) 25 else 75
            return setStreamVolumePercent(context, "alarm", pct)
        }
        if (Regex("\\b(ringtone volume|ring volume)\\b").containsMatchIn(q)) {
            val pct = Regex("(\\d{1,3})").find(q)?.groupValues?.get(1)?.toIntOrNull()
                ?: if (q.contains("full") || q.contains("max")) 100 else if (q.contains("low") || q.contains("kam")) 25 else 70
            return setStreamVolumePercent(context, "ring", pct)
        }
        if (Regex("\\b(call volume)\\b").containsMatchIn(q)) {
            val pct = Regex("(\\d{1,3})").find(q)?.groupValues?.get(1)?.toIntOrNull()
                ?: if (q.contains("full") || q.contains("max")) 100 else if (q.contains("low") || q.contains("kam")) 35 else 80
            return setStreamVolumePercent(context, "call", pct)
        }

        if (Regex("\\b(read screen aloud|screen padh ke sunao|article padho|page padh kar sunao)\\b").containsMatchIn(q)) {
            val acc = JarvisAccessibilityService.instance
                ?: return "Enable Accessibility Service to read screen aloud."
            val (ok, txt) = acc.extractAllVisibleText(1800)
            return if (ok) txt.substringAfter("\n") else txt
        }
        if (Regex("\\b(scroll to top|top par jao|upar top tak)\\b").containsMatchIn(q)) {
            val ok = JarvisAccessibilityService.instance?.scrollExtreme(toTop = true) == true
            return if (ok) "Scrolled to the top." else "Enable Accessibility Service to scroll."
        }
        if (Regex("\\b(scroll to bottom|bilkul neeche jao|bottom par jao)\\b").containsMatchIn(q)) {
            val ok = JarvisAccessibilityService.instance?.scrollExtreme(toTop = false) == true
            return if (ok) "Scrolled to the bottom." else "Enable Accessibility Service to scroll."
        }

        // Voice Shopping & To-Do Checklist (0.1s offline)
        val addListHi = Regex("(shopping|to-?do|grocery)\\s*list\\s*(?:me|mein)\\s+(.+?)\\s*(?:add|jod|daal)").find(q)
        val addListEn = Regex("add\\s+(.+?)\\s+to\\s+(?:my\\s+)?(shopping|to-?do|grocery)\\s*list").find(q)
        if (addListHi != null || addListEn != null) {
            val listName = (addListHi?.groupValues?.get(1) ?: addListEn?.groupValues?.get(2) ?: "Shopping").replaceFirstChar { it.uppercase() }
            val itemsRaw = addListHi?.groupValues?.get(2) ?: addListEn?.groupValues?.get(1) ?: ""
            val n = JarvisApp.instance.memoryDb.addChecklistItems(listName, itemsRaw)
            return if (n > 0) "Added $n item(s) to $listName list." else "Could not parse items to add."
        }
        if (Regex("\\b(shopping list|to-?do list|meri list|read checklist)\\b").containsMatchIn(q)) {
            val target = when {
                q.contains("shopping") -> "Shopping"
                q.contains("todo") || q.contains("to-do") -> "To-Do"
                else -> null
            }
            return JarvisApp.instance.memoryDb.buildChecklistSummary(target)
        }

        // 0e. Direct voice reply to last incoming notification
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

        // 6b. Screen Time / App Usage Check
        if (Regex("\\b(screen time|kitni der chalaya|app usage|usage stats)\\b").containsMatchIn(q)) {
            val appHit = listOf("instagram", "youtube", "whatsapp", "chrome", "spotify", "telegram", "facebook")
                .firstOrNull { q.contains(it) }
            return com.myjarvis.assistant.ui.usage.ScreenTimeHelper.buildVoiceSummary(context, appHit)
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
        private val delayedScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        fun setStreamVolumePercent(context: Context, stream: String, percent: Int): String {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val pct = percent.coerceIn(0, 100)
            if (stream.lowercase() == "all_mute") {
                listOf(AudioManager.STREAM_MUSIC, AudioManager.STREAM_RING, AudioManager.STREAM_NOTIFICATION, AudioManager.STREAM_ALARM).forEach { st ->
                    try { am.setStreamVolume(st, 0, 0) } catch (_: Exception) {}
                }
                return "Muted Media, Ring, Notification, and Alarm volumes."
            }
            val code = when (stream.lowercase()) {
                "alarm" -> AudioManager.STREAM_ALARM
                "ring", "ringtone" -> AudioManager.STREAM_RING
                "call", "voice" -> AudioManager.STREAM_VOICE_CALL
                "notification", "notif" -> AudioManager.STREAM_NOTIFICATION
                else -> AudioManager.STREAM_MUSIC
            }
            val max = am.getStreamMaxVolume(code)
            am.setStreamVolume(code, (pct * max) / 100, AudioManager.FLAG_SHOW_UI)
            return "${stream.replaceFirstChar { it.uppercase() }} volume set to $pct%."
        }

        fun applySmartMode(context: Context, mode: String): String {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
            val canWrite = Settings.System.canWrite(context)
            fun setBright(pct: Int) {
                if (canWrite) {
                    Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, 0)
                    Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, (pct * 255) / 100)
                }
            }
            fun setDndSafe(on: Boolean) {
                if (nm.isNotificationPolicyAccessGranted) {
                    nm.setInterruptionFilter(
                        if (on) android.app.NotificationManager.INTERRUPTION_FILTER_PRIORITY
                        else android.app.NotificationManager.INTERRUPTION_FILTER_ALL
                    )
                }
            }
            return when (mode.lowercase()) {
                "cinema" -> {
                    setDndSafe(true)
                    setBright(25)
                    if (canWrite) Settings.System.putInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 1)
                    JarvisNotificationListenerService.clearAllNotifications()
                    "Cinema Mode activated: DND ON, brightness 25%, auto-rotate ON, notifications cleared."
                }
                "outdoor", "sunlight" -> {
                    setDndSafe(false)
                    setBright(100)
                    setStreamVolumePercent(context, "media", 85)
                    try { am.ringerMode = AudioManager.RINGER_MODE_NORMAL } catch (_: Exception) {}
                    "Outdoor Sunlight Mode activated: Brightness 100%, volume 85%, normal ring."
                }
                "meeting" -> {
                    setDndSafe(true)
                    try { am.ringerMode = AudioManager.RINGER_MODE_VIBRATE } catch (_: Exception) {}
                    setStreamVolumePercent(context, "media", 0)
                    "Meeting Mode activated: Vibrate ON, DND ON, media muted."
                }
                "gaming" -> {
                    setDndSafe(true)
                    setBright(80)
                    JarvisAccessibilityService.instance?.clearRecentsApps()
                    "Gaming Boost Mode activated: Background apps cleared, DND ON, brightness 80%."
                }
                "ultra_battery" -> {
                    setBright(15)
                    if (canWrite) Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, 15_000)
                    JarvisAccessibilityService.instance?.clearRecentsApps()
                    JarvisAccessibilityService.instance?.toggleQuickSettingTile("battery_saver")
                    "Ultra Battery Save Mode activated: Brightness 15%, timeout 15s, background apps cleared, battery saver toggled."
                }
                else -> "Unknown mode '$mode'. Available: cinema, outdoor, meeting, gaming, ultra_battery."
            }
        }

        fun scheduleDelayedSystemAction(context: Context, delaySeconds: Long, action: String) {
            val appCtx = context.applicationContext
            delayedScope.launch {
                delay(delaySeconds.coerceIn(3L, 10800L) * 1000L)
                when (action.lowercase()) {
                    "flashlight_off" -> try {
                        val cm = appCtx.getSystemService(Context.CAMERA_SERVICE) as CameraManager
                        cm.cameraIdList.firstOrNull {
                            cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                        }?.let { cm.setTorchMode(it, false) }
                    } catch (_: Exception) {}
                    "ring_silent" -> try {
                        (appCtx.getSystemService(Context.AUDIO_SERVICE) as AudioManager).ringerMode = AudioManager.RINGER_MODE_SILENT
                    } catch (_: Exception) {}
                    "dnd_on" -> try {
                        val nm = appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
                        if (nm.isNotificationPolicyAccessGranted) {
                            nm.setInterruptionFilter(android.app.NotificationManager.INTERRUPTION_FILTER_PRIORITY)
                        }
                    } catch (_: Exception) {}
                    "lock_screen" -> JarvisAccessibilityService.instance?.lockScreenAction()
                    "auto_scroll_stop" -> JarvisAccessibilityService.instance?.stopAutoScroll()
                    else -> dispatchMediaKey(appCtx, KeyEvent.KEYCODE_MEDIA_PAUSE)
                }
            }
        }

        fun tryOfflineMath(q: String): String? {
            // Percentage: "18 percent of 4500" or "4500 ka 18 percent"
            val pctEn = Regex("(\\d+(?:\\.\\d+)?)\\s*(?:%|percent)\\s+of\\s+(\\d+(?:\\.\\d+)?)").find(q)
            if (pctEn != null) {
                val p = pctEn.groupValues[1].toDoubleOrNull() ?: return null
                val total = pctEn.groupValues[2].toDoubleOrNull() ?: return null
                return "$p% of $total is ${"%.2f".format(total * p / 100.0).trimEnd('0').trimEnd('.')}."
            }
            val pctHi = Regex("(\\d+(?:\\.\\d+)?)\\s+ka\\s+(\\d+(?:\\.\\d+)?)\\s*(?:%|percent|pratishat)").find(q)
            if (pctHi != null) {
                val total = pctHi.groupValues[1].toDoubleOrNull() ?: return null
                val p = pctHi.groupValues[2].toDoubleOrNull() ?: return null
                return "$total ka $p% hai ${"%.2f".format(total * p / 100.0).trimEnd('0').trimEnd('.')}."
            }
            // Basic arithmetic: "125 * 48", "500 + 275", "1000 divided by 8"
            val arith = Regex("(\\d+(?:\\.\\d+)?)\\s*(\\+|-|\\*|/|x|into|plus|minus|divided by)\\s*(\\d+(?:\\.\\d+)?)").find(q)
            if (arith != null) {
                val a = arith.groupValues[1].toDoubleOrNull() ?: return null
                val op = arith.groupValues[2]
                val b = arith.groupValues[3].toDoubleOrNull() ?: return null
                val res = when (op) {
                    "+", "plus" -> a + b
                    "-", "minus" -> a - b
                    "*", "x", "into" -> a * b
                    "/", "divided by" -> if (b != 0.0) a / b else return "Cannot divide by zero."
                    else -> return null
                }
                return "Result: ${"%.2f".format(res).trimEnd('0').trimEnd('.')}."
            }
            // Unit conversions: km <-> miles, kg <-> lbs
            val km = Regex("(\\d+(?:\\.\\d+)?)\\s*km\\s+(?:to|in)\\s+miles?").find(q)
            if (km != null) {
                val v = km.groupValues[1].toDoubleOrNull() ?: return null
                return "$v km = ${"%.2f".format(v * 0.621371)} miles."
            }
            val kg = Regex("(\\d+(?:\\.\\d+)?)\\s*kg\\s+(?:to|in)\\s+(?:lb|lbs|pounds?)").find(q)
            if (kg != null) {
                val v = kg.groupValues[1].toDoubleOrNull() ?: return null
                return "$v kg = ${"%.2f".format(v * 2.20462)} lbs."
            }
            return null
        }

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
