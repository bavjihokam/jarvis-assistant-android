package com.myjarvis.assistant.ui.clipboard

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myjarvis.assistant.JarvisApp
import com.myjarvis.assistant.gemini.GeminiRestChatClient
import com.myjarvis.assistant.ui.theme.JarvisCard
import com.myjarvis.assistant.ui.theme.JarvisGradientButton
import com.myjarvis.assistant.ui.theme.JarvisSerif
import com.myjarvis.assistant.ui.theme.JarvisSubScaffold
import com.myjarvis.assistant.ui.theme.JarvisTheme
import com.myjarvis.assistant.ui.theme.LocalJarvisPalette
import kotlinx.coroutines.launch

class ClipboardActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            JarvisTheme {
                ClipboardScreen(onBack = { finish() })
            }
        }
    }
}

@Composable
private fun ClipboardScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val db = JarvisApp.instance.memoryDb
    val prefs = JarvisApp.instance.prefs
    val p = LocalJarvisPalette.current
    val scope = rememberCoroutineScope()

    var items by remember { mutableStateOf(db.getClipboardItems()) }
    var aiResultTitle by remember { mutableStateOf<String?>(null) }
    var aiResultBody by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun captureCurrentClipboard(showToast: Boolean) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val txt = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
        if (txt.isNotBlank()) {
            db.addClipboardText(txt)
            items = db.getClipboardItems()
            if (showToast) Toast.makeText(context, "Clipboard captured!", Toast.LENGTH_SHORT).show()
        } else if (showToast) {
            Toast.makeText(context, "Clipboard is empty", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(Unit) { captureCurrentClipboard(false) }

    if (aiResultTitle != null && aiResultBody != null) {
        AlertDialog(
            onDismissRequest = { aiResultTitle = null; aiResultBody = null },
            containerColor = p.cardBg,
            shape = RoundedCornerShape(24.dp),
            title = { Text(aiResultTitle!!, fontFamily = JarvisSerif, fontWeight = FontWeight.Bold, color = p.textPrimary) },
            text = { Text(aiResultBody!!, fontFamily = JarvisSerif, fontSize = 14.sp, color = p.textPrimary, lineHeight = 20.sp) },
            confirmButton = {
                TextButton(onClick = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("jarvis_ai", aiResultBody))
                    Toast.makeText(context, "Copied result", Toast.LENGTH_SHORT).show()
                    aiResultTitle = null; aiResultBody = null
                }) { Text("Copy Result", fontFamily = JarvisSerif, color = p.accent, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { aiResultTitle = null; aiResultBody = null }) {
                    Text("Close", fontFamily = JarvisSerif, color = p.textSecondary)
                }
            }
        )
    }

    JarvisSubScaffold(
        title = "Smart Clipboard",
        subtitle = "Local History • Instant Gemini AI Actions",
        onBack = onBack
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            JarvisGradientButton(
                text = if (busy) "Running Gemini AI Action..." else "Capture Current Clipboard",
                onClick = { captureCurrentClipboard(true) }
            )
            Spacer(modifier = Modifier.height(14.dp))

            if (items.isEmpty()) {
                JarvisCard {
                    Text(
                        "Copy any text, link, or paragraph on your phone and tap Capture above — then 1-tap Summarize, Translate, Fix Grammar, or Save to Memory.",
                        fontFamily = JarvisSerif, fontSize = 14.sp, color = p.textSecondary, lineHeight = 20.sp
                    )
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(items, key = { it.id }) { clip ->
                        JarvisCard {
                            Row(verticalAlignment = Alignment.Top) {
                                Text(
                                    text = clip.text,
                                    fontFamily = JarvisSerif,
                                    fontSize = 14.sp,
                                    color = p.textPrimary,
                                    maxLines = 4,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = {
                                        db.deleteClipboardItem(clip.id)
                                        items = db.getClipboardItems()
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Rounded.Delete, "Delete", tint = p.danger, modifier = Modifier.size(18.dp))
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ClipChip("Copy") {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("clip", clip.text))
                                    Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                                }
                                ClipChip("Summarize") {
                                    if (!busy) {
                                        busy = true
                                        scope.launch {
                                            val (_, out) = GeminiRestChatClient.runQuickPrompt(prefs, "Summarize concisely in 2-3 bullet points:", clip.text)
                                            busy = false; aiResultTitle = "Summary"; aiResultBody = out
                                        }
                                    }
                                }
                                ClipChip("Translate") {
                                    if (!busy) {
                                        busy = true
                                        scope.launch {
                                            val (_, out) = GeminiRestChatClient.runQuickPrompt(prefs, "Translate into natural Hindi & English:", clip.text)
                                            busy = false; aiResultTitle = "Translation"; aiResultBody = out
                                        }
                                    }
                                }
                                ClipChip("Fix Grammar") {
                                    if (!busy) {
                                        busy = true
                                        scope.launch {
                                            val (_, out) = GeminiRestChatClient.runQuickPrompt(prefs, "Fix grammar and polish clearly (return only corrected text):", clip.text)
                                            busy = false; aiResultTitle = "Polished Text"; aiResultBody = out
                                        }
                                    }
                                }
                                ClipChip("Save Memory") {
                                    db.addMemory("Personal", clip.text.take(240))
                                    Toast.makeText(context, "Saved to Memory Core", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    }
                    item { Spacer(modifier = Modifier.height(16.dp)) }
                }
            }
        }
    }
}

@Composable
private fun ClipChip(label: String, onClick: () -> Unit) {
    val p = LocalJarvisPalette.current
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = p.cardBgSoft,
        border = BorderStroke(1.dp, p.accent.copy(alpha = 0.55f))
    ) {
        Text(
            text = label,
            fontFamily = JarvisSerif,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = p.accent,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}
