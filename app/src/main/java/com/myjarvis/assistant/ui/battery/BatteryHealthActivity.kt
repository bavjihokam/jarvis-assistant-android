package com.myjarvis.assistant.ui.battery

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myjarvis.assistant.JarvisApp
import com.myjarvis.assistant.automation.BatteryGuardianMonitor
import com.myjarvis.assistant.ui.theme.JarvisCard
import com.myjarvis.assistant.ui.theme.JarvisGradientButton
import com.myjarvis.assistant.ui.theme.JarvisSerif
import com.myjarvis.assistant.ui.theme.JarvisSubScaffold
import com.myjarvis.assistant.ui.theme.JarvisSwitch
import com.myjarvis.assistant.ui.theme.JarvisTheme
import com.myjarvis.assistant.ui.theme.LocalJarvisPalette
import java.util.Locale

class BatteryHealthActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            JarvisTheme {
                BatteryHealthScreen(onBack = { finish() })
            }
        }
    }
}

@Composable
private fun BatteryHealthScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = JarvisApp.instance.prefs
    val p = LocalJarvisPalette.current

    var snapshot by remember { mutableStateOf(BatteryGuardianMonitor.readSnapshot(context)) }
    var guardianEnabled by remember { mutableStateOf(prefs.batteryGuardianEnabled) }
    var chargeLimit by remember { mutableIntStateOf(prefs.batteryChargeLimitPct) }
    var lowLimit by remember { mutableIntStateOf(prefs.batteryLowAlertPct) }

    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    DisposableEffect(Unit) {
        val engine = TextToSpeech(context.applicationContext) { st ->
            if (st == TextToSpeech.SUCCESS) tts?.language = Locale.getDefault()
        }
        tts = engine

        val rx = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                snapshot = BatteryGuardianMonitor.readSnapshot(c)
            }
        }
        context.registerReceiver(rx, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        onDispose {
            try { context.unregisterReceiver(rx) } catch (_: Exception) {}
            try { engine.stop(); engine.shutdown() } catch (_: Exception) {}
        }
    }

    val battColor = when {
        snapshot.tempCelsius >= 43f -> Color(0xFFEF4444)
        snapshot.isCharging -> p.badgeGreenText
        snapshot.batteryPct <= lowLimit -> Color(0xFFF59E0B)
        else -> p.accent
    }

    JarvisSubScaffold(
        title = "Battery & Device Health",
        subtitle = "Live Thermals • Charge Limit Guardian • RAM & Storage",
        onBack = onBack
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Circular Battery Gauge + Live Telemetry
            JarvisCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Box(modifier = Modifier.size(134.dp), contentAlignment = Alignment.Center) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val sw = 12.dp.toPx()
                            val pad = sw / 2f + 4.dp.toPx()
                            val sz = Size(size.width - pad * 2, size.height - pad * 2)
                            drawArc(
                                color = p.border.copy(alpha = 0.35f),
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                topLeft = Offset(pad, pad),
                                size = sz,
                                style = Stroke(width = sw, cap = StrokeCap.Round)
                            )
                            drawArc(
                                color = battColor,
                                startAngle = -90f,
                                sweepAngle = 360f * (snapshot.batteryPct / 100f).coerceIn(0f, 1f),
                                useCenter = false,
                                topLeft = Offset(pad, pad),
                                size = sz,
                                style = Stroke(width = sw, cap = StrokeCap.Round)
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                "${snapshot.batteryPct}%",
                                fontFamily = JarvisSerif,
                                fontSize = 30.sp,
                                fontWeight = FontWeight.Bold,
                                color = p.textPrimary
                            )
                            Text(
                                if (snapshot.isCharging) "CHARGING" else "BATTERY",
                                fontFamily = JarvisSerif,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = battColor
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(snapshot.chargeSource, fontFamily = JarvisSerif, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                        Text("Temp: ${"%.1f".format(snapshot.tempCelsius)}°C", fontFamily = JarvisSerif, fontSize = 13.sp, color = if (snapshot.tempCelsius >= 42f) Color(0xFFEF4444) else p.textSecondary)
                        Text("Voltage: ${"%.2f".format(snapshot.voltageVolts)} V", fontFamily = JarvisSerif, fontSize = 13.sp, color = p.textSecondary)
                        Text("Current: ${snapshot.currentMa} mA", fontFamily = JarvisSerif, fontSize = 13.sp, color = p.textSecondary)
                        Text("Health: ${snapshot.batteryHealth} • ${snapshot.technology}", fontFamily = JarvisSerif, fontSize = 12.sp, color = p.badgeGreenText, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Charge Limit Guardian Settings Card
            JarvisCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Charge Limit Guardian", fontFamily = JarvisSerif, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                        Text("Notifies & speaks when target charge % is reached", fontFamily = JarvisSerif, fontSize = 12.sp, color = p.textSecondary)
                    }
                    JarvisSwitch(checked = guardianEnabled) {
                        guardianEnabled = it
                        prefs.batteryGuardianEnabled = it
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Unplug Charger Alert", fontFamily = JarvisSerif, fontSize = 13.sp, color = p.textPrimary)
                    Text("$chargeLimit%", fontFamily = JarvisSerif, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = p.accent)
                }
                Slider(
                    value = chargeLimit.toFloat(),
                    onValueChange = {
                        chargeLimit = it.toInt()
                        prefs.batteryChargeLimitPct = chargeLimit
                    },
                    valueRange = 75f..100f,
                    steps = 4,
                    colors = SliderDefaults.colors(thumbColor = p.accent, activeTrackColor = p.accent)
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Low Battery Alert", fontFamily = JarvisSerif, fontSize = 13.sp, color = p.textPrimary)
                    Text("$lowLimit%", fontFamily = JarvisSerif, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFFF59E0B))
                }
                Slider(
                    value = lowLimit.toFloat(),
                    onValueChange = {
                        lowLimit = it.toInt()
                        prefs.batteryLowAlertPct = lowLimit
                    },
                    valueRange = 10f..35f,
                    steps = 4,
                    colors = SliderDefaults.colors(thumbColor = Color(0xFFF59E0B), activeTrackColor = Color(0xFFF59E0B))
                )
            }

            // RAM, Storage & Network Diagnostics Card
            JarvisCard {
                Text("SYSTEM DIAGNOSTICS", fontFamily = JarvisSerif, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = p.accent)
                Spacer(modifier = Modifier.height(10.dp))

                val ramFrac = if (snapshot.ramTotalGb > 0) (snapshot.ramUsedGb / snapshot.ramTotalGb).toFloat().coerceIn(0f, 1f) else 0f
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("RAM Memory", fontFamily = JarvisSerif, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                    Text("${"%.1f".format(snapshot.ramUsedGb)} / ${"%.1f".format(snapshot.ramTotalGb)} GB", fontFamily = JarvisSerif, fontSize = 13.sp, color = p.textSecondary)
                }
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { ramFrac },
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
                    color = p.accent,
                    trackColor = p.border.copy(alpha = 0.35f)
                )

                Spacer(modifier = Modifier.height(14.dp))
                val usedStorage = (snapshot.storageTotalGb - snapshot.storageFreeGb).coerceAtLeast(0.0)
                val storFrac = if (snapshot.storageTotalGb > 0) (usedStorage / snapshot.storageTotalGb).toFloat().coerceIn(0f, 1f) else 0f
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Internal Storage", fontFamily = JarvisSerif, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                    Text("${"%.1f".format(snapshot.storageFreeGb)} GB free / ${"%.1f".format(snapshot.storageTotalGb)} GB", fontFamily = JarvisSerif, fontSize = 13.sp, color = p.textSecondary)
                }
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { storFrac },
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
                    color = p.badgeGreenText,
                    trackColor = p.border.copy(alpha = 0.35f)
                )

                Spacer(modifier = Modifier.height(14.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Network Status", fontFamily = JarvisSerif, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                    Text(snapshot.networkLabel, fontFamily = JarvisSerif, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = p.accent)
                }
            }

            JarvisGradientButton(
                text = "Speak Full System Health Report",
                onClick = {
                    val report = BatteryGuardianMonitor.buildVoiceHealthSummary(context)
                    tts?.speak(report, TextToSpeech.QUEUE_FLUSH, null, "health_report")
                }
            )
            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}
