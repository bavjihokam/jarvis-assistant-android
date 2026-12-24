package com.myjarvis.assistant.ui.sensors

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.material.icons.rounded.PhonelinkLock
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.myjarvis.assistant.JarvisApp
import com.myjarvis.assistant.automation.SensorGestureGuardian
import com.myjarvis.assistant.background.JarvisConversationService
import com.myjarvis.assistant.ui.theme.JarvisCard
import com.myjarvis.assistant.ui.theme.JarvisGradientButton
import com.myjarvis.assistant.ui.theme.JarvisSectionHeader
import com.myjarvis.assistant.ui.theme.JarvisSerif
import com.myjarvis.assistant.ui.theme.JarvisSettingsRow
import com.myjarvis.assistant.ui.theme.JarvisSubScaffold
import com.myjarvis.assistant.ui.theme.JarvisSwitch
import com.myjarvis.assistant.ui.theme.JarvisTheme
import com.myjarvis.assistant.ui.theme.LocalJarvisPalette

class SensorGuardianActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            JarvisTheme {
                SensorGuardianScreen(onBack = { finish() })
            }
        }
    }
}

@Composable
private fun SensorGuardianScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = JarvisApp.instance.prefs
    val p = LocalJarvisPalette.current

    var hudOn by remember { mutableStateOf(prefs.telemetryHudEnabled) }
    var shakeOn by remember { mutableStateOf(prefs.shakeWakeEnabled) }
    var waveOn by remember { mutableStateOf(prefs.proximityWaveEnabled) }
    var flipOn by remember { mutableStateOf(prefs.flipSilenceEnabled) }
    var antiTheftOn by remember { mutableStateOf(prefs.antiTheftArmed) }
    var callerGuardOn by remember { mutableStateOf(prefs.callerGuardianEnabled) }
    var galleryTick by remember { mutableIntStateOf(0) }

    val alarmTriggered by SensorGestureGuardian.isAlarmTriggered.collectAsState()
    val lastEvent by SensorGestureGuardian.lastIntruderEvent.collectAsState()

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        Toast.makeText(context, "Permissions updated", Toast.LENGTH_SHORT).show()
    }

    val photos = remember(galleryTick, alarmTriggered) {
        SensorGestureGuardian.getIntruderPhotos(context)
    }

    JarvisSubScaffold(
        title = "HUD, Gestures & Shield",
        subtitle = "Telemetry Pill, Air Gestures, Anti-Theft & Caller AI",
        onBack = onBack
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            if (alarmTriggered) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = p.danger.copy(alpha = 0.16f),
                    border = BorderStroke(1.5.dp, p.danger),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            "🚨 ANTI-THEFT ALARM ACTIVE",
                            fontFamily = JarvisSerif,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.danger
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            lastEvent ?: "Security breach detected!",
                            fontFamily = JarvisSerif,
                            fontSize = 13.sp,
                            color = p.textPrimary
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Surface(
                            onClick = {
                                SensorGestureGuardian.disarmAlarm(context)
                                antiTheftOn = false
                                JarvisConversationService.sendAction(context, JarvisConversationService.ACTION_REFRESH_SENSORS)
                                galleryTick++
                            },
                            shape = CircleShape,
                            color = p.danger,
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    "DISARM & STOP SIREN",
                                    fontFamily = JarvisSerif,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
            }

            // 1. Iron-Man Live Telemetry HUD
            JarvisSectionHeader("Iron-Man Live Telemetry HUD")
            JarvisCard(padding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                JarvisSettingsRow(
                    icon = Icons.Rounded.Dashboard,
                    title = "Floating Sci-Fi Telemetry HUD",
                    subtitle = "Live Net Speed (KB/s–MB/s), RAM %, Temp °C & Voice Waveform over any app",
                    badge = if (hudOn) "LIVE" else null,
                    badgeGreen = true,
                    showDivider = false,
                    trailing = {
                        JarvisSwitch(checked = hudOn) { enabled ->
                            if (enabled && !Settings.canDrawOverlays(context)) {
                                Toast.makeText(context, "Allow 'Display over other apps' first", Toast.LENGTH_SHORT).show()
                                context.startActivity(
                                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                                )
                                return@JarvisSwitch
                            }
                            hudOn = enabled
                            prefs.telemetryHudEnabled = enabled
                            JarvisConversationService.sendAction(context, JarvisConversationService.ACTION_REFRESH_TELEMETRY_HUD)
                        }
                    }
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
            // 2. Hands-Free Air Gestures & Motion Controls
            JarvisSectionHeader("Air Gestures & Motion Controls")
            JarvisCard(padding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                JarvisSettingsRow(
                    icon = Icons.Rounded.Vibration,
                    title = "Double-Shake to Wake JARVIS",
                    subtitle = "Shake phone twice quickly to start live voice listening anywhere",
                    trailing = {
                        JarvisSwitch(checked = shakeOn) {
                            shakeOn = it
                            prefs.shakeWakeEnabled = it
                            JarvisConversationService.sendAction(context, JarvisConversationService.ACTION_REFRESH_SENSORS)
                        }
                    }
                )
                JarvisSettingsRow(
                    icon = Icons.Rounded.PanTool,
                    title = "Proximity Hand Wave",
                    subtitle = "Wave hand over top sensor to answer call or toggle JARVIS mic",
                    trailing = {
                        JarvisSwitch(checked = waveOn) {
                            waveOn = it
                            prefs.proximityWaveEnabled = it
                            JarvisConversationService.sendAction(context, JarvisConversationService.ACTION_REFRESH_SENSORS)
                        }
                    }
                )
                JarvisSettingsRow(
                    icon = Icons.Rounded.ScreenRotation,
                    title = "Flip Face-Down to Silence",
                    subtitle = "Place phone face-down on table for instant Vibrate + JARVIS standby",
                    showDivider = false,
                    trailing = {
                        JarvisSwitch(checked = flipOn) {
                            flipOn = it
                            prefs.flipSilenceEnabled = it
                            JarvisConversationService.sendAction(context, JarvisConversationService.ACTION_REFRESH_SENSORS)
                        }
                    }
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
            // 3. Smart Caller Intelligence & Post-Call Assistant
            JarvisSectionHeader("Smart Caller Intelligence")
            JarvisCard(padding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                JarvisSettingsRow(
                    icon = Icons.Rounded.Call,
                    title = "Caller Briefing & Post-Call Assistant",
                    subtitle = "Shows Memory Core notes on incoming calls + 1-tap follow-up reminder after call ends",
                    showDivider = false,
                    trailing = {
                        JarvisSwitch(checked = callerGuardOn) { enabled ->
                            if (enabled && ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) {
                                permLauncher.launch(arrayOf(Manifest.permission.READ_PHONE_STATE, Manifest.permission.READ_CONTACTS))
                            }
                            callerGuardOn = enabled
                            prefs.callerGuardianEnabled = enabled
                        }
                    }
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
            // 4. Anti-Theft Pocket & Charger Intruder Shield
            JarvisSectionHeader("Anti-Theft & Intruder Shield")
            JarvisCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Security, null, tint = if (antiTheftOn) p.danger else p.accent, modifier = Modifier.size(24.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            if (antiTheftOn) "GUARD ARMED" else "Anti-Theft Pocket & Charger Guard",
                            fontFamily = JarvisSerif,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (antiTheftOn) p.danger else p.textPrimary
                        )
                        Text(
                            "Triggers siren, flash strobe & silent front-camera selfie if charger unplugged or phone snatched.",
                            fontFamily = JarvisSerif,
                            fontSize = 12.sp,
                            color = p.textSecondary
                        )
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                if (antiTheftOn) {
                    Surface(
                        onClick = {
                            SensorGestureGuardian.disarmAlarm(context)
                            antiTheftOn = false
                            JarvisConversationService.sendAction(context, JarvisConversationService.ACTION_REFRESH_SENSORS)
                            Toast.makeText(context, "Anti-Theft Guard Disarmed", Toast.LENGTH_SHORT).show()
                        },
                        shape = CircleShape,
                        color = p.danger,
                        modifier = Modifier.fillMaxWidth().height(50.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                            Icon(Icons.Rounded.PhonelinkLock, null, tint = Color.White, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Disarm Anti-Theft Guard", fontFamily = JarvisSerif, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                } else {
                    JarvisGradientButton(
                        text = "Arm Anti-Theft Guard Now",
                        onClick = {
                            if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                                permLauncher.launch(arrayOf(Manifest.permission.CAMERA))
                            }
                            antiTheftOn = true
                            prefs.antiTheftArmed = true
                            JarvisConversationService.sendAction(context, JarvisConversationService.ACTION_REFRESH_SENSORS)
                            Toast.makeText(context, "Anti-Theft Guard ARMED!", Toast.LENGTH_SHORT).show()
                        }
                    )
                }

                if (photos.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        "Captured Intruder Snapshots (${photos.size})",
                        fontFamily = JarvisSerif,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.textPrimary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(photos) { file ->
                            val bmp = remember(file.absolutePath) { BitmapFactory.decodeFile(file.absolutePath) }
                            if (bmp != null) {
                                Box(
                                    modifier = Modifier
                                        .size(110.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(p.cardBgSoft)
                                ) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "Intruder",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    IconButton(
                                        onClick = { file.delete(); galleryTick++ },
                                        modifier = Modifier.align(Alignment.TopEnd).size(30.dp)
                                    ) {
                                        Icon(Icons.Rounded.Delete, "Delete", tint = Color.White, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
