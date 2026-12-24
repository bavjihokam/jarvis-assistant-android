package com.myjarvis.assistant.ui.composer

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.myjarvis.assistant.JarvisApp
import com.myjarvis.assistant.gemini.GeminiRestChatClient
import com.myjarvis.assistant.ui.theme.JarvisCard
import com.myjarvis.assistant.ui.theme.JarvisGradientButton
import com.myjarvis.assistant.ui.theme.JarvisSerif
import com.myjarvis.assistant.ui.theme.JarvisSubScaffold
import com.myjarvis.assistant.ui.theme.JarvisTheme
import com.myjarvis.assistant.ui.theme.LocalJarvisPalette
import kotlinx.coroutines.launch
import java.net.URLEncoder

class ComposerActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            JarvisTheme {
                ComposerStudioScreen(onBack = { finish() })
            }
        }
    }
}

@Composable
private fun ComposerStudioScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = JarvisApp.instance.prefs
    val db = JarvisApp.instance.memoryDb
    val p = LocalJarvisPalette.current
    val scope = rememberCoroutineScope()

    val channels = listOf("WhatsApp", "Email", "Leave App", "SMS", "Formal")
    val tones = listOf("Professional", "Friendly", "Polite Decline", "Short & Crisp", "Hinglish")
    val languages = listOf("English", "Hindi", "Hinglish", "Marathi", "Gujarati", "Tamil", "Telugu")

    var channel by remember { mutableStateOf(channels.first()) }
    var tone by remember { mutableStateOf(tones.first()) }
    var language by remember { mutableStateOf(prefs.spokenLanguage.ifBlank { "English" }) }
    var recipient by remember { mutableStateOf("") }
    var idea by remember { mutableStateOf("") }
    var draftedSubject by remember { mutableStateOf("") }
    var draftedBody by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var listening by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val recognizer = remember {
        if (SpeechRecognizer.isRecognitionAvailable(context)) SpeechRecognizer.createSpeechRecognizer(context) else null
    }
    DisposableEffect(Unit) {
        onDispose {
            try { recognizer?.destroy() } catch (_: Exception) {}
        }
    }

    fun startDictation() {
        val sr = recognizer ?: run {
            Toast.makeText(context, "Speech recognizer unavailable", Toast.LENGTH_SHORT).show()
            return
        }
        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { listening = true }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { listening = false }
            override fun onError(error: Int) { listening = false }
            override fun onResults(results: Bundle?) {
                listening = false
                val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!spoken.isNullOrBlank()) {
                    idea = if (idea.isBlank()) spoken else "$idea $spoken"
                }
            }
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
        }
        sr.startListening(intent)
    }

    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) startDictation()
    }

    JarvisSubScaffold(
        title = "AI Message Composer",
        subtitle = "Tone-Aware WhatsApp, Email & Leave Drafter",
        onBack = onBack
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Channel Chips
            Text("FORMAT", fontFamily = JarvisSerif, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = p.accent)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                channels.forEach { item ->
                    val sel = channel == item
                    Surface(
                        onClick = { channel = item },
                        shape = CircleShape,
                        color = if (sel) p.badgeAccentBg else p.cardBg,
                        border = BorderStroke(1.dp, if (sel) p.accent else p.border)
                    ) {
                        Text(
                            text = item,
                            fontFamily = JarvisSerif,
                            fontSize = 12.sp,
                            fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                            color = if (sel) p.accent else p.textPrimary,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            // Tone Chips
            Text("TONE & LANGUAGE", fontFamily = JarvisSerif, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = p.accent)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                tones.forEach { item ->
                    val sel = tone == item
                    Surface(
                        onClick = { tone = item },
                        shape = CircleShape,
                        color = if (sel) p.badgeAccentBg else p.cardBg,
                        border = BorderStroke(1.dp, if (sel) p.accent else p.border)
                    ) {
                        Text(
                            text = item,
                            fontFamily = JarvisSerif,
                            fontSize = 12.sp,
                            fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                            color = if (sel) p.accent else p.textPrimary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                languages.forEach { lang ->
                    val sel = language.equals(lang, ignoreCase = true)
                    Surface(
                        onClick = { language = lang },
                        shape = CircleShape,
                        color = if (sel) p.cardBgSoft else p.cardBg,
                        border = BorderStroke(1.dp, if (sel) p.accent else p.border)
                    ) {
                        Text(
                            text = lang,
                            fontFamily = JarvisSerif,
                            fontSize = 11.sp,
                            fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                            color = if (sel) p.accent else p.textSecondary,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            // Prompt Card
            JarvisCard {
                OutlinedTextField(
                    value = recipient,
                    onValueChange = { recipient = it },
                    label = { Text("Recipient (Optional — e.g. Boss, Sir, Client)", fontFamily = JarvisSerif) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = idea,
                    onValueChange = { idea = it },
                    label = { Text("What do you want to say?", fontFamily = JarvisSerif) },
                    placeholder = { Text("e.g. Kal bukhar ki wajah se 1 din ki chhutti chahiye", fontFamily = JarvisSerif) },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    onClick = {
                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                            startDictation()
                        } else {
                            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    shape = CircleShape,
                    color = if (listening) p.badgeAccentBg else p.cardBgSoft,
                    border = BorderStroke(1.dp, if (listening) p.accent else p.border),
                    modifier = Modifier.fillMaxWidth().height(42.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                        Icon(Icons.Rounded.Mic, null, tint = p.accent, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (listening) "Listening... Speak your idea" else "Dictate Idea by Voice",
                            fontFamily = JarvisSerif,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.textPrimary
                        )
                    }
                }
            }

            JarvisGradientButton(
                text = if (loading) "Drafting with Gemini..." else "Draft Perfect Message",
                enabled = idea.isNotBlank() && !loading,
                onClick = {
                    loading = true
                    errorMsg = null
                    scope.launch {
                        val (ok, res) = GeminiRestChatClient.draftMessage(
                            prefs = prefs,
                            channel = channel,
                            tone = tone,
                            language = language,
                            recipient = recipient,
                            idea = idea
                        )
                        loading = false
                        if (ok) {
                            val parts = res.split("---", limit = 2)
                            if (parts.size == 2) {
                                draftedSubject = parts[0].replace(Regex("(?i)^SUBJECT:\\s*"), "").trim()
                                draftedBody = parts[1].trim()
                            } else {
                                draftedSubject = "$channel Draft"
                                draftedBody = res.trim()
                            }
                        } else {
                            errorMsg = res
                        }
                    }
                }
            )

            if (loading) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = p.accent)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Crafting polished draft...", fontFamily = JarvisSerif, fontSize = 13.sp, color = p.textSecondary)
                }
            }

            errorMsg?.let { err ->
                JarvisCard {
                    Text(err, fontFamily = JarvisSerif, fontSize = 13.sp, color = Color(0xFFE11D48))
                }
            }

            if (draftedBody.isNotBlank()) {
                JarvisCard {
                    Text("READY-TO-SEND DRAFT", fontFamily = JarvisSerif, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = p.accent)
                    Spacer(modifier = Modifier.height(8.dp))
                    if (draftedSubject.isNotBlank()) {
                        OutlinedTextField(
                            value = draftedSubject,
                            onValueChange = { draftedSubject = it },
                            label = { Text("Subject", fontFamily = JarvisSerif) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    OutlinedTextField(
                        value = draftedBody,
                        onValueChange = { draftedBody = it },
                        label = { Text("Message Body (Editable)", fontFamily = JarvisSerif) },
                        minLines = 5,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    // 1-Tap Send Buttons
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(
                            onClick = {
                                try {
                                    val enc = URLEncoder.encode(draftedBody, "UTF-8")
                                    val i = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/?text=$enc"))
                                    context.startActivity(i)
                                } catch (_: Exception) {
                                    val share = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, draftedBody)
                                    }
                                    context.startActivity(Intent.createChooser(share, "Send via"))
                                }
                            },
                            modifier = Modifier.weight(1f).height(44.dp),
                            shape = CircleShape,
                            color = p.badgeGreenBg,
                            border = BorderStroke(1.dp, p.badgeGreenText)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                                Icon(Icons.Rounded.Send, null, tint = p.badgeGreenText, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("WhatsApp", fontFamily = JarvisSerif, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = p.badgeGreenText)
                            }
                        }

                        Surface(
                            onClick = {
                                val mail = Intent(Intent.ACTION_SENDTO).apply {
                                    data = Uri.parse("mailto:")
                                    putExtra(Intent.EXTRA_SUBJECT, draftedSubject)
                                    putExtra(Intent.EXTRA_TEXT, draftedBody)
                                }
                                try {
                                    context.startActivity(mail)
                                } catch (_: Exception) {
                                    Toast.makeText(context, "No email app found", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.weight(1f).height(44.dp),
                            shape = CircleShape,
                            color = p.badgeAccentBg,
                            border = BorderStroke(1.dp, p.accent)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                                Icon(Icons.Rounded.Email, null, tint = p.accent, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Email / Gmail", fontFamily = JarvisSerif, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = p.accent)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("JARVIS Draft", draftedBody))
                                Toast.makeText(context, "Copied draft to clipboard!", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.weight(1f).height(42.dp),
                            shape = CircleShape,
                            color = p.cardBgSoft,
                            border = BorderStroke(1.dp, p.border)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                                Icon(Icons.Rounded.ContentCopy, null, tint = p.textPrimary, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Copy", fontFamily = JarvisSerif, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                            }
                        }

                        Surface(
                            onClick = {
                                db.addMemory("Draft", "${draftedSubject.ifBlank { channel }}: ${draftedBody.take(260)}")
                                Toast.makeText(context, "Saved draft to Memory Core!", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.weight(1f).height(42.dp),
                            shape = CircleShape,
                            color = p.cardBgSoft,
                            border = BorderStroke(1.dp, p.border)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                                Icon(Icons.Rounded.BookmarkAdd, null, tint = p.accent, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Save Memory", fontFamily = JarvisSerif, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}
