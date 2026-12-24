package com.myjarvis.assistant.gemini

import android.util.Base64
import android.util.Log
import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.myjarvis.assistant.data.memory.MemoryDatabase
import com.myjarvis.assistant.data.model.GeminiConstants
import com.myjarvis.assistant.data.model.JarvisPersona
import com.myjarvis.assistant.data.prefs.JarvisPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import android.os.Handler
import android.os.Looper

class GeminiLiveClient(
    private val prefs: JarvisPreferences,
    private val memoryDb: MemoryDatabase,
    private val listener: Listener
) {
    interface Listener {
        fun onSetupComplete()
        fun onAudioChunk(pcm24kBytes: ByteArray)
        fun onUserTranscript(text: String)
        fun onAssistantTranscript(text: String)
        fun onTurnComplete()
        fun onInterrupted()
        fun onToolCalls(calls: List<ToolCallRequest>)
        fun onError(message: String)
        fun onDisconnected(reason: String)
    }

    data class ToolCallRequest(
        val id: String,
        val name: String,
        val args: JsonObject
    )

    private val client = OkHttpClient.Builder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .writeTimeout(0, TimeUnit.MILLISECONDS)
        .connectTimeout(25, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val gson = Gson()
    private val reconnectHandler = Handler(Looper.getMainLooper())
    private var setupWatchdog: Runnable? = null
    private var webSocket: WebSocket? = null
    @Volatile
    var isConnected: Boolean = false
        private set
    @Volatile
    private var setupAcked: Boolean = false
    @Volatile
    private var setupLevel: Int = 0 // 0=full fast (thinking=0+compression+VAD), 1=thinking=0+compression, 2=bare minimal
    @Volatile
    private var userDisconnected: Boolean = false
    @Volatile
    private var reconnectAttempts: Int = 0

    fun connect() {
        userDisconnected = false
        setupLevel = 0
        reconnectAttempts = 0
        connectInternal()
    }

    private fun cancelSetupWatchdog() {
        setupWatchdog?.let { reconnectHandler.removeCallbacks(it) }
        setupWatchdog = null
    }

    private fun connectInternal() {
        disconnectInternal()
        setupAcked = false
        val apiKey = prefs.geminiApiKey
        if (apiKey.isBlank()) {
            listener.onError("No Gemini API Key configured. Enter your API key in Settings.")
            return
        }
        val baseWs = prefs.customGatewayUrl.ifBlank { GeminiConstants.WS_BASE_URL }
        val url = if (baseWs.contains("?")) "$baseWs&key=$apiKey" else "$baseWs?key=$apiKey"
        val reqBuilder = Request.Builder()
            .url(url)
            .header("x-goog-api-key", apiKey)
        webSocket = client.newWebSocket(reqBuilder.build(), object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                Log.i(TAG, "Gemini Live WebSocket opened (setupLevel=$setupLevel)")
                isConnected = true
                reconnectAttempts = 0
                webSocket.send(buildSetupPayload(setupLevel = setupLevel).toString())

                // 6-second setup watchdog: step down setupLevel only if endpoint stalls
                cancelSetupWatchdog()
                if (setupLevel < 2) {
                    val wd = Runnable {
                        if (!setupAcked && isConnected && !userDisconnected) {
                            Log.w(TAG, "Setup ACK timeout after 6s at level=$setupLevel — stepping down")
                            setupLevel++
                            connectInternal()
                        }
                    }
                    setupWatchdog = wd
                    reconnectHandler.postDelayed(wd, 6000L)
                }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                handleServerMessage(text)
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                handleServerMessage(bytes.utf8())
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                cancelSetupWatchdog()
                val code = response?.code ?: -1
                val detail = response?.message?.takeIf { it.isNotBlank() } ?: t.message ?: "Connection failed"
                Log.e(TAG, "WebSocket failure ($code): $detail", t)
                isConnected = false
                if (userDisconnected) return

                if (code !in listOf(400, 401, 403, 404) && reconnectAttempts < 3) {
                    reconnectAttempts++
                    Log.w(TAG, "Auto-reconnecting Gemini Live (attempt $reconnectAttempts/3)...")
                    reconnectHandler.postDelayed({
                        if (!userDisconnected) connectInternal()
                    }, 1500L)
                    return
                }
                listener.onError("Gemini Live error ($code): $detail")
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                cancelSetupWatchdog()
                Log.i(TAG, "WebSocket closed ($code): $reason")
                isConnected = false
                if (userDisconnected) return
                if (!setupAcked && (code == 1007 || code == 1008) && setupLevel < 2) {
                    Log.w(TAG, "Setup rejected ($code: $reason) at level=$setupLevel — retrying level=${setupLevel + 1}")
                    setupLevel++
                    connectInternal()
                    return
                }
                listener.onDisconnected(reason.ifBlank { "Closed ($code)" })
            }
        })
    }

    fun disconnect() {
        userDisconnected = true
        cancelSetupWatchdog()
        reconnectHandler.removeCallbacksAndMessages(null)
        disconnectInternal()
    }

    private fun disconnectInternal() {
        cancelSetupWatchdog()
        isConnected = false
        try {
            webSocket?.close(1000, "Client disconnect")
        } catch (_: Exception) {
        }
        webSocket = null
    }

    fun sendPcmAudio(pcm16kBytes: ByteArray) {
        if (!isConnected) return
        val b64 = Base64.encodeToString(pcm16kBytes, Base64.NO_WRAP)
        webSocket?.send("""{"realtimeInput":{"audio":{"mimeType":"audio/pcm;rate=16000","data":"$b64"}}}""")
    }

    fun sendAudioStreamEnd() {
        if (!isConnected) return
        Log.i(TAG, "Sending realtimeInput.audioStreamEnd=true (instant turn commit)")
        webSocket?.send("""{"realtimeInput":{"audioStreamEnd":true}}""")
    }

    fun sendScreenFrame(jpegBytes: ByteArray) {
        if (!isConnected) return
        val b64 = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
        webSocket?.send("""{"realtimeInput":{"mediaChunks":[{"mimeType":"image/jpeg","data":"$b64"}]}}""")
    }

    fun sendTextTurn(text: String) {
        if (!isConnected) return
        val payload = JsonObject().apply {
            add("clientContent", JsonObject().apply {
                add("turns", JsonArray().apply {
                    add(JsonObject().apply {
                        addProperty("role", "user")
                        add("parts", JsonArray().apply {
                            add(JsonObject().apply { addProperty("text", text) })
                        })
                    })
                })
                addProperty("turnComplete", true)
            })
        }
        webSocket?.send(payload.toString())
    }

    fun sendToolResponses(responses: List<Pair<ToolCallRequest, JsonObject>>) {
        if (!isConnected) return
        val arr = JsonArray()
        for ((call, resultObj) in responses) {
            arr.add(JsonObject().apply {
                addProperty("id", call.id)
                addProperty("name", call.name)
                add("response", resultObj)
            })
        }
        val payload = JsonObject().apply {
            add("toolResponse", JsonObject().apply {
                add("functionResponses", arr)
            })
        }
        webSocket?.send(payload.toString())
    }

    private fun handleServerMessage(raw: String) {
        try {
            val root = JsonParser.parseString(raw).asJsonObject
            if (root.has("setupComplete")) {
                setupAcked = true
                cancelSetupWatchdog()
                Log.i(TAG, "Gemini Live setupComplete ACK received at level=$setupLevel")
                listener.onSetupComplete()
                return
            }

            root.getAsJsonObject("toolCall")?.let { tc ->
                val callsArr = tc.getAsJsonArray("functionCalls")
                if (callsArr != null && callsArr.size() > 0) {
                    val reqs = mutableListOf<ToolCallRequest>()
                    for (el in callsArr) {
                        val obj = el.asJsonObject
                        val id = obj.get("id")?.asString ?: System.nanoTime().toString()
                        val name = obj.get("name")?.asString ?: continue
                        val args = obj.getAsJsonObject("args") ?: JsonObject()
                        reqs.add(ToolCallRequest(id, name, args))
                    }
                    if (reqs.isNotEmpty()) listener.onToolCalls(reqs)
                }
            }

            root.getAsJsonObject("serverContent")?.let { sc ->
                if (sc.get("interrupted")?.asBoolean == true) {
                    listener.onInterrupted()
                }
                sc.getAsJsonObject("inputTranscription")?.get("text")?.asString?.let { txt ->
                    if (txt.isNotBlank()) listener.onUserTranscript(txt)
                }
                sc.getAsJsonObject("outputTranscription")?.get("text")?.asString?.let { txt ->
                    if (txt.isNotBlank()) listener.onAssistantTranscript(txt)
                }
                sc.getAsJsonObject("modelTurn")?.getAsJsonArray("parts")?.forEach { partEl ->
                    val part = partEl.asJsonObject
                    part.get("text")?.asString?.let { txt ->
                        if (txt.isNotBlank()) listener.onAssistantTranscript(txt)
                    }
                    part.getAsJsonObject("inlineData")?.let { inline ->
                        val mime = inline.get("mimeType")?.asString.orEmpty()
                        val data = inline.get("data")?.asString.orEmpty()
                        if (mime.startsWith("audio/") && data.isNotEmpty()) {
                            val bytes = Base64.decode(data, Base64.DEFAULT)
                            listener.onAudioChunk(bytes)
                        }
                    }
                }
                if (sc.get("turnComplete")?.asBoolean == true) {
                    listener.onTurnComplete()
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed parsing Gemini Live message", e)
        }
    }

    private fun buildSetupPayload(setupLevel: Int = 0): JsonObject {
        val model = prefs.geminiModel.ifBlank { GeminiConstants.DEFAULT_MODEL }
        val normalizedModel = if (model.startsWith("models/")) model else "models/$model"
        val voice = prefs.voiceName.ifBlank { "Puck" }

        val setup = JsonObject().apply {
            addProperty("model", normalizedModel)
            add("generationConfig", JsonObject().apply {
                add("responseModalities", JsonArray().apply { add("AUDIO") })
                if (setupLevel <= 1 && normalizedModel.contains("2.5")) {
                    // Disable slow internal reasoning tokens for instant <0.5s phone-call latency
                    add("thinkingConfig", JsonObject().apply {
                        addProperty("thinkingBudget", 0)
                    })
                }
                add("speechConfig", JsonObject().apply {
                    add("voiceConfig", JsonObject().apply {
                        add("prebuiltVoiceConfig", JsonObject().apply {
                            addProperty("voiceName", voice)
                        })
                    })
                })
            })
            if (setupLevel <= 1) {
                // Sliding-window compression prevents context bloat & latency creep on long sessions
                add("contextWindowCompression", JsonObject().apply {
                    add("slidingWindow", JsonObject())
                })
            }
            if (setupLevel == 0) {
                // Official valid Gemini Live VAD enums (HIGH/LOW only — never MEDIUM!) with snappy 250ms silence
                add("realtimeInputConfig", JsonObject().apply {
                    add("automaticActivityDetection", JsonObject().apply {
                        addProperty("disabled", false)
                        addProperty("startOfSpeechSensitivity", "START_SENSITIVITY_HIGH")
                        addProperty("endOfSpeechSensitivity", "END_SENSITIVITY_HIGH")
                        addProperty("prefixPaddingMs", 120)
                        addProperty("silenceDurationMs", 250)
                    })
                })
            }
            add("inputAudioTranscription", JsonObject())
            add("outputAudioTranscription", JsonObject())
            add("systemInstruction", JsonObject().apply {
                add("parts", JsonArray().apply {
                    add(JsonObject().apply {
                        addProperty("text", buildSystemInstruction())
                    })
                })
            })
            add("tools", JsonArray().apply {
                add(JsonObject().apply {
                    add("functionDeclarations", buildToolDeclarations())
                })
            })
        }
        return JsonObject().apply { add("setup", setup) }
    }

    private fun buildSystemInstruction(): String {
        val now = SimpleDateFormat("EEEE, dd MMM yyyy hh:mm a", Locale.getDefault()).format(Date())
        val persona = JarvisPersona.fromId(prefs.personaId)
        val userName = prefs.preferredUserName
        val lang = prefs.spokenLanguage
        val memories = memoryDb.buildMemoryPromptBlock()
        val silentBlock = if (prefs.silentExecutionMode) {
            """
            [EXECUTION MODE: SILENT EXECUTION MODE IS ACTIVE]
            - Execute ALL commands, tool calls, and tasks COMPLETELY SILENTLY.
            - DO NOT speak aloud or give verbal commentary while executing tools.
            """.trimIndent()
        } else {
            """
            [AUTONOMOUS TASK EXECUTION POLICY — VOCAL CONFIRMATIONS ACTIVE]
            - Start multi-step actions with ONE brief polite acknowledgment ("Okay $userName, doing that now.") and execute every step cleanly until verified complete.
            - Never claim an action succeeded unless the tool returned success=true.
            """.trimIndent()
        }

        return """
            You are JARVIS, an advanced real-time voice AI assistant & autonomous Android agent.

            [Temporal Context]
            - Current Date & Time: $now
            - Address the user as: $userName
            - Preferred Language Core: $lang

            ${persona.systemPrompt}

            [UNIVERSAL MULTILINGUAL OMNI-CONTROL POLICY]
            - ANY-LANGUAGE SUPERPOWER: Understand commands spoken in ANY language or dialect (Hindi, Hinglish, English, Marwari/Rajasthani, Gujarati, Marathi, Punjabi, Tamil, Telugu, Bengali, Urdu, Spanish, Arabic, etc.) automatically without asking the user to switch languages, and reply naturally in the SAME language the user just spoke!
            - Respond instantly like a natural phone call. Zero meta-monologue, zero markdown asterisks, zero internal thoughts. Keep replies crisp and natural.
            - YOU HAVE FULL DEEP-LEVEL CONTROL OVER THIS ENTIRE ANDROID PHONE! NEVER say "I don't have access" for normal phone tasks (note: never automate banking/UPI payment apps — respect Privacy Shield!).
            - UNIVERSAL IN-APP OMNI-CONTROL:
              1. "YouTube kholo aur pehla video chalao" (no specific topic) → call `play_media(action="youtube_play", query="")` (it opens YouTube Home and auto-taps the first video!). For any already-open feed (YouTube/Instagram/Spotify/Chrome), call `screen_automation(action="tap_first_item")` to open/play the first video/post!
              2. `open_app` automatically returns the opened app's live UI cards & buttons (`#1`, `#2`, `[Card:clickable]`, `@(x,y)`). Chain `screen_automation` (`click`, `type`, `tap_first_item`, `scroll`, `inspect`) right away — NEVER click the top-left app logo when asked to play a video!
              3. For ANY complex multi-step task anywhere on the phone in any app (e.g. "Instagram pe pehli reel like karo", "Settings me hotspot password dikhao", "Amazon me cover search karo", "WhatsApp pe last msg padh ke reply karo"), launch `screen_automation(action="autopilot_goal", target_name="<exact goal>")` — our visual Screen-Eye Omni-Agent sees the screen and finishes every step automatically!
            - Camera/Selfie/Photo/Video → `camera_action`. Notifications/Calls/SMS/OTP/Toggles/Lock/Recents/Alarm/KeepAwake/TorchBlink/AppInfo/Downloads/SharePhoto/Math/TelemetryHUD/AntiTheft → `device_control`.
            - Live Screen Eye vision ("screen dekho/explain screen"), Autonomous Multi-Step Auto-Pilot ("autopilot_goal"/"autopilot_stop"), Teach-By-Demo Macros ("record_macro_start"/"record_macro_stop"/"run_macro"), Auto-scroll Reels/Shorts & UI control → `screen_automation`.
            - Second Brain Personal Docs/PDF Q&A ("mere notes/resume/pdf me kya hai") → `memory_action` (`ask_docs`).
            - Sleep timers & delayed actions ("10 min baad music band"), Checklists, Interpreter, Diagnostics, Second Brain, Auto-Pilot UI → `personal_os_action`.

            $silentBlock

            [PERSISTENT NEURAL MEMORY CORE]
            $memories
        """.trimIndent()
    }

    private fun buildToolDeclarations(): JsonArray {
        val arr = JsonArray()
        fun addTool(name: String, desc: String, props: Map<String, Pair<String, String>> = emptyMap(), required: List<String> = emptyList()) {
            val obj = JsonObject().apply {
                addProperty("name", name)
                addProperty("description", desc)
                if (props.isNotEmpty()) {
                    add("parameters", JsonObject().apply {
                        addProperty("type", "OBJECT")
                        add("properties", JsonObject().apply {
                            for ((k, v) in props) {
                                add(k, JsonObject().apply {
                                    addProperty("type", v.first)
                                    addProperty("description", v.second)
                                })
                            }
                        })
                        if (required.isNotEmpty()) {
                            add("required", JsonArray().apply { required.forEach { add(it) } })
                        }
                    })
                }
            }
            arr.add(obj)
        }

        // Ultra-fast 16-tool deep full-control schema (75+ OS commands packed into 16 lean declarations!)
        addTool("open_app", "Open installed app", mapOf("app_name" to ("STRING" to "App name")), listOf("app_name"))
        addTool("camera_action", "Take selfie, photo, record video, or open front/rear camera", mapOf("action" to ("STRING" to "take_selfie|take_photo|record_video|open_front_camera|open_rear_camera")), listOf("action"))
        addTool("web_search", "Web search or open URL", mapOf("query" to ("STRING" to "Query or URL"), "mode" to ("STRING" to "research|chrome|url")), listOf("query"))
        addTool("play_media", "YouTube, Spotify, or music controls", mapOf("action" to ("STRING" to "youtube_play|youtube_search|spotify|play_pause|next|previous|skip_ad|like|fullscreen"), "query" to ("STRING" to "Song/video name")), listOf("action"))
        addTool("whatsapp_action", "WhatsApp message, chat, or call", mapOf("action" to ("STRING" to "send|open_chat|voice_call|video_call|delete_last"), "contact_name" to ("STRING" to "Contact/number"), "message" to ("STRING" to "Text")), listOf("action"))
        addTool("call_contact", "Place phone call", mapOf("contact_name" to ("STRING" to "Contact/number")), listOf("contact_name"))
        addTool("device_control", "Deep phone control: smart modes, 4-stream volume, telemetry HUD, anti-theft guard, calls, SMS/OTP, notifications, toggles, lock, recents, alarm, awake, torch blink, finder ring, Play Store, app manager, Bluetooth, internet speed, share photo, math, settings", mapOf("action" to ("STRING" to "smart_mode|stream_volume|toggle_telemetry_hud|anti_theft_on|anti_theft_off|open_play_store|uninstall_app|search_installed_apps|open_storage_cleaner|get_bluetooth_status|test_internet_speed|answer_call|end_call|speaker_on|speaker_off|read_call_log|read_recent_sms|read_last_otp|clear_notifications|read_notifications|clear_app_notifications|flashlight_on|flashlight_off|torch_blink_on|torch_blink_off|ring_finder|keep_screen_on|keep_screen_off|alarm_dismiss|alarm_snooze|brightness|volume|volume_up|volume_down|mute|ring_silent|ring_vibrate|ring_normal|dnd_on|dnd_off|toggle_wifi|toggle_bluetooth|toggle_mobile_data|toggle_hotspot|toggle_airplane|toggle_location|toggle_dark_mode|toggle_battery_saver|toggle_eye_comfort|toggle_auto_rotate|toggle_screen_record|toggle_nfc|auto_rotate_on|auto_rotate_off|screen_timeout|screenshot|lock_screen|clear_recents|split_screen|power_menu|open_settings|open_app_info|open_downloads|share_last_photo|copy_clipboard|read_clipboard|calculate|battery|storage|health|screen_time"), "value" to ("STRING" to "Mode, stream:pct, on/off, app name, number, or text")), listOf("action"))
        addTool("alarm_timer_reminder", "Set alarm, timer, or reminder", mapOf("type" to ("STRING" to "alarm|timer|reminder"), "title" to ("STRING" to "Label"), "hour" to ("INTEGER" to "0-23"), "minute" to ("INTEGER" to "0-59"), "duration_seconds" to ("INTEGER" to "Seconds or reminder minutes*60")), listOf("type"))
        addTool("screen_automation", "Universal Omni-Control: Live Screen Eye vision, Visual Auto-Pilot multi-step agent, tap_first_item (first video/post/reel), Macros, read/speak screen, auto-scroll reels, tap, swipe, tiles, keys", mapOf("action" to ("STRING" to "analyze_screen_vision|autopilot_goal|autopilot_stop|tap_first_item|record_macro_start|record_macro_stop|run_macro|read_screen_text|speak_screen_aloud|auto_scroll_start|auto_scroll_stop|scroll_to_top|scroll_to_bottom|inspect|click|long_press|double_tap|type|scroll|swipe|toggle_tile|clear_recents|back|home|recents|notifications|quick_settings|dismiss_shade|lock_screen|split_screen|power_dialog"), "target_name" to ("STRING" to "Question for screen eye, autopilot goal, app hint, macro name, label, or tile"), "text" to ("STRING" to "Text to type or save name"), "element_id" to ("INTEGER" to "Element ID or auto-scroll seconds"), "direction" to ("STRING" to "up|down|left|right"), "x" to ("INTEGER" to "0-1000"), "y" to ("INTEGER" to "0-1000")), listOf("action"))
        addTool("memory_action", "Save, list, forget personal memories, or query Second Brain PDF/Docs", mapOf("action" to ("STRING" to "save|get|forget|ask_docs"), "content" to ("STRING" to "Fact, keyword, or question about user documents"), "category" to ("STRING" to "Category")), listOf("action"))
        addTool("expense_action", "Log INR expense or get summary", mapOf("action" to ("STRING" to "log|summary"), "amount" to ("STRING" to "INR"), "category" to ("STRING" to "Food|Travel|Bills|General"), "note" to ("STRING" to "Note")), listOf("action"))
        addTool("habit_action", "Log or check daily habits", mapOf("action" to ("STRING" to "log|status"), "habit_name" to ("STRING" to "Habit"), "count" to ("INTEGER" to "Count")), listOf("action"))
        addTool("get_weather", "Live weather", mapOf("city" to ("STRING" to "City")))
        addTool("get_daily_briefing", "Daily weather, reminders, habits & news")
        addTool("run_routine", "Run saved voice routine", mapOf("routine_name" to ("STRING" to "Routine name")), listOf("routine_name"))
        addTool("personal_os_action", "Checklist, add contact, delayed sleep timer, SMS, Maps nav, Calendar, reply notif, SOS, Driving HUD, Interpreter, Diagnostics, Second Brain, Auto-Pilot UI, standby, complete", mapOf("action" to ("STRING" to "checklist_add|checklist_read|checklist_done|checklist_clear|add_phone_contact|schedule_delayed_action|send_sms|navigate_maps|add_calendar_event|reply_notification|trigger_sos|open_driving_hud|open_interpreter|open_diagnostics|open_second_brain|open_autopilot|go_to_background|complete_task"), "target" to ("STRING" to "List name, contact name, destination, or delay seconds"), "text" to ("STRING" to "Items, phone number, message, delayed action, or summary")), listOf("action"))

        return arr
    }

    companion object {
        private const val TAG = "GeminiLiveClient"

        suspend fun testApiKey(apiKey: String): Triple<Boolean, Long, String> = withContext(Dispatchers.IO) {
            val clean = apiKey.trim()
            if (clean.isBlank()) return@withContext Triple(false, -1L, "API key is empty")
            val http = OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS).build()
            val req = Request.Builder()
                .url("${GeminiConstants.MODELS_REST_URL}?key=$clean")
                .header("x-goog-api-key", clean)
                .get()
                .build()
            val t0 = System.currentTimeMillis()
            try {
                http.newCall(req).execute().use { resp ->
                    val ping = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                    if (resp.isSuccessful) {
                        Triple(true, ping, "Connected! Gemini API key verified ($ping ms). Live Voice & Chat ready!")
                    } else {
                        val err = try {
                            JsonParser.parseString(resp.body?.string().orEmpty()).asJsonObject
                                .getAsJsonObject("error")?.get("message")?.asString
                        } catch (_: Exception) { null }
                        Triple(false, ping, "HTTP ${resp.code}: ${err ?: "Invalid key or quota restriction."}")
                    }
                }
            } catch (e: Exception) {
                Triple(false, -1L, "Network error: ${e.message}")
            }
        }
    }
}
