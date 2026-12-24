package com.myjarvis.assistant.ui.settings

import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myjarvis.assistant.JarvisApp
import com.myjarvis.assistant.data.model.GeminiConstants
import com.myjarvis.assistant.gemini.GeminiLiveClient
import com.myjarvis.assistant.ui.theme.JarvisCard
import com.myjarvis.assistant.ui.theme.JarvisGradientButton
import com.myjarvis.assistant.ui.theme.JarvisPillButton
import com.myjarvis.assistant.ui.theme.JarvisSerif
import com.myjarvis.assistant.ui.theme.JarvisSubScaffold
import com.myjarvis.assistant.ui.theme.JarvisTheme
import com.myjarvis.assistant.ui.theme.LocalJarvisPalette
import kotlinx.coroutines.launch

class ApiConnectionActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            JarvisTheme {
                ApiConnectionScreen(onBack = { finish() })
            }
        }
    }
}

@Composable
private fun ApiConnectionScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = JarvisApp.instance.prefs
    val p = LocalJarvisPalette.current
    val scope = rememberCoroutineScope()

    var apiKey by remember { mutableStateOf(prefs.geminiApiKey) }
    var showKey by remember { mutableStateOf(false) }
    var selectedModel by remember { mutableStateOf(prefs.geminiModel) }
    var customGateway by remember { mutableStateOf(prefs.customGatewayUrl) }
    var testing by remember { mutableStateOf(false) }
    var pingMs by remember { mutableStateOf<Long?>(null) }
    var testOk by remember { mutableStateOf(true) }
    var testMsg by remember { mutableStateOf<String?>(null) }

    val modelOptions = listOf(
        GeminiConstants.AVAILABLE_MODELS[0] to "gemini-2.5-flash-native-audio-12-2025 (Latest Ultra-Low Latency • Recommended)",
        GeminiConstants.AVAILABLE_MODELS[1] to "gemini-2.5-flash-native-audio-09-2025 (Previous Native Audio)",
        GeminiConstants.AVAILABLE_MODELS[2] to "gemini-2.0-flash-live-001 (Flagship Conversational Intelligence)",
        GeminiConstants.AVAILABLE_MODELS[3] to "gemini-2.0-flash-exp (Balanced Multi-Modal Autonomous Agent)"
    )

    JarvisSubScaffold(
        title = "API & Connection",
        subtitle = "Gemini Live WebSocket & Engine",
        onBack = onBack
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Connection Status & Latency Card
            JarvisCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(if (apiKey.isNotBlank()) p.badgeGreenText else p.danger)
                        )
                        Text(
                            text = if (apiKey.isNotBlank()) "KEY CONFIGURED • READY" else "API KEY REQUIRED",
                            fontFamily = JarvisSerif,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.textPrimary
                        )
                    }
                    Text(
                        text = "Ping: ${pingMs?.let { "$it ms" } ?: "-- ms"}",
                        fontFamily = JarvisSerif,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = p.accent
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = customGateway.ifBlank { "wss://generativelanguage.googleapis.com (Gemini Live Protocol)" },
                    fontFamily = JarvisSerif,
                    fontSize = 13.sp,
                    color = p.textSecondary
                )
                Spacer(modifier = Modifier.height(14.dp))
                Surface(
                    onClick = {
                        if (!testing) {
                            testing = true
                            testMsg = null
                            scope.launch {
                                val (ok, ms, msg) = GeminiLiveClient.testApiKey(apiKey)
                                pingMs = if (ms > 0) ms else null
                                testOk = ok
                                testMsg = msg
                                testing = false
                                if (!ok) Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    shape = CircleShape,
                    color = p.cardBg,
                    border = BorderStroke(1.2.dp, p.accent),
                    modifier = Modifier.height(44.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (testing) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = p.accent)
                        } else {
                            Icon(Icons.Rounded.GraphicEq, null, tint = p.accent, modifier = Modifier.size(18.dp))
                        }
                        Text(
                            text = if (testing) "Testing Latency..." else "Test Connection & Latency",
                            fontFamily = JarvisSerif,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = p.accent
                        )
                    }
                }
                testMsg?.let { msg ->
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(msg, fontFamily = JarvisSerif, fontSize = 12.sp, color = if (testOk) p.badgeGreenText else p.danger)
                }
            }

            Text("API Credentials", fontFamily = JarvisSerif, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = p.textSecondary)
            JarvisCard {
                Text("Gemini API Key", fontFamily = JarvisSerif, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                Text("Supports both Google AI Studio (AIzaSy...) & Vertex Express (AQ.) keys", fontFamily = JarvisSerif, fontSize = 13.sp, color = p.textSecondary)
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("AIzaSy... or AQ....", fontFamily = JarvisSerif) },
                    singleLine = true,
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showKey = !showKey }) {
                            Icon(
                                if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                "Toggle",
                                tint = p.textSecondary
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = p.accent,
                        unfocusedBorderColor = p.border
                    )
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    JarvisPillButton(text = "Paste Clipboard", onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        val clip = cm.primaryClip?.getItemAt(0)?.text?.toString()?.trim().orEmpty()
                        if (clip.isNotEmpty()) {
                            apiKey = clip
                            Toast.makeText(context, "Pasted from clipboard", Toast.LENGTH_SHORT).show()
                        }
                    })
                    JarvisPillButton(text = "Clear", color = p.textSecondary, onClick = { apiKey = "" })
                }
            }

            Text("Model Engine", fontFamily = JarvisSerif, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = p.textSecondary)
            JarvisCard {
                modelOptions.forEachIndexed { idx, (id, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedModel = id }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selectedModel == id,
                            onClick = { selectedModel = id },
                            colors = RadioButtonDefaults.colors(selectedColor = p.accent, unselectedColor = p.textSecondary)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(label, fontFamily = JarvisSerif, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = p.textPrimary)
                    }
                    if (idx < modelOptions.lastIndex) {
                        HorizontalDivider(color = p.border.copy(alpha = 0.45f))
                    }
                }
            }

            Text("Custom Endpoint (Optional)", fontFamily = JarvisSerif, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = p.textSecondary)
            JarvisCard {
                Text("Custom Gateway URL", fontFamily = JarvisSerif, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                Text(
                    "Override standard Google endpoint with your proxy or relay (leave empty for default)",
                    fontFamily = JarvisSerif,
                    fontSize = 13.sp,
                    color = p.textSecondary
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = customGateway,
                    onValueChange = { customGateway = it },
                    placeholder = { Text("wss://your-gateway.com/live", fontFamily = JarvisSerif) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = p.accent,
                        unfocusedBorderColor = p.border
                    )
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            JarvisGradientButton(
                text = "Save & Apply Configuration",
                onClick = {
                    prefs.geminiApiKey = apiKey
                    prefs.geminiModel = selectedModel.ifBlank { GeminiConstants.DEFAULT_MODEL }
                    prefs.customGatewayUrl = customGateway
                    Toast.makeText(context, "Configuration saved & applied", Toast.LENGTH_SHORT).show()
                    onBack()
                }
            )
        }
    }
}
