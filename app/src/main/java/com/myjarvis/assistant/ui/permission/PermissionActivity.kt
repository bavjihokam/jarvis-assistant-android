package com.myjarvis.assistant.ui.permission

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.myjarvis.assistant.automation.JarvisNotificationListenerService
import com.myjarvis.assistant.automation.accessibility.JarvisAccessibilityService
import com.myjarvis.assistant.ui.theme.JarvisGradientButton
import com.myjarvis.assistant.ui.theme.JarvisSerif
import com.myjarvis.assistant.ui.theme.JarvisSubScaffold
import com.myjarvis.assistant.ui.theme.JarvisTheme
import com.myjarvis.assistant.ui.theme.LocalJarvisPalette

class PermissionActivity : ComponentActivity() {
    private var refreshTick by mutableIntStateOf(0)

    override fun onResume() {
        super.onResume()
        refreshTick++
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            JarvisTheme {
                PermissionChecklistScreen(refreshKey = refreshTick, onBack = { finish() })
            }
        }
    }
}

private data class PermEntry(
    val title: String,
    val description: String,
    val granted: Boolean,
    val required: Boolean,
    val onGrant: () -> Unit
)

@Composable
private fun PermissionChecklistScreen(refreshKey: Int, onBack: () -> Unit) {
    val context = LocalContext.current
    val p = LocalJarvisPalette.current

    @Suppress("UNUSED_VARIABLE")
    val tick = refreshKey
    var localTick by remember { mutableIntStateOf(0) }

    val runtimeLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { localTick++ }

    fun hasPerm(perm: String): Boolean =
        ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED

    val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
    val batteryOk = pm.isIgnoringBatteryOptimizations(context.packageName)
    val accessibilityOk = JarvisAccessibilityService.instance != null
    val notifAccessOk = JarvisNotificationListenerService.instance != null
    val dndPolicyOk = nm.isNotificationPolicyAccessGranted
    val overlayOk = Settings.canDrawOverlays(context)
    val writeSettingsOk = Settings.System.canWrite(context)

    val allRuntimePerms = buildList {
        add(Manifest.permission.RECORD_AUDIO)
        add(Manifest.permission.READ_CONTACTS)
        add(Manifest.permission.CALL_PHONE)
        add(Manifest.permission.CAMERA)
        add(Manifest.permission.ACCESS_FINE_LOCATION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(Manifest.permission.BLUETOOTH_CONNECT)
    }

    val items = listOf(
        PermEntry("Microphone", "Live voice conversation, offline wake-word & voice biometrics.", hasPerm(Manifest.permission.RECORD_AUDIO), true) {
            runtimeLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
        },
        PermEntry("Notifications", "Keeps foreground voice & standby service alive reliably.",
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) hasPerm(Manifest.permission.POST_NOTIFICATIONS) else true, true
        ) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                runtimeLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
            }
        },
        PermEntry("Accessibility Service", "UI inspection, WhatsApp/YouTube automation & Privacy Shield.", accessibilityOk, true) {
            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        },
        PermEntry("Display Over Other Apps", "Draggable floating JARVIS avatar & compact task progress HUD.", overlayOk, false) {
            context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")))
        },
        PermEntry("Contacts", "Look up saved contacts & aliases for calling and WhatsApp.", hasPerm(Manifest.permission.READ_CONTACTS), false) {
            runtimeLauncher.launch(arrayOf(Manifest.permission.READ_CONTACTS))
        },
        PermEntry("Phone Calls", "Place direct voice calls when requested.", hasPerm(Manifest.permission.CALL_PHONE), false) {
            runtimeLauncher.launch(arrayOf(Manifest.permission.CALL_PHONE))
        },
        PermEntry("Camera / Flashlight", "Toggle flashlight / torch on voice command.", hasPerm(Manifest.permission.CAMERA), false) {
            runtimeLauncher.launch(arrayOf(Manifest.permission.CAMERA))
        },
        PermEntry("Location", "Live weather & local atmosphere refresh.", hasPerm(Manifest.permission.ACCESS_FINE_LOCATION), false) {
            runtimeLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION))
        },
        PermEntry("Bluetooth Headset", "Route voice audio to Bluetooth earphones.",
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) hasPerm(Manifest.permission.BLUETOOTH_CONNECT) else true, false
        ) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                runtimeLauncher.launch(arrayOf(Manifest.permission.BLUETOOTH_CONNECT))
            }
        },
        PermEntry("Unrestricted Battery", "Prevents Android from pausing background standby.", batteryOk, false) {
            try {
                context.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}")))
            } catch (_: Exception) {
                context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
        },
        PermEntry("Brightness (Write Settings)", "Adjust screen brightness by voice command.", writeSettingsOk, false) {
            context.startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}")))
        },
        PermEntry("Notification Access (Smart Announcer)", "Read incoming WhatsApp/SMS messages aloud & send quick voice replies.", notifAccessOk, false) {
            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        },
        PermEntry("Do Not Disturb Access", "Allows JARVIS & Voice Routines to toggle Do Not Disturb mode.", dndPolicyOk, false) {
            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
        }
    )

    @Suppress("UNUSED_VARIABLE")
    val forceRecompose = localTick

    JarvisSubScaffold(
        title = "System Authorizations",
        subtitle = "${items.count { it.granted }} / ${items.size} Permissions Active",
        onBack = onBack
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            JarvisGradientButton(
                text = "Grant All Runtime Permissions",
                onClick = { runtimeLauncher.launch(allRuntimePerms.toTypedArray()) }
            )
            Spacer(modifier = Modifier.height(4.dp))
            items.forEach { entry ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { entry.onGrant() },
                    shape = RoundedCornerShape(20.dp),
                    color = p.cardBg,
                    border = BorderStroke(1.dp, if (entry.granted) p.badgeGreenText.copy(alpha = 0.5f) else p.border)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = entry.title,
                                fontFamily = JarvisSerif,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = p.textPrimary
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = entry.description,
                                fontFamily = JarvisSerif,
                                fontSize = 12.sp,
                                color = p.textSecondary,
                                lineHeight = 17.sp
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        val bg = when {
                            entry.granted -> p.badgeGreenBg
                            entry.required -> p.badgeAccentBg
                            else -> p.cardBgSoft
                        }
                        val fg = when {
                            entry.granted -> p.badgeGreenText
                            entry.required -> p.danger
                            else -> p.accent
                        }
                        Surface(
                            shape = CircleShape,
                            color = bg,
                            border = BorderStroke(1.dp, fg.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = when {
                                    entry.granted -> "ACTIVE"
                                    entry.required -> "GRANT"
                                    else -> "OPTIONAL"
                                },
                                fontFamily = JarvisSerif,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = fg,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
