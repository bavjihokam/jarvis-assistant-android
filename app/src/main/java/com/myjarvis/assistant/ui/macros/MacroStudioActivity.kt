package com.myjarvis.assistant.ui.macros

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myjarvis.assistant.JarvisApp
import com.myjarvis.assistant.automation.MacroRecorderManager
import com.myjarvis.assistant.core.JarvisRuntimeState
import com.myjarvis.assistant.ui.theme.JarvisCard
import com.myjarvis.assistant.ui.theme.JarvisGradientButton
import com.myjarvis.assistant.ui.theme.JarvisPillButton
import com.myjarvis.assistant.ui.theme.JarvisSectionHeader
import com.myjarvis.assistant.ui.theme.JarvisSerif
import com.myjarvis.assistant.ui.theme.JarvisSubScaffold
import com.myjarvis.assistant.ui.theme.JarvisTheme
import com.myjarvis.assistant.ui.theme.LocalJarvisPalette

class MacroStudioActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            JarvisTheme {
                MacroStudioScreen(onBack = { finish() })
            }
        }
    }
}

@Composable
private fun MacroStudioScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val db = JarvisApp.instance.memoryDb
    val p = LocalJarvisPalette.current

    val isRecording by MacroRecorderManager.isRecording.collectAsState()
    val isReplaying by MacroRecorderManager.isReplaying.collectAsState()
    val recordedSteps by MacroRecorderManager.recordedSteps.collectAsState()
    val statusText by MacroRecorderManager.statusText.collectAsState()
    val accActive by JarvisRuntimeState.accessibilityActive.collectAsState()

    var macroName by remember { mutableStateOf("") }
    var refreshTick by remember { mutableIntStateOf(0) }
    val savedMacros = remember(refreshTick, isRecording) { db.getMacros() }

    JarvisSubScaffold(
        title = "Macro Studio",
        subtitle = "Teach-By-Demo • Record Taps & Voice Replay",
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
                    Text(
                        "Accessibility Service Needed",
                        fontFamily = JarvisSerif,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.danger
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "Enable JARVIS Accessibility Service to record and replay screen gestures.",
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

            JarvisSectionHeader("Teach JARVIS New Macro")
            JarvisCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (isRecording) Icons.Rounded.FiberManualRecord else Icons.Rounded.TouchApp,
                        null,
                        tint = if (isRecording) p.danger else p.accent,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            if (isRecording) "RECORDING LIVE STEPS..." else "Record by Demonstration",
                            fontFamily = JarvisSerif,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isRecording) p.danger else p.textPrimary
                        )
                        Text(
                            statusText,
                            fontFamily = JarvisSerif,
                            fontSize = 12.sp,
                            color = p.textSecondary
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                if (isRecording) {
                    Surface(
                        onClick = {
                            val msg = MacroRecorderManager.stopRecording(macroName.ifBlank { null })
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            refreshTick++
                        },
                        shape = CircleShape,
                        color = p.danger,
                        modifier = Modifier.fillMaxWidth().height(50.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                            Icon(Icons.Rounded.Stop, null, tint = Color.White, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Stop Recording (${recordedSteps.size} steps)", fontFamily = JarvisSerif, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                } else {
                    JarvisGradientButton(
                        text = "Start Recording Macro",
                        onClick = {
                            val msg = MacroRecorderManager.startRecording()
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                    )
                }

                if (recordedSteps.isNotEmpty() && !isRecording) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        "Captured Draft (${recordedSteps.size} steps):",
                        fontFamily = JarvisSerif,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.textPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    recordedSteps.take(8).forEachIndexed { idx, step ->
                        Text(
                            "${idx + 1}. [${step.type.uppercase()}] ${step.label}",
                            fontFamily = JarvisSerif,
                            fontSize = 12.sp,
                            color = p.textSecondary
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = macroName,
                        onValueChange = { macroName = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Name this macro (e.g. Morning Check)", fontFamily = JarvisSerif) },
                        shape = RoundedCornerShape(16.dp),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = p.accent,
                            unfocusedBorderColor = p.border,
                            focusedTextColor = p.textPrimary,
                            unfocusedTextColor = p.textPrimary
                        )
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    JarvisGradientButton(
                        text = "Save Macro to Library",
                        enabled = macroName.isNotBlank(),
                        onClick = {
                            if (MacroRecorderManager.saveCurrentDraft(macroName)) {
                                Toast.makeText(context, "Saved macro '$macroName'!", Toast.LENGTH_SHORT).show()
                                macroName = ""
                                refreshTick++
                            }
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
            JarvisSectionHeader("Saved Voice Macros (${savedMacros.size})")
            if (isReplaying) {
                Surface(
                    onClick = { MacroRecorderManager.stopReplay() },
                    shape = CircleShape,
                    color = p.danger,
                    modifier = Modifier.fillMaxWidth().height(46.dp).padding(bottom = 8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                        Icon(Icons.Rounded.Stop, null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("STOP ACTIVE REPLAY", fontFamily = JarvisSerif, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }

            if (savedMacros.isEmpty()) {
                JarvisCard {
                    Text(
                        "No recorded macros yet. Tap 'Start Recording Macro', perform steps in any app, then return here to save & replay by voice (\"Jarvis run macro <name>\").",
                        fontFamily = JarvisSerif,
                        fontSize = 13.sp,
                        color = p.textSecondary
                    )
                }
            } else {
                savedMacros.forEach { macro ->
                    val steps = remember(macro.stepsJson) { MacroRecorderManager.parseSteps(macro.stepsJson) }
                    JarvisCard(modifier = Modifier.padding(bottom = 12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    macro.name,
                                    fontFamily = JarvisSerif,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = p.textPrimary
                                )
                                Text(
                                    "${steps.size} step(s) • Say: \"Jarvis run macro ${macro.name}\"",
                                    fontFamily = JarvisSerif,
                                    fontSize = 12.sp,
                                    color = p.textSecondary
                                )
                            }
                            Surface(
                                onClick = {
                                    val msg = MacroRecorderManager.replayMacro(context, macro)
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                },
                                shape = CircleShape,
                                color = p.badgeAccentBg,
                                border = BorderStroke(1.dp, p.accent)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, "Run", tint = p.accent, modifier = Modifier.size(18.dp))
                                    Text("Run", fontFamily = JarvisSerif, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = p.accent)
                                }
                            }
                            IconButton(onClick = { db.deleteMacro(macro.id); refreshTick++ }) {
                                Icon(Icons.Rounded.Delete, "Delete", tint = p.danger, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
