package com.myjarvis.assistant.ui.settings

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myjarvis.assistant.JarvisApp
import com.myjarvis.assistant.core.JarvisRuntimeState
import com.myjarvis.assistant.ui.permission.PermissionActivity
import com.myjarvis.assistant.ui.theme.JarvisCard
import com.myjarvis.assistant.ui.theme.JarvisPillButton
import com.myjarvis.assistant.ui.theme.JarvisSectionHeader
import com.myjarvis.assistant.ui.theme.JarvisSerif
import com.myjarvis.assistant.ui.theme.JarvisSubScaffold
import com.myjarvis.assistant.ui.theme.JarvisSwitch
import com.myjarvis.assistant.ui.theme.JarvisTheme
import com.myjarvis.assistant.ui.theme.JarvisWordmark
import com.myjarvis.assistant.ui.theme.LocalJarvisPalette

class HandsFreeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            JarvisTheme {
                HandsFreeGuideScreen(onBack = { finish() })
            }
        }
    }
}

@Composable
private fun HandsFreeGuideScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = JarvisApp.instance.prefs
    val p = LocalJarvisPalette.current
    val accActive by JarvisRuntimeState.accessibilityActive.collectAsState()

    var wakeWord by remember { mutableStateOf(prefs.wakeWordEnabled) }
    var ytAuto by remember { mutableStateOf(prefs.youtubeAutomationEnabled) }
    var waAuto by remember { mutableStateOf(prefs.whatsappAutomationEnabled) }
    var fastPath by remember { mutableStateOf(prefs.offlineFastPathEnabled) }
    var notifReader by remember { mutableStateOf(prefs.notificationReaderEnabled) }

    JarvisSubScaffold(
        title = "Hands-Free & App Control",
        subtitle = "Autonomous Voice Automation Guide",
        onBack = onBack
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Hero Card
            JarvisCard {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    JarvisWordmark(fontSizeSp = 38)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Autonomous Device Control",
                        fontFamily = JarvisSerif,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.textPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Control WhatsApp, YouTube, and phone settings completely hands-free with your voice.",
                        fontFamily = JarvisSerif,
                        fontSize = 14.sp,
                        color = p.textSecondary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Surface(
                        onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
                        shape = CircleShape,
                        color = p.cardBg,
                        border = BorderStroke(1.dp, p.border)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(if (accActive) p.badgeGreenText else p.danger)
                            )
                            Text(
                                text = if (accActive) "SERVICE ACTIVE • HANDS-FREE READY" else "SERVICE DISABLED • TAP TO ENABLE",
                                fontFamily = JarvisSerif,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp,
                                color = if (accActive) p.badgeGreenText else p.danger
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Surface(
                        onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
                        shape = CircleShape,
                        color = p.accent,
                        modifier = Modifier.fillMaxWidth().height(50.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = if (accActive) "Manage Accessibility Service" else "Enable Accessibility Service",
                                fontFamily = JarvisSerif,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }
            }

            // How It Works Guide
            JarvisSectionHeader("How It Works (Easy Guide)")
            JarvisCard {
                GuideStep(
                    Icons.Rounded.Mic,
                    "1. Hold the Microphone Button",
                    "Tap the center mic button or 3D Orb to speak, or say 'Hey Jarvis' in offline standby."
                )
                HorizontalDivider(color = p.border.copy(alpha = 0.45f), modifier = Modifier.padding(vertical = 12.dp))
                GuideStep(
                    Icons.Rounded.Layers,
                    "2. Gemini Live Brain",
                    "Your speech is processed in real time using Gemini Live. Understands Hindi, Hinglish, English, and all Indian languages."
                )
                HorizontalDivider(color = p.border.copy(alpha = 0.45f), modifier = Modifier.padding(vertical = 12.dp))
                GuideStep(
                    Icons.Rounded.GridView,
                    "3. Digital Hands on Your Mobile",
                    "Jarvis uses Android Accessibility Service to type messages, tap send, play YouTube songs, and adjust settings."
                )
            }

            // Automation Switches
            JarvisSectionHeader("Automation Toggles")
            JarvisCard {
                ToggleLine("Offline Wake-Word Standby", wakeWord) { wakeWord = it; prefs.wakeWordEnabled = it }
                HorizontalDivider(color = p.border.copy(alpha = 0.4f), modifier = Modifier.padding(vertical = 8.dp))
                ToggleLine("Instant Offline Fast-Path (0.2s)", fastPath) { fastPath = it; prefs.offlineFastPathEnabled = it }
                HorizontalDivider(color = p.border.copy(alpha = 0.4f), modifier = Modifier.padding(vertical = 8.dp))
                ToggleLine("Smart Notification Announcer", notifReader) {
                    notifReader = it
                    prefs.notificationReaderEnabled = it
                    if (it && !JarvisRuntimeState.notificationListenerActive.value) {
                        context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    }
                }
                HorizontalDivider(color = p.border.copy(alpha = 0.4f), modifier = Modifier.padding(vertical = 8.dp))
                ToggleLine("YouTube Direct Automation", ytAuto) { ytAuto = it; prefs.youtubeAutomationEnabled = it }
                HorizontalDivider(color = p.border.copy(alpha = 0.4f), modifier = Modifier.padding(vertical = 8.dp))
                ToggleLine("WhatsApp Hands-Free Control", waAuto) { waAuto = it; prefs.whatsappAutomationEnabled = it }
                Spacer(modifier = Modifier.height(10.dp))
                JarvisPillButton(
                    text = "Set JARVIS as Default Digital Assistant",
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    onClick = {
                        try {
                            context.startActivity(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS))
                        } catch (_: Exception) {
                            context.startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
                        }
                    }
                )
            }

            // Why Accessibility Card
            JarvisCard {
                Text(
                    text = "Why does Jarvis need Accessibility Permission?",
                    fontFamily = JarvisSerif,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.textPrimary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Android protects other apps from being controlled. For Jarvis to send WhatsApp messages or open YouTube videos on your command, grant the Jarvis Accessibility Service permission.",
                    fontFamily = JarvisSerif,
                    fontSize = 14.sp,
                    color = p.textSecondary,
                    lineHeight = 20.sp
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text("Quick Steps to Enable:", fontFamily = JarvisSerif, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = p.accent)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "1. Tap 'Open Accessibility Settings' below.\n" +
                        "2. Tap 'Downloaded Apps' or 'Installed Services'.\n" +
                        "3. Tap 'JARVIS'.\n" +
                        "4. Turn the switch ON and tap 'Allow'.",
                    fontFamily = JarvisSerif,
                    fontSize = 14.sp,
                    color = p.textPrimary,
                    lineHeight = 21.sp
                )
                Spacer(modifier = Modifier.height(14.dp))
                Surface(
                    onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
                    shape = CircleShape,
                    color = p.accent,
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("Open Accessibility Settings", fontFamily = JarvisSerif, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                JarvisPillButton(
                    text = "Grant All System Authorizations",
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    onClick = { context.startActivity(Intent(context, PermissionActivity::class.java)) }
                )
            }

            // Voice Commands Catalog
            JarvisSectionHeader("Voice Commands Catalog")
            JarvisCard {
                CommandGroup(
                    "WhatsApp Hands-Free Commands",
                    listOf(
                        "\"Send WhatsApp to Rahul saying I will reach in 10 minutes\"",
                        "\"Call Mom on WhatsApp\"",
                        "\"Make a video call to Priya on WhatsApp\"",
                        "\"Delete last message for everyone\""
                    )
                )
                HorizontalDivider(color = p.border.copy(alpha = 0.45f), modifier = Modifier.padding(vertical = 12.dp))
                CommandGroup(
                    "YouTube & Music Commands",
                    listOf(
                        "\"Play Arijit Singh songs on YouTube\"",
                        "\"Search Iron Man highlights on YouTube\"",
                        "\"Skip YouTube ad\" / \"Like this video\"",
                        "\"Make video fullscreen\""
                    )
                )
                HorizontalDivider(color = p.border.copy(alpha = 0.45f), modifier = Modifier.padding(vertical = 12.dp))
                CommandGroup(
                    "Phone Hardware & Settings",
                    listOf(
                        "\"Turn on flashlight / torch\"",
                        "\"Increase volume to 80%\" / \"Set brightness to 50%\"",
                        "\"Open Instagram\" / \"Open Chrome\""
                    )
                )
                HorizontalDivider(color = p.border.copy(alpha = 0.45f), modifier = Modifier.padding(vertical = 12.dp))
                CommandGroup(
                    "Neural Memory & Daily Life",
                    listOf(
                        "\"Remember that my passport is in the blue bag\"",
                        "\"Where is my passport?\"",
                        "\"What is the weather outside?\""
                    )
                )
            }

            // AI Model Quick Card
            JarvisSectionHeader("AI Model & API")
            JarvisCard {
                Text(
                    text = "Active Model: ${prefs.geminiModel.substringAfterLast("/")}",
                    fontFamily = JarvisSerif,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.textPrimary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Direct ultra-low latency Gemini Live WebSocket streaming using your own encrypted Google AI Studio API key.",
                    fontFamily = JarvisSerif,
                    fontSize = 13.sp,
                    color = p.textSecondary
                )
                Spacer(modifier = Modifier.height(12.dp))
                JarvisPillButton(
                    text = "Manage API Key & Models",
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    onClick = { context.startActivity(Intent(context, ApiConnectionActivity::class.java)) }
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun GuideStep(icon: ImageVector, title: String, desc: String) {
    val p = LocalJarvisPalette.current
    Row(verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(p.cardBgSoft)
                .border(1.dp, p.border, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, null, tint = p.accent, modifier = Modifier.size(20.dp))
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontFamily = JarvisSerif, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
            Spacer(modifier = Modifier.height(4.dp))
            Text(desc, fontFamily = JarvisSerif, fontSize = 13.sp, color = p.textSecondary, lineHeight = 19.sp)
        }
    }
}

@Composable
private fun ToggleLine(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val p = LocalJarvisPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(title, fontFamily = JarvisSerif, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = p.textPrimary)
        JarvisSwitch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun CommandGroup(title: String, bullets: List<String>) {
    val p = LocalJarvisPalette.current
    Text(title, fontFamily = JarvisSerif, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
    Spacer(modifier = Modifier.height(6.dp))
    bullets.forEach { b ->
        Text("• $b", fontFamily = JarvisSerif, fontSize = 13.sp, color = p.textSecondary, lineHeight = 20.sp)
    }
}
