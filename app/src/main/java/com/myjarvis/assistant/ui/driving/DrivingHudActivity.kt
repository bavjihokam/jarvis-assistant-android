package com.myjarvis.assistant.ui.driving

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Reply
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.myjarvis.assistant.JarvisApp
import com.myjarvis.assistant.automation.JarvisNotificationListenerService
import com.myjarvis.assistant.automation.LocalFastPathRouter
import com.myjarvis.assistant.background.JarvisConversationService
import com.myjarvis.assistant.core.JarvisRuntimeState
import com.myjarvis.assistant.data.model.ConversationState
import com.myjarvis.assistant.ui.theme.JarvisSerif
import com.myjarvis.assistant.ui.theme.JarvisTheme
import java.net.URLEncoder
import java.util.Locale

class DrivingHudActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            JarvisTheme {
                DrivingHudScreen(onBack = { finish() })
            }
        }
    }
}

@Composable
private fun DrivingHudScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = JarvisApp.instance.prefs
    val state by JarvisRuntimeState.state.collectAsState()

    var speedKmh by remember { mutableFloatStateOf(0f) }
    var gpsStatus by remember { mutableStateOf("GPS Standby") }
    var showEditPlaces by remember { mutableStateOf(false) }
    var homeAddr by remember { mutableStateOf(prefs.drivingHomeAddress) }
    var workAddr by remember { mutableStateOf(prefs.drivingWorkAddress) }
    var autoReply by remember { mutableStateOf(prefs.drivingAutoReplyText) }

    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    DisposableEffect(Unit) {
        val engine = TextToSpeech(context.applicationContext) { st ->
            if (st == TextToSpeech.SUCCESS) tts?.language = Locale.getDefault()
        }
        tts = engine

        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val hasLoc = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                speedKmh = (location.speed * 3.6f).coerceIn(0f, 240f)
                gpsStatus = "GPS Locked • ±${location.accuracy.toInt()}m"
            }
            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        }
        if (hasLoc) {
            try {
                if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                    lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1200L, 1f, listener)
                    gpsStatus = "Searching GPS..."
                } else {
                    gpsStatus = "Enable GPS for live speed"
                }
            } catch (_: Exception) {
                gpsStatus = "GPS unavailable"
            }
        } else {
            gpsStatus = "Grant Location permission"
        }

        onDispose {
            try { lm.removeUpdates(listener) } catch (_: Exception) {}
            try { engine.stop(); engine.shutdown() } catch (_: Exception) {}
        }
    }

    fun navigateTo(dest: String, label: String) {
        if (dest.isBlank()) {
            showEditPlaces = true
            Toast.makeText(context, "Set your $label address first", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val uri = Uri.parse("google.navigation:q=${URLEncoder.encode(dest, "UTF-8")}")
            val i = Intent(Intent.ACTION_VIEW, uri).apply {
                setPackage("com.google.android.apps.maps")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(i)
        } catch (_: Exception) {
            val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/dir/?api=1&destination=${URLEncoder.encode(dest, "UTF-8")}"))
            context.startActivity(web)
        }
    }

    val hudBg = Color(0xFF070B12)
    val hudCard = Color(0xFF111827)
    val hudBorder = Color(0xFF243247)
    val cyan = Color(0xFF00E5FF)
    val amber = Color(0xFFF59E0B)
    val lastNotif = JarvisNotificationListenerService.lastIncoming

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(hudBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Top HUD Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Surface(
                onClick = onBack,
                shape = CircleShape,
                color = hudCard,
                border = BorderStroke(1.dp, hudBorder),
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.ArrowBack, "Back", tint = Color.White)
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.DirectionsCar, null, tint = cyan, modifier = Modifier.size(20.dp))
                    Text("DRIVING HUD", fontFamily = JarvisSerif, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White, letterSpacing = 1.5.sp)
                }
                Text(gpsStatus, fontFamily = JarvisSerif, fontSize = 12.sp, color = cyan.copy(alpha = 0.8f))
            }
            Surface(
                onClick = { showEditPlaces = true },
                shape = CircleShape,
                color = hudCard,
                border = BorderStroke(1.dp, hudBorder),
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Edit, "Edit Addresses", tint = Color.White)
                }
            }
        }

        // Speedometer Gauge + Giant Mic Side-by-Side
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Circular Speedometer
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = hudCard,
                border = BorderStroke(1.dp, hudBorder),
                modifier = Modifier.weight(1f).height(186.dp)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(10.dp)) {
                    Canvas(modifier = Modifier.size(152.dp)) {
                        val sw = 12.dp.toPx()
                        val pad = sw / 2f + 4.dp.toPx()
                        val sz = Size(size.width - pad * 2, size.height - pad * 2)
                        drawArc(
                            color = Color(0xFF1F2A3E),
                            startAngle = 140f,
                            sweepAngle = 260f,
                            useCenter = false,
                            topLeft = Offset(pad, pad),
                            size = sz,
                            style = Stroke(width = sw, cap = StrokeCap.Round)
                        )
                        val frac = (speedKmh / 140f).coerceIn(0f, 1f)
                        drawArc(
                            color = if (speedKmh > 80f) amber else cyan,
                            startAngle = 140f,
                            sweepAngle = 260f * frac,
                            useCenter = false,
                            topLeft = Offset(pad, pad),
                            size = sz,
                            style = Stroke(width = sw, cap = StrokeCap.Round)
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "${speedKmh.toInt()}",
                            fontFamily = JarvisSerif,
                            fontSize = 44.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = "KM/H",
                            fontFamily = JarvisSerif,
                            fontSize = 12.sp,
                            letterSpacing = 1.5.sp,
                            color = cyan
                        )
                    }
                }
            }

            // Giant Hands-Free Voice Mic Orb
            Surface(
                onClick = {
                    if (state == ConversationState.OFF) {
                        JarvisConversationService.sendAction(context, JarvisConversationService.ACTION_START_CONVERSATION)
                    } else {
                        JarvisConversationService.sendAction(context, JarvisConversationService.ACTION_STOP_ALL)
                    }
                },
                shape = RoundedCornerShape(26.dp),
                color = hudCard,
                border = BorderStroke(1.5.dp, if (state != ConversationState.OFF) cyan else hudBorder),
                modifier = Modifier.weight(1f).height(186.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(86.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    if (state != ConversationState.OFF) listOf(Color(0xFF06B6D4), Color(0xFF7C3AED))
                                    else listOf(Color(0xFF1E293B), Color(0xFF334155))
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Mic, "Voice", tint = Color.White, modifier = Modifier.size(42.dp))
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = if (state == ConversationState.OFF) "TAP TO TALK" else state.badgeText,
                        fontFamily = JarvisSerif,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (state != ConversationState.OFF) cyan else Color.White
                    )
                }
            }
        }

        // Giant Offline Media Control Deck
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = hudCard,
            border = BorderStroke(1.dp, hudBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("OFFLINE MEDIA DECK", fontFamily = JarvisSerif, fontSize = 11.sp, letterSpacing = 1.2.sp, color = Color(0xFF94A3B8))
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        onClick = { LocalFastPathRouter.dispatchMediaKey(context, KeyEvent.KEYCODE_MEDIA_PREVIOUS) },
                        shape = CircleShape,
                        color = Color(0xFF1E293B),
                        modifier = Modifier.size(68.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.SkipPrevious, "Prev", tint = Color.White, modifier = Modifier.size(34.dp))
                        }
                    }
                    Surface(
                        onClick = { LocalFastPathRouter.dispatchMediaKey(context, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) },
                        shape = CircleShape,
                        color = cyan,
                        modifier = Modifier.size(80.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.PlayArrow, "Play Pause", tint = Color(0xFF04101B), modifier = Modifier.size(44.dp))
                        }
                    }
                    Surface(
                        onClick = { LocalFastPathRouter.dispatchMediaKey(context, KeyEvent.KEYCODE_MEDIA_NEXT) },
                        shape = CircleShape,
                        color = Color(0xFF1E293B),
                        modifier = Modifier.size(68.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.SkipNext, "Next", tint = Color.White, modifier = Modifier.size(34.dp))
                        }
                    }
                }
            }
        }

        // Big 1-Tap Quick Navigation Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                onClick = { navigateTo(homeAddr, "Home") },
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFF132238),
                border = BorderStroke(1.2.dp, cyan.copy(alpha = 0.55f)),
                modifier = Modifier.weight(1f).height(84.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Rounded.Home, null, tint = cyan, modifier = Modifier.size(28.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text("GO HOME", fontFamily = JarvisSerif, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        Text(homeAddr.ifBlank { "Tap to set" }, fontFamily = JarvisSerif, fontSize = 11.sp, color = Color(0xFF94A3B8), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            Surface(
                onClick = { navigateTo(workAddr, "Work") },
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFF231C12),
                border = BorderStroke(1.2.dp, amber.copy(alpha = 0.6f)),
                modifier = Modifier.weight(1f).height(84.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Rounded.Work, null, tint = amber, modifier = Modifier.size(28.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text("GO WORK", fontFamily = JarvisSerif, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        Text(workAddr.ifBlank { "Tap to set" }, fontFamily = JarvisSerif, fontSize = 11.sp, color = Color(0xFF94A3B8), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        // Incoming Notification Hands-Free Bar
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = hudCard,
            border = BorderStroke(1.dp, hudBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("HANDS-FREE MESSAGE BAR", fontFamily = JarvisSerif, fontSize = 11.sp, letterSpacing = 1.sp, color = amber)
                Text(
                    text = if (lastNotif != null) "${lastNotif.sender}: ${lastNotif.text}" else "No recent incoming message captured yet.",
                    fontFamily = JarvisSerif,
                    fontSize = 14.sp,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Surface(
                        onClick = {
                            val spoken = if (lastNotif != null) "Message from ${lastNotif.sender}: ${lastNotif.text}"
                            else "No incoming messages right now."
                            tts?.speak(spoken, TextToSpeech.QUEUE_FLUSH, null, "hud_read")
                        },
                        shape = CircleShape,
                        color = Color(0xFF1E293B),
                        modifier = Modifier.weight(1f).height(50.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                            Icon(Icons.Rounded.VolumeUp, null, tint = cyan, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Read Aloud", fontFamily = JarvisSerif, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }

                    Surface(
                        onClick = {
                            val (ok, msg) = JarvisNotificationListenerService.replyToLast(autoReply)
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            if (ok) tts?.speak("Driving reply sent.", TextToSpeech.QUEUE_FLUSH, null, "hud_replied")
                        },
                        shape = CircleShape,
                        color = Color(0xFF0E7490),
                        modifier = Modifier.weight(1f).height(50.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                            Icon(Icons.Rounded.Reply, null, tint = Color.White, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Driving Reply", fontFamily = JarvisSerif, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
    }

    if (showEditPlaces) {
        var h by remember { mutableStateOf(homeAddr) }
        var w by remember { mutableStateOf(workAddr) }
        var r by remember { mutableStateOf(autoReply) }
        AlertDialog(
            onDismissRequest = { showEditPlaces = false },
            containerColor = hudCard,
            title = { Text("Driving HUD Settings", fontFamily = JarvisSerif, fontWeight = FontWeight.Bold, color = Color.White) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = h, onValueChange = { h = it }, label = { Text("Home Address / Landmark") }, singleLine = true)
                    OutlinedTextField(value = w, onValueChange = { w = it }, label = { Text("Work / College Address") }, singleLine = true)
                    OutlinedTextField(value = r, onValueChange = { r = it }, label = { Text("1-Tap Auto-Reply Text") })
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    homeAddr = h; workAddr = w; autoReply = r
                    prefs.drivingHomeAddress = h
                    prefs.drivingWorkAddress = w
                    prefs.drivingAutoReplyText = r
                    showEditPlaces = false
                }) {
                    Text("Save", fontFamily = JarvisSerif, color = cyan, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditPlaces = false }) {
                    Text("Cancel", fontFamily = JarvisSerif, color = Color(0xFF94A3B8))
                }
            }
        )
    }
}
