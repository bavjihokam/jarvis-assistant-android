package com.myjarvis.assistant.ui.interpreter

import android.Manifest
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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.myjarvis.assistant.JarvisApp
import com.myjarvis.assistant.gemini.GeminiRestChatClient
import com.myjarvis.assistant.ui.theme.JarvisSerif
import com.myjarvis.assistant.ui.theme.JarvisTheme
import com.myjarvis.assistant.ui.theme.LocalJarvisPalette
import kotlinx.coroutines.launch
import java.util.Locale

data class InterpLang(val name: String, val bcp47: String, val locale: Locale)

class FaceToFaceInterpreterActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            JarvisTheme {
                FaceToFaceScreen(onBack = { finish() })
            }
        }
    }
}

@Composable
private fun FaceToFaceScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val p = LocalJarvisPalette.current
    val scope = rememberCoroutineScope()

    val langs = remember {
        listOf(
            InterpLang("Hindi", "hi-IN", Locale("hi", "IN")),
            InterpLang("English", "en-US", Locale.US),
            InterpLang("Spanish", "es-ES", Locale("es", "ES")),
            InterpLang("French", "fr-FR", Locale.FRENCH),
            InterpLang("Japanese", "ja-JP", Locale.JAPANESE),
            InterpLang("Arabic", "ar-SA", Locale("ar", "SA")),
            InterpLang("German", "de-DE", Locale.GERMAN),
            InterpLang("Tamil", "ta-IN", Locale("ta", "IN")),
            InterpLang("Telugu", "te-IN", Locale("te", "IN")),
            InterpLang("Bengali", "bn-IN", Locale("bn", "IN")),
            InterpLang("Marathi", "mr-IN", Locale("mr", "IN")),
            InterpLang("Gujarati", "gu-IN", Locale("gu", "IN")),
            InterpLang("Russian", "ru-RU", Locale("ru", "RU")),
            InterpLang("Korean", "ko-KR", Locale.KOREAN)
        )
    }

    var bottomLang by remember { mutableStateOf(langs[0]) } // User side (Hindi)
    var topLang by remember { mutableStateOf(langs[1]) }    // Guest side (English)
    var bottomText by remember { mutableStateOf("Tap Mic & speak in ${langs[0].name}") }
    var topText by remember { mutableStateOf("Tap Mic & speak in ${langs[1].name}") }
    var activeSide by remember { mutableStateOf<String?>(null) } // "bottom" | "top" | null

    val tts = remember {
        var inst: TextToSpeech? = null
        inst = TextToSpeech(context.applicationContext) { /* ready */ }
        inst
    }
    val recognizer = remember { SpeechRecognizer.createSpeechRecognizer(context) }

    DisposableEffect(Unit) {
        onDispose {
            try { recognizer.destroy() } catch (_: Exception) {}
            try { tts.stop(); tts.shutdown() } catch (_: Exception) {}
        }
    }

    val micPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) Toast.makeText(context, "Microphone permission required", Toast.LENGTH_SHORT).show()
    }

    fun speakOut(text: String, locale: Locale) {
        try {
            tts.language = locale
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "f2f_${System.currentTimeMillis()}")
        } catch (_: Exception) {}
    }

    fun startListening(side: String) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            micPerm.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        val srcLang = if (side == "bottom") bottomLang else topLang
        val dstLang = if (side == "bottom") topLang else bottomLang
        activeSide = side
        if (side == "bottom") bottomText = "Listening (${srcLang.name})..." else topText = "Listening (${srcLang.name})..."

        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onError(error: Int) {
                activeSide = null
                val msg = "Tap Mic to retry"
                if (side == "bottom") bottomText = msg else topText = msg
            }
            override fun onResults(results: Bundle?) {
                activeSide = null
                val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                if (spoken.isBlank()) return
                if (side == "bottom") {
                    bottomText = spoken
                    topText = "Translating..."
                } else {
                    topText = spoken
                    bottomText = "Translating..."
                }
                scope.launch {
                    val (ok, translated) = GeminiRestChatClient.translateText(
                        JarvisApp.instance.prefs, spoken, srcLang.name, dstLang.name
                    )
                    if (side == "bottom") topText = translated else bottomText = translated
                    if (ok) speakOut(translated, dstLang.locale)
                }
            }
            override fun onPartialResults(partialResults: Bundle?) {
                val pTxt = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!pTxt.isNullOrBlank()) {
                    if (side == "bottom") bottomText = pTxt else topText = pTxt
                }
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, srcLang.bcp47)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }
        try {
            recognizer.startListening(i)
        } catch (e: Exception) {
            activeSide = null
            Toast.makeText(context, "Speech error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(p.bgTop, p.bgBottom)))
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // TOP HALF — ROTATED 180° FOR THE PERSON SITTING ACROSS FROM YOU!
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .graphicsLayer { rotationZ = 180f }
                .padding(16.dp)
        ) {
            InterpreterPanel(
                label = "GUEST SIDE",
                selectedLang = topLang,
                allLangs = langs,
                text = topText,
                isListening = activeSide == "top",
                onSelectLang = { topLang = it },
                onMicTap = { startListening("top") },
                onSpeakTap = { speakOut(topText, topLang.locale) }
            )
        }

        // CENTER DIVIDER BAR (Back + Swap)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(p.cardBg)
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = p.textPrimary)
            }
            Text(
                "FACE-TO-FACE LIVE INTERPRETER",
                fontFamily = JarvisSerif,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                color = p.accent
            )
            IconButton(onClick = {
                val tmp = bottomLang
                bottomLang = topLang
                topLang = tmp
            }) {
                Icon(Icons.Rounded.SwapVert, "Swap", tint = p.accent)
            }
        }
        HorizontalDivider(color = p.border)

        // BOTTOM HALF — NORMAL ORIENTATION FOR YOU
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            InterpreterPanel(
                label = "YOUR SIDE",
                selectedLang = bottomLang,
                allLangs = langs,
                text = bottomText,
                isListening = activeSide == "bottom",
                onSelectLang = { bottomLang = it },
                onMicTap = { startListening("bottom") },
                onSpeakTap = { speakOut(bottomText, bottomLang.locale) }
            )
        }
    }
}

