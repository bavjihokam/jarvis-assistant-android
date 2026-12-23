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
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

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
        .pingInterval(20, TimeUnit.SECONDS)
        .connectTimeout(15, TimeUnit.SECONDS)
        .build()

    private val gson = Gson()
    private var webSocket: WebSocket? = null
    @Volatile
    var isConnected: Boolean = false
        private set

    fun connect() {
        disconnect()
        val apiKey = prefs.geminiApiKey
        if (apiKey.isBlank()) {
            listener.onError("No Gemini API Key configured. Enter your API key in Settings.")
            return
        }
        val baseWs = prefs.customGatewayUrl.ifBlank { GeminiConstants.WS_BASE_URL }
        val url = if (baseWs.contains("?")) "$baseWs&key=$apiKey" else "$baseWs?key=$apiKey"
        val request = Request.Builder().url(url).build()
        webSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(ws: WebSocket, response: Response) {
                Log.i(TAG, "Gemini Live WebSocket opened")
                isConnected = true
                ws.send(buildSetupPayload().toString())
            }

            override fun onMessage(ws: WebSocket, text: String) {
                handleServerMessage(text)
            }

            override fun onMessage(ws: WebSocket, bytes: ByteString) {
                handleServerMessage(bytes.utf8())
            }

            override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) {
                val detail = response?.message ?: t.message ?: "Connection failed"
                Log.e(TAG, "WebSocket failure: $detail", t)
                isConnected = false
                listener.onError("Gemini Live error: $detail")
            }

            override fun onClosed(ws: WebSocket, code: Int, reason: String) {
                Log.i(TAG, "WebSocket closed ($code): $reason")
                isConnected = false
                listener.onDisconnected(reason.ifBlank { "Closed ($code)" })
            }
        })
    }

    fun disconnect() {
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
        val chunk = JsonObject().apply {
            addProperty("mimeType", "audio/pcm;rate=16000")
            addProperty("data", b64)
        }
        val payload = JsonObject().apply {
            add("realtimeInput", JsonObject().apply {
                add("mediaChunks", JsonArray().apply { add(chunk) })
            })
        }
        webSocket?.send(payload.toString())
    }

    fun sendScreenFrame(jpegBytes: ByteArray) {
        if (!isConnected) return
        val b64 = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
        val chunk = JsonObject().apply {
            addProperty("mimeType", "image/jpeg")
            addProperty("data", b64)
        }
        val payload = JsonObject().apply {
            add("realtimeInput", JsonObject().apply {
                add("mediaChunks", JsonArray().apply { add(chunk) })
            })
        }
        webSocket?.send(payload.toString())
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

    private fun buildSetupPayload(): JsonObject {
        val model = prefs.geminiModel.ifBlank { GeminiConstants.DEFAULT_MODEL }
        val normalizedModel = if (model.startsWith("models/")) model else "models/$model"
        val voice = prefs.voiceName.ifBlank { "Puck" }

        val setup = JsonObject().apply {
            addProperty("model", normalizedModel)
            add("generationConfig", JsonObject().apply {
                add("responseModalities", JsonArray().apply { add("AUDIO") })
                add("speechConfig", JsonObject().apply {
                    add("voiceConfig", JsonObject().apply {
                        add("prebuiltVoiceConfig", JsonObject().apply {
                            addProperty("voiceName", voice)
                        })
                    })
                })
            })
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

            [REAL-TIME CONVERSATIONAL MANDATE]
            - Respond instantly like a natural phone call. Zero meta-monologue, zero markdown asterisks, zero internal thoughts.
            - When the user shares personal info (birthday, routine, preferences) or asks to remember/forget something, call `save_memory` or `forget_memory` immediately.
            - For flashlight/torch requests, ALWAYS call `set_flashlight` unconditionally.
            - If the user says "play <song/video>", ALWAYS call `search_and_play_youtube` (or `play_spotify` if Spotify is requested). If they explicitly say "search on YouTube", call `search_youtube`.
            - Use `inspect_screen`, `click_ui_element`, `type_text`, `scroll_screen`, `press_key` for multi-step UI automation. Verify each step before calling `complete_task`.
            - Only call `go_to_background` when the user explicitly asks to minimize, sleep, or enter standby.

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

        addTool("open_app", "Opens an installed Android app by name (e.g. WhatsApp, YouTube, Instagram, Chrome, Camera, Settings).",
            mapOf("app_name" to ("STRING" to "App display name")), listOf("app_name"))
        addTool("open_website", "Opens a URL in Chrome/browser.",
            mapOf("url" to ("STRING" to "Website URL or domain")), listOf("url"))
        addTool("search_in_chrome", "Opens Google search in Chrome for a query.",
            mapOf("query" to ("STRING" to "Search query")), listOf("query"))
        addTool("web_research", "Performs invisible background web research for real-time facts, news, or information.",
            mapOf("query" to ("STRING" to "Factual search query")), listOf("query"))
        addTool("get_weather", "Gets live weather conditions for a city or current location.",
            mapOf("city" to ("STRING" to "Optional city name")))
        addTool("search_and_play_youtube", "Searches YouTube and immediately plays the requested song or video.",
            mapOf("query" to ("STRING" to "Song or video name")), listOf("query"))
        addTool("search_youtube", "Opens YouTube search results without auto-playing.",
            mapOf("query" to ("STRING" to "Search topic")), listOf("query"))
        addTool("youtube_accessibility_action", "Performs an in-app YouTube action: skip_ad, like, subscribe, open_channel, or fullscreen.",
            mapOf("action" to ("STRING" to "One of: skip_ad, like, subscribe, open_channel, fullscreen")), listOf("action"))
        addTool("play_spotify", "Searches and plays a song, artist, or playlist in Spotify.",
            mapOf("query" to ("STRING" to "Song, artist, or playlist")), listOf("query"))
        addTool("send_whatsapp_message", "Opens WhatsApp and sends a text message to a saved contact or phone number.",
            mapOf("contact_name" to ("STRING" to "Contact name or phone number"), "message" to ("STRING" to "Text message content")),
            listOf("contact_name", "message"))
        addTool("whatsapp_call", "Starts a WhatsApp voice or video call to a contact.",
            mapOf("contact_name" to ("STRING" to "Contact name"), "call_type" to ("STRING" to "voice or video")),
            listOf("contact_name"))
        addTool("delete_whatsapp_message", "Deletes the last sent WhatsApp message in the open chat.",
            mapOf("for_everyone" to ("BOOLEAN" to "True to delete for everyone")))
        addTool("call_contact", "Places a normal phone call to a contact name or phone number.",
            mapOf("contact_name" to ("STRING" to "Contact name or number")), listOf("contact_name"))
        addTool("set_flashlight", "Turns the phone flashlight/torch ON or OFF unconditionally.",
            mapOf("enabled" to ("BOOLEAN" to "true to turn on, false to turn off")), listOf("enabled"))
        addTool("set_brightness", "Adjusts screen brightness from 0 to 100.",
            mapOf("percent" to ("INTEGER" to "Brightness percentage 0-100")), listOf("percent"))
        addTool("set_volume", "Sets volume level (0-100) for media, ring, alarm, or call stream.",
            mapOf("level" to ("INTEGER" to "Volume percentage 0-100"), "stream" to ("STRING" to "media, ring, alarm, or call")),
            listOf("level"))
        addTool("inspect_screen", "Reads foreground app, screen title, and accessible UI elements with IDs.")
        addTool("click_ui_element", "Clicks a UI element by element_id, target_name, or normalized x/y (0-1000) coordinates.",
            mapOf(
                "element_id" to ("INTEGER" to "Element index from inspect_screen"),
                "target_name" to ("STRING" to "Visible label or button text"),
                "x" to ("INTEGER" to "Normalized X coordinate 0-1000"),
                "y" to ("INTEGER" to "Normalized Y coordinate 0-1000")
            ))
        addTool("type_text", "Types text into a grounded input field and verifies read-back.",
            mapOf(
                "text" to ("STRING" to "Text to enter"),
                "target_name" to ("STRING" to "Optional hint or label of input field"),
                "x" to ("INTEGER" to "Optional normalized X 0-1000"),
                "y" to ("INTEGER" to "Optional normalized Y 0-1000"),
                "submit" to ("BOOLEAN" to "Press search/enter after typing")
            ), listOf("text"))
        addTool("scroll_screen", "Scrolls the screen in a direction: up, down, left, right.",
            mapOf("direction" to ("STRING" to "up, down, left, or right")), listOf("direction"))
        addTool("press_key", "Presses a global Android key: back, home, recents, notifications.",
            mapOf("key" to ("STRING" to "back, home, recents, or notifications")), listOf("key"))
        addTool("save_memory", "Saves a personal fact, birthday, preference, or daily routine to local Memory Core.",
            mapOf("category" to ("STRING" to "birthday, routine, identity, preference, or fact"), "content" to ("STRING" to "Memory text")),
            listOf("content"))
        addTool("get_memories", "Retrieves all stored facts and routines from Memory Core.")
        addTool("forget_memory", "Removes matching facts from Memory Core.",
            mapOf("query" to ("STRING" to "Keyword or phrase to forget")), listOf("query"))
        addTool("go_to_background", "Minimizes JARVIS to home screen and enters offline wake-word standby.")
        addTool("complete_task", "Marks the multi-step autonomous task completed after visual/accessibility verification.",
            mapOf("summary" to ("STRING" to "Short completion summary")), listOf("summary"))
        addTool("set_alarm", "Sets an Android alarm for a specific hour (0-23) and minute (0-59).",
            mapOf("hour" to ("INTEGER" to "Hour 0-23"), "minute" to ("INTEGER" to "Minute 0-59"), "label" to ("STRING" to "Optional alarm label")),
            listOf("hour", "minute"))
        addTool("set_timer", "Starts a countdown timer for the given duration in seconds.",
            mapOf("seconds" to ("INTEGER" to "Duration in seconds"), "label" to ("STRING" to "Optional timer label")),
            listOf("seconds"))
        addTool("get_battery_status", "Returns current phone battery percentage, charging state, and temperature.")
        addTool("get_storage_status", "Returns free and total device storage in GB.")
        addTool("set_dnd", "Turns Do Not Disturb mode ON or OFF.",
            mapOf("enabled" to ("BOOLEAN" to "true for ON, false for OFF")), listOf("enabled"))
        addTool("open_wifi_settings", "Opens Android Wi-Fi / Internet quick panel.")
        addTool("open_bluetooth_settings", "Opens Bluetooth settings.")
        addTool("take_screenshot", "Captures a screenshot of the current screen via Accessibility Service.")
        addTool("run_routine", "Executes a saved custom Voice Routine / Macro by name or trigger phrase (e.g. Good Night Mode, Study Focus, Morning Boost).",
            mapOf("routine_name" to ("STRING" to "Routine name or trigger phrase")), listOf("routine_name"))
        addTool("reply_last_notification", "Sends an instant direct reply to the most recent incoming WhatsApp/SMS/Telegram notification.",
            mapOf("message" to ("STRING" to "Reply text to send")), listOf("message"))
        addTool("control_media", "Controls media playback across any active music/video app: play_pause, next, previous, or stop.",
            mapOf("action" to ("STRING" to "play_pause, next, previous, or stop")), listOf("action"))
        addTool("add_reminder", "Schedules a local notification reminder after the given number of minutes.",
            mapOf("title" to ("STRING" to "Reminder message"), "in_minutes" to ("INTEGER" to "Minutes from now")),
            listOf("title", "in_minutes"))
        addTool("log_expense", "Logs a daily expense amount in INR to the local JARVIS Expense Ledger.",
            mapOf("amount" to ("STRING" to "Numeric amount e.g. 250"), "category" to ("STRING" to "Food, Travel, Bills, Shopping, or General"), "note" to ("STRING" to "Short description")),
            listOf("amount", "note"))
        addTool("get_expenses_summary", "Returns today's and total logged expenses from the local ledger.")

        return arr
    }

    companion object {
        private const val TAG = "GeminiLiveClient"

        suspend fun testApiKey(apiKey: String): Triple<Boolean, Long, String> = withContext(Dispatchers.IO) {
            if (apiKey.isBlank()) return@withContext Triple(false, -1L, "API key is empty")
            val http = OkHttpClient.Builder().callTimeout(12, TimeUnit.SECONDS).build()
            val req = Request.Builder()
                .url("${GeminiConstants.MODELS_REST_URL}?key=${apiKey.trim()}")
                .get()
                .build()
            val t0 = System.currentTimeMillis()
            try {
                http.newCall(req).execute().use { resp ->
                    val ping = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                    if (resp.isSuccessful) {
                        Triple(true, ping, "Connected! Gemini Live API verified (${ping} ms).")
                    } else {
                        Triple(false, ping, "HTTP ${resp.code}: Invalid key or quota restriction.")
                    }
                }
            } catch (e: Exception) {
                Triple(false, -1L, "Network error: ${e.message}")
            }
        }
    }
}
