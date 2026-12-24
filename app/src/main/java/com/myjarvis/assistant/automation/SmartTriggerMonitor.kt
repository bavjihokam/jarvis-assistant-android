package com.myjarvis.assistant.automation

import android.Manifest
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.wifi.WifiManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.myjarvis.assistant.JarvisApp
import com.myjarvis.assistant.data.memory.SmartTriggerItem
import com.myjarvis.assistant.ui.driving.DrivingHudActivity
import com.myjarvis.assistant.ui.focus.FocusActivity
import com.myjarvis.assistant.ui.usage.ScreenTimeHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * JARVIS v6.0 Event-Driven Smart Triggers Engine:
 * - Bluetooth device connect (e.g., Earbuds / Car)
 * - Wi-Fi SSID connect (e.g., Home / Office)
 * - GPS Geofence arrival (lat,lon,radiusMeters)
 * - Daily App Usage Time-Limit Guard (appName:minutes)
 */
class SmartTriggerMonitor(
    private val context: Context,
    private val onSpeakLocal: (String) -> Unit
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var periodicJob: Job? = null
    private var receiverRegistered = false
    private val firedCooldowns = mutableMapOf<Long, Long>()

    private val eventReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            val triggers = JarvisApp.instance.memoryDb.getSmartTriggers().filter { it.enabled }
            if (triggers.isEmpty()) return

            when (intent.action) {
                BluetoothDevice.ACTION_ACL_CONNECTED -> {
                    @Suppress("DEPRECATION")
                    val dev = intent.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)
                    val devName = try {
                        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED ||
                            android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S
                        ) {
                            dev?.name.orEmpty()
                        } else ""
                    } catch (_: Exception) { "" }

                    triggers.filter { it.triggerType == "bluetooth" }.forEach { trig ->
                        val cond = trig.conditionValue.lowercase()
                        if (cond.isBlank() || cond == "any" || devName.lowercase().contains(cond)) {
                            fireTrigger(trig, "Bluetooth connected ($devName)")
                        }
                    }
                }
                ConnectivityManager.CONNECTIVITY_ACTION -> {
                    val ssid = getCurrentWifiSsid(ctx)
                    if (ssid.isNotBlank()) {
                        triggers.filter { it.triggerType == "wifi" }.forEach { trig ->
                            if (ssid.lowercase().contains(trig.conditionValue.lowercase())) {
                                fireTrigger(trig, "Wi-Fi connected ($ssid)")
                            }
                        }
                    }
                }
            }
        }
    }

    fun start() {
        if (!receiverRegistered) {
            val filter = IntentFilter().apply {
                addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
                @Suppress("DEPRECATION")
                addAction(ConnectivityManager.CONNECTIVITY_ACTION)
            }
            try {
                context.registerReceiver(eventReceiver, filter)
                receiverRegistered = true
            } catch (_: Exception) {}
        }
        if (periodicJob?.isActive != true) {
            periodicJob = scope.launch {
                while (isActive) {
                    delay(45_000L)
                    checkPeriodicTriggers()
                }
            }
        }
    }

    fun stop() {
        periodicJob?.cancel()
        periodicJob = null
        if (receiverRegistered) {
            try { context.unregisterReceiver(eventReceiver) } catch (_: Exception) {}
            receiverRegistered = false
        }
    }

    private fun checkPeriodicTriggers() {
        val triggers = JarvisApp.instance.memoryDb.getSmartTriggers().filter { it.enabled }
        if (triggers.isEmpty()) return

        // 1. App Time-Limit Guard ("instagram:30")
        val appLimitTriggers = triggers.filter { it.triggerType == "app_limit" }
        if (appLimitTriggers.isNotEmpty()) {
            val stats = ScreenTimeHelper.getTodayUsage(context)
            for (trig in appLimitTriggers) {
                val parts = trig.conditionValue.split(":")
                val appQ = parts.getOrNull(0)?.trim()?.lowercase().orEmpty()
                val limitMin = parts.getOrNull(1)?.trim()?.toIntOrNull() ?: 30
                if (appQ.isBlank()) continue
                val usedMin = stats.firstOrNull {
                    it.appName.lowercase().contains(appQ) || it.packageName.lowercase().contains(appQ)
                }?.minutes ?: 0L
                if (usedMin >= limitMin.toLong()) {
                    fireTrigger(trig, "$appQ crossed $limitMin min limit ($usedMin min used)", cooldownMs = 30 * 60_000L)
                }
            }
        }

        // 2. GPS Geofence ("lat,lon,radiusMeters")
        val geoTriggers = triggers.filter { it.triggerType == "geofence" }
        if (geoTriggers.isNotEmpty() &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        ) {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            val loc = try {
                lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                    ?: lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
            } catch (_: Exception) { null }
            if (loc != null) {
                for (trig in geoTriggers) {
                    val parts = trig.conditionValue.split(",")
                    val lat = parts.getOrNull(0)?.trim()?.toDoubleOrNull() ?: continue
                    val lon = parts.getOrNull(1)?.trim()?.toDoubleOrNull() ?: continue
                    val radius = parts.getOrNull(2)?.trim()?.toFloatOrNull() ?: 200f
                    val dist = FloatArray(1)
                    Location.distanceBetween(loc.latitude, loc.longitude, lat, lon, dist)
                    if (dist[0] <= radius) {
                        fireTrigger(trig, "Arrived at geofence '${trig.name}'", cooldownMs = 45 * 60_000L)
                    }
                }
            }
        }
    }

    private fun fireTrigger(trig: SmartTriggerItem, reason: String, cooldownMs: Long = 10 * 60_000L) {
        val now = System.currentTimeMillis()
        val last = firedCooldowns[trig.id] ?: 0L
        if (now - last < cooldownMs) return
        firedCooldowns[trig.id] = now
        Log.i(TAG, "Firing smart trigger '${trig.name}': $reason -> ${trig.actionType}")

        when (trig.actionType) {
            "driving_hud" -> {
                context.startActivity(Intent(context, DrivingHudActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                onSpeakLocal("Smart trigger ${trig.name}: Driving HUD activated.")
            }
            "focus_mode" -> {
                context.startActivity(Intent(context, FocusActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                onSpeakLocal("App limit reached. Launching Focus Mode.")
            }
            "smart_mode" -> {
                val msg = LocalFastPathRouter.applySmartMode(context, trig.actionPayload.ifBlank { "meeting" })
                onSpeakLocal("Smart trigger ${trig.name}: $msg")
            }
            "ring_silent" -> {
                try {
                    (context.getSystemService(Context.AUDIO_SERVICE) as AudioManager).ringerMode = AudioManager.RINGER_MODE_VIBRATE
                } catch (_: Exception) {}
                onSpeakLocal("Smart trigger ${trig.name}: Phone set to vibrate.")
            }
            "ring_normal" -> {
                try {
                    (context.getSystemService(Context.AUDIO_SERVICE) as AudioManager).ringerMode = AudioManager.RINGER_MODE_NORMAL
                } catch (_: Exception) {}
                onSpeakLocal("Smart trigger ${trig.name}: Normal sound restored.")
            }
            "speak" -> {
                onSpeakLocal(trig.actionPayload.ifBlank { reason })
            }
            else -> onSpeakLocal("Smart trigger ${trig.name} activated.")
        }
    }

    companion object {
        private const val TAG = "SmartTriggerMonitor"

        @Suppress("DEPRECATION")
        fun getCurrentWifiSsid(context: Context): String {
            return try {
                val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
                val raw = wm.connectionInfo?.ssid.orEmpty().trim('"')
                if (raw.equals("<unknown ssid>", ignoreCase = true)) "" else raw
            } catch (_: Exception) {
                ""
            }
        }
    }
}
