package com.myjarvis.assistant.ui.diagnostics

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Bundle
import android.os.Environment
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myjarvis.assistant.ui.theme.JarvisCard
import com.myjarvis.assistant.ui.theme.JarvisGradientButton
import com.myjarvis.assistant.ui.theme.JarvisSectionHeader
import com.myjarvis.assistant.ui.theme.JarvisSerif
import com.myjarvis.assistant.ui.theme.JarvisSubScaffold
import com.myjarvis.assistant.ui.theme.JarvisTheme
import com.myjarvis.assistant.ui.theme.LocalJarvisPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class LargeFileItem(val file: File, val sizeMb: Double)

class CyberDiagnosticsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            JarvisTheme {
                CyberDiagnosticsScreen(onBack = { finish() })
            }
        }
    }
}

@Composable
private fun CyberDiagnosticsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val p = LocalJarvisPalette.current
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableIntStateOf(0) } // 0=Radar, 1=Sensors, 2=Storage Hunter

    // Live Sensors State
    var magUt by remember { mutableFloatStateOf(0f) }
    var azimuthDeg by remember { mutableFloatStateOf(0f) }
    var tiltX by remember { mutableFloatStateOf(0f) }
    var tiltY by remember { mutableFloatStateOf(0f) }
    var lightLux by remember { mutableFloatStateOf(0f) }

    // Network State
    var speedTestBusy by remember { mutableStateOf(false) }
    var speedTestResult by remember { mutableStateOf("") }

    // Large File Hunter State
    var scanningFiles by remember { mutableStateOf(false) }
    var largeFiles by remember { mutableStateOf<List<LargeFileItem>>(emptyList()) }
    var deleteCandidate by remember { mutableStateOf<LargeFileItem?>(null) }

    DisposableEffect(selectedTab) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val listener = object : SensorEventListener {
            override fun onSensorChanged(ev: SensorEvent?) {
                if (ev == null) return
                when (ev.sensor.type) {
                    Sensor.TYPE_MAGNETIC_FIELD -> {
                        val x = ev.values[0]; val y = ev.values[1]; val z = ev.values[2]
                        magUt = sqrt(x * x + y * y + z * z)
                        azimuthDeg = ((Math.toDegrees(atan2(y.toDouble(), x.toDouble())) + 360.0) % 360.0).toFloat()
                    }
                    Sensor.TYPE_ACCELEROMETER -> {
                        tiltX = ev.values[0]
                        tiltY = ev.values[1]
                    }
                    Sensor.TYPE_LIGHT -> lightLux = ev.values[0]
                }
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        if (selectedTab == 1) {
            sm.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)?.let { sm.registerListener(listener, it, SensorManager.SENSOR_DELAY_UI) }
            sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { sm.registerListener(listener, it, SensorManager.SENSOR_DELAY_UI) }
            sm.getDefaultSensor(Sensor.TYPE_LIGHT)?.let { sm.registerListener(listener, it, SensorManager.SENSOR_DELAY_UI) }
        }
        onDispose { sm.unregisterListener(listener) }
    }

    LaunchedEffect(selectedTab) {
        if (selectedTab == 2 && largeFiles.isEmpty() && !scanningFiles) {
            scanningFiles = true
            largeFiles = scanLargeFiles()
            scanningFiles = false
        }
    }

    if (deleteCandidate != null) {
        val cand = deleteCandidate!!
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            containerColor = p.cardBg,
            title = { Text("Delete Large File?", fontFamily = JarvisSerif, fontWeight = FontWeight.Bold, color = p.textPrimary) },
            text = {
                Text(
                    "Permanently delete '${cand.file.name}' (${"%.1f".format(cand.sizeMb)} MB)?",
                    fontFamily = JarvisSerif, color = p.textSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val ok = cand.file.delete()
                    Toast.makeText(context, if (ok) "Deleted ${cand.file.name}" else "Permission denied by Android storage", Toast.LENGTH_SHORT).show()
                    largeFiles = largeFiles.filterNot { it.file.absolutePath == cand.file.absolutePath }
                    deleteCandidate = null
                }) { Text("Delete", color = p.danger, fontFamily = JarvisSerif, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidate = null }) { Text("Cancel", color = p.textSecondary, fontFamily = JarvisSerif) }
            }
        )
    }

    JarvisSubScaffold(
        title = "Cyber Diagnostics Lab",
        subtitle = "Network Radar • Metal Detector • Storage Hunter",
        onBack = onBack
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            // Mode Switcher Pills
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Net Radar", "Sensor Lab", "Storage Hunter").forEachIndexed { idx, label ->
                    val sel = selectedTab == idx
                    Surface(
                        onClick = { selectedTab = idx },
                        modifier = Modifier.weight(1f).height(44.dp),
                        shape = CircleShape,
                        color = if (sel) p.badgeAccentBg else p.cardBg,
                        border = BorderStroke(1.dp, if (sel) p.accent else p.border)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                label,
                                fontFamily = JarvisSerif,
                                fontSize = 12.sp,
                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                color = if (sel) p.accent else p.textSecondary
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            when (selectedTab) {
                0 -> {
                    // TAB 1: LIVE NETWORK RADAR
                    val netInfo = remember { readNetworkDiagnostics(context) }
                    val inf = rememberInfiniteTransition(label = "radar")
                    val sweepDeg by inf.animateFloat(
                        initialValue = 0f,
                        targetValue = 360f,
                        animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart),
                        label = "sweep"
                    )
                    JarvisSectionHeader("Live Signal & Telemetry Radar")
                    JarvisCard {
                        Box(modifier = Modifier.fillMaxWidth().height(175.dp), contentAlignment = Alignment.Center) {
                            Canvas(modifier = Modifier.size(164.dp)) {
                                val c = Offset(size.width / 2f, size.height / 2f)
                                val r = size.minDimension / 2f
                                listOf(0.33f, 0.66f, 1.0f).forEach { frac ->
                                    drawCircle(p.accent.copy(alpha = 0.35f), r * frac, c, style = Stroke(1.2.dp.toPx()))
                                }
                                val rad = Math.toRadians(sweepDeg.toDouble())
                                drawLine(
                                    color = p.accent,
                                    start = c,
                                    end = Offset(c.x + (cos(rad) * r).toFloat(), c.y + (sin(rad) * r).toFloat()),
                                    strokeWidth = 2.4.dp.toPx()
                                )
                                drawCircle(p.badgeGreenText, 6.dp.toPx(), Offset(c.x + r * 0.38f, c.y - r * 0.25f))
                                drawCircle(p.accent, 4.dp.toPx(), c)
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        netInfo.forEach { (k, v) ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(k, fontFamily = JarvisSerif, fontSize = 13.sp, color = p.textSecondary)
                                Text(v, fontFamily = JarvisSerif, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        JarvisGradientButton(
                            text = if (speedTestBusy) "Measuring Ping & Speed..." else "Run Live Ping & Throughput Test",
                            enabled = !speedTestBusy,
                            onClick = {
                                speedTestBusy = true
                                scope.launch {
                                    speedTestResult = runRealSpeedTest()
                                    speedTestBusy = false
                                }
                            }
                        )
                        if (speedTestResult.isNotBlank()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.NetworkCheck, null, tint = p.badgeGreenText, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(speedTestResult, fontFamily = JarvisSerif, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = p.badgeGreenText)
                            }
                        }
                    }
                }

                1 -> {
                    // TAB 2: SENSOR LAB (METAL DETECTOR + COMPASS + BUBBLE LEVEL + LUX)
                    val metalAlert = magUt > 72f
                    JarvisSectionHeader("Magnetometer Metal Detector & Compass")
                    JarvisCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Explore, null, tint = if (metalAlert) p.danger else p.accent, modifier = Modifier.size(26.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "${"%.1f".format(magUt)} µT",
                                    fontFamily = JarvisSerif,
                                    fontSize = 28.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (metalAlert) p.danger else p.textPrimary
                                )
                                Text(
                                    if (metalAlert) "⚠️ STRONG METAL / MAGNET DETECTED!" else "Normal Earth magnetic field (25–65 µT)",
                                    fontFamily = JarvisSerif,
                                    fontSize = 12.sp,
                                    color = if (metalAlert) p.danger else p.textSecondary
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            "Compass Heading: ${"%.0f".format(azimuthDeg)}°  •  Ambient Light: ${"%.0f".format(lightLux)} lux",
                            fontFamily = JarvisSerif,
                            fontSize = 13.sp,
                            color = p.textPrimary
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    JarvisSectionHeader("Gyroscope / Accelerometer Bubble Level")
                    JarvisCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Sensors, null, tint = p.accent, modifier = Modifier.size(22.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                "Tilt X: ${"%.1f".format(tiltX)}  •  Tilt Y: ${"%.1f".format(tiltY)}",
                                fontFamily = JarvisSerif,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = p.textPrimary
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Box(modifier = Modifier.fillMaxWidth().height(130.dp), contentAlignment = Alignment.Center) {
                            Canvas(modifier = Modifier.size(120.dp)) {
                                val c = Offset(size.width / 2f, size.height / 2f)
                                val r = size.minDimension / 2f
                                drawCircle(p.border, r, c, style = Stroke(2.dp.toPx()))
                                drawCircle(p.accent.copy(alpha = 0.4f), r * 0.28f, c, style = Stroke(1.2.dp.toPx()))
                                val bx = (c.x - (tiltX / 10f).coerceIn(-1f, 1f) * (r - 16.dp.toPx()))
                                val by = (c.y + (tiltY / 10f).coerceIn(-1f, 1f) * (r - 16.dp.toPx()))
                                val leveled = kotlin.math.abs(tiltX) < 0.7f && kotlin.math.abs(tiltY) < 0.7f
                                drawCircle(if (leveled) p.badgeGreenText else p.accent, 14.dp.toPx(), Offset(bx, by))
                            }
                        }
                    }
                }

                else -> {
                    // TAB 3: LARGE FILE STORAGE HUNTER (≥ 50 MB)
                    JarvisSectionHeader("Large Files (≥ 50 MB)")
                    JarvisCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                if (scanningFiles) "Scanning /sdcard..." else "Found ${largeFiles.size} large file(s)",
                                fontFamily = JarvisSerif,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = p.textPrimary
                            )
                            if (scanningFiles) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = p.accent)
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        if (!scanningFiles && largeFiles.isEmpty()) {
                            Text(
                                "No files larger than 50 MB visible (or grant storage access). Your storage is looking clean!",
                                fontFamily = JarvisSerif,
                                fontSize = 13.sp,
                                color = p.textSecondary
                            )
                        } else {
                            largeFiles.forEach { item ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.Folder, null, tint = p.accent, modifier = Modifier.size(22.dp))
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(item.file.name, fontFamily = JarvisSerif, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = p.textPrimary, maxLines = 1)
                                        Text(
                                            "${"%.1f".format(item.sizeMb)} MB • ${item.file.parentFile?.name ?: "sdcard"}",
                                            fontFamily = JarvisSerif,
                                            fontSize = 12.sp,
                                            color = p.textSecondary
                                        )
                                    }
                                    IconButton(onClick = { deleteCandidate = item }) {
                                        Icon(Icons.Rounded.Delete, "Delete", tint = p.danger, modifier = Modifier.size(20.dp))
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

@Suppress("DEPRECATION")
private fun readNetworkDiagnostics(context: Context): List<Pair<String, String>> {
    val rows = mutableListOf<Pair<String, String>>()
    try {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork)
        val transport = when {
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true -> "Wi-Fi"
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true -> "Cellular (4G/5G)"
            else -> "Offline"
        }
        rows.add("Transport" to transport)
        rows.add("Downstream Cap" to "${(caps?.linkDownstreamBandwidthKbps ?: 0) / 1000} Mbps")
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val wi = wm.connectionInfo
        if (wi != null && wi.networkId != -1) {
            rows.add("Wi-Fi SSID" to wi.ssid.orEmpty().trim('"'))
            rows.add("Signal RSSI" to "${wi.rssi} dBm")
            rows.add("Link Speed" to "${wi.linkSpeed} Mbps (${wi.frequency} MHz)")
            rows.add("Local IP" to Formatter.formatIpAddress(wi.ipAddress))
        }
    } catch (_: Exception) {
        rows.add("Status" to "Unable to query full Wi-Fi info")
    }
    return rows
}

private suspend fun runRealSpeedTest(): String = withContext(Dispatchers.IO) {
    try {
        val http = OkHttpClient.Builder().callTimeout(10, TimeUnit.SECONDS).build()
        val t0 = System.currentTimeMillis()
        http.newCall(Request.Builder().url("https://www.google.com/generate_204").get().build()).execute().use {}
        val pingMs = (System.currentTimeMillis() - t0).coerceAtLeast(1L)

        val d0 = System.currentTimeMillis()
        var bytes = 0L
        http.newCall(Request.Builder().url("https://speed.cloudflare.com/__down?bytes=1500000").get().build()).execute().use { resp ->
            bytes = resp.body?.bytes()?.size?.toLong() ?: 0L
        }
        val dtSec = ((System.currentTimeMillis() - d0).coerceAtLeast(100L)) / 1000.0
        val mbps = (bytes * 8.0) / (dtSec * 1_000_000.0)
        "Ping: ${pingMs} ms  •  Download: ${"%.1f".format(mbps)} Mbps"
    } catch (e: Exception) {
        "Speed test failed: ${e.message}"
    }
}

private suspend fun scanLargeFiles(): List<LargeFileItem> = withContext(Dispatchers.IO) {
    val found = mutableListOf<LargeFileItem>()
    val root = Environment.getExternalStorageDirectory() ?: return@withContext emptyList()
    val threshold = 50L * 1024L * 1024L
    fun walk(dir: File, depth: Int) {
        if (depth > 5 || found.size >= 40) return
        val children = dir.listFiles() ?: return
        for (f in children) {
            if (f.name.startsWith(".") || f.name == "Android") continue
            if (f.isDirectory) {
                walk(f, depth + 1)
            } else if (f.length() >= threshold) {
                found.add(LargeFileItem(f, f.length() / (1024.0 * 1024.0)))
            }
        }
    }
    try { walk(root, 0) } catch (_: Exception) {}
    found.sortedByDescending { it.sizeMb }.take(25)
}
