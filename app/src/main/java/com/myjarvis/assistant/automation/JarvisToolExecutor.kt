package com.myjarvis.assistant.automation

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.Settings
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
                else -> result(false, "Unknown tool: ${call.name}")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Tool ${call.name} failed", e)
            result(false, "Tool error: ${e.message}")
        }
    }

    private fun openApp(name: String): JsonObject {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(intent, 0)
        val target = name.trim().lowercase()
        val match = apps.firstOrNull {
            it.loadLabel(pm).toString().lowercase() == target
        } ?: apps.firstOrNull {
            it.loadLabel(pm).toString().lowercase().contains(target)
        }
        if (match == null) return result(false, "App '$name' not found on device")
        val launch = pm.getLaunchIntentForPackage(match.activityInfo.packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ?: return result(false, "Cannot launch '$name'")
        context.startActivity(launch)
        return result(true, "Opened ${match.loadLabel(pm)}")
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
        val enc = URLEncoder.encode(query, "UTF-8")
        // Try fetching top video ID from YouTube search HTML for instant direct playback (no API key needed)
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
            context.startActivity(intent)
        } catch (_: Exception) {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        if (videoId == null) {
            delay(1800)
            JarvisAccessibilityService.instance?.tapCoordinates(
                context.resources.displayMetrics.widthPixels * 0.5f,
                context.resources.displayMetrics.heightPixels * 0.36f
            )
        }
        return result(true, "Playing '$query' on YouTube")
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

    private fun playSpotify(query: String): JsonObject {
        val i = Intent(Intent.ACTION_VIEW, Uri.parse("spotify:search:${Uri.encode(query)}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(i)
            result(true, "Opened Spotify search for '$query'")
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
        val intent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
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
        context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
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
            submit = args.bool("submit", false)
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
    }
}
