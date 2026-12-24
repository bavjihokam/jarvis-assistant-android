package com.myjarvis.assistant.automation

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.location.LocationManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.telephony.SmsManager
import androidx.core.content.ContextCompat
import com.myjarvis.assistant.JarvisApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 100% Offline Emergency SOS & Guardian Mode Engine.
 * Dispatches GPS Maps link + Battery % via SMS (or SMS composer fallback),
 * triggers optional loud emergency siren & flashlight strobe.
 */
object SosEngine {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var alarmJob: Job? = null
    private var toneGen: ToneGenerator? = null

    private val _sosActive = MutableStateFlow(false)
    val sosActive: StateFlow<Boolean> = _sosActive.asStateFlow()

    fun getCurrentLocationLink(context: Context): Pair<String, String> {
        val hasLoc = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (hasLoc) {
            try {
                val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
                val loc = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                    ?: lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                    ?: lm.getLastKnownLocation(LocationManager.PASSIVE_PROVIDER)
                if (loc != null) {
                    val lat = "%.5f".format(loc.latitude)
                    val lon = "%.5f".format(loc.longitude)
                    return "https://maps.google.com/?q=$lat,$lon" to "GPS Lock: $lat, $lon"
                }
            } catch (_: Exception) {
            }
        }
        return "Location unavailable (enable GPS)" to "GPS unavailable"
    }

    fun buildEmergencyMessage(context: Context): String {
        val prefs = JarvisApp.instance.prefs
        val (mapUrl, _) = getCurrentLocationLink(context)
        val battIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = battIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = battIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else -1
        return "${prefs.sosCustomMessage}\n$mapUrl\nBattery: ${if (pct >= 0) "$pct%" else "N/A"} • Sent via JARVIS SOS"
    }

    fun triggerSos(context: Context, startAlerts: Boolean = true): String {
        val prefs = JarvisApp.instance.prefs
        val contacts = JarvisApp.instance.memoryDb.getSosContacts()
        val message = buildEmergencyMessage(context)

        if (startAlerts) {
            startAlarmAndStrobe(context, prefs.sosAutoSiren, prefs.sosAutoStrobe)
        }

        if (contacts.isEmpty()) {
            return "SOS Siren/Strobe active! Add Emergency Contacts inside SOS Guardian to send GPS SMS automatically."
        }

        val hasSms = ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED
        if (hasSms) {
            var sent = 0
            try {
                val smsMgr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    context.getSystemService(SmsManager::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    SmsManager.getDefault()
                }
                contacts.forEach { c ->
                    val parts = smsMgr.divideMessage(message)
                    smsMgr.sendMultipartTextMessage(c.phone, null, parts, null, null)
                    sent++
                }
                return "EMERGENCY SOS SENT! Dispatched GPS location SMS to $sent guardian(s)."
            } catch (_: Exception) {
            }
        }

        // Fallback: open SMS app pre-addressed to emergency contacts
        try {
            val numbers = contacts.joinToString(";") { it.phone }
            val i = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$numbers")).apply {
                putExtra("sms_body", message)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(i)
            return "SOS active! Opened SMS composer with GPS link for ${contacts.size} guardian(s)."
        } catch (e: Exception) {
            return "SOS alerts active, SMS launch failed: ${e.message}"
        }
    }

    fun startAlarmAndStrobe(context: Context, siren: Boolean, strobe: Boolean) {
        stopSos(context)
        _sosActive.value = true
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val flashId = try {
            cm.cameraIdList.firstOrNull {
                cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        } catch (_: Exception) {
            null
        }

        if (siren) {
            try {
                val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                am.setStreamVolume(AudioManager.STREAM_ALARM, am.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0)
                toneGen = ToneGenerator(AudioManager.STREAM_ALARM, 100)
            } catch (_: Exception) {
            }
        }

        alarmJob = scope.launch {
            var torchOn = false
            while (isActive && _sosActive.value) {
                if (strobe && flashId != null) {
                    torchOn = !torchOn
                    try {
                        cm.setTorchMode(flashId, torchOn)
                    } catch (_: Exception) {
                    }
                }
                if (siren) {
                    try {
                        toneGen?.startTone(ToneGenerator.TONE_CDMA_EMERGENCY_RINGBACK, 360)
                    } catch (_: Exception) {
                    }
                }
                delay(420L)
            }
            if (flashId != null) {
                try { cm.setTorchMode(flashId, false) } catch (_: Exception) {}
            }
        }
    }

    fun stopSos(context: Context) {
        _sosActive.value = false
        alarmJob?.cancel()
        alarmJob = null
        try {
            toneGen?.stopTone()
            toneGen?.release()
        } catch (_: Exception) {
        }
        toneGen = null
        try {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            cm.cameraIdList.firstOrNull {
                cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }?.let { cm.setTorchMode(it, false) }
        } catch (_: Exception) {
        }
    }
}
