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
            return@withContext false to "No Gemini API Key configured. Add your free Google AI Studio key in Settings → Gemini Live API & Model."
        }

        val payload = buildPayload(prefs, memoryDb, userText, history, codeMode, attachedImageJpeg)
        val bodyStr = payload.toString()
        val mediaType = "application/json; charset=utf-8".toMediaType()

        var lastError = "Gemini API request failed."
        for (model in REST_MODELS) {
            val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey"
            val req = Request.Builder()
                .url(url)
                .post(bodyStr.toRequestBody(mediaType))
                .build()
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
        val mediaType = "application/json; charset=utf-8".toMediaType()
        for (model in REST_MODELS) {
            val req = Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey")
                .post(payload.toString().toRequestBody(mediaType))
                .build()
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
