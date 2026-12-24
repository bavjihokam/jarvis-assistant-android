package com.myjarvis.assistant.data.rag

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.provider.OpenableColumns
import com.myjarvis.assistant.JarvisApp
import com.myjarvis.assistant.data.memory.KnowledgeDocItem
import com.myjarvis.assistant.gemini.GeminiRestChatClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/**
 * JARVIS v6.0 Personal "Second Brain" Local Document RAG Engine.
 * Imports PDF (rendered pages -> Gemini Vision OCR) and Text/Markdown/Notes,
 * chunks locally, scores top relevant passages via fast TF/keyword search, and answers with citations.
 */
object SecondBrainEngine {

    data class ScoredChunk(
        val docTitle: String,
        val text: String,
        val score: Double
    )

    suspend fun importDocumentFromUri(context: Context, uri: Uri): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val prefs = JarvisApp.instance.prefs
        val db = JarvisApp.instance.memoryDb
        val mime = context.contentResolver.getType(uri).orEmpty().lowercase()
        val displayName = resolveDisplayName(context, uri) ?: "Imported Document"

        try {
            if (mime == "application/pdf" || displayName.lowercase().endsWith(".pdf")) {
                val pfd = context.contentResolver.openFileDescriptor(uri, "r")
                    ?: return@withContext false to "Unable to open PDF file."
                val sb = StringBuilder()
                pfd.use { fd ->
                    PdfRenderer(fd).use { renderer ->
                        val pagesToScan = renderer.pageCount.coerceAtMost(5)
                        for (i in 0 until pagesToScan) {
                            renderer.openPage(i).use { page ->
                                val w = page.width.coerceAtMost(1024)
                                val h = ((page.height.toFloat() / page.width.coerceAtLeast(1)) * w).toInt().coerceAtLeast(1)
                                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                                bmp.eraseColor(Color.WHITE)
                                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                val out = ByteArrayOutputStream()
                                bmp.compress(Bitmap.CompressFormat.JPEG, 80, out)
                                bmp.recycle()
                                val (ok, extracted) = GeminiRestChatClient.analyzeScreenVision(
                                    prefs = prefs,
                                    imageJpeg = out.toByteArray(),
                                    question = "Extract all readable text, headings, tables, and formulas from this PDF page cleanly verbatim. No commentary."
                                )
                                if (ok && extracted.isNotBlank()) {
                                    sb.appendLine("--- Page ${i + 1} ---")
                                    sb.appendLine(extracted)
                                }
                            }
                        }
                    }
                }
                val fullText = sb.toString().trim()
                if (fullText.isEmpty()) {
                    return@withContext false to "Could not extract text from PDF. Check Gemini API key & internet."
                }
                db.addKnowledgeDoc(displayName, "PDF", fullText)
                true to "Indexed PDF '$displayName' (${fullText.length} chars) into Second Brain!"
            } else {
                val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (raw.isBlank()) return@withContext false to "Selected file is empty."
                db.addKnowledgeDoc(displayName, "TEXT", raw)
                true to "Indexed '$displayName' (${raw.length} chars) into Second Brain!"
            }
        } catch (e: Exception) {
            false to "Import failed: ${e.message}"
        }
    }

    fun retrieveRelevantChunks(docs: List<KnowledgeDocItem>, query: String, topK: Int = 5): List<ScoredChunk> {
        val stopWords = setOf(
            "the", "is", "are", "was", "were", "what", "who", "how", "when", "where", "why",
            "in", "on", "of", "to", "for", "and", "or", "a", "an", "my", "me", "mere", "mera",
            "kya", "hai", "ka", "ki", "ke", "se", "batao", "about", "from", "with"
        )
        val tokens = query.lowercase()
            .split(Regex("[^a-z0-9\\u0900-\\u097F]+"))
            .filter { it.length >= 2 && it !in stopWords }
            .distinct()

        val scored = mutableListOf<ScoredChunk>()
        for (doc in docs) {
            val chunks = chunkText(doc.content, chunkSize = 650, overlap = 100)
            for (chunk in chunks) {
                val low = chunk.lowercase()
                val titleLow = doc.title.lowercase()
                var score = 0.0
                for (tok in tokens) {
                    if (titleLow.contains(tok)) score += 3.0
                    var idx = low.indexOf(tok)
                    var hits = 0
                    while (idx >= 0 && hits < 8) {
                        hits++
                        idx = low.indexOf(tok, idx + tok.length)
                    }
                    score += hits * 1.6
                }
                if (tokens.isEmpty() || score > 0.0) {
                    scored.add(ScoredChunk(doc.title, chunk, score))
                }
            }
        }
        return if (scored.isNotEmpty()) {
            scored.sortedByDescending { it.score }.take(topK)
        } else {
            // Fallback: give leading excerpt of newest docs so Gemini still has context
            docs.take(3).map { ScoredChunk(it.title, it.content.take(700), 0.1) }
        }
    }

    suspend fun askSecondBrain(question: String): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val db = JarvisApp.instance.memoryDb
        val prefs = JarvisApp.instance.prefs
        val docs = db.getKnowledgeDocs()
        if (docs.isEmpty()) {
            return@withContext false to "Your Second Brain is empty. Import a PDF, text file, or study note in Second Brain first!"
        }
        val topChunks = retrieveRelevantChunks(docs, question, topK = 5)
        val contextBlock = topChunks.joinToString("\n\n") { c ->
            "[Source: ${c.docTitle}]\n${c.text}"
        }
        val instruction = """
            You are JARVIS Second Brain answering ${prefs.preferredUserName} using ONLY their personal documents below.
            Language preference: ${prefs.spokenLanguage}.
            Always cite the document title in brackets like [SourceName]. If the answer is not in the documents, say so honestly.
            Keep your answer crisp, accurate, and easy to read or hear aloud.
        """.trimIndent()
        GeminiRestChatClient.runQuickPrompt(
            prefs = prefs,
            instruction = instruction,
            content = "Question: $question\n\nRelevant Document Excerpts:\n$contextBlock"
        )
    }

    private fun chunkText(text: String, chunkSize: Int, overlap: Int): List<String> {
        val clean = text.trim()
        if (clean.length <= chunkSize) return listOf(clean)
        val result = mutableListOf<String>()
        var start = 0
        while (start < clean.length) {
            val end = (start + chunkSize).coerceAtMost(clean.length)
            result.add(clean.substring(start, end))
            if (end == clean.length) break
            start = (end - overlap).coerceAtLeast(start + 1)
        }
        return result
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        } catch (_: Exception) {
            uri.lastPathSegment
        }
    }
}
