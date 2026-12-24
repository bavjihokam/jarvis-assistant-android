package com.myjarvis.assistant.automation

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.ImageFormat
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.media.AudioManager
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log
import androidx.core.content.ContextCompat
import com.myjarvis.assistant.JarvisApp
import com.myjarvis.assistant.automation.accessibility.JarvisAccessibilityService
import com.myjarvis.assistant.core.JarvisRuntimeState
import com.myjarvis.assistant.data.model.ConversationState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.sqrt

/**
 * JARVIS v6.0 Air Gestures, Shake-to-Wake, Flip-to-Silence & Anti-Theft Intruder Guardian.
 */
class SensorGestureGuardian(
    private val context: Context,
    private val onWakeRequested: () -> Unit,
    private val onSilenceRequested: () -> Unit,
    private val onSpeakLocal: (String) -> Unit
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val accelSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val proxSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_PROXIMITY)

    private var registered = false
    private var lastShakePeakMs = 0L
    private var shakeCount = 0
    private var lastShakeFireMs = 0L

    private var wasNear = false
    private var nearStartMs = 0L
    private var lastWaveFireMs = 0L

    private var wasFaceDown = false
    private var faceDownSinceMs = 0L

    private var powerReceiverRegistered = false
    private val powerDisconnectReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_POWER_DISCONNECTED && JarvisApp.instance.prefs.antiTheftArmed) {
                triggerAntiTheftAlarm("Charger unplugged while Anti-Theft Guard armed!")
            }
        }
    }

    fun startOrRefresh() {
        val prefs = JarvisApp.instance.prefs
        val needSensors = prefs.shakeWakeEnabled || prefs.proximityWaveEnabled || prefs.flipSilenceEnabled || prefs.antiTheftArmed
        if (needSensors && !registered) {
            accelSensor?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
            proxSensor?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
            registered = true
        } else if (!needSensors && registered) {
            sensorManager.unregisterListener(this)
            registered = false
        }

        if (prefs.antiTheftArmed && !powerReceiverRegistered) {
            try {
                context.registerReceiver(powerDisconnectReceiver, IntentFilter(Intent.ACTION_POWER_DISCONNECTED))
                powerReceiverRegistered = true
            } catch (_: Exception) {}
        } else if (!prefs.antiTheftArmed && powerReceiverRegistered) {
            try {
                context.unregisterReceiver(powerDisconnectReceiver)
            } catch (_: Exception) {}
            powerReceiverRegistered = false
        }
    }

    fun stop() {
        if (registered) {
            sensorManager.unregisterListener(this)
            registered = false
        }
        if (powerReceiverRegistered) {
            try { context.unregisterReceiver(powerDisconnectReceiver) } catch (_: Exception) {}
            powerReceiverRegistered = false
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null) return
        val prefs = JarvisApp.instance.prefs
        val now = System.currentTimeMillis()

        when (event.sensor.type) {
            Sensor.TYPE_ACCELEROMETER -> {
                val ax = event.values[0]
                val ay = event.values[1]
                val az = event.values[2]
                val gForce = sqrt(ax * ax + ay * ay + az * az) / SensorManager.GRAVITY_EARTH

                // 1. Double-Shake Wake
                if (prefs.shakeWakeEnabled && gForce > 2.35f) {
                    if (now - lastShakePeakMs in 140L..700L) {
                        shakeCount++
                    } else if (now - lastShakePeakMs > 700L) {
                        shakeCount = 1
                    }
                    lastShakePeakMs = now
                    if (shakeCount >= 2 && now - lastShakeFireMs > 3000L) {
                        shakeCount = 0
                        lastShakeFireMs = now
                        vibrateShort()
                        onWakeRequested()
                    }
                }

                // 2. Flip Face-Down to Silence
                if (prefs.flipSilenceEnabled) {
                    val isFaceDown = az < -8.3f && kotlin.math.abs(ax) < 3.5f && kotlin.math.abs(ay) < 3.5f
                    if (isFaceDown) {
                        if (!wasFaceDown) {
                            wasFaceDown = true
                            faceDownSinceMs = now
                        } else if (now - faceDownSinceMs in 600L..1200L) {
                            faceDownSinceMs = now + 60_000L // fire once per flip
                            try {
                                val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                                am.ringerMode = AudioManager.RINGER_MODE_VIBRATE
                            } catch (_: Exception) {}
                            onSilenceRequested()
                            vibrateShort()
                        }
                    } else {
                        wasFaceDown = false
                    }
                }

                // 3. Anti-Theft Sudden Snatch Detection when armed
                if (prefs.antiTheftArmed && gForce > 2.75f && !isAlarmTriggered.value) {
                    triggerAntiTheftAlarm("Sudden phone snatch / movement detected!")
                }
            }

            Sensor.TYPE_PROXIMITY -> {
                val maxRange = event.sensor.maximumRange.coerceAtMost(5f)
                val isNear = event.values[0] < maxRange

                // Pocket removal detection when Anti-Theft armed
                if (prefs.antiTheftArmed && wasNear && !isNear && (now - nearStartMs > 2500L) && !isAlarmTriggered.value) {
                    triggerAntiTheftAlarm("Phone removed from pocket while Anti-Theft Guard armed!")
                }

                // Proximity Hand Wave (rapid near -> far within 850ms)
                if (prefs.proximityWaveEnabled) {
                    if (isNear && !wasNear) {
                        nearStartMs = now
                    } else if (!isNear && wasNear) {
                        val held = now - nearStartMs
                        if (held in 60L..850L && now - lastWaveFireMs > 1800L) {
                            lastWaveFireMs = now
                            vibrateShort()
                            val answered = JarvisAccessibilityService.instance?.tryAnswerOrEndCall(answer = true) == true
                            if (!answered) {
                                if (JarvisRuntimeState.state.value == ConversationState.OFF ||
                                    JarvisRuntimeState.state.value == ConversationState.STANDBY
                                ) {
                                    onWakeRequested()
                                } else {
                                    onSilenceRequested()
                                }
                            }
                        }
                    }
                } else if (isNear && !wasNear) {
                    nearStartMs = now
                }
                wasNear = isNear
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun triggerAntiTheftAlarm(reason: String) {
        if (_isAlarmTriggered.value) return
        _isAlarmTriggered.value = true
        _lastIntruderEvent.value = reason
        JarvisRuntimeState.setStatusBanner("🚨 ANTI-THEFT ALARM: $reason")
        SosEngine.startAlarmAndStrobe(context, siren = true, strobe = true)
        onSpeakLocal("Warning! Security breach detected. Anti-theft alarm activated.")
        captureSilentIntruderSelfie(context)
    }

    private fun vibrateShort() {
        try {
            @Suppress("DEPRECATION")
            val v = context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                v.vibrate(VibrationEffect.createOneShot(60, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(60)
            }
        } catch (_: Exception) {}
    }

    companion object {
        private const val TAG = "SensorGuardian"

        private val _isAlarmTriggered = MutableStateFlow(false)
        val isAlarmTriggered: StateFlow<Boolean> = _isAlarmTriggered.asStateFlow()

        private val _lastIntruderEvent = MutableStateFlow<String?>(null)
        val lastIntruderEvent: StateFlow<String?> = _lastIntruderEvent.asStateFlow()

        fun disarmAlarm(context: Context) {
            JarvisApp.instance.prefs.antiTheftArmed = false
            _isAlarmTriggered.value = false
            SosEngine.stopSos(context)
            JarvisRuntimeState.setStatusBanner(null)
        }

        fun getIntruderPhotos(context: Context): List<File> {
            val dir = File(context.filesDir, "intruder_shots")
            if (!dir.exists()) return emptyList()
            return dir.listFiles()?.filter { it.extension.equals("jpg", ignoreCase = true) }
                ?.sortedByDescending { it.lastModified() } ?: emptyList()
        }

        @SuppressLint("MissingPermission")
        fun captureSilentIntruderSelfie(context: Context) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                return
            }
            try {
                val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
                val frontId = cm.cameraIdList.firstOrNull { id ->
                    cm.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING) ==
                        CameraCharacteristics.LENS_FACING_FRONT
                } ?: return

                val thread = HandlerThread("JarvisIntruderCam").apply { start() }
                val handler = Handler(thread.looper)
                val reader = ImageReader.newInstance(640, 480, ImageFormat.JPEG, 1)

                cm.openCamera(frontId, object : CameraDevice.StateCallback() {
                    override fun onOpened(camera: CameraDevice) {
                        try {
                            reader.setOnImageAvailableListener({ r ->
                                try {
                                    val img = r.acquireLatestImage() ?: return@setOnImageAvailableListener
                                    val buf = img.planes[0].buffer
                                    val bytes = ByteArray(buf.remaining())
                                    buf.get(bytes)
                                    img.close()
                                    val dir = File(context.filesDir, "intruder_shots").apply { mkdirs() }
                                    val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                                    val file = File(dir, "intruder_$ts.jpg")
                                    FileOutputStream(file).use { it.write(bytes) }
                                    Log.i(TAG, "Captured intruder photo: ${file.absolutePath}")
                                } catch (e: Exception) {
                                    Log.e(TAG, "Intruder save failed", e)
                                } finally {
                                    try { camera.close(); reader.close(); thread.quitSafely() } catch (_: Exception) {}
                                }
                            }, handler)

                            @Suppress("DEPRECATION")
                            camera.createCaptureSession(listOf(reader.surface), object : CameraCaptureSession.StateCallback() {
                                override fun onConfigured(session: CameraCaptureSession) {
                                    try {
                                        val req = camera.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE).apply {
                                            addTarget(reader.surface)
                                            set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                                        }
                                        session.capture(req.build(), null, handler)
                                    } catch (_: Exception) {
                                        try { camera.close(); reader.close(); thread.quitSafely() } catch (_: Exception) {}
                                    }
                                }

                                override fun onConfigureFailed(session: CameraCaptureSession) {
                                    try { camera.close(); reader.close(); thread.quitSafely() } catch (_: Exception) {}
                                }
                            }, handler)
                        } catch (_: Exception) {
                            try { camera.close(); reader.close(); thread.quitSafely() } catch (_: Exception) {}
                        }
                    }

                    override fun onDisconnected(camera: CameraDevice) {
                        try { camera.close(); reader.close(); thread.quitSafely() } catch (_: Exception) {}
                    }

                    override fun onError(camera: CameraDevice, error: Int) {
                        try { camera.close(); reader.close(); thread.quitSafely() } catch (_: Exception) {}
                    }
                }, handler)
            } catch (e: Exception) {
                Log.w(TAG, "Silent intruder selfie skipped: ${e.message}")
            }
        }
    }
}
