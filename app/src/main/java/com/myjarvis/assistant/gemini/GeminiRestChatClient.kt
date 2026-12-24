package com.myjarvis.assistant.gemini

import android.util.Base64
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.myjarvis.assistant.data.memory.MemoryDatabase
import com.myjarvis.assistant.data.model.ChatTurn
import com.myjarvis.assistant.data.model.JarvisPersona
import com.myjarvis.assistant.data.prefs.JarvisPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Pure direct Google Gemini REST Chat & Code Client (BYOK Gemini API key only).
 * Zero third-party proxy, zero FreeLLMAPI, zero local Ollama.
 */
object GeminiRestChatClient {

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .build()

    private val REST_MODELS = listOf(
        "gemini-2.5-flash",
        "gemini-2.0-flash"
    )

    private fun buildRestUrl(apiKey: String, model: String, action: String, extraQuery: String = ""): String {
        val cleanKey = apiKey.trim()
        return "https://generativelanguage.googleapis.com/v1beta/models/$model:$action?key=$cleanKey$extraQuery"
    }

    private fun buildPostRequest(url: String, apiKey: String, bodyJson: String): Request {
        val mediaType = "application/json; charset=utf-8".toMediaType()
        return Request.Builder()
            .url(url)
            .header("x-goog-api-key", apiKey.trim())
            .post(bodyJson.toRequestBody(mediaType))
            .build()
    }

    private fun attachFastGenerationConfig(payload: JsonObject, model: String): JsonObject {
        val copy = payload.deepCopy()
        if (model.contains("2.5")) {
            val gc = copy.getAsJsonObject("generationConfig") ?: JsonObject()
            gc.add("thinkingConfig", JsonObject().apply {
                addProperty("thinkingBudget", 0)
            })
            copy.add("generationConfig", gc)
        }
        return copy
    }

