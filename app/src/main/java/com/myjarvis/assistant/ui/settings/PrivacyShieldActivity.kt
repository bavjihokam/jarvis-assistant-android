package com.myjarvis.assistant.ui.settings

import android.os.Bundle
import android.widget.Toast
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myjarvis.assistant.JarvisApp
import com.myjarvis.assistant.ui.theme.JarvisCard
import com.myjarvis.assistant.ui.theme.JarvisPillButton
import com.myjarvis.assistant.ui.theme.JarvisSectionHeader
import com.myjarvis.assistant.ui.theme.JarvisSerif
import com.myjarvis.assistant.ui.theme.JarvisSubScaffold
import com.myjarvis.assistant.ui.theme.JarvisSwitch
import com.myjarvis.assistant.ui.theme.JarvisTheme
import com.myjarvis.assistant.ui.theme.JarvisWordmark
import com.myjarvis.assistant.ui.theme.LocalJarvisPalette

class PrivacyShieldActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            JarvisTheme {
                PrivacyDataShieldScreen(onBack = { finish() })
            }
        }
    }
}

@Composable
private fun PrivacyDataShieldScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = JarvisApp.instance.prefs
    val p = LocalJarvisPalette.current

    var shieldEnabled by remember { mutableStateOf(prefs.privacyShieldEnabled) }
    var pauseBanking by remember { mutableStateOf(prefs.pauseScreenShareOnBanking) }
    var otpDetect by remember { mutableStateOf(prefs.otpAutoDetectEnabled) }
    var confirmWipe by remember { mutableStateOf(false) }

    if (confirmWipe) {
        AlertDialog(
            onDismissRequest = { confirmWipe = false },
            containerColor = p.cardBg,
            shape = RoundedCornerShape(24.dp),
            title = { Text("Wipe All Local Data?", fontFamily = JarvisSerif, fontWeight = FontWeight.Bold, color = p.textPrimary) },
            text = {
                Text(
                    "Clears your Gemini API key, enrolled owner voiceprint, neural memories, chat history, and settings from this device.",
                    fontFamily = JarvisSerif,
                    color = p.textSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    prefs.clearAllSettings()
                    JarvisApp.instance.memoryDb.clearMemories()
                    JarvisApp.instance.memoryDb.clearChatHistory()
                    confirmWipe = false
                    Toast.makeText(context, "All local data wiped", Toast.LENGTH_SHORT).show()
                    onBack()
                }) { Text("Wipe Everything", fontFamily = JarvisSerif, color = p.danger, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { confirmWipe = false }) {
                    Text("Cancel", fontFamily = JarvisSerif, color = p.textSecondary)
                }
            }
        )
    }

    JarvisSubScaffold(
        title = "Privacy & Data Shield",
        subtitle = "Zero-Backend • 100% On-Device Security",
        onBack = onBack
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Hero Identity Card
            JarvisCard {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    JarvisWordmark(fontSizeSp = 38)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "System Authorized Jarvis",
                        fontFamily = JarvisSerif,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.textPrimary
                    )
                    Text(
                        text = "Neural Assistant Architecture",
                        fontFamily = JarvisSerif,
                        fontSize = 13.sp,
                        color = p.accent
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        shape = CircleShape,
                        color = p.cardBg,
                        border = BorderStroke(1.dp, p.border)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(p.badgeGreenText)
                            )
                            Text(
                                text = "100% PRIVATE • ZERO TRACKING",
                                fontFamily = JarvisSerif,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp,
                                color = p.badgeGreenText
                            )
                        }
                    }
                }
            }

            // Data Ownership Card
            JarvisSectionHeader("Data Ownership & Storage")
            JarvisCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(p.cardBgSoft)
                            .border(1.dp, p.border, RoundedCornerShape(16.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.VerifiedUser, null, tint = p.accent, modifier = Modifier.size(24.dp))
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column {
                        Text("Your data is on your mobile.", fontFamily = JarvisSerif, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                        Text("Zero external server databases", fontFamily = JarvisSerif, fontSize = 13.sp, color = p.textSecondary)
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "In this app there is no backend, nothing. Everything runs totally locally on your mobile and connects directly to Gemini Live for your conversation. No accounts, no sign-ups, no trackers.",
                    fontFamily = JarvisSerif,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = p.textPrimary,
                    lineHeight = 21.sp
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "• No Sign-Up, No Accounts, No Trackers\n" +
                        "• Voice Biometrics run 100% locally on-device\n" +
                        "• Direct encrypted TLS 1.3 socket to Gemini Live",
                    fontFamily = JarvisSerif,
                    fontSize = 13.sp,
                    color = p.textSecondary,
                    lineHeight = 21.sp
                )
            }

            // Active Shield Controls
            JarvisSectionHeader("Active Shield Controls")
            JarvisCard {
                ShieldSwitchRow(
                    "Privacy Shield Master Guard",
                    "Protects sensitive apps from live Screen Share capture.",
                    shieldEnabled
                ) { shieldEnabled = it; prefs.privacyShieldEnabled = it }
                HorizontalDivider(color = p.border.copy(alpha = 0.4f), modifier = Modifier.padding(vertical = 10.dp))
                ShieldSwitchRow(
                    "Auto-Pause on Banking & UPI",
                    "Pauses frames when GPay, PhonePe, Paytm, Bank or Authenticator apps open.",
                    pauseBanking
                ) { pauseBanking = it; prefs.pauseScreenShareOnBanking = it }
                HorizontalDivider(color = p.border.copy(alpha = 0.4f), modifier = Modifier.padding(vertical = 10.dp))
                ShieldSwitchRow(
                    "OTP Notification Assist (Optional)",
                    "Off by default. Detects incoming OTP codes only if you turn this on.",
                    otpDetect
                ) { otpDetect = it; prefs.otpAutoDetectEnabled = it }
            }

            JarvisPillButton(
                text = "Wipe All Local Data & Reset",
                color = p.danger,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                onClick = { confirmWipe = true }
            )
            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@Composable
private fun ShieldSwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val p = LocalJarvisPalette.current
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontFamily = JarvisSerif, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
            Text(subtitle, fontFamily = JarvisSerif, fontSize = 12.sp, color = p.textSecondary, lineHeight = 17.sp)
        }
        Spacer(modifier = Modifier.width(10.dp))
        JarvisSwitch(checked = checked, onCheckedChange = onChange)
    }
}
