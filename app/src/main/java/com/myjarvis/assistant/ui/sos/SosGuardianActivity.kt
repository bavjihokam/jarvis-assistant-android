package com.myjarvis.assistant.ui.sos

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.myjarvis.assistant.JarvisApp
import com.myjarvis.assistant.automation.SosEngine
import com.myjarvis.assistant.ui.theme.JarvisCard
import com.myjarvis.assistant.ui.theme.JarvisPillButton
import com.myjarvis.assistant.ui.theme.JarvisSerif
import com.myjarvis.assistant.ui.theme.JarvisSubScaffold
import com.myjarvis.assistant.ui.theme.JarvisSwitch
import com.myjarvis.assistant.ui.theme.JarvisTheme
import com.myjarvis.assistant.ui.theme.LocalJarvisPalette
import kotlinx.coroutines.delay

class SosGuardianActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            JarvisTheme {
                SosGuardianScreen(onBack = { finish() })
            }
        }
    }
}

@Composable
private fun SosGuardianScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = JarvisApp.instance.prefs
    val db = JarvisApp.instance.memoryDb
    val p = LocalJarvisPalette.current

    val sosActive by SosEngine.sosActive.collectAsState()
    var contacts by remember { mutableStateOf(db.getSosContacts()) }
    var sirenOn by remember { mutableStateOf(prefs.sosAutoSiren) }
    var strobeOn by remember { mutableStateOf(prefs.sosAutoStrobe) }
    var customMsg by remember { mutableStateOf(prefs.sosCustomMessage) }
    var countdown by remember { mutableIntStateOf(0) }
    var statusText by remember { mutableStateOf("Ready • Say \"Jarvis SOS\" or tap the shield below") }
    var showAddDialog by remember { mutableStateOf(false) }

    val (_, gpsLabel) = remember(sosActive) { SosEngine.getCurrentLocationLink(context) }

    val smsPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        Toast.makeText(
            context,
            if (granted) "Auto-SOS SMS enabled!" else "SMS fallback composer will be used instead",
            Toast.LENGTH_SHORT
        ).show()
    }

    LaunchedEffect(countdown) {
        if (countdown > 0) {
            delay(1000L)
            if (countdown == 1) {
                countdown = 0
                statusText = SosEngine.triggerSos(context, startAlerts = true)
            } else {
                countdown--
            }
        }
    }

    JarvisSubScaffold(
        title = "Emergency SOS Guardian",
        subtitle = "100% Offline GPS SMS • Siren • Flashlight Strobe",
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
            // Giant Red SOS Trigger Circle
            Box(
                modifier = Modifier
                    .size(196.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = if (sosActive || countdown > 0) {
                                listOf(Color(0xFFFF2E4C), Color(0xFFB91C1C))
                            } else {
                                listOf(Color(0xFFEF4444), Color(0xFF991B1B))
                            }
                        )
                    )
                    .clickable {
                        when {
                            sosActive -> {
                                SosEngine.stopSos(context)
                                statusText = "SOS Siren & Strobe stopped."
                            }
                            countdown > 0 -> {
                                countdown = 0
                                statusText = "SOS countdown cancelled."
                            }
                            else -> {
                                countdown = 3
                                statusText = "Triggering SOS in 3 seconds... Tap again to cancel!"
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        if (sosActive) Icons.Rounded.Shield else Icons.Rounded.Warning,
                        null,
                        tint = Color.White,
                        modifier = Modifier.size(44.dp)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = when {
                            sosActive -> "STOP SOS"
                            countdown > 0 -> "CANCEL ($countdown)"
                            else -> "TAP SOS"
                        },
                        fontFamily = JarvisSerif,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = if (sosActive) "Siren & Strobe ON" else "3-sec safety delay",
                        fontFamily = JarvisSerif,
                        fontSize = 11.sp,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }
            }

            Text(
                text = statusText,
                fontFamily = JarvisSerif,
                fontSize = 13.sp,
                color = if (sosActive) Color(0xFFEF4444) else p.textSecondary,
                textAlign = TextAlign.Center
            )

            // Live GPS & SMS Permission Card
            JarvisCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.LocationOn, null, tint = p.accent, modifier = Modifier.size(22.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Live Location Beacon", fontFamily = JarvisSerif, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                        Text(gpsLabel, fontFamily = JarvisSerif, fontSize = 12.sp, color = p.textSecondary)
                    }
                    val hasSms = ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED
                    if (!hasSms) {
                        TextButton(onClick = { smsPermLauncher.launch(Manifest.permission.SEND_SMS) }) {
                            Text("Enable Auto SMS", fontFamily = JarvisSerif, fontSize = 12.sp, color = p.accent, fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Text("SMS READY", fontFamily = JarvisSerif, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = p.badgeGreenText)
                    }
                }
            }

            // Emergency Contacts List
            JarvisCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("Emergency Guardians (${contacts.size})", fontFamily = JarvisSerif, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                        Text("Receive your GPS link + battery level via SMS", fontFamily = JarvisSerif, fontSize = 12.sp, color = p.textSecondary)
                    }
                    Surface(
                        onClick = { showAddDialog = true },
                        shape = CircleShape,
                        color = p.badgeAccentBg,
                        border = BorderStroke(1.dp, p.accent)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Add, null, tint = p.accent, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Add", fontFamily = JarvisSerif, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = p.accent)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                if (contacts.isEmpty()) {
                    Text(
                        "No emergency guardians added yet. Tap + Add to save Mummy, Papa, or a trusted friend.",
                        fontFamily = JarvisSerif,
                        fontSize = 13.sp,
                        color = p.textSecondary
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        contacts.forEach { c ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = p.cardBgSoft,
                                border = BorderStroke(1.dp, p.border)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(c.name, fontFamily = JarvisSerif, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                                        Text(c.phone, fontFamily = JarvisSerif, fontSize = 12.sp, color = p.textSecondary)
                                    }
                                    IconButton(onClick = {
                                        val i = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${c.phone}"))
                                        context.startActivity(i)
                                    }) {
                                        Icon(Icons.Rounded.Call, "Call", tint = p.badgeGreenText)
                                    }
                                    IconButton(onClick = {
                                        db.deleteSosContact(c.id)
                                        contacts = db.getSosContacts()
                                    }) {
                                        Icon(Icons.Rounded.Delete, "Delete", tint = p.textSecondary)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Siren, Strobe & Message Settings
            JarvisCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Loud Emergency Siren", fontFamily = JarvisSerif, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                        Text("Sounds maximum-volume alarm beacon", fontFamily = JarvisSerif, fontSize = 12.sp, color = p.textSecondary)
                    }
                    JarvisSwitch(checked = sirenOn) {
                        sirenOn = it
                        prefs.sosAutoSiren = it
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Flashlight Distress Strobe", fontFamily = JarvisSerif, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                        Text("Flashes rear camera LED rapidly", fontFamily = JarvisSerif, fontSize = 12.sp, color = p.textSecondary)
                    }
                    JarvisSwitch(checked = strobeOn) {
                        strobeOn = it
                        prefs.sosAutoStrobe = it
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = customMsg,
                    onValueChange = {
                        customMsg = it
                        prefs.sosCustomMessage = it
                    },
                    label = { Text("Emergency SMS Text", fontFamily = JarvisSerif) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )
            }

            JarvisPillButton(
                text = "Test Siren & Strobe (Tap SOS Circle to Stop)",
                modifier = Modifier.fillMaxWidth().height(46.dp),
                onClick = {
                    if (sosActive) SosEngine.stopSos(context)
                    else SosEngine.startAlarmAndStrobe(context, sirenOn, strobeOn)
                }
            )
            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showAddDialog) {
        var name by remember { mutableStateOf("") }
        var phone by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = p.cardBg,
            title = { Text("Add Emergency Guardian", fontFamily = JarvisSerif, fontWeight = FontWeight.Bold, color = p.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name (e.g. Papa)") }, singleLine = true)
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone Number") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (name.isNotBlank() && phone.isNotBlank()) {
                        db.addSosContact(name, phone)
                        contacts = db.getSosContacts()
                        showAddDialog = false
                    }
                }) {
                    Text("Save", fontFamily = JarvisSerif, color = p.accent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text("Cancel", fontFamily = JarvisSerif, color = p.textSecondary)
                }
            }
        )
    }
}