    suspend fun sendMessageStream(
        prefs: JarvisPreferences,
        memoryDb: MemoryDatabase,
        userText: String,
        history: List<ChatTurn>,
        codeMode: Boolean,
        attachedImageJpeg: ByteArray? = null,
        onPartial: suspend (String) -> Unit
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val apiKey = prefs.geminiApiKey
        if (apiKey.isBlank()) {
            return@withContext false to "No Gemini API Key configured. Add your free Google AI Studio (AIzaSy...) or Vertex Express (AQ.) key in Settings → Gemini Live API & Model."
        }
        val basePayload = buildPayload(prefs, memoryDb, userText, history, codeMode, attachedImageJpeg)
        var lastError = "Gemini API request failed."

        for (model in REST_MODELS) {
            val payload = attachFastGenerationConfig(basePayload, model)
            val url = buildRestUrl(apiKey, model, "streamGenerateContent", "&alt=sse")
            val req = buildPostRequest(url, apiKey, payload.toString())
            try {
                http.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        val errBody = resp.body?.string().orEmpty()
                        lastError = "HTTP ${resp.code}: ${extractErrorMessage(errBody)}"
                        // Fallback retry without thinkingConfig if endpoint rejected it
                        if (resp.code == 400 && errBody.contains("thinking", ignoreCase = true)) {
                            val retryReq = buildPostRequest(url, apiKey, basePayload.toString())
                            http.newCall(retryReq).execute().use { retryResp ->
                                if (retryResp.isSuccessful) {
                                    val sb2 = StringBuilder()
                                    retryResp.body?.charStream()?.buffered()?.use { r ->
                                        var line: String?
                                        while (r.readLine().also { line = it } != null) {
                                            val l = line!!.trim()
                                            if (l.startsWith("data:")) {
                                                val j = l.removePrefix("data:").trim()
                                                if (j.isNotEmpty() && j != "[DONE]") {
                                                    extractReplyText(j)?.let { d -> sb2.append(d); onPartial(sb2.toString()) }
                                                }
                                            }
                                        }
                                    }
                                    val full2 = sb2.toString().trim()
                                    if (full2.isNotEmpty()) return@withContext true to full2
                                }
                            }
                        }
                    } else {
                        val reader = resp.body?.charStream()?.buffered()
                        val sb = StringBuilder()
                        if (reader != null) {
                            var line: String?
                            while (reader.readLine().also { line = it } != null) {
                                val l = line!!.trim()
                                if (l.startsWith("data:")) {
                                    val jsonPart = l.removePrefix("data:").trim()
                                    if (jsonPart.isNotEmpty() && jsonPart != "[DONE]") {
                                        val delta = extractReplyText(jsonPart)
                                        if (!delta.isNullOrEmpty()) {
                                            sb.append(delta)
                                            onPartial(sb.toString())
                                        }
                                    }
                                }
                            }
                        }
                        val full = sb.toString().trim()
                        if (full.isNotEmpty()) {
                            return@withContext true to full
                        }
                    }
                }
            } catch (e: Exception) {
                lastError = "Network error: ${e.message}"
            }
        }
        false to lastError
    }

    suspend fun sendMessage(
        prefs: JarvisPreferences,
        memoryDb: MemoryDatabase,
        userText: String,
        history: List<ChatTurn>,
        codeMode: Boolean,
        attachedImageJpeg: ByteArray? = null
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val apiKey = prefs.geminiApiKey
        if (apiKey.isBlank()) {
            return@withContext false to "No Gemini API Key configured. Add your Google AI Studio (AIzaSy...) or Vertex Express (AQ.) key in Settings → Gemini Live API & Model."
        }

        val basePayload = buildPayload(prefs, memoryDb, userText, history, codeMode, attachedImageJpeg)

        var lastError = "Gemini API request failed."
        for (model in REST_MODELS) {
            val payload = attachFastGenerationConfig(basePayload, model)
            val url = buildRestUrl(apiKey, model, "generateContent")
            val req = buildPostRequest(url, apiKey, payload.toString())
            try {
                http.newCall(req).execute().use { resp ->
                    val respText = resp.body?.string().orEmpty()
                    if (resp.isSuccessful) {
                        val parsed = extractReplyText(respText)
                        if (!parsed.isNullOrBlank()) {
                            return@withContext true to parsed
                        }
                    } else {
                        lastError = "HTTP ${resp.code}: ${extractErrorMessage(respText)}"
                    }
                }
            } catch (e: Exception) {
                lastError = "Network error: ${e.message}"
            }
        }
        false to lastError
    }

    suspend fun translateText(
        prefs: JarvisPreferences,
        text: String,
        sourceLang: String,
        targetLang: String
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val apiKey = prefs.geminiApiKey
        if (apiKey.isBlank()) {
            return@withContext false to "Add your Gemini API key in Settings first."
        }
        val prompt = """
            Translate the following text from $sourceLang to $targetLang accurately and naturally.
            Return ONLY the translated sentence with no quotes, no explanation, and no extra commentary.

            Text: $text
        """.trimIndent()
        val payload = JsonObject().apply {
            add("contents", JsonArray().apply {
                add(JsonObject().apply {
                    addProperty("role", "user")
                    add("parts", JsonArray().apply {
                        add(JsonObject().apply { addProperty("text", prompt) })
                    })
                })
            })
        }
        for (model in REST_MODELS) {
            val req = buildPostRequest(
                buildRestUrl(apiKey, model, "generateContent"),
                apiKey,
                attachFastGenerationConfig(payload, model).toString()
            )
            try {
                http.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (resp.isSuccessful) {
                        extractReplyText(body)?.let { return@withContext true to it }
                    }
                }
            } catch (_: Exception) {
            }
        }
        false to "Translation failed. Check internet & API key."
    }

    suspend fun runQuickPrompt(
        prefs: JarvisPreferences,
        instruction: String,
        content: String
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val apiKey = prefs.geminiApiKey
        if (apiKey.isBlank()) {
            return@withContext false to "Add your Gemini API key in Settings first."
        }
        val payload = JsonObject().apply {
            add("contents", JsonArray().apply {
                add(JsonObject().apply {
                    addProperty("role", "user")
                    add("parts", JsonArray().apply {
                        add(JsonObject().apply { addProperty("text", "$instruction\n\n$content") })
                    })
                })
            })
        }
        for (model in REST_MODELS) {
            val req = buildPostRequest(
                buildRestUrl(apiKey, model, "generateContent"),
                apiKey,
                attachFastGenerationConfig(payload, model).toString()
            )
            try {
                http.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (resp.isSuccessful) {
                        extractReplyText(body)?.let { return@withContext true to it }
                    }
                }
            } catch (_: Exception) {
            }
        }
        false to "Request failed. Check internet & Gemini API key."
    }

    suspend fun analyzeDocumentImage(
        prefs: JarvisPreferences,
        imageJpeg: ByteArray,
        scanMode: String
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val apiKey = prefs.geminiApiKey
        if (apiKey.isBlank()) {
            return@withContext false to "Add your Gemini API key in Settings → Gemini Live API & Model first."
        }
        val prompt = """
            Analyze this scanned image in mode: $scanMode.
            Return ONLY valid raw JSON (no markdown fences, no commentary) with exact keys:
            {
              "docType": "RECEIPT" or "CONTACT" or "EVENT" or "NOTE",
              "title": "Short descriptive title",
              "summary": "2-3 concise bullet points or clean summary",
              "extractedText": "Full clean readable OCR text",
              "amount": 0,
              "category": "Food" or "Travel" or "Bills" or "Shopping" or "General",
              "contactName": "",
              "phone": "",
              "reminderTitle": "",
              "reminderMinutes": 60
            }
            If it is a bill/receipt/UPI screenshot, set docType="RECEIPT" and extract the total numeric amount in INR.
            If it is a visiting card or phone number, set docType="CONTACT" and fill contactName & phone.
            If it is an event/ticket/deadline notice, set docType="EVENT" and fill reminderTitle.
            Otherwise set docType="NOTE".
        """.trimIndent()

        val payload = JsonObject().apply {
            add("contents", JsonArray().apply {
                add(JsonObject().apply {
                    addProperty("role", "user")
                    add("parts", JsonArray().apply {
                        add(JsonObject().apply {
                            add("inlineData", JsonObject().apply {
                                addProperty("mimeType", "image/jpeg")
                                addProperty("data", Base64.encodeToString(imageJpeg, Base64.NO_WRAP))
                            })
                        })
                        add(JsonObject().apply { addProperty("text", prompt) })
                    })
                })
            })
        }
        var lastError = "Document scan failed."
        for (model in REST_MODELS) {
            val req = buildPostRequest(
                buildRestUrl(apiKey, model, "generateContent"),
                apiKey,
                attachFastGenerationConfig(payload, model).toString()
            )
            try {
                http.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (resp.isSuccessful) {
                        extractReplyText(body)?.let { return@withContext true to it }
                    } else {
                        lastError = "HTTP ${resp.code}: ${extractErrorMessage(body)}"
                    }
                }
            } catch (e: Exception) {
                lastError = "Network error: ${e.message}"
            }
        }
        false to lastError
    }

    suspend fun draftMessage(
        prefs: JarvisPreferences,
        channel: String,
        tone: String,
        language: String,
        recipient: String,
        idea: String
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val instruction = """
            You are JARVIS Communication Studio helping ${prefs.preferredUserName}.
            Draft a ready-to-send $channel message.
            Tone: $tone
            Language: $language
            Recipient: ${recipient.ifBlank { "Not specified" }}
            Format strictly as:
            SUBJECT: <short subject line if email/leave app, otherwise brief title>
            ---
            <ready to send message body with proper greetings and sign-off as ${prefs.preferredUserName}>
        """.trimIndent()
        runQuickPrompt(prefs, instruction, "User's idea / context:\n$idea")
    }

    suspend fun analyzeScreenVision(
        prefs: JarvisPreferences,
        imageJpeg: ByteArray,
        question: String
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val apiKey = prefs.geminiApiKey
        if (apiKey.isBlank()) {
            return@withContext false to "Add your Gemini API key in Settings → Gemini Live API & Model first."
        }
        val prompt = """
            You are JARVIS Screen Eye watching ${prefs.preferredUserName}'s Android phone screen live.
            Language preference: ${prefs.spokenLanguage}.
            User question: ${question.ifBlank { "Explain clearly what is on this screen and highlight key details or errors." }}
            Give a crisp, helpful, natural answer (no markdown asterisks).
        """.trimIndent()
        val payload = JsonObject().apply {
            add("contents", JsonArray().apply {
                add(JsonObject().apply {
                    addProperty("role", "user")
                    add("parts", JsonArray().apply {
                        add(JsonObject().apply {
                            add("inlineData", JsonObject().apply {
                                addProperty("mimeType", "image/jpeg")
                                addProperty("data", Base64.encodeToString(imageJpeg, Base64.NO_WRAP))
                            })
                        })
                        add(JsonObject().apply { addProperty("text", prompt) })
                    })
                })
            })
        }
        var lastError = "Screen vision analysis failed."
        for (model in REST_MODELS) {
            val req = buildPostRequest(
                buildRestUrl(apiKey, model, "generateContent"),
                apiKey,
                attachFastGenerationConfig(payload, model).toString()
            )
            try {
                http.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (resp.isSuccessful) {
                        extractReplyText(body)?.let { return@withContext true to it }
                    } else {
                        lastError = "HTTP ${resp.code}: ${extractErrorMessage(body)}"
                    }
                }
            } catch (e: Exception) {
                lastError = "Network error: ${e.message}"
            }
        }
        false to lastError
    }

    suspend fun decideAutopilotStep(
        prefs: JarvisPreferences,
        goal: String,
        uiSummary: String,
        previousSteps: List<String>,
        screenJpeg: ByteArray? = null
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val apiKey = prefs.geminiApiKey
        if (apiKey.isBlank()) return@withContext false to "No Gemini API key."
        val historyBlock = if (previousSteps.isEmpty()) "None yet." else previousSteps.takeLast(8).joinToString("\n")
        val prompt = """
            You are JARVIS Universal Multilingual Android Omni-Agent (Auto-Pilot).
            You understand goals in ANY human language or dialect (Hindi, Hinglish, English, Marwari, Gujarati, Marathi, Punjabi, Tamil, Telugu, Bengali, Urdu, Spanish, Arabic, etc.).
            Goal: $goal
            Previous steps executed:
            $historyBlock

            Current Android UI Tree (each element has #id, type, label, and normalized screen coords @(x,y) on a 0..1000 grid):
            ${uiSummary.take(4600)}

            STRICT SAFETY: NEVER automate banking, UPI, payment, or PIN apps. If a payment app appears, return action="abort".
            You can also SEE the live screenshot attached! Use BOTH the screenshot and UI Tree to choose the exact next action.
            Return ONLY raw valid JSON (no markdown fences) with exact keys:
            {
              "action": "open_app" | "click" | "tap_xy" | "tap_first_item" | "long_press" | "type" | "scroll" | "swipe" | "back" | "home" | "wait" | "done" | "abort",
              "app_name": "",
              "element_id": 0,
              "target_name": "",
              "x": 500,
              "y": 500,
              "text": "",
              "direction": "down",
              "reason": "Short 6-word explanation in user's language"
            }
            SMART RULES:
            - To play the first video/post/reel on a feed (YouTube, Instagram, Spotify, Chrome), use action="tap_first_item" OR action="tap_xy" directly on the visible video/post thumbnail (NEVER click the top-left app logo or filter chips!).
            - Use action="tap_xy" with exact visual x,y (0..1000) whenever a button/thumbnail is visible in the screenshot even if missing from the UI tree!
            - Use action="click" with element_id (#1, #2...) or target_name for clear buttons/tabs/chats.
            - Use action="type" to enter text (automatically presses Search/Send/Enter).
            - Use action="done" ONLY when the goal is truly visible & completed on screen!
        """.trimIndent()
        val parts = JsonArray().apply {
            if (screenJpeg != null && screenJpeg.isNotEmpty()) {
                add(JsonObject().apply {
                    add("inlineData", JsonObject().apply {
                        addProperty("mimeType", "image/jpeg")
                        addProperty("data", Base64.encodeToString(screenJpeg, Base64.NO_WRAP))
                    })
                })
            }
            add(JsonObject().apply { addProperty("text", prompt) })
        }
        val payload = JsonObject().apply {
            add("contents", JsonArray().apply {
                add(JsonObject().apply {
                    addProperty("role", "user")
                    add("parts", parts)
                })
            })
        }
        for (model in REST_MODELS) {
            val req = buildPostRequest(
                buildRestUrl(apiKey, model, "generateContent"),
                apiKey,
                attachFastGenerationConfig(payload, model).toString()
            )
            try {
                http.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (resp.isSuccessful) {
                        extractReplyText(body)?.let { return@withContext true to it }
                    }
                }
            } catch (_: Exception) {
            }
        }
        false to "Auto-Pilot decision failed."
    }

    private fun buildPayload(
        prefs: JarvisPreferences,
        memoryDb: MemoryDatabase,
        userText: String,
        history: List<ChatTurn>,
        codeMode: Boolean,
        imageJpeg: ByteArray?
    ): JsonObject {
        val now = SimpleDateFormat("EEEE, dd MMM yyyy hh:mm a", Locale.getDefault()).format(Date())
        val persona = JarvisPersona.fromId(prefs.personaId)
        val sysText = if (codeMode) {
            """
            You are JARVIS Code Architect helping ${prefs.preferredUserName}.
            Current Date & Time: $now.
            Respond with clean, accurate, production-ready code inside fenced markdown code blocks (```kotlin, ```python, ```js, etc.) and concise explanations.
            Preferred language for explanations: ${prefs.spokenLanguage}.
            """.trimIndent()
        } else {
            """
            You are JARVIS, personal AI assistant addressing the user as ${prefs.preferredUserName}.
            Current Date & Time: $now.
            Preferred Language: ${prefs.spokenLanguage}.
            ${persona.systemPrompt}

            [Stored Personal Memories]
            ${memoryDb.buildMemoryPromptBlock()}
            """.trimIndent()
        }

        val contents = JsonArray()
        history.filter { it.role == "user" || it.role == "jarvis" }.takeLast(12).forEach { turn ->
            contents.add(JsonObject().apply {
                addProperty("role", if (turn.role == "user") "user" else "model")
                add("parts", JsonArray().apply {
                    add(JsonObject().apply { addProperty("text", turn.text) })
                })
            })
        }

        val currentParts = JsonArray().apply {
            if (imageJpeg != null && imageJpeg.isNotEmpty()) {
                add(JsonObject().apply {
                    add("inlineData", JsonObject().apply {
                        addProperty("mimeType", "image/jpeg")
                        addProperty("data", Base64.encodeToString(imageJpeg, Base64.NO_WRAP))
                    })
                })
            }
            add(JsonObject().apply { addProperty("text", userText) })
        }
        contents.add(JsonObject().apply {
            addProperty("role", "user")
            add("parts", currentParts)
        })

        return JsonObject().apply {
            add("systemInstruction", JsonObject().apply {
                add("parts", JsonArray().apply {
                    add(JsonObject().apply { addProperty("text", sysText) })
                })
            })
            add("contents", contents)
        }
    }

    private fun extractReplyText(json: String): String? {
        return try {
            val root = JsonParser.parseString(json).asJsonObject
            val parts = root.getAsJsonArray("candidates")
                ?.firstOrNull()?.asJsonObject
                ?.getAsJsonObject("content")
                ?.getAsJsonArray("parts")
            parts?.mapNotNull { it.asJsonObject.get("text")?.asString }
                ?.joinToString("\n")
                ?.trim()
        } catch (_: Exception) {
            null
        }
    }

    private fun extractErrorMessage(json: String): String {
        return try {
            JsonParser.parseString(json).asJsonObject
                .getAsJsonObject("error")
                ?.get("message")?.asString
                ?: "Request failed"
        } catch (_: Exception) {
            "Request failed"
        }
    }
}
