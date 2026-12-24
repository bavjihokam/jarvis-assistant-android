package com.myjarvis.assistant.ui.triggers

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.myjarvis.assistant.JarvisApp
import com.myjarvis.assistant.automation.SmartTriggerMonitor
import com.myjarvis.assistant.ui.theme.JarvisCard
import com.myjarvis.assistant.ui.theme.JarvisGradientButton
import com.myjarvis.assistant.ui.theme.JarvisPillButton
import com.myjarvis.assistant.ui.theme.JarvisSectionHeader
import com.myjarvis.assistant.ui.theme.JarvisSerif
import com.myjarvis.assistant.ui.theme.JarvisSubScaffold
import com.myjarvis.assistant.ui.theme.JarvisSwitch
import com.myjarvis.assistant.ui.theme.JarvisTheme
import com.myjarvis.assistant.ui.theme.LocalJarvisPalette

class SmartTriggersActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            JarvisTheme {
                SmartTriggersScreen(onBack = { finish() })
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SmartTriggersScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val db = JarvisApp.instance.memoryDb
    val p = LocalJarvisPalette.current

    var triggerName by remember { mutableStateOf("") }
    var triggerType by remember { mutableStateOf("bluetooth") }
    var conditionVal by remember { mutableStateOf("any") }
    var actionType by remember { mutableStateOf("driving_hud") }
    var actionPayload by remember { mutableStateOf("") }
    var refreshTick by remember { mutableIntStateOf(0) }

    val triggers = remember(refreshTick) { db.getSmartTriggers() }

    val types = listOf(
        "bluetooth" to "Bluetooth",
        "wifi" to "Wi-Fi SSID",
        "geofence" to "GPS Location",
        "app_limit" to "App Time Limit"
    )
    val actions = listOf(
        "driving_hud" to "Launch Driving HUD",
        "focus_mode" to "Launch Focus Mode",
        "ring_silent" to "Vibrate / Silent",
        "ring_normal" to "Normal Ring",
        "smart_mode" to "Smart Mode (Cinema/Meeting)",
        "speak" to "Voice Announcement"
    )

