package com.myjarvis.assistant.ui.memos

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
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
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class VoiceMemoActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            JarvisTheme {
                VoiceMemoScreen(onBack = { finish() })
            }
        }
    }
}

@Composable
private fun VoiceMemoScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val db = JarvisApp.instance.memoryDb
    val prefs = JarvisApp.instance.prefs
    val p = LocalJarvisPalette.current
    val scope = rememberCoroutineScope()

    var memos by remember { mutableStateOf(db.getVoiceMemos()) }
    var draftTitle by remember { mutableStateOf("") }
    var draftText by remember { mutableStateOf("") }
    var listening by remember { mutableStateOf(false) }
    var summarizingId by remember { mutableStateOf<Long?>(null) }
    val fmt = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()) }

    var speechRec by remember { mutableStateOf<SpeechRecognizer?>(null) }
    DisposableEffect(Unit) {
        val sr = if (SpeechRecognizer.isRecognitionAvailable(context)) {
            SpeechRecognizer.createSpeechRecognizer(context)
        } else null
        speechRec = sr
        onDispose { try { sr?.destroy() } catch (_: Exception) {} }
    }

    val micPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (!ok) Toast.makeText(context, "Microphone permission required", Toast.LENGTH_SHORT).show()
    }

    fun startDictation() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            micPerm.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        val sr = speechRec ?: return
        listening = true
        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { listening = false }
            override fun onError(error: Int) { listening = false }
            override fun onResults(results: Bundle?) {
                listening = false
                val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                if (spoken.isNotBlank()) {
                    draftText = if (draftText.isBlank()) spoken else "$draftText $spoken"
                }
            }
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        }
        sr.startListening(intent)
    }

    JarvisSubScaffold(
        title = "Voice Memos & AI Notes",
        subtitle = "Dictate Lectures & Ideas → Gemini Auto-Summary",
        onBack = onBack
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            JarvisCard {
                OutlinedTextField(
                    value = draftTitle,
                    onValueChange = { draftTitle = it },
                    placeholder = { Text("Memo title (optional)", fontFamily = JarvisSerif, fontSize = 13.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = draftText,
                    onValueChange = { draftText = it },
                    placeholder = { Text("Tap Dictate to record speech or paste meeting/lecture notes...", fontFamily = JarvisSerif, fontSize = 13.sp) },
                    minLines = 3,
                    maxLines = 5,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Surface(
                        onClick = { startDictation() },
                        shape = CircleShape,
                        color = if (listening) p.danger else p.badgeAccentBg,
                        border = BorderStroke(1.dp, if (listening) p.danger else p.accent),
                        modifier = Modifier.weight(1f).height(46.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Icon(Icons.Rounded.Mic, null, tint = if (listening) Color.White else p.accent, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                if (listening) "Listening..." else "Dictate Voice",
                                fontFamily = JarvisSerif,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (listening) Color.White else p.accent
                            )
                        }
                    }
                    Surface(
                        onClick = {
                            if (draftText.isNotBlank()) {
                                db.addVoiceMemo(draftTitle.ifBlank { draftText.take(28) }, draftText)
                                draftTitle = ""
                                draftText = ""
                                memos = db.getVoiceMemos()
                                Toast.makeText(context, "Voice memo saved", Toast.LENGTH_SHORT).show()
                            }
                        },
                        shape = CircleShape,
                        color = p.accent,
                        modifier = Modifier.weight(1f).height(46.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Text("Save Memo", fontFamily = JarvisSerif, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(memos, key = { it.id }) { memo ->
                    JarvisCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(memo.title, fontFamily = JarvisSerif, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                                Text(fmt.format(Date(memo.createdAt)), fontFamily = JarvisSerif, fontSize = 11.sp, color = p.textSecondary)
                            }
                            IconButton(onClick = {
                                db.deleteVoiceMemo(memo.id)
                                memos = db.getVoiceMemos()
                            }) {
                                Icon(Icons.Rounded.Delete, "Delete", tint = p.danger)
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(memo.transcript, fontFamily = JarvisSerif, fontSize = 13.sp, color = p.textPrimary, lineHeight = 19.sp)

                        if (memo.summary.isNotBlank()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = p.cardBgSoft,
                                border = BorderStroke(1.dp, p.accent.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text("AI SUMMARY & ACTION ITEMS", fontFamily = JarvisSerif, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = p.accent)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(memo.summary, fontFamily = JarvisSerif, fontSize = 13.sp, color = p.textPrimary, lineHeight = 19.sp)
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(
                                onClick = {
                                    if (summarizingId != null) return@Surface
                                    summarizingId = memo.id
                                    scope.launch {
                                        val (ok, sum) = GeminiRestChatClient.runQuickPrompt(
                                            prefs,
                                            "Summarize this voice memo into concise bullet takeaways and clear Action Items:",
                                            memo.transcript
                                        )
                                        summarizingId = null
                                        if (ok) {
                                            db.updateVoiceMemoSummary(memo.id, sum)
                                            memos = db.getVoiceMemos()
                                        } else {
                                            Toast.makeText(context, sum, Toast.LENGTH_LONG).show()
                                        }
                                    }
                                },
                                shape = CircleShape,
                                color = p.badgeAccentBg,
                                border = BorderStroke(1.dp, p.accent)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(Icons.Rounded.AutoAwesome, null, tint = p.accent, modifier = Modifier.size(15.dp))
                                    Text(
                                        if (summarizingId == memo.id) "Summarizing..." else "AI Summary",
                                        fontFamily = JarvisSerif, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = p.accent
                                    )
                                }
                            }
                            Surface(
                                onClick = {
                                    db.addMemory("Personal", memo.summary.ifBlank { memo.transcript }.take(240))
                                    Toast.makeText(context, "Saved to Memory Core", Toast.LENGTH_SHORT).show()
                                },
                                shape = CircleShape,
                                color = p.cardBgSoft,
                                border = BorderStroke(1.dp, p.border)
                            ) {
                                Text(
                                    "Save to Memory",
                                    fontFamily = JarvisSerif, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = p.textPrimary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }
                item { Spacer(modifier = Modifier.height(16.dp)) }
            }
        }
    }
}