@Composable
private fun InterpreterPanel(
    label: String,
    selectedLang: InterpLang,
    allLangs: List<InterpLang>,
    text: String,
    isListening: Boolean,
    onSelectLang: (InterpLang) -> Unit,
    onMicTap: () -> Unit,
    onSpeakTap: () -> Unit
) {
    val p = LocalJarvisPalette.current
    var expanded by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(26.dp),
        color = p.cardBg,
        border = BorderStroke(1.5.dp, if (isListening) p.accent else p.border),
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(label, fontFamily = JarvisSerif, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = p.textSecondary)
                Box {
                    Surface(
                        shape = CircleShape,
                        color = p.badgeAccentBg,
                        border = BorderStroke(1.dp, p.accent),
                        modifier = Modifier.clickable { expanded = true }
                    ) {
                        Text(
                            "${selectedLang.name} ▾",
                            fontFamily = JarvisSerif,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.accent,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }
                    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        allLangs.forEach { lang ->
                            DropdownMenuItem(
                                text = { Text(lang.name, fontFamily = JarvisSerif) },
                                onClick = { onSelectLang(lang); expanded = false }
                            )
                        }
                    }
                }
                IconButton(onClick = onSpeakTap) {
                    Icon(Icons.Rounded.VolumeUp, "Speak", tint = p.accent)
                }
            }

            Text(
                text = text,
                fontFamily = JarvisSerif,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = p.textPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
            )

            Surface(
                onClick = onMicTap,
                shape = CircleShape,
                color = if (isListening) p.danger else p.accent,
                modifier = Modifier.size(64.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Mic, "Speak", tint = Color.White, modifier = Modifier.size(30.dp))
                }
            }
        }
    }
}
