package com.myjarvis.assistant.ui.agent

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.RemoveRedEye
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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
import com.myjarvis.assistant.JarvisApp
import com.myjarvis.assistant.automation.AutonomousAgentEngine
import com.myjarvis.assistant.automation.accessibility.JarvisAccessibilityService
import com.myjarvis.assistant.core.JarvisRuntimeState
import com.myjarvis.assistant.gemini.GeminiRestChatClient
import com.myjarvis.assistant.ui.theme.JarvisCard
import com.myjarvis.assistant.ui.theme.JarvisGradientButton
import com.myjarvis.assistant.ui.theme.JarvisPillButton
import com.myjarvis.assistant.ui.theme.JarvisSectionHeader
import com.myjarvis.assistant.ui.theme.JarvisSerif
import com.myjarvis.assistant.ui.theme.JarvisSubScaffold
import com.myjarvis.assistant.ui.theme.JarvisSwitch
import com.myjarvis.assistant.ui.theme.JarvisTheme
import com.myjarvis.assistant.ui.theme.LocalJarvisPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class AutonomousAgentActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            JarvisTheme {
                AutonomousAgentScreen(onBack = { finish() })
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AutonomousAgentScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val p = LocalJarvisPalette.current
    val scope = rememberCoroutineScope()

    val isRunning by AutonomousAgentEngine.isRunning.collectAsState()
    val stepLogs by AutonomousAgentEngine.stepLogs.collectAsState()
    val accActive by JarvisRuntimeState.accessibilityActive.collectAsState()

    var goalText by remember { mutableStateOf("") }
    var useVisualEyes by remember { mutableStateOf(true) }
    var screenEyeQuestion by remember { mutableStateOf("Explain what is on my screen right now") }
    var screenEyeBusy by remember { mutableStateOf(false) }
    var screenEyeAnswer by remember { mutableStateOf("") }

    val presetMissions = listOf(
        "Open YouTube and search Arijit Singh latest song",
        "Open Chrome and search today gold price in India",
        "Open Settings and open Battery usage",
        "Open Play Store and search Telegram"
    )

    JarvisSubScaffold(
        title = "Auto-Pilot & Screen Eye",
        subtitle = "Autonomous Visual Agent • Zero Payment Risk",
        onBack = onBack
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            if (!accActive) {
                JarvisCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Shield, null, tint = p.danger, modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            "Accessibility Service Required",
                            fontFamily = JarvisSerif,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.danger
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "Enable JARVIS Accessibility Service to unlock Live Screen Eye vision and Autonomous Auto-Pilot.",
                        fontFamily = JarvisSerif,
                        fontSize = 13.sp,
                        color = p.textSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    JarvisPillButton("Open Accessibility Settings", onClick = {
                        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    })
                }
                Spacer(modifier = Modifier.height(14.dp))
            }

            // Section 1: Autonomous Auto-Pilot Mission Control
            JarvisSectionHeader("Autonomous Multi-Step Auto-Pilot")
            JarvisCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.RocketLaunch, null, tint = p.accent, modifier = Modifier.size(22.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        "Plan → Execute → Verify Loop",
                        fontFamily = JarvisSerif,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.textPrimary
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "JARVIS inspects your live UI tree & screen, executes taps/typing step-by-step, and blocks banking/UPI apps via Privacy Shield.",
                    fontFamily = JarvisSerif,
                    fontSize = 12.sp,
                    color = p.textSecondary
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = goalText,
                    onValueChange = { goalText = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Enter multi-step mission...", fontFamily = JarvisSerif) },
                    shape = RoundedCornerShape(16.dp),
                    maxLines = 3,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = p.accent,
                        unfocusedBorderColor = p.border,
                        focusedTextColor = p.textPrimary,
                        unfocusedTextColor = p.textPrimary
                    )
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "Use Live Screen Eye Vision",
                        fontFamily = JarvisSerif,
                        fontSize = 13.sp,
                        color = p.textPrimary
                    )
                    JarvisSwitch(checked = useVisualEyes, onCheckedChange = { useVisualEyes = it })
                }
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    presetMissions.forEach { preset ->
                        Surface(
                            onClick = { goalText = preset },
                            shape = CircleShape,
                            color = p.cardBgSoft,
                            border = BorderStroke(1.dp, p.border)
                        ) {
                            Text(
                                text = preset.take(30) + if (preset.length > 30) "…" else "",
                                fontFamily = JarvisSerif,
                                fontSize = 11.sp,
                                color = p.textSecondary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                if (isRunning) {
                    Surface(
                        onClick = {
                            val msg = AutonomousAgentEngine.stop()
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.fillMaxWidth().height(54.dp),
                        shape = CircleShape,
                        color = p.danger
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Rounded.Stop, null, tint = Color.White, modifier = Modifier.size(22.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                "EMERGENCY STOP AUTO-PILOT",
                                fontFamily = JarvisSerif,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                } else {
                    JarvisGradientButton(
                        text = "Launch Auto-Pilot Mission",
                        enabled = goalText.isNotBlank(),
                        onClick = {
                            val msg = AutonomousAgentEngine.startGoal(context, goalText, useVisualEyes)
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                    )
                }
            }

            if (stepLogs.isNotEmpty()) {
                Spacer(modifier = Modifier.height(14.dp))
                JarvisSectionHeader("Live Mission Telemetry")
                JarvisCard {
                    stepLogs.forEach { line ->
                        Text(
                            text = line,
                            fontFamily = JarvisSerif,
                            fontSize = 12.sp,
                            color = p.textPrimary,
                            modifier = Modifier.padding(vertical = 3.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
            // Section 2: Instant Live Screen Eye (Zero-Prompt Vision Snapshot)
            JarvisSectionHeader("Live Screen Eye (Instant Screen Vision)")
            JarvisCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.RemoveRedEye, null, tint = p.accent, modifier = Modifier.size(22.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        "Analyze Any Screen with Gemini Vision",
                        fontFamily = JarvisSerif,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.textPrimary
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "Or say by voice while on any app: \"Jarvis screen dekho aur samjhao\". Tap below to wait 3s (switch to any app) and analyze it!",
                    fontFamily = JarvisSerif,
                    fontSize = 12.sp,
                    color = p.textSecondary
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = screenEyeQuestion,
                    onValueChange = { screenEyeQuestion = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Ask about screen", fontFamily = JarvisSerif) },
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = p.accent,
                        unfocusedBorderColor = p.border,
                        focusedTextColor = p.textPrimary,
                        unfocusedTextColor = p.textPrimary
                    )
                )
                Spacer(modifier = Modifier.height(12.dp))
                JarvisGradientButton(
                    text = if (screenEyeBusy) "Capturing & Analyzing..." else "Capture & Analyze Screen Now",
                    enabled = !screenEyeBusy,
                    onClick = {
                        val acc = JarvisAccessibilityService.instance
                        if (acc == null) {
                            Toast.makeText(context, "Enable Accessibility Service first", Toast.LENGTH_SHORT).show()
                            return@JarvisGradientButton
                        }
                        screenEyeBusy = true
                        screenEyeAnswer = ""
                        scope.launch {
                            delay(400)
                            val jpeg = acc.captureScreenJpegSuspend()
                            if (jpeg == null) {
                                screenEyeAnswer = "Could not capture screen (ensure Android 11+ Accessibility or Privacy Shield is clear)."
                            } else {
                                val (_, ans) = GeminiRestChatClient.analyzeScreenVision(
                                    JarvisApp.instance.prefs, jpeg, screenEyeQuestion
                                )
                                screenEyeAnswer = ans
                            }
                            screenEyeBusy = false
                        }
                    }
                )
                if (screenEyeBusy) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = p.accent)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Inspecting pixels with Gemini Vision...", fontFamily = JarvisSerif, fontSize = 12.sp, color = p.textSecondary)
                    }
                }
                if (screenEyeAnswer.isNotBlank()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(p.cardBgSoft, RoundedCornerShape(16.dp))
                            .padding(14.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.AutoAwesome, null, tint = p.accent, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("SCREEN EYE ANALYSIS", fontFamily = JarvisSerif, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = p.accent)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(screenEyeAnswer, fontFamily = JarvisSerif, fontSize = 13.sp, color = p.textPrimary, lineHeight = 19.sp)
                    }
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