    JarvisSubScaffold(
        title = "Smart Triggers",
        subtitle = "Wi-Fi, Bluetooth, Geofence & App-Limit Automation",
        onBack = onBack
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            JarvisSectionHeader("Create Event-Driven Rule")
            JarvisCard {
                Text("1. Trigger Event", fontFamily = JarvisSerif, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    types.forEach { (id, label) ->
                        val sel = triggerType == id
                        Surface(
                            onClick = {
                                triggerType = id
                                conditionVal = when (id) {
                                    "bluetooth" -> "any"
                                    "wifi" -> SmartTriggerMonitor.getCurrentWifiSsid(context)
                                    "app_limit" -> "instagram:30"
                                    else -> ""
                                }
                            },
                            shape = CircleShape,
                            color = if (sel) p.badgeAccentBg else p.cardBgSoft,
                            border = BorderStroke(1.dp, if (sel) p.accent else p.border)
                        ) {
                            Text(
                                label,
                                fontFamily = JarvisSerif,
                                fontSize = 12.sp,
                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                color = if (sel) p.accent else p.textSecondary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = triggerName,
                    onValueChange = { triggerName = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Rule Name (e.g. Car Earbuds, Office Arrival)", fontFamily = JarvisSerif) },
                    shape = RoundedCornerShape(16.dp),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = p.accent, unfocusedBorderColor = p.border,
                        focusedTextColor = p.textPrimary, unfocusedTextColor = p.textPrimary
                    )
                )
                Spacer(modifier = Modifier.height(8.dp))
                val condHint = when (triggerType) {
                    "bluetooth" -> "Device name or 'any' (e.g. Boat, Car, Buds)"
                    "wifi" -> "Wi-Fi Network Name (SSID)"
                    "geofence" -> "lat,lon,radiusMeters (tap Capture GPS below)"
                    else -> "appName:minutes (e.g. instagram:30 or youtube:45)"
                }
                OutlinedTextField(
                    value = conditionVal,
                    onValueChange = { conditionVal = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(condHint, fontFamily = JarvisSerif) },
                    shape = RoundedCornerShape(16.dp),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = p.accent, unfocusedBorderColor = p.border,
                        focusedTextColor = p.textPrimary, unfocusedTextColor = p.textPrimary
                    )
                )

                if (triggerType == "wifi") {
                    Spacer(modifier = Modifier.height(8.dp))
                    JarvisPillButton("Use Current Wi-Fi", onClick = {
                        val ssid = SmartTriggerMonitor.getCurrentWifiSsid(context)
                        if (ssid.isNotBlank()) conditionVal = ssid
                        else Toast.makeText(context, "Connect to Wi-Fi (with Location ON) first", Toast.LENGTH_SHORT).show()
                    })
                } else if (triggerType == "geofence") {
                    Spacer(modifier = Modifier.height(8.dp))
                    JarvisPillButton("Capture Current GPS Coordinates", onClick = {
                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                            Toast.makeText(context, "Grant Location permission first", Toast.LENGTH_SHORT).show()
                            return@JarvisPillButton
                        }
                        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
                        val loc = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                            ?: lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                        if (loc != null) {
                            conditionVal = "${"%.5f".format(loc.latitude)},${"%.5f".format(loc.longitude)},200"
                        } else {
                            Toast.makeText(context, "GPS fix unavailable right now", Toast.LENGTH_SHORT).show()
                        }
                    })
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text("2. Automatic Action", fontFamily = JarvisSerif, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    actions.forEach { (id, label) ->
                        val sel = actionType == id
                        Surface(
                            onClick = { actionType = id },
                            shape = CircleShape,
                            color = if (sel) p.badgeAccentBg else p.cardBgSoft,
                            border = BorderStroke(1.dp, if (sel) p.accent else p.border)
                        ) {
                            Text(
                                label,
                                fontFamily = JarvisSerif,
                                fontSize = 11.sp,
                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                color = if (sel) p.accent else p.textSecondary,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                if (actionType == "speak" || actionType == "smart_mode") {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = actionPayload,
                        onValueChange = { actionPayload = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = {
                            Text(
                                if (actionType == "speak") "Message JARVIS should speak" else "Mode: meeting | cinema | outdoor | gaming",
                                fontFamily = JarvisSerif
                            )
                        },
                        shape = RoundedCornerShape(16.dp),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = p.accent, unfocusedBorderColor = p.border,
                            focusedTextColor = p.textPrimary, unfocusedTextColor = p.textPrimary
                        )
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))
                JarvisGradientButton(
                    text = "Save Smart Trigger",
                    enabled = triggerName.isNotBlank() && conditionVal.isNotBlank(),
                    onClick = {
                        db.addSmartTrigger(triggerName, triggerType, conditionVal, actionType, actionPayload)
                        Toast.makeText(context, "Smart Trigger '$triggerName' active!", Toast.LENGTH_SHORT).show()
                        triggerName = ""
                        actionPayload = ""
                        refreshTick++
                    }
                )
            }

            Spacer(modifier = Modifier.height(18.dp))
            JarvisSectionHeader("Active Smart Triggers (${triggers.size})")
            if (triggers.isEmpty()) {
                JarvisCard {
                    Text(
                        "No event triggers added yet. Example: Connect Bluetooth Earbuds → Launch Driving HUD, or Instagram > 30 min → Launch Focus Mode!",
                        fontFamily = JarvisSerif,
                        fontSize = 13.sp,
                        color = p.textSecondary
                    )
                }
            } else {
                triggers.forEach { trig ->
                    val icon = when (trig.triggerType) {
                        "bluetooth" -> Icons.Rounded.Bluetooth
                        "wifi" -> Icons.Rounded.Wifi
                        "geofence" -> Icons.Rounded.MyLocation
                        else -> Icons.Rounded.HourglassTop
                    }
                    JarvisCard(modifier = Modifier.padding(bottom = 10.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Icon(icon, null, tint = p.accent, modifier = Modifier.size(22.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(trig.name, fontFamily = JarvisSerif, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = p.textPrimary)
                                Text(
                                    "${trig.triggerType.uppercase()}: ${trig.conditionValue} → ${trig.actionType}",
                                    fontFamily = JarvisSerif,
                                    fontSize = 12.sp,
                                    color = p.textSecondary
                                )
                            }
                            JarvisSwitch(checked = trig.enabled) { on ->
                                db.setSmartTriggerEnabled(trig.id, on)
                                refreshTick++
                            }
                            IconButton(onClick = { db.deleteSmartTrigger(trig.id); refreshTick++ }) {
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
