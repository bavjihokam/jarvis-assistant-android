package com.myjarvis.assistant.ui.translator

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import java.util.Locale

class TranslatorActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            JarvisTheme {
                LiveTranslatorScreen(onBack = { finish() })
            }
        }
    }
}

private data class TranslationPair(
    val id: Long,
    val sourceLang: String,
    val targetLang: String,
    val original: String,
    val translated: String
)

@Composable
private fun LiveTranslatorScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = JarvisApp.instance.prefs
    val p = LocalJarvisPalette.current
    val scope = rememberCoroutineScope()

    val langs = listOf(
        "Hindi" to "hi-IN",
        "English" to "en-US",
        "Hinglish" to "hi-IN",
        "Telugu" to "te-IN",
        "Tamil" to "ta-IN",
        "Kannada" to "kn-IN",
        "Malayalam" to "ml-IN",
        "Bengali" to "bn-IN",
        "Marathi" to "mr-IN",
        "Gujarati" to "gu-IN",
        "Punjabi" to "pa-IN",
        "Spanish" to "es-ES",
        "French" to "fr-FR",
        "Japanese" to "ja-JP",
        "Arabic" to "ar-SA"
    )

    var sourceIdx by remember { mutableStateOf(0) } // Hindi
    var targetIdx by remember { mutableStateOf(1) } // English
    var showSrcMenu by remember { mutableStateOf(false) }
    var showDstMenu by remember { mutableStateOf(false) }
    var manualInput by remember { mutableStateOf("") }
    var listening by remember { mutableStateOf(false) }
    var translating by remember { mutableStateOf(false) }
    val history = remember { mutableStateListOf<TranslationPair>() }

    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    var speechRec by remember { mutableStateOf<SpeechRecognizer?>(null) }

    DisposableEffect(Unit) {
        val engine = TextToSpeech(context.applicationContext) {}
        tts = engine
        val sr = if (SpeechRecognizer.isRecognitionAvailable(context)) {
            SpeechRecognizer.createSpeechRecognizer(context)
        } else null
        speechRec = sr
        onDispose {
            try { sr?.destroy() } catch (_: Exception) {}
            try { engine.shutdown() } catch (_: Exception) {}
        }
    }

    fun speakIn(text: String, localeTag: String) {
        try {
            tts?.language = Locale.forLanguageTag(localeTag)
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "tr_${System.currentTimeMillis()}")
        } catch (_: Exception) {
        }
    }

    fun runTranslate(text: String) {
        val clean = text.trim()
        if (clean.isEmpty() || translating) return
        translating = true
        val src = langs[sourceIdx]
        val dst = langs[targetIdx]
        scope.launch {
            val (ok, out) = GeminiRestChatClient.translateText(prefs, clean, src.first, dst.first)
            translating = false
            if (ok) {
                history.add(0, TranslationPair(System.currentTimeMillis(), src.first, dst.first, clean, out))
                speakIn(out, dst.second)
            } else {
                Toast.makeText(context, out, Toast.LENGTH_LONG).show()
            }
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) Toast.makeText(context, "Microphone permission required", Toast.LENGTH_SHORT).show()
    }

    fun startVoiceListen() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        val sr = speechRec
        if (sr == null) {
            Toast.makeText(context, "Speech recognizer unavailable — type below", Toast.LENGTH_SHORT).show()
            return
        }
        listening = true
        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { listening = false }
            override fun onError(error: Int) {
                listening = false
                Toast.makeText(context, "Didn't catch that, try again", Toast.LENGTH_SHORT).show()
            }
            override fun onResults(results: Bundle?) {
                listening = false
                val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                if (spoken.isNotBlank()) runTranslate(spoken)
            }
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, langs[sourceIdx].second)
        }
        sr.startListening(intent)
    }

    JarvisSubScaffold(
        title = "Live Translator",
        subtitle = "Real-Time Multilingual Voice Interpreter",
        onBack = onBack
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            // Source <-> Target Picker Bar
            JarvisCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        Surface(
                            onClick = { showSrcMenu = true },
                            shape = CircleShape,
                            color = p.cardBgSoft,
                            border = BorderStroke(1.dp, p.border),
                            modifier = Modifier.fillMaxWidth().height(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(langs[sourceIdx].first, fontFamily = JarvisSerif, fontWeight = FontWeight.Bold, color = p.textPrimary)
                            }
                        }
                        DropdownMenu(expanded = showSrcMenu, onDismissRequest = { showSrcMenu = false }) {
                            langs.forEachIndexed { idx, (name, _) ->
                                DropdownMenuItem(text = { Text(name, fontFamily = JarvisSerif) }, onClick = {
                                    sourceIdx = idx; showSrcMenu = false
                                })
                            }
                        }
                    }

                    IconButton(onClick = {
                        val tmp = sourceIdx; sourceIdx = targetIdx; targetIdx = tmp
                    }) {
                        Icon(Icons.Rounded.SwapHoriz, "Swap languages", tint = p.accent, modifier = Modifier.size(26.dp))
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        Surface(
                            onClick = { showDstMenu = true },
                            shape = CircleShape,
                            color = p.badgeAccentBg,
                            border = BorderStroke(1.dp, p.accent),
                            modifier = Modifier.fillMaxWidth().height(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(langs[targetIdx].first, fontFamily = JarvisSerif, fontWeight = FontWeight.Bold, color = p.accent)
                            }
                        }
                        DropdownMenu(expanded = showDstMenu, onDismissRequest = { showDstMenu = false }) {
                            langs.forEachIndexed { idx, (name, _) ->
                                DropdownMenuItem(text = { Text(name, fontFamily = JarvisSerif) }, onClick = {
                                    targetIdx = idx; showDstMenu = false
                                })
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = manualInput,
                        onValueChange = { manualInput = it },
                        placeholder = { Text("Or type text to translate...", fontFamily = JarvisSerif, fontSize = 13.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        onClick = {
                            if (manualInput.isNotBlank()) {
                                val t = manualInput; manualInput = ""; runTranslate(t)
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = p.accent,
                        modifier = Modifier.height(50.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 14.dp)) {
                            Text("Go", fontFamily = JarvisSerif, fontWeight = FontWeight.Bold, color = androidx.compose.ui.graphics.Color.White)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Translation Transcript
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(history, key = { it.id }) { item ->
                    JarvisCard {
                        Text(
                            "${item.sourceLang}: ${item.original}",
                            fontFamily = JarvisSerif,
                            fontSize = 13.sp,
                            color = p.textSecondary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            item.translated,
                            fontFamily = JarvisSerif,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.textPrimary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            val dstTag = langs.firstOrNull { it.first == item.targetLang }?.second ?: "en-US"
                            Row(
                                modifier = Modifier.clickable { speakIn(item.translated, dstTag) },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.VolumeUp, null, tint = p.accent, modifier = Modifier.size(16.dp))
                                Text("Speak", fontFamily = JarvisSerif, fontSize = 12.sp, color = p.accent)
                            }
                            Row(
                                modifier = Modifier.clickable {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("translation", item.translated))
                                    Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                                },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Rounded.ContentCopy, null, tint = p.textSecondary, modifier = Modifier.size(15.dp))
                                Text("Copy", fontFamily = JarvisSerif, fontSize = 12.sp, color = p.textSecondary)
                            }
                        }
                    }
                }
            }

            Box(modifier = Modifier.padding(vertical = 12.dp)) {
                JarvisGradientButton(
                    text = when {
                        listening -> "Listening (${langs[sourceIdx].first})..."
                        translating -> "Translating..."
                        else -> "Speak in ${langs[sourceIdx].first} → ${langs[targetIdx].first}"
                    },
                    onClick = { startVoiceListen() }
                )
            }
        }
    }
}
