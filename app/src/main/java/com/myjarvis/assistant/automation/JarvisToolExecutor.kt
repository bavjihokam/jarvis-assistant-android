package com.myjarvis.assistant.automation

import android.Manifest
import android.app.DownloadManager
import android.app.NotificationManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.CallLog
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.provider.Telephony
import android.telecom.TelecomManager
import android.telephony.SmsManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.myjarvis.assistant.automation.accessibility.JarvisAccessibilityService
import com.myjarvis.assistant.core.JarvisRuntimeState
import com.myjarvis.assistant.data.memory.MemoryDatabase
import com.myjarvis.assistant.data.prefs.JarvisPreferences
import com.myjarvis.assistant.data.routines.RoutineRepository
import com.myjarvis.assistant.gemini.GeminiLiveClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class JarvisToolExecutor(
    private val context: Context,
    private val prefs: JarvisPreferences,
    private val memoryDb: MemoryDatabase,
    private val onGoBackground: () -> Unit
) {
    private val http = OkHttpClient.Builder()
        .callTimeout(12, TimeUnit.SECONDS)
        .build()

    suspend fun execute(call: GeminiLiveClient.ToolCallRequest): JsonObject = withContext(Dispatchers.IO) {
        JarvisRuntimeState.updateTaskStep("${call.name}...")
        try {
            when (call.name) {
                "open_app" -> openApp(call.args.str("app_name"))
                "open_website" -> openWebsite(call.args.str("url"))
                "search_in_chrome" -> searchInChrome(call.args.str("query"))
                "web_research" -> webResearch(call.args.str("query"))
                "get_weather" -> getWeather(call.args.str("city"))
                "search_and_play_youtube" -> searchAndPlayYouTube(call.args.str("query"))
                "search_youtube" -> searchYouTubeOnly(call.args.str("query"))
                "youtube_accessibility_action" -> youtubeAccessibilityAction(call.args.str("action"))
                "play_spotify" -> playSpotify(call.args.str("query"))
                "send_whatsapp_message" -> sendWhatsAppMessage(call.args.str("contact_name"), call.args.str("message"))
                "whatsapp_call" -> whatsAppCall(call.args.str("contact_name"), call.args.str("call_type").ifBlank { "voice" })
                "delete_whatsapp_message" -> deleteWhatsAppMessage()
                "call_contact" -> callContact(call.args.str("contact_name"))
                "set_flashlight" -> setFlashlight(call.args.bool("enabled", true))
                "set_brightness" -> setBrightness(call.args.int("percent", 50))
                "set_volume" -> setVolume(call.args.int("level", 60), call.args.str("stream").ifBlank { "media" })
                "inspect_screen" -> inspectScreen()
                "click_ui_element" -> clickUiElement(call.args)
                "type_text" -> typeText(call.args)
                "scroll_screen" -> scrollScreen(call.args.str("direction").ifBlank { "down" })
                "press_key" -> pressKey(call.args.str("key").ifBlank { "back" })
                "save_memory" -> saveMemory(call.args.str("category").ifBlank { "fact" }, call.args.str("content"))
                "get_memories" -> getMemories()
                "forget_memory" -> forgetMemory(call.args.str("query"))
                "go_to_background" -> goToBackground()
                "complete_task" -> completeTask(call.args.str("summary").ifBlank { "Task completed" })
                "set_alarm" -> setAlarm(call.args.int("hour", 7), call.args.int("minute", 0), call.args.str("label").ifBlank { "JARVIS Alarm" })
                "set_timer" -> setTimer(call.args.int("seconds", 60), call.args.str("label").ifBlank { "JARVIS Timer" })
                "get_battery_status" -> result(true, LocalFastPathRouter.getBatterySummary(context))
                "get_storage_status" -> result(true, LocalFastPathRouter.getStorageSummary())
                "set_dnd" -> setDnd(call.args.bool("enabled", true))
                "open_wifi_settings" -> openWifiPanel()
                "open_bluetooth_settings" -> openBluetoothSettings()
                "take_screenshot" -> takeScreenshot()
                "run_routine" -> runRoutine(call.args.str("routine_name"))
                "reply_last_notification" -> replyLastNotification(call.args.str("message"))
                "control_media" -> controlMedia(call.args.str("action"))
                "add_reminder" -> addReminderTool(call.args.str("title"), call.args.int("in_minutes", 10))
                "log_expense" -> logExpenseTool(call.args.str("amount").toDoubleOrNull() ?: 0.0, call.args.str("category").ifBlank { "General" }, call.args.str("note"))
                "get_expenses_summary" -> result(true, "Today: ₹${"%.0f".format(memoryDb.getTodayExpenseTotal())} • Total logged: ₹${"%.0f".format(memoryDb.getExpenses().sumOf { it.amount })}")
                "get_daily_briefing" -> result(true, DailyBriefingEngine.generate(context).spokenScript)
                "get_screen_time" -> result(true, com.myjarvis.assistant.ui.usage.ScreenTimeHelper.buildVoiceSummary(context, call.args.str("app_name").ifBlank { null }))
                "log_habit" -> {
                    val today = com.myjarvis.assistant.ui.habits.HabitDateHelper.todayKey()
                    val (ok, msg) = memoryDb.logHabitByName(call.args.str("habit_name"), today, call.args.int("count", 1))
                    result(ok, msg)
                }
                "get_habits_status" -> result(true, memoryDb.getTodayHabitsSummary(com.myjarvis.assistant.ui.habits.HabitDateHelper.todayKey()))
                "trigger_emergency_sos" -> result(true, SosEngine.triggerSos(context, startAlerts = true))
                "get_device_health" -> result(true, BatteryGuardianMonitor.buildVoiceHealthSummary(context))
                "open_driving_hud" -> {
                    context.startActivity(
                        Intent(context, com.myjarvis.assistant.ui.driving.DrivingHudActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                    result(true, "Opened JARVIS Driving Hands-Free HUD.")
                }
                // Ultra-fast grouped v5.0.4 routers (15 tools → all 47 capabilities!)
                "web_search" -> when (call.args.str("mode").lowercase()) {
                    "url" -> openWebsite(call.args.str("query"))
                    "chrome" -> searchInChrome(call.args.str("query"))
                    else -> webResearch(call.args.str("query"))
                }
                "play_media" -> when (val act = call.args.str("action").lowercase()) {
                    "youtube_play" -> searchAndPlayYouTube(call.args.str("query"))
                    "youtube_search" -> searchYouTubeOnly(call.args.str("query"))
                    "spotify" -> playSpotify(call.args.str("query"))
                    "skip_ad", "like", "subscribe", "open_channel", "fullscreen" -> youtubeAccessibilityAction(act)
                    else -> controlMedia(act)
                }
                "whatsapp_action" -> when (call.args.str("action").lowercase()) {
                    "voice_call" -> whatsAppCall(call.args.str("contact_name"), "voice")
                    "video_call" -> whatsAppCall(call.args.str("contact_name"), "video")
                    "delete_last" -> deleteWhatsAppMessage()
                    "open_chat" -> openWhatsAppChat(call.args.str("contact_name"))
                    else -> sendWhatsAppMessage(call.args.str("contact_name"), call.args.str("message"))
                }
                "camera_action" -> handleCameraAction(call.args.str("action"))
                "device_control" -> {
                    val v = call.args.str("value")
                    when (call.args.str("action").lowercase()) {
                        "flashlight_on" -> setFlashlight(true)
                        "flashlight_off" -> setFlashlight(false)
                        "torch_blink_on" -> toggleTorchBlink(true)
                        "torch_blink_off" -> toggleTorchBlink(false)
                        "ring_finder" -> playPhoneFinderRing()
                        "keep_screen_on" -> setKeepScreenAwake(true)
                        "keep_screen_off" -> setKeepScreenAwake(false)
                        "answer_call" -> handlePhoneCallControl(answer = true)
                        "end_call" -> handlePhoneCallControl(answer = false)
                        "speaker_on" -> setSpeakerphone(true)
                        "speaker_off" -> setSpeakerphone(false)
                        "read_call_log" -> readRecentCallLog()
                        "read_recent_sms" -> readRecentSms(onlyOtp = false)
                        "read_last_otp" -> readRecentSms(onlyOtp = true)
                        "alarm_dismiss" -> handleAlarmControl(dismiss = true)
                        "alarm_snooze" -> handleAlarmControl(dismiss = false)
                        "open_app_info" -> openAppInfoPage(v)
                        "open_downloads" -> openDownloadsFolder()
                        "share_last_photo" -> shareLatestPhoto()
                        "calculate" -> result(true, LocalFastPathRouter.tryOfflineMath(v.lowercase()) ?: "Could not compute '$v'")
                        "smart_mode" -> result(true, LocalFastPathRouter.applySmartMode(context, v.ifBlank { "cinema" }))
                        "toggle_telemetry_hud" -> {
                            val enable = when (v.lowercase()) {
                                "off", "false", "0", "hide" -> false
                                "on", "true", "1", "show" -> true
                                else -> !prefs.telemetryHudEnabled
                            }
                            prefs.telemetryHudEnabled = enable
                            com.myjarvis.assistant.background.JarvisConversationService.sendAction(
                                context, com.myjarvis.assistant.background.JarvisConversationService.ACTION_REFRESH_TELEMETRY_HUD
                            )
                            result(true, if (enable) "Iron-Man Telemetry HUD enabled on screen." else "Telemetry HUD hidden.")
                        }
                        "anti_theft_on" -> {
                            prefs.antiTheftArmed = true
                            com.myjarvis.assistant.background.JarvisConversationService.sendAction(
                                context, com.myjarvis.assistant.background.JarvisConversationService.ACTION_REFRESH_SENSORS
                            )
                            result(true, "Anti-Theft Pocket & Charger Guard ARMED! Intruder alarm & front-camera capture ready.")
                        }
                        "anti_theft_off" -> {
                            SensorGestureGuardian.disarmAlarm(context)
                            com.myjarvis.assistant.background.JarvisConversationService.sendAction(
                                context, com.myjarvis.assistant.background.JarvisConversationService.ACTION_REFRESH_SENSORS
                            )
                            result(true, "Anti-Theft Guard disarmed.")
                        }
                        "stream_volume" -> {
                            val parts = v.split(":")
                            val st = parts.getOrNull(0)?.ifBlank { "media" } ?: "media"
                            val pct = parts.getOrNull(1)?.toIntOrNull() ?: 60
                            result(true, LocalFastPathRouter.setStreamVolumePercent(context, st, pct))
                        }
                        "open_play_store" -> openPlayStore(v)
                        "uninstall_app" -> openUninstallApp(v)
                        "search_installed_apps" -> searchInstalledApps(v)
                        "open_storage_cleaner" -> openStorageCleaner()
                        "get_bluetooth_status" -> getBluetoothAudioStatus()
                        "test_internet_speed" -> testInternetSpeed()
                        "brightness" -> setBrightness(v.toIntOrNull() ?: 50)
                        "volume" -> setVolume(v.toIntOrNull() ?: 60, "media")
                        "volume_up" -> adjustVolumeStep(AudioManager.ADJUST_RAISE)
                        "volume_down" -> adjustVolumeStep(AudioManager.ADJUST_LOWER)
                        "mute" -> setVolume(0, "media")
                        "ring_silent" -> setRingerMode(AudioManager.RINGER_MODE_SILENT)
                        "ring_vibrate" -> setRingerMode(AudioManager.RINGER_MODE_VIBRATE)
                        "ring_normal" -> setRingerMode(AudioManager.RINGER_MODE_NORMAL)
                        "dnd_on" -> setDnd(true)
                        "dnd_off" -> setDnd(false)
                        "wifi" -> openWifiPanel()
                        "bluetooth" -> openBluetoothSettings()
                        "toggle_wifi" -> toggleQuickTile("wifi")
                        "toggle_bluetooth" -> toggleQuickTile("bluetooth")
                        "toggle_mobile_data" -> toggleQuickTile("mobile_data")
                        "toggle_hotspot" -> toggleQuickTile("hotspot")
                        "toggle_airplane" -> toggleQuickTile("airplane")
                        "toggle_location" -> toggleQuickTile("location")
                        "toggle_dark_mode" -> toggleQuickTile("dark_mode")
                        "toggle_battery_saver" -> toggleQuickTile("battery_saver")
                        "toggle_eye_comfort" -> toggleQuickTile("eye_comfort")
                        "toggle_screen_record" -> toggleQuickTile("screen_record")
                        "toggle_nfc" -> toggleQuickTile("nfc")
                        "toggle_auto_rotate" -> toggleQuickTile("auto_rotate")
                        "auto_rotate_on" -> setAutoRotate(true)
                        "auto_rotate_off" -> setAutoRotate(false)
                        "screen_timeout" -> setScreenTimeout(v.toIntOrNull() ?: 60)
                        "screenshot" -> takeScreenshot()
                        "lock_screen" -> lockPhoneScreen()
                        "clear_recents" -> clearBackgroundApps()
                        "split_screen" -> pressKey("split_screen")
                        "power_menu" -> pressKey("power_dialog")
                        "clear_notifications" -> {
                            val (ok, msg) = JarvisNotificationListenerService.clearAllNotifications()
                            result(ok, msg)
                        }
                        "clear_app_notifications" -> {
                            val (ok, msg) = JarvisNotificationListenerService.clearNotificationsForApp(v)
                            result(ok, msg)
                        }
                        "read_notifications" -> result(true, JarvisNotificationListenerService.getActiveNotificationsSummary())
                        "open_settings" -> openSettingsPage(v)
                        "copy_clipboard" -> copyClipboard(v)
                        "read_clipboard" -> readClipboard()
                        "battery" -> result(true, LocalFastPathRouter.getBatterySummary(context))
                        "storage" -> result(true, LocalFastPathRouter.getStorageSummary())
                        "health" -> result(true, BatteryGuardianMonitor.buildVoiceHealthSummary(context))
                        "screen_time" -> result(true, com.myjarvis.assistant.ui.usage.ScreenTimeHelper.buildVoiceSummary(context, v.ifBlank { null }))
                        else -> result(false, "Unknown device_control action: ${call.args.str("action")}")
                    }
                }
                "alarm_timer_reminder" -> when (call.args.str("type").lowercase()) {
                    "alarm" -> setAlarm(call.args.int("hour", 7), call.args.int("minute", 0), call.args.str("title").ifBlank { "JARVIS Alarm" })
                    "timer" -> setTimer(call.args.int("duration_seconds", 60), call.args.str("title").ifBlank { "JARVIS Timer" })
                    else -> addReminderTool(call.args.str("title").ifBlank { "JARVIS Reminder" }, (call.args.int("duration_seconds", 600) / 60).coerceAtLeast(1))
                }
                "screen_automation" -> when (val act = call.args.str("action").lowercase()) {
                    "analyze_screen_vision" -> {
                        val acc = JarvisAccessibilityService.instance
                            ?: return@withContext result(false, "Enable Accessibility Service to use Live Screen Eye.")
                        val question = call.args.str("target_name").ifBlank { call.args.str("text") }
                        val jpeg = acc.captureScreenJpegSuspend()
                            ?: return@withContext result(false, "Could not capture screen (or Privacy Shield blocked a sensitive app).")
                        val (ok, ans) = com.myjarvis.assistant.gemini.GeminiRestChatClient.analyzeScreenVision(prefs, jpeg, question)
                        result(ok, ans)
                    }
                    "autopilot_goal" -> {
                        val goal = call.args.str("target_name").ifBlank { call.args.str("text") }
                        result(true, AutonomousAgentEngine.startGoal(context, goal))
                    }
                    "autopilot_stop" -> result(true, AutonomousAgentEngine.stop())
                    "record_macro_start" -> result(true, MacroRecorderManager.startRecording())
                    "record_macro_stop" -> {
                        val name = call.args.str("text").ifBlank { call.args.str("target_name") }.ifBlank { null }
                        result(true, MacroRecorderManager.stopRecording(name))
                    }
                    "run_macro" -> {
                        val macroName = call.args.str("target_name").ifBlank { call.args.str("text") }
                        val macro = memoryDb.findMacroByName(macroName)
                        if (macro != null) result(true, MacroRecorderManager.replayMacro(context, macro))
                        else result(false, "No saved macro found matching '$macroName'.")
                    }
                    "tap_first_item", "play_first_video" -> {
                        val acc = JarvisAccessibilityService.instance
                            ?: return@withContext result(false, "Enable Accessibility Service to tap feed items.")
                        val (ok, msg) = acc.tapFirstContentItem(call.args.str("target_name"))
                        result(ok, msg)
                    }
                    "inspect" -> inspectScreen()
                    "read_screen_text" -> {
                        val acc = JarvisAccessibilityService.instance
                            ?: return@withContext result(false, "Accessibility Service is not enabled")
                        val (ok, txt) = acc.extractAllVisibleText()
                        result(ok, txt)
                    }
                    "auto_scroll_start" -> {
                        val acc = JarvisAccessibilityService.instance
                            ?: return@withContext result(false, "Accessibility Service is not enabled")
                        val sec = call.args.int("element_id", 12).takeIf { it >= 4 } ?: 12
                        val dir = call.args.str("direction").ifBlank { "down" }
                        result(true, acc.startAutoScroll(sec, dir))
                    }
                    "auto_scroll_stop" -> {
                        JarvisAccessibilityService.instance?.stopAutoScroll()
                        result(true, "Stopped hands-free auto-scroll.")
                    }
                    "scroll_to_top" -> {
                        val ok = JarvisAccessibilityService.instance?.scrollExtreme(toTop = true) == true
                        result(ok, if (ok) "Scrolled to top of page." else "Accessibility Service not enabled")
                    }
                    "scroll_to_bottom" -> {
                        val ok = JarvisAccessibilityService.instance?.scrollExtreme(toTop = false) == true
                        result(ok, if (ok) "Scrolled to bottom of page." else "Accessibility Service not enabled")
                    }
                    "speak_screen_aloud" -> speakCurrentScreenOffline()
                    "click" -> clickUiElement(call.args)
                    "long_press" -> longPressUiElement(call.args)
                    "double_tap" -> {
                        val acc = JarvisAccessibilityService.instance
                            ?: return@withContext result(false, "Accessibility Service is not enabled")
                        val ok = acc.doubleTapCoordinates(call.args.int("x", 500), call.args.int("y", 500))
                        result(ok, if (ok) "Double-tapped screen" else "Double-tap failed")
                    }
                    "type" -> typeText(call.args)
                    "scroll" -> scrollScreen(call.args.str("direction").ifBlank { "down" })
                    "swipe" -> {
                        val acc = JarvisAccessibilityService.instance
                            ?: return@withContext result(false, "Accessibility Service is not enabled")
                        val ok = acc.swipeNormalized(
                            call.args.int("x1", 500), call.args.int("y1", 700),
                            call.args.int("x2", 500), call.args.int("y2", 300)
                        )
                        result(ok, if (ok) "Swiped screen" else "Swipe failed")
                    }
                    "toggle_tile" -> toggleQuickTile(call.args.str("target_name"))
                    "clear_recents" -> clearBackgroundApps()
                    "back", "home", "recents", "notifications", "quick_settings", "dismiss_shade", "lock_screen", "split_screen", "power_dialog" -> pressKey(act)
                    else -> result(false, "Unknown screen_automation action: $act")
                }
                "memory_action" -> when (call.args.str("action").lowercase()) {
                    "get" -> getMemories()
                    "forget" -> forgetMemory(call.args.str("content"))
                    "ask_docs" -> {
                        val (ok, ans) = com.myjarvis.assistant.data.rag.SecondBrainEngine.askSecondBrain(call.args.str("content"))
                        result(ok, ans)
                    }
                    else -> saveMemory(call.args.str("category").ifBlank { "fact" }, call.args.str("content"))
                }
                "expense_action" -> when (call.args.str("action").lowercase()) {
                    "summary" -> result(true, "Today: ₹${"%.0f".format(memoryDb.getTodayExpenseTotal())} • Total logged: ₹${"%.0f".format(memoryDb.getExpenses().sumOf { it.amount })}")
                    else -> logExpenseTool(call.args.str("amount").toDoubleOrNull() ?: 0.0, call.args.str("category").ifBlank { "General" }, call.args.str("note"))
                }
                "habit_action" -> when (call.args.str("action").lowercase()) {
                    "status" -> result(true, memoryDb.getTodayHabitsSummary(com.myjarvis.assistant.ui.habits.HabitDateHelper.todayKey()))
                    else -> {
                        val today = com.myjarvis.assistant.ui.habits.HabitDateHelper.todayKey()
                        val (ok, msg) = memoryDb.logHabitByName(call.args.str("habit_name"), today, call.args.int("count", 1))
                        result(ok, msg)
                    }
                }
                "personal_os_action" -> when (call.args.str("action").lowercase()) {
                    "reply_notification" -> replyLastNotification(call.args.str("text"))
                    "send_sms" -> sendSmsMessage(call.args.str("target"), call.args.str("text"))
                    "navigate_maps" -> navigateMaps(call.args.str("target").ifBlank { call.args.str("text") })
                    "add_calendar_event" -> addCalendarEvent(call.args.str("text").ifBlank { "JARVIS Event" })
                    "schedule_delayed_action" -> {
                        val delaySec = call.args.str("target").toLongOrNull() ?: 300L
                        val act = call.args.str("text").ifBlank { "media_pause" }
                        LocalFastPathRouter.scheduleDelayedSystemAction(context, delaySec, act)
                        result(true, "Scheduled '$act' after $delaySec seconds.")
                    }
                    "add_phone_contact" -> addNewPhoneContact(call.args.str("target"), call.args.str("text"))
                    "checklist_add" -> {
                        val listName = call.args.str("target").ifBlank { "Shopping" }
                        val items = call.args.str("text")
                        val count = memoryDb.addChecklistItems(listName, items)
                        result(count > 0, if (count > 0) "Added $count item(s) to $listName list." else "No items provided.")
                    }
                    "checklist_read" -> result(true, memoryDb.buildChecklistSummary(call.args.str("target").ifBlank { null }))
                    "checklist_done" -> result(true, memoryDb.markChecklistItemDone(call.args.str("text").ifBlank { call.args.str("target") }))
                    "checklist_clear" -> {
                        val removed = memoryDb.clearCompletedChecklist(call.args.str("target").ifBlank { null })
                        result(true, "Cleared $removed completed item(s).")
                    }
                    "trigger_sos" -> result(true, SosEngine.triggerSos(context, startAlerts = true))
                    "open_driving_hud" -> {
                        context.startActivity(
                            Intent(context, com.myjarvis.assistant.ui.driving.DrivingHudActivity::class.java)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                        result(true, "Opened JARVIS Driving Hands-Free HUD.")
                    }
                    "open_interpreter" -> {
                        context.startActivity(
                            Intent(context, com.myjarvis.assistant.ui.interpreter.FaceToFaceInterpreterActivity::class.java)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                        result(true, "Opened Face-to-Face Dual-Screen Live Interpreter.")
                    }
                    "open_diagnostics" -> {
                        context.startActivity(
                            Intent(context, com.myjarvis.assistant.ui.diagnostics.CyberDiagnosticsActivity::class.java)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                        result(true, "Opened JARVIS Cyber Diagnostics & Sensor Radar Lab.")
                    }
                    "open_second_brain" -> {
                        context.startActivity(
                            Intent(context, com.myjarvis.assistant.ui.brain.SecondBrainActivity::class.java)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                        result(true, "Opened JARVIS Second Brain Document Library.")
                    }
                    "open_autopilot" -> {
                        context.startActivity(
                            Intent(context, com.myjarvis.assistant.ui.agent.AutonomousAgentActivity::class.java)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                        result(true, "Opened JARVIS Autonomous Auto-Pilot Mission Control.")
                    }
                    "go_to_background" -> goToBackground()
                    "complete_task" -> completeTask(call.args.str("text").ifBlank { "Task completed" })
                    else -> result(false, "Unknown personal_os_action: ${call.args.str("action")}")
                }
                else -> result(false, "Unknown tool: ${call.name}")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Tool ${call.name} failed", e)
            result(false, "Tool error: ${e.message}")
        }
    }

    private fun startActivityReliable(intent: Intent) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        val launchedViaAcc = JarvisAccessibilityService.instance?.launchAppIntent(intent) == true
        if (!launchedViaAcc) {
            context.startActivity(intent)
        }
    }

    private suspend fun openApp(name: String): JsonObject {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(intent, 0)
        val raw = name.trim().lowercase()
        val compact = raw.replace(Regex("[^a-z0-9]"), "")

        val aliasMap = mapOf(
            "insta" to listOf("com.instagram.android", "instagram"),
            "instagram" to listOf("com.instagram.android", "instagram"),
            "yt" to listOf("com.google.android.youtube", "youtube"),
            "youtube" to listOf("com.google.android.youtube", "youtube"),
            "wp" to listOf("com.whatsapp", "whatsapp"),
            "wa" to listOf("com.whatsapp", "whatsapp"),
            "whatsapp" to listOf("com.whatsapp", "whatsapp"),
            "whatsappbusiness" to listOf("com.whatsapp.w4b", "whatsapp business"),
            "fb" to listOf("com.facebook.katana", "facebook"),
            "facebook" to listOf("com.facebook.katana", "facebook"),
            "chrome" to listOf("com.android.chrome", "chrome"),
            "browser" to listOf("com.android.chrome", "browser", "chrome"),
            "playstore" to listOf("com.android.vending", "play store"),
            "store" to listOf("com.android.vending", "play store"),
            "settings" to listOf("com.android.settings", "settings"),
            "setting" to listOf("com.android.settings", "settings"),
            "camera" to listOf("com.oplus.camera", "com.android.camera", "camera"),
            "gallery" to listOf("com.coloros.gallery3d", "com.google.android.apps.photos", "photos", "gallery"),
            "photos" to listOf("com.google.android.apps.photos", "com.coloros.gallery3d", "photos", "gallery"),
            "files" to listOf("com.coloros.filemanager", "com.google.android.apps.nbu.files", "my files", "files"),
            "filemanager" to listOf("com.coloros.filemanager", "com.google.android.apps.nbu.files", "files"),
            "calc" to listOf("com.coloros.calculator", "com.google.android.calculator", "calculator"),
            "calculator" to listOf("com.coloros.calculator", "com.google.android.calculator", "calculator"),
            "clock" to listOf("com.coloros.alarmclock", "com.google.android.deskclock", "clock"),
            "contacts" to listOf("com.google.android.contacts", "com.android.contacts", "contacts"),
            "phone" to listOf("com.google.android.dialer", "com.android.dialer", "phone"),
            "dialer" to listOf("com.google.android.dialer", "com.android.dialer", "phone"),
            "messages" to listOf("com.google.android.apps.messaging", "messages"),
            "sms" to listOf("com.google.android.apps.messaging", "messages"),
            "gmail" to listOf("com.google.android.gm", "gmail"),
            "mail" to listOf("com.google.android.gm", "gmail"),
            "maps" to listOf("com.google.android.apps.maps", "maps"),
            "googlemaps" to listOf("com.google.android.apps.maps", "maps"),
            "spotify" to listOf("com.spotify.music", "spotify"),
            "tg" to listOf("org.telegram.messenger", "telegram"),
            "telegram" to listOf("org.telegram.messenger", "telegram"),
            "snap" to listOf("com.snapchat.android", "snapchat"),
            "snapchat" to listOf("com.snapchat.android", "snapchat"),
            "twitter" to listOf("com.twitter.android", "x"),
            "calendar" to listOf("com.google.android.calendar", "calendar"),
            "notes" to listOf("com.coloros.note", "com.google.android.keep", "notes", "keep")
        )

        val candidates = aliasMap[compact] ?: listOf(raw, compact)
        // 1. Direct package launch if candidate matches an installed package
        var resolvedPkg: String? = null
        var resolvedLabel: String = name
        for (c in candidates) {
            if (c.contains(".")) {
                val li = pm.getLaunchIntentForPackage(c)
                if (li != null) {
                    resolvedPkg = c
                    resolvedLabel = try {
                        pm.getApplicationLabel(pm.getApplicationInfo(c, 0)).toString()
                    } catch (_: Exception) { name }
                    break
                }
            }
        }
        // 2. Label exact / contains / space-stripped / package contains match
        if (resolvedPkg == null) {
            val match = apps.firstOrNull {
                val lbl = it.loadLabel(pm).toString().lowercase()
                val lblCompact = lbl.replace(Regex("[^a-z0-9]"), "")
                lbl == raw || lblCompact == compact || candidates.any { c -> lbl == c || lblCompact == c }
            } ?: apps.firstOrNull {
                val lbl = it.loadLabel(pm).toString().lowercase()
                val lblCompact = lbl.replace(Regex("[^a-z0-9]"), "")
                val pkg = it.activityInfo.packageName.lowercase()
                lbl.contains(raw) || (compact.length >= 2 && (lblCompact.contains(compact) || pkg.contains(compact))) ||
                    candidates.any { c -> lbl.contains(c) }
            }
            if (match != null) {
                resolvedPkg = match.activityInfo.packageName
                resolvedLabel = match.loadLabel(pm).toString()
            }
        }

        if (resolvedPkg == null) {
            val sample = apps.take(12).joinToString(", ") { it.loadLabel(pm).toString() }
            return result(false, "App '$name' not found on device. Installed examples: $sample")
        }
        if (prefs.privacyShieldEnabled && resolvedPkg in com.myjarvis.assistant.data.model.GeminiConstants.SENSITIVE_PACKAGES) {
            return result(false, "Privacy Shield blocked opening protected banking/UPI app '$resolvedLabel'.")
        }
        val launch = pm.getLaunchIntentForPackage(resolvedPkg)
            ?: return result(false, "Cannot launch '$resolvedLabel'")

        startActivityReliable(launch)

        // Wait for app to come to foreground & auto-inspect its live UI elements so JARVIS can immediately tap/type!
        val acc = JarvisAccessibilityService.instance
        if (acc != null) {
            delay(1300)
            val (uiTree, nodes) = acc.inspectScreen(maxItems = 65)
            val preview = if (nodes.isNotEmpty()) "\nCurrent screen UI:\n${uiTree.take(2600)}" else ""
            return result(true, "Opened $resolvedLabel ($resolvedPkg).$preview")
        }
        return result(true, "Opened $resolvedLabel")
    }

    private fun openWebsite(rawUrl: String): JsonObject {
        val url = if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) rawUrl else "https://$rawUrl"
        val i = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(i)
        return result(true, "Opened $url")
    }

    private fun searchInChrome(query: String): JsonObject {
        val enc = URLEncoder.encode(query, "UTF-8")
        val i = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=$enc"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(i)
        return result(true, "Searching Chrome for '$query'")
    }

    private fun webResearch(query: String): JsonObject {
        if (!prefs.webResearchEnabled) return result(false, "Background web research is disabled in Settings")
        val enc = URLEncoder.encode(query, "UTF-8")
        val req = Request.Builder()
            .url("https://html.duckduckgo.com/html/?q=$enc")
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/125.0")
            .build()
        http.newCall(req).execute().use { resp ->
            val html = resp.body?.string().orEmpty()
            val snippets = Regex("""class="result__snippet"[^>]*>(.*?)</a>""", RegexOption.DOT_MATCHES_ALL)
                .findAll(html)
                .map { it.groupValues[1].replace(Regex("<[^>]+>"), "").trim() }
                .filter { it.isNotBlank() }
                .take(4)
                .toList()
            val text = if (snippets.isNotEmpty()) snippets.joinToString("\n• ", prefix = "• ")
            else "No instant web snippets extracted for '$query'."
            return result(true, text)
        }
    }

    private fun getWeather(city: String): JsonObject {
        val q = city.ifBlank { "New Delhi" }
        val enc = URLEncoder.encode(q, "UTF-8")
        val geoReq = Request.Builder()
            .url("https://geocoding-api.open-meteo.com/v1/search?name=$enc&count=1")
            .build()
        http.newCall(geoReq).execute().use { geoResp ->
            val geoJson = JsonParser.parseString(geoResp.body?.string().orEmpty()).asJsonObject
            val first = geoJson.getAsJsonArray("results")?.firstOrNull()?.asJsonObject
                ?: return result(false, "Could not locate '$q'")
            val lat = first.get("latitude").asDouble
            val lon = first.get("longitude").asDouble
            val place = first.get("name").asString
            val wReq = Request.Builder()
                .url("https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current_weather=true")
                .build()
            http.newCall(wReq).execute().use { wResp ->
                val wJson = JsonParser.parseString(wResp.body?.string().orEmpty()).asJsonObject
                val cw = wJson.getAsJsonObject("current_weather")
                val temp = cw?.get("temperature")?.asDouble ?: 0.0
                val wind = cw?.get("windspeed")?.asDouble ?: 0.0
                return result(true, "Weather in $place: ${temp}°C, wind ${wind} km/h.")
            }
        }
    }

    private suspend fun searchAndPlayYouTube(query: String): JsonObject {
        if (!prefs.youtubeAutomationEnabled) return result(false, "YouTube automation disabled in Settings")
        val cleanQ = query.trim()

        // Case 1: Empty / generic "first video" request ("YouTube kholo aur pehla video chalao") -> open YouTube Home & tap first real feed video!
        val isGenericFirst = cleanQ.isEmpty() ||
            Regex("(?i)^(first|first video|pehla|pehla video|any|any video|top video|home|trending)$").matches(cleanQ)
        if (isGenericFirst) {
            val ytLaunch = context.packageManager.getLaunchIntentForPackage("com.google.android.youtube")
            if (ytLaunch != null) {
                startActivityReliable(ytLaunch)
            } else {
                startActivityReliable(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com")))
            }
            val acc = JarvisAccessibilityService.instance
                ?: return result(true, "Opened YouTube. Enable Accessibility Service so JARVIS can auto-tap the first video.")
            delay(2300)
            val (ok, msg) = acc.tapFirstContentItem("youtube")
            return result(ok, if (ok) "Opened YouTube and $msg" else "Opened YouTube, could not auto-tap video: $msg")
        }

        // Case 2: Specific song / video search -> fetch top videoId directly for instant playback!
        val enc = URLEncoder.encode(cleanQ, "UTF-8")
        var videoId: String? = null
        try {
            val req = Request.Builder()
                .url("https://www.youtube.com/results?search_query=$enc")
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/125.0")
                .build()
            http.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                videoId = Regex(""""videoId":"([a-zA-Z0-9_-]{11})"""").find(body)?.groupValues?.get(1)
            }
        } catch (_: Exception) {
        }

        val uri = if (videoId != null) {
            Uri.parse("https://www.youtube.com/watch?v=$videoId")
        } else {
            Uri.parse("https://www.youtube.com/results?search_query=$enc")
        }
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            setPackage("com.google.android.youtube")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            startActivityReliable(intent)
        } catch (_: Exception) {
            startActivityReliable(Intent(Intent.ACTION_VIEW, uri))
        }
        if (videoId == null) {
            delay(2300)
            JarvisAccessibilityService.instance?.tapFirstContentItem("youtube")
        }
        return result(true, "Playing '$cleanQ' on YouTube")
    }

    private fun searchYouTubeOnly(query: String): JsonObject {
        val enc = URLEncoder.encode(query, "UTF-8")
        val uri = Uri.parse("https://www.youtube.com/results?search_query=$enc")
        val i = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(i)
        return result(true, "Showing YouTube search results for '$query'")
    }

    private fun youtubeAccessibilityAction(action: String): JsonObject {
        val acc = JarvisAccessibilityService.instance
            ?: return result(false, "Accessibility Service is not enabled")
        val (ok, msg) = acc.youtubeAction(action)
        return result(ok, msg)
    }

    private suspend fun playSpotify(query: String): JsonObject {
        val i = Intent(Intent.ACTION_VIEW, Uri.parse("spotify:search:${Uri.encode(query)}"))
        return try {
            startActivityReliable(i)
            delay(1800)
            val acc = JarvisAccessibilityService.instance
            if (acc != null) {
                val (ok, _) = acc.clickElement(targetName = "Play")
                if (!ok) acc.clickElement(targetName = query)
            }
            result(true, "Opened Spotify for '$query'")
        } catch (_: Exception) {
            result(false, "Spotify is not installed on this device")
        }
    }

    private suspend fun sendWhatsAppMessage(contactName: String, message: String): JsonObject {
        if (!prefs.whatsappAutomationEnabled) return result(false, "WhatsApp automation disabled in Settings")
        val phone = lookupContactPhone(contactName)
            ?: return result(false, "Contact '$contactName' not found or Contacts permission missing")
        val cleanPhone = phone.replace(Regex("[^0-9+]"), "").removePrefix("+")
        val uri = Uri.parse("https://api.whatsapp.com/send?phone=$cleanPhone&text=${URLEncoder.encode(message, "UTF-8")}")
        startActivityReliable(Intent(Intent.ACTION_VIEW, uri))
        delay(1700)
        val sent = JarvisAccessibilityService.instance?.tryClickSendInWhatsApp() == true
        return result(
            true,
            if (sent) "Sent WhatsApp message to $contactName." else "Opened WhatsApp chat for $contactName with message ready to send."
        )
    }

    private suspend fun whatsAppCall(contactName: String, callType: String): JsonObject {
        val phone = lookupContactPhone(contactName)
            ?: return result(false, "Contact '$contactName' not found or Contacts permission missing")
        val cleanPhone = phone.replace(Regex("[^0-9+]"), "").removePrefix("+")
        val uri = Uri.parse("https://api.whatsapp.com/send?phone=$cleanPhone")
        startActivityReliable(Intent(Intent.ACTION_VIEW, uri))
        delay(1600)
        val isVideo = callType.equals("video", ignoreCase = true)
        val tapped = JarvisAccessibilityService.instance?.tryTapWhatsAppCall(isVideo) == true
        return result(
            tapped,
            if (tapped) "Started WhatsApp ${if (isVideo) "video" else "voice"} call to $contactName"
            else "Opened WhatsApp chat for $contactName; tap call icon or enable Accessibility."
        )
    }

    private fun deleteWhatsAppMessage(): JsonObject {
        val acc = JarvisAccessibilityService.instance
            ?: return result(false, "Accessibility Service is required to delete messages")
        val (ok, msg) = acc.clickElement(targetName = "Delete")
        return result(ok, msg)
    }

    private fun callContact(contactName: String): JsonObject {
        val phone = lookupContactPhone(contactName)
            ?: return result(false, "Contact '$contactName' not found or Contacts permission missing")
        val hasCallPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) ==
            PackageManager.PERMISSION_GRANTED
        val action = if (hasCallPerm) Intent.ACTION_CALL else Intent.ACTION_DIAL
        val intent = Intent(action, Uri.parse("tel:${Uri.encode(phone)}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        return result(true, if (hasCallPerm) "Calling $contactName" else "Opened dialer for $contactName")
    }

    private fun lookupContactPhone(nameOrNumber: String): String? {
        if (nameOrNumber.replace(Regex("[\\s+\\-()]"), "").all { it.isDigit() } && nameOrNumber.length >= 6) {
            return nameOrNumber
        }
        // Check custom Contact Aliases FIRST (e.g. Mummy, Papa, Bhai, Boss)
        memoryDb.findAliasPhone(nameOrNumber)?.let { return it }

        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) !=
            PackageManager.PERMISSION_GRANTED
        ) return null
        val cursor = context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            ),
            null, null, null
        ) ?: return null
        val q = nameOrNumber.trim().lowercase()
        cursor.use { c ->
            var fallback: String? = null
            while (c.moveToNext()) {
                val n = c.getString(0)?.lowercase().orEmpty()
                val num = c.getString(1)?.trim().orEmpty()
                if (n == q) return num
                if (fallback == null && n.contains(q)) fallback = num
            }
            return fallback
        }
    }

    private fun setFlashlight(enabled: Boolean): JsonObject {
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val camId = cm.cameraIdList.firstOrNull { id ->
            cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        } ?: return result(false, "No flashlight available on this device")
        cm.setTorchMode(camId, enabled)
        return result(true, if (enabled) "Flashlight turned ON" else "Flashlight turned OFF")
    }

    private fun setBrightness(percent: Int): JsonObject {
        if (!Settings.System.canWrite(context)) {
            return result(false, "Write Settings permission required to adjust brightness")
        }
        val clamped = percent.coerceIn(1, 100)
        val value = (clamped * 255) / 100
        Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
        Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, value)
        return result(true, "Screen brightness set to $clamped%")
    }

    private fun setVolume(level: Int, stream: String): JsonObject {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val s = when (stream.lowercase()) {
            "ring" -> AudioManager.STREAM_RING
            "alarm" -> AudioManager.STREAM_ALARM
            "call" -> AudioManager.STREAM_VOICE_CALL
            else -> AudioManager.STREAM_MUSIC
        }
        val max = am.getStreamMaxVolume(s)
        val target = ((level.coerceIn(0, 100) / 100f) * max).toInt()
        am.setStreamVolume(s, target, AudioManager.FLAG_SHOW_UI)
        return result(true, "${stream.replaceFirstChar { it.uppercase() }} volume set to $level%")
    }

    private fun inspectScreen(): JsonObject {
        val acc = JarvisAccessibilityService.instance
            ?: return result(false, "Accessibility Service is not enabled")
        val (summary, _) = acc.inspectScreen()
        return result(true, summary)
    }

    private fun clickUiElement(args: JsonObject): JsonObject {
        val acc = JarvisAccessibilityService.instance
            ?: return result(false, "Accessibility Service is not enabled")
        val (ok, msg) = acc.clickElement(
            elementId = args.optInt("element_id"),
            targetName = args.str("target_name").ifBlank { null },
            xNorm = args.optInt("x"),
            yNorm = args.optInt("y")
        )
        return result(ok, msg)
    }

    private fun typeText(args: JsonObject): JsonObject {
        val acc = JarvisAccessibilityService.instance
            ?: return result(false, "Accessibility Service is not enabled")
        val (ok, msg) = acc.typeText(
            text = args.str("text"),
            targetName = args.str("target_name").ifBlank { null },
            xNorm = args.optInt("x"),
            yNorm = args.optInt("y"),
            submit = args.bool("submit", true)
        )
        return result(ok, msg)
    }

    private fun scrollScreen(direction: String): JsonObject {
        val acc = JarvisAccessibilityService.instance
            ?: return result(false, "Accessibility Service is not enabled")
        val ok = acc.scrollScreen(direction)
        return result(ok, if (ok) "Scrolled $direction" else "Scroll failed")
    }

    private fun pressKey(key: String): JsonObject {
        val acc = JarvisAccessibilityService.instance
            ?: return result(false, "Accessibility Service is not enabled")
        val ok = acc.pressGlobalKey(key)
        return result(ok, if (ok) "Pressed $key" else "Failed pressing $key")
    }

    private fun saveMemory(category: String, content: String): JsonObject {
        memoryDb.addMemory(category, content)
        return result(true, "Saved to Memory Core: $content")
    }

    private fun getMemories(): JsonObject {
        return result(true, memoryDb.buildMemoryPromptBlock())
    }

    private fun forgetMemory(query: String): JsonObject {
        val removed = memoryDb.forgetMatching(query)
        return result(true, if (removed > 0) "Forgot $removed memory item(s)." else "No matching memory found.")
    }

    private fun goToBackground(): JsonObject {
        val home = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(home)
        onGoBackground()
        return result(true, "Sent JARVIS to background standby mode.")
    }

    private fun completeTask(summary: String): JsonObject {
        JarvisRuntimeState.finishTask(summary)
        return result(true, summary)
    }

    private fun setAlarm(hour: Int, minute: Int, label: String): JsonObject {
        val hr = hour.coerceIn(0, 23)
        val min = minute.coerceIn(0, 59)
        val i = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hr)
            putExtra(AlarmClock.EXTRA_MINUTES, min)
            putExtra(AlarmClock.EXTRA_MESSAGE, label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(i)
        return result(true, "Alarm set for %02d:%02d (%s)".format(hr, min, label))
    }

    private fun setTimer(seconds: Int, label: String): JsonObject {
        val secs = seconds.coerceAtLeast(1)
        val i = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, secs)
            putExtra(AlarmClock.EXTRA_MESSAGE, label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(i)
        return result(true, "Timer started for $secs seconds ($label)")
    }

    private fun setDnd(enabled: Boolean): JsonObject {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (!nm.isNotificationPolicyAccessGranted) {
            context.startActivity(
                Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return result(false, "Opened Do Not Disturb access settings. Allow JARVIS to control DND.")
        }
        nm.setInterruptionFilter(
            if (enabled) NotificationManager.INTERRUPTION_FILTER_PRIORITY
            else NotificationManager.INTERRUPTION_FILTER_ALL
        )
        return result(true, if (enabled) "Do Not Disturb turned ON" else "Do Not Disturb turned OFF")
    }

    private fun openWifiPanel(): JsonObject {
        val action = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Settings.Panel.ACTION_INTERNET_CONNECTIVITY
        else Settings.ACTION_WIFI_SETTINGS
        context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return result(true, "Opened Wi-Fi & Internet controls")
    }

    private fun openBluetoothSettings(): JsonObject {
        context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return result(true, "Opened Bluetooth settings")
    }

    private fun takeScreenshot(): JsonObject {
        val ok = JarvisAccessibilityService.instance?.takeScreenshotAction() == true
        return result(ok, if (ok) "Screenshot captured." else "Enable Accessibility Service to capture screenshots.")
    }

    private fun runRoutine(name: String): JsonObject {
        val match = RoutineRepository.findMatchingRoutine(prefs, name)
            ?: return result(false, "No routine found matching '$name'")
        val summary = RoutineRepository.executeRoutine(context, prefs, match)
        return result(true, summary)
    }

    private fun replyLastNotification(message: String): JsonObject {
        val (ok, msg) = JarvisNotificationListenerService.replyToLast(message)
        return result(ok, msg)
    }

    private fun controlMedia(action: String): JsonObject {
        val code = when (action.lowercase()) {
            "next" -> android.view.KeyEvent.KEYCODE_MEDIA_NEXT
            "previous", "prev" -> android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS
            "stop" -> android.view.KeyEvent.KEYCODE_MEDIA_STOP
            else -> android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
        }
        LocalFastPathRouter.dispatchMediaKey(context, code)
        return result(true, "Media action '$action' sent.")
    }

    private fun addReminderTool(title: String, inMinutes: Int): JsonObject {
        val mins = inMinutes.coerceAtLeast(1)
        val triggerAt = System.currentTimeMillis() + mins * 60_000L
        val id = memoryDb.addReminder(title.ifBlank { "JARVIS Reminder" }, triggerAt)
        ReminderReceiver.schedule(context, id, title.ifBlank { "JARVIS Reminder" }, triggerAt)
        return result(true, "Reminder scheduled in $mins minute(s): $title")
    }

    private fun logExpenseTool(amount: Double, category: String, note: String): JsonObject {
        if (amount <= 0.0) return result(false, "Expense amount must be greater than 0")
        memoryDb.addExpense(amount, category, note.ifBlank { category })
        return result(true, "Logged ₹${"%.0f".format(amount)} ($category: $note). Today total: ₹${"%.0f".format(memoryDb.getTodayExpenseTotal())}")
    }

    // ==================== DEEP FULL PHONE CONTROL (v5.1.0) ====================
    private fun handleCameraAction(rawAction: String): JsonObject {
        val act = rawAction.lowercase()
        val isFront = act.contains("selfie") || act.contains("front")
        val isVideo = act.contains("video")
        val autoSnap = act == "take_selfie" || act == "take_photo" || act == "record_video"

        val intentAction = if (isVideo) MediaStore.INTENT_ACTION_VIDEO_CAMERA else MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA
        val intent = Intent(intentAction).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (isFront) {
                putExtra("android.intent.extras.CAMERA_FACING", 1)
                putExtra("android.intent.extras.LENS_FACING_FRONT", 1)
                putExtra("android.intent.extra.USE_FRONT_CAMERA", true)
                putExtra("com.google.assistant.extra.USE_FRONT_CAMERA", true)
            } else {
                putExtra("android.intent.extras.CAMERA_FACING", 0)
                putExtra("android.intent.extras.LENS_FACING_BACK", 1)
                putExtra("android.intent.extra.USE_FRONT_CAMERA", false)
            }
        }
        return try {
            context.startActivity(intent)
            if (autoSnap) {
                val acc = JarvisAccessibilityService.instance
                if (acc != null) {
                    val (ok, msg) = acc.triggerCameraCapture(wantFront = isFront, isVideo = isVideo)
                    result(ok, msg)
                } else {
                    result(true, "Opened ${if (isFront) "Front" else "Rear"} Camera! Enable Accessibility Service for hands-free auto-shutter click.")
                }
            } else {
                result(true, "Opened ${if (isFront) "Front" else "Rear"} Camera.")
            }
        } catch (e: Exception) {
            result(false, "Failed to open camera: ${e.message}")
        }
    }

    private fun adjustVolumeStep(direction: Int): JsonObject {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
        return result(true, if (direction == AudioManager.ADJUST_RAISE) "Volume increased." else "Volume decreased.")
    }

    private fun setRingerMode(mode: Int): JsonObject {
        return try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.ringerMode = mode
            val label = when (mode) {
                AudioManager.RINGER_MODE_SILENT -> "Silent"
                AudioManager.RINGER_MODE_VIBRATE -> "Vibrate"
                else -> "Normal Ring"
            }
            result(true, "Phone ringer mode set to $label.")
        } catch (e: Exception) {
            result(false, "Grant Do Not Disturb permission to switch silent mode: ${e.message}")
        }
    }

    private fun setAutoRotate(enabled: Boolean): JsonObject {
        if (Settings.System.canWrite(context)) {
            Settings.System.putInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION, if (enabled) 1 else 0)
            return result(true, if (enabled) "Auto-rotate turned ON." else "Auto-rotate turned OFF.")
        }
        return toggleQuickTile("auto_rotate")
    }

    private fun setScreenTimeout(seconds: Int): JsonObject {
        if (!Settings.System.canWrite(context)) {
            return result(false, "Grant Modify System Settings permission to change screen timeout.")
        }
        val ms = seconds.coerceIn(15, 1800) * 1000
        Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, ms)
        return result(true, "Screen timeout set to ${seconds.coerceIn(15, 1800)} seconds.")
    }

    private fun lockPhoneScreen(): JsonObject {
        val ok = JarvisAccessibilityService.instance?.lockScreenAction() == true
        return result(ok, if (ok) "Locked phone screen." else "Enable Accessibility Service to lock the screen.")
    }

    private fun clearBackgroundApps(): JsonObject {
        val acc = JarvisAccessibilityService.instance
            ?: return result(false, "Enable Accessibility Service to close background apps.")
        val (ok, msg) = acc.clearRecentsApps()
        return result(ok, msg)
    }

    private fun toggleQuickTile(tileKey: String): JsonObject {
        val acc = JarvisAccessibilityService.instance
            ?: return result(false, "Enable Accessibility Service to toggle '$tileKey' from Quick Settings.")
        val (ok, msg) = acc.toggleQuickSettingTile(tileKey)
        return result(ok, msg)
    }

    private fun longPressUiElement(args: JsonObject): JsonObject {
        val acc = JarvisAccessibilityService.instance
            ?: return result(false, "Accessibility Service is not enabled")
        val (ok, msg) = acc.longPressElement(
            elementId = args.optInt("element_id"),
            targetName = args.str("target_name").ifBlank { null },
            xNorm = args.optInt("x"),
            yNorm = args.optInt("y")
        )
        return result(ok, msg)
    }

    private fun openSettingsPage(page: String): JsonObject {
        val action = when (page.lowercase()) {
            "wifi", "wi-fi" -> Settings.ACTION_WIFI_SETTINGS
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "display", "brightness" -> Settings.ACTION_DISPLAY_SETTINGS
            "sound", "volume" -> Settings.ACTION_SOUND_SETTINGS
            "battery" -> Intent.ACTION_POWER_USAGE_SUMMARY
            "storage" -> Settings.ACTION_INTERNAL_STORAGE_SETTINGS
            "apps" -> Settings.ACTION_APPLICATION_SETTINGS
            "location", "gps" -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
            "security" -> Settings.ACTION_SECURITY_SETTINGS
            "accessibility" -> Settings.ACTION_ACCESSIBILITY_SETTINGS
            "developer" -> Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS
            "hotspot", "tethering" -> Settings.ACTION_WIRELESS_SETTINGS
            "airplane" -> Settings.ACTION_AIRPLANE_MODE_SETTINGS
            "date", "time" -> Settings.ACTION_DATE_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        return try {
            context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            result(true, "Opened ${page.ifBlank { "Device" }} Settings.")
        } catch (e: Exception) {
            context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            result(true, "Opened Device Settings.")
        }
    }

    private fun copyClipboard(text: String): JsonObject {
        if (text.isBlank()) return result(false, "Nothing to copy.")
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("JARVIS", text))
        memoryDb.addClipboardText(text)
        return result(true, "Copied to clipboard.")
    }

    private fun readClipboard(): JsonObject {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val txt = cm.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
        return if (txt.isNotBlank()) result(true, "Clipboard contains: $txt")
        else result(false, "Clipboard is empty or restricted in background.")
    }

    private fun sendSmsMessage(contactQuery: String, message: String): JsonObject {
        if (contactQuery.isBlank() || message.isBlank()) return result(false, "Contact and SMS message are required.")
        val phone = lookupContactPhone(contactQuery) ?: contactQuery.filter { it.isDigit() || it == '+' }
        if (phone.length < 7) return result(false, "No phone number found for '$contactQuery'.")
        val hasSms = ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED
        if (hasSms) {
            return try {
                val smsMgr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    context.getSystemService(SmsManager::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    SmsManager.getDefault()
                }
                val parts = smsMgr.divideMessage(message)
                smsMgr.sendMultipartTextMessage(phone, null, parts, null, null)
                result(true, "Sent SMS to $contactQuery ($phone): \"$message\"")
            } catch (e: Exception) {
                result(false, "SMS failed: ${e.message}")
            }
        }
        val i = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$phone")).apply {
            putExtra("sms_body", message)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(i)
        return result(true, "Opened SMS app for $contactQuery with pre-filled message.")
    }

    private fun navigateMaps(destination: String): JsonObject {
        if (destination.isBlank()) return result(false, "Destination is required.")
        val enc = URLEncoder.encode(destination, "UTF-8")
        return try {
            val i = Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=$enc")).apply {
                setPackage("com.google.android.apps.maps")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(i)
            result(true, "Started Google Maps navigation to $destination.")
        } catch (_: Exception) {
            val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/dir/?api=1&destination=$enc"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(web)
            result(true, "Opened Maps directions to $destination.")
        }
    }

    private fun addCalendarEvent(title: String): JsonObject {
        val now = System.currentTimeMillis() + 3600_000L
        val i = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, title)
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, now)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, now + 3600_000L)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(i)
        return result(true, "Opened Calendar to create event '$title'.")
    }

    // ==================== v5.2.0 POWER CONTROLS (NO PAYMENT APPS) ====================
    private fun handlePhoneCallControl(answer: Boolean): JsonObject {
        val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.ANSWER_PHONE_CALLS) == PackageManager.PERMISSION_GRANTED
        if (hasPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val tm = context.getSystemService(Context.TELECOM_SERVICE) as TelecomManager
                if (answer) {
                    @Suppress("DEPRECATION")
                    tm.acceptRingingCall()
                    return result(true, "Answered incoming call.")
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    @Suppress("DEPRECATION")
                    val ended = tm.endCall()
                    if (ended) return result(true, "Ended/rejected call.")
                }
            } catch (_: Exception) {
            }
        }
        val accOk = JarvisAccessibilityService.instance?.tryAnswerOrEndCall(answer) == true
        return result(
            accOk,
            if (accOk) (if (answer) "Answered call via screen button." else "Ended call via screen button.")
            else "Grant Phone / Answer Calls permission or enable Accessibility to control calls."
        )
    }

    private fun setSpeakerphone(on: Boolean): JsonObject {
        return try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            @Suppress("DEPRECATION")
            am.isSpeakerphoneOn = on
            result(true, if (on) "Speakerphone turned ON." else "Speakerphone turned OFF.")
        } catch (e: Exception) {
            result(false, "Speakerphone toggle failed: ${e.message}")
        }
    }

    private fun readRecentCallLog(): JsonObject {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED) {
            return result(false, "Call Log permission not granted yet. Enable Phone/Call Log permission in Android App Settings.")
        }
        val lines = mutableListOf<String>()
        try {
            context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                arrayOf(CallLog.Calls.CACHED_NAME, CallLog.Calls.NUMBER, CallLog.Calls.TYPE, CallLog.Calls.DATE),
                null, null, "${CallLog.Calls.DATE} DESC"
            )?.use { c ->
                val fmt = java.text.SimpleDateFormat("hh:mm a", java.util.Locale.getDefault())
                while (c.moveToNext() && lines.size < 5) {
                    val name = c.getString(0)?.takeIf { it.isNotBlank() } ?: c.getString(1) ?: "Unknown"
                    val type = when (c.getInt(2)) {
                        CallLog.Calls.MISSED_TYPE -> "Missed"
                        CallLog.Calls.INCOMING_TYPE -> "Incoming"
                        CallLog.Calls.OUTGOING_TYPE -> "Outgoing"
                        CallLog.Calls.REJECTED_TYPE -> "Rejected"
                        else -> "Call"
                    }
                    val timeStr = fmt.format(java.util.Date(c.getLong(3)))
                    lines.add("$type from $name at $timeStr")
                }
            }
        } catch (e: Exception) {
            return result(false, "Failed reading call log: ${e.message}")
        }
        return if (lines.isEmpty()) result(true, "No recent calls found.")
        else result(true, "Recent calls:\n" + lines.joinToString("\n• ", prefix = "• "))
    }

    private fun readRecentSms(onlyOtp: Boolean): JsonObject {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) != PackageManager.PERMISSION_GRANTED) {
            val cachedOtp = JarvisRuntimeState.lastDetectedOtp.value
            if (onlyOtp && !cachedOtp.isNullOrBlank()) {
                copyClipboard(cachedOtp)
                return result(true, "Latest detected OTP is $cachedOtp (copied to clipboard).")
            }
            return result(false, "SMS permission not granted. Showing active notifications instead: ${JarvisNotificationListenerService.getActiveNotificationsSummary(4)}")
        }
        val otpRegex = Regex("""(?i)\b(?:OTP|code|verification|passcode|pin|password)[^\d]{0,16}(\d{4,8})\b|\b(\d{6})\b""")
        val lines = mutableListOf<String>()
        try {
            context.contentResolver.query(
                Telephony.Sms.Inbox.CONTENT_URI,
                arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY),
                null, null, "${Telephony.Sms.DATE} DESC"
            )?.use { c ->
                while (c.moveToNext() && lines.size < 5) {
                    val sender = c.getString(0).orEmpty()
                    val body = c.getString(1).orEmpty().trim()
                    if (onlyOtp) {
                        val m = otpRegex.find(body)
                        val code = m?.groupValues?.getOrNull(1)?.ifBlank { null }
                            ?: m?.groupValues?.getOrNull(2)?.ifBlank { null }
                        if (!code.isNullOrBlank()) {
                            copyClipboard(code)
                            return result(true, "Your latest OTP from $sender is $code (copied to clipboard).")
                        }
                    } else {
                        lines.add("$sender: ${body.take(100)}")
                    }
                }
            }
        } catch (e: Exception) {
            return result(false, "Failed reading SMS: ${e.message}")
        }
        if (onlyOtp) return result(false, "No recent OTP found in SMS inbox.")
        return if (lines.isEmpty()) result(true, "No recent SMS messages found.")
        else result(true, "Recent SMS:\n" + lines.joinToString("\n• ", prefix = "• "))
    }

    private fun handleAlarmControl(dismiss: Boolean): JsonObject {
        val action = if (dismiss) AlarmClock.ACTION_DISMISS_ALARM else AlarmClock.ACTION_SNOOZE_ALARM
        return try {
            context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            result(true, if (dismiss) "Dismissed active alarm." else "Snoozed active alarm.")
        } catch (e: Exception) {
            result(false, "Could not ${if (dismiss) "dismiss" else "snooze"} alarm: ${e.message}")
        }
    }

    private fun setKeepScreenAwake(enable: Boolean): JsonObject {
        return try {
            if (enable) {
                keepAwakeLock?.let { if (it.isHeld) it.release() }
                val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
                @Suppress("DEPRECATION")
                val wl = pm.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ON_AFTER_RELEASE, "JARVIS::KeepScreenOn")
                wl.acquire(30 * 60 * 1000L)
                keepAwakeLock = wl
                result(true, "Screen will stay awake for up to 30 minutes.")
            } else {
                keepAwakeLock?.let { if (it.isHeld) it.release() }
                keepAwakeLock = null
                result(true, "Keep-screen-on turned OFF.")
            }
        } catch (e: Exception) {
            result(false, "Keep screen awake failed: ${e.message}")
        }
    }

    private fun toggleTorchBlink(enable: Boolean): JsonObject {
        return if (enable) {
            SosEngine.startAlarmAndStrobe(context, siren = false, strobe = true)
            result(true, "Flashlight blink mode turned ON. Say 'torch blink off' to stop.")
        } else {
            SosEngine.stopSos(context)
            result(true, "Flashlight blink stopped.")
        }
    }

    private fun playPhoneFinderRing(): JsonObject {
        return try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            val r = RingtoneManager.getRingtone(context, uri)
            r?.play()
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                try { r?.stop() } catch (_: Exception) {}
            }, 5000L)
            result(true, "Playing phone finder ringtone for 5 seconds!")
        } catch (e: Exception) {
            result(false, "Finder ring failed: ${e.message}")
        }
    }

    private fun openAppInfoPage(appName: String): JsonObject {
        val pm = context.packageManager
        val apps = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        val q = appName.trim().lowercase()
        val match = apps.firstOrNull { it.loadLabel(pm).toString().lowercase().contains(q) }
            ?: return result(false, "App '$appName' not found.")
        val i = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${match.activityInfo.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(i)
        return result(true, "Opened App Info & Storage/Cache page for ${match.loadLabel(pm)}.")
    }

    private fun openDownloadsFolder(): JsonObject {
        return try {
            context.startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            result(true, "Opened Downloads folder.")
        } catch (e: Exception) {
            result(false, "Could not open Downloads: ${e.message}")
        }
    }

    private fun shareLatestPhoto(): JsonObject {
        try {
            val proj = arrayOf(MediaStore.Images.Media._ID)
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                proj, null, null, "${MediaStore.Images.Media.DATE_ADDED} DESC"
            )?.use { c ->
                if (c.moveToFirst()) {
                    val id = c.getLong(0)
                    val uri = Uri.withAppendedPath(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id.toString())
                    val share = Intent(Intent.ACTION_SEND).apply {
                        type = "image/*"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(Intent.createChooser(share, "Share Latest Photo").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    return result(true, "Opened Share sheet with your latest photo/screenshot.")
                }
            }
        } catch (e: Exception) {
            return result(false, "Could not read latest photo: ${e.message}")
        }
        return result(false, "No recent photos found in Gallery.")
    }

    private fun openWhatsAppChat(contactName: String): JsonObject {
        val phone = lookupContactPhone(contactName) ?: contactName.filter { it.isDigit() }
        if (phone.length < 7) return result(false, "Contact '$contactName' not found.")
        val normalized = if (phone.length == 10) "91$phone" else phone.trimStart('+')
        val i = Intent(Intent.ACTION_VIEW, Uri.parse("https://api.whatsapp.com/send?phone=$normalized"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(i)
        return result(true, "Opened WhatsApp chat with $contactName.")
    }

    // ==================== v5.3.0 SMART MODES, APP MGR, BT, SPEED, TTS & CONTACTS ====================
    private fun openPlayStore(query: String): JsonObject {
        val uri = if (query.isBlank()) Uri.parse("market://search?q=apps")
        else Uri.parse("market://search?q=${URLEncoder.encode(query, "UTF-8")}")
        return try {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            result(true, "Opened Play Store${if (query.isNotBlank()) " for '$query'" else ""}.")
        } catch (_: Exception) {
            val web = Uri.parse("https://play.google.com/store/search?q=${URLEncoder.encode(query, "UTF-8")}")
            context.startActivity(Intent(Intent.ACTION_VIEW, web).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            result(true, "Opened Play Store in browser.")
        }
    }

    private fun openUninstallApp(appName: String): JsonObject {
        if (appName.isBlank()) return result(false, "Tell me which app to uninstall.")
        val pm = context.packageManager
        val apps = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        val q = appName.trim().lowercase()
        val match = apps.firstOrNull { it.loadLabel(pm).toString().lowercase().contains(q) }
            ?: return result(false, "App '$appName' not found.")
        val pkg = match.activityInfo.packageName
        if (pkg == context.packageName) return result(false, "Cannot uninstall JARVIS itself.")
        val i = Intent(Intent.ACTION_DELETE, Uri.parse("package:$pkg")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(i)
        return result(true, "Opened uninstall confirmation for ${match.loadLabel(pm)}.")
    }

    private fun searchInstalledApps(query: String): JsonObject {
        val pm = context.packageManager
        val apps = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.loadLabel(pm).toString() }
            .distinct()
            .sorted()
        if (query.isBlank()) {
            return result(true, "You have ${apps.size} launcher apps installed. Sample: ${apps.take(15).joinToString(", ")}.")
        }
        val hits = apps.filter { it.lowercase().contains(query.trim().lowercase()) }
        return if (hits.isEmpty()) result(false, "No installed apps matching '$query'.")
        else result(true, "Found ${hits.size} app(s): ${hits.take(12).joinToString(", ")}.")
    }

    private fun openStorageCleaner(): JsonObject {
        return try {
            val act = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1) android.os.storage.StorageManager.ACTION_MANAGE_STORAGE
            else Settings.ACTION_INTERNAL_STORAGE_SETTINGS
            context.startActivity(Intent(act).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            result(true, "Opened Android Storage Manager / Cleaner.")
        } catch (_: Exception) {
            context.startActivity(Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            result(true, "Opened Storage Settings.")
        }
    }

    private fun getBluetoothAudioStatus(): JsonObject {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val btDevices = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).filter {
            it.type == android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                it.type == android.media.AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && it.type == android.media.AudioDeviceInfo.TYPE_BLE_HEADSET)
        }
        return if (btDevices.isEmpty()) {
            result(true, "No Bluetooth headphones or speakers are currently connected.")
        } else {
            val names = btDevices.map { it.productName?.toString()?.ifBlank { "Bluetooth Audio" } ?: "Bluetooth Audio" }.distinct()
            result(true, "Connected Bluetooth audio device(s): ${names.joinToString(", ")}.")
        }
    }

    private fun addNewPhoneContact(name: String, phone: String): JsonObject {
        val cleanName = name.trim()
        val cleanPhone = phone.trim()
        if (cleanName.isBlank() || cleanPhone.isBlank()) {
            return result(false, "Provide both contact name and phone number.")
        }
        memoryDb.addContactAlias(cleanName, cleanName, cleanPhone)
        val i = Intent(ContactsContract.Intents.Insert.ACTION).apply {
            type = ContactsContract.RawContacts.CONTENT_TYPE
            putExtra(ContactsContract.Intents.Insert.NAME, cleanName)
            putExtra(ContactsContract.Intents.Insert.PHONE, cleanPhone)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(i)
        return result(true, "Saved '$cleanName' ($cleanPhone) to JARVIS Aliases & opened Android Contacts save card.")
    }

    private fun testInternetSpeed(): JsonObject {
        val health = BatteryGuardianMonitor.readSnapshot(context)
        return try {
            val tPing0 = System.currentTimeMillis()
            val pingReq = Request.Builder().url("https://www.google.com/generate_204").head().build()
            http.newCall(pingReq).execute().use { }
            val pingMs = (System.currentTimeMillis() - tPing0).coerceAtLeast(1L)

            val tDl0 = System.currentTimeMillis()
            val dlReq = Request.Builder().url("https://speed.cloudflare.com/__down?bytes=500000").get().build()
            var totalBytes = 0L
            http.newCall(dlReq).execute().use { resp ->
                totalBytes = resp.body?.bytes()?.size?.toLong() ?: 0L
            }
            val elapsedSec = ((System.currentTimeMillis() - tDl0).coerceAtLeast(50L)) / 1000.0
            val mbps = (totalBytes * 8.0) / (elapsedSec * 1_000_000.0)
            result(true, "Network: ${health.networkLabel} • Ping: ${pingMs} ms • Download speed: ~${"%.1f".format(mbps)} Mbps.")
        } catch (e: Exception) {
            result(false, "Network: ${health.networkLabel} • Speed test failed: ${e.message}")
        }
    }

    private fun speakCurrentScreenOffline(): JsonObject {
        val acc = JarvisAccessibilityService.instance
            ?: return result(false, "Enable Accessibility Service to read screen aloud.")
        val (ok, txt) = acc.extractAllVisibleText(2200)
        if (!ok) return result(false, txt)
        val body = txt.substringAfter("\n").trim()
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            var engine: android.speech.tts.TextToSpeech? = null
            engine = android.speech.tts.TextToSpeech(context.applicationContext) { st ->
                if (st == android.speech.tts.TextToSpeech.SUCCESS) {
                    engine?.language = java.util.Locale.getDefault()
                    engine?.speak(body.take(1500), android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "screen_read")
                }
            }
        }
        return result(true, "Reading current screen aloud offline (${body.length} chars).")
    }

    private fun result(success: Boolean, message: String): JsonObject = JsonObject().apply {
        addProperty("success", success)
        addProperty("verified", success)
        addProperty("message", message)
    }

    private fun JsonObject.str(key: String): String =
        if (has(key) && !get(key).isJsonNull) get(key).asString else ""

    private fun JsonObject.bool(key: String, def: Boolean): Boolean =
        if (has(key) && !get(key).isJsonNull) get(key).asBoolean else def

    private fun JsonObject.int(key: String, def: Int): Int =
        if (has(key) && !get(key).isJsonNull) get(key).asInt else def

    private fun JsonObject.optInt(key: String): Int? =
        if (has(key) && !get(key).isJsonNull) get(key).asInt else null

    companion object {
        private const val TAG = "JarvisToolExecutor"
        @Volatile
        private var keepAwakeLock: PowerManager.WakeLock? = null
    }
}
