package com.myjarvis.assistant.automation

import android.app.ActivityManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import androidx.core.app.NotificationCompat
import com.myjarvis.assistant.JarvisApp
import com.myjarvis.assistant.R

data class DeviceHealthSnapshot(
    val batteryPct: Int,
    val isCharging: Boolean,
    val chargeSource: String,
    val tempCelsius: Float,
    val voltageVolts: Float,
    val currentMa: Int,
    val batteryHealth: String,
    val technology: String,
    val ramUsedGb: Double,
    val ramTotalGb: Double,
    val storageFreeGb: Double,
    val storageTotalGb: Double,
    val networkLabel: String
)

object BatteryGuardianMonitor {
    private const val CHANNEL_ID = "jarvis_battery_guardian"
    @Volatile
    private var lastFullAlertPct = -1
    @Volatile
    private var lastLowAlertPct = -1

    fun readSnapshot(context: Context): DeviceHealthSnapshot {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else 0
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val plugged = intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val chargeSource = when (plugged) {
            BatteryManager.BATTERY_PLUGGED_AC -> "AC Fast/Wall"
            BatteryManager.BATTERY_PLUGGED_USB -> "USB Port"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless Pad"
            else -> if (isCharging) "Charging" else "On Battery"
        }
        val tempC = (intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f
        val voltageV = (intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0) / 1000f
        val tech = intent?.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY).orEmpty().ifBlank { "Li-ion" }
        val healthCode = intent?.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_GOOD)
            ?: BatteryManager.BATTERY_HEALTH_GOOD
        val healthLabel = when (healthCode) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheating!"
            BatteryManager.BATTERY_HEALTH_COLD -> "Cold"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over Voltage"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Degraded"
            else -> "Good"
        }
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val currentMicro = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        val currentMa = if (kotlin.math.abs(currentMicro) > 10_000) currentMicro / 1000 else currentMicro

        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)
        val ramTotalGb = memInfo.totalMem / (1024.0 * 1024.0 * 1024.0)
        val ramAvailGb = memInfo.availMem / (1024.0 * 1024.0 * 1024.0)
        val ramUsedGb = (ramTotalGb - ramAvailGb).coerceAtLeast(0.0)

        val stat = StatFs(Environment.getDataDirectory().path)
        val freeGb = stat.availableBytes / (1024.0 * 1024.0 * 1024.0)
        val totalGb = stat.totalBytes / (1024.0 * 1024.0 * 1024.0)

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork)
        val netLabel = when {
            caps == null -> "Offline"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi Connected"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile Data (4G/5G)"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Connected"
        }

        return DeviceHealthSnapshot(
            batteryPct = pct,
            isCharging = isCharging,
            chargeSource = chargeSource,
            tempCelsius = tempC,
            voltageVolts = voltageV,
            currentMa = currentMa,
            batteryHealth = healthLabel,
            technology = tech,
            ramUsedGb = ramUsedGb,
            ramTotalGb = ramTotalGb,
            storageFreeGb = freeGb,
            storageTotalGb = totalGb,
            networkLabel = netLabel
        )
    }

    fun buildVoiceHealthSummary(context: Context): String {
        val s = readSnapshot(context)
        return "Battery ${s.batteryPct}% (${s.chargeSource}, ${"%.1f".format(s.tempCelsius)}°C, health ${s.batteryHealth}). " +
            "RAM ${"%.1f".format(s.ramUsedGb)} of ${"%.1f".format(s.ramTotalGb)} GB used. " +
            "Storage ${"%.1f".format(s.storageFreeGb)} GB free out of ${"%.1f".format(s.storageTotalGb)} GB. Network: ${s.networkLabel}."
    }

    /**
     * Called from BatteryReceiver / JarvisConversationService to alert when charge limit or low threshold hits.
     * Returns alert text if triggered so caller can optionally speak via TTS.
     */
    fun checkAndNotify(context: Context, intent: Intent?): String? {
        val prefs = JarvisApp.instance.prefs
        if (!prefs.batteryGuardianEnabled || intent == null) return null
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        if (level < 0 || scale <= 0) return null
        val pct = (level * 100) / scale
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL

        if (charging && pct >= prefs.batteryChargeLimitPct) {
            if (lastFullAlertPct != pct) {
                lastFullAlertPct = pct
                val msg = "Battery reached $pct% (your ${prefs.batteryChargeLimitPct}% guardian limit). Please unplug charger to protect battery lifespan."
                postNotification(context, "JARVIS Battery Guardian", msg, 5101)
                return msg
            }
        } else if (!charging) {
            lastFullAlertPct = -1
        }

        if (!charging && pct <= prefs.batteryLowAlertPct) {
            if (lastLowAlertPct != pct && pct % 5 == 0) {
                lastLowAlertPct = pct
                val msg = "Battery is low at $pct%. Consider plugging in your charger."
                postNotification(context, "JARVIS Low Battery Alert", msg, 5102)
                return msg
            }
        } else if (charging) {
            lastLowAlertPct = -1
        }
        return null
    }

    private fun postNotification(context: Context, title: String, body: String, notifId: Int) {
        try {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val ch = NotificationChannel(CHANNEL_ID, "Battery Guardian Alerts", NotificationManager.IMPORTANCE_HIGH)
                nm.createNotificationChannel(ch)
            }
            val n = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .build()
            nm.notify(notifId, n)
        } catch (_: Exception) {
        }
    }
}
