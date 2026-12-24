package com.myjarvis.assistant.background

import android.app.Activity
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.ImageReader
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import com.myjarvis.assistant.JarvisApp
import com.myjarvis.assistant.R
import com.myjarvis.assistant.automation.BatteryGuardianMonitor
import com.myjarvis.assistant.automation.CallerGuardianMonitor
import com.myjarvis.assistant.automation.JarvisToolExecutor
import com.myjarvis.assistant.automation.LocalFastPathRouter
import com.myjarvis.assistant.automation.SensorGestureGuardian
import com.myjarvis.assistant.automation.SmartTriggerMonitor
import com.myjarvis.assistant.camera.CameraVisionController
import com.myjarvis.assistant.core.JarvisRuntimeState
import com.myjarvis.assistant.data.model.ConversationState
import com.myjarvis.assistant.gemini.GeminiLiveClient
import com.myjarvis.assistant.overlay.FloatingOverlayManager
import com.myjarvis.assistant.overlay.TelemetryHudOverlay
import com.myjarvis.assistant.ui.home.MainActivity
import com.myjarvis.assistant.voice.VoskModelManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

class JarvisConversationService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())

    private lateinit var geminiClient: GeminiLiveClient
    private lateinit var toolExecutor: JarvisToolExecutor
    private lateinit var overlayManager: FloatingOverlayManager
    private lateinit var telemetryHud: TelemetryHudOverlay
    private lateinit var sensorGuardian: SensorGestureGuardian
    private lateinit var callerGuardian: CallerGuardianMonitor
    private lateinit var smartTriggerMonitor: SmartTriggerMonitor
    private lateinit var fastPathRouter: LocalFastPathRouter
    private lateinit var cameraVision: CameraVisionController

    private var wakeLock: PowerManager.WakeLock? = null
    private var micJob: Job? = null
    private var audioPlayJob: Job? = null
    private var audioQueue: Channel<ByteArray>? = null
    private var screenLoopJob: Job? = null
    private var audioTrack: AudioTrack? = null
    @Volatile
    private var isSpeakerPlayingNow: Boolean = false
    @Volatile
    private var lastSpeakerAudioMs: Long = 0L

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var captureThread: HandlerThread? = null

    private val assistantTextBuffer = StringBuilder()
    private val userTextBuffer = StringBuilder()
    private var toolCallsThisTurn = 0

    private val batteryGuardianReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val alert = BatteryGuardianMonitor.checkAndNotify(context, intent)
            if (!alert.isNullOrBlank()) {
                fastPathRouter.speakLocal(alert)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        val app = JarvisApp.instance
        overlayManager = FloatingOverlayManager(this, app.prefs)
        telemetryHud = TelemetryHudOverlay(this)
        fastPathRouter = LocalFastPathRouter(this, app.prefs)
        sensorGuardian = SensorGestureGuardian(
            context = this,
            onWakeRequested = { mainHandler.post { startLiveConversation() } },
            onSilenceRequested = { mainHandler.post { enterStandbyMode() } },
            onSpeakLocal = { msg -> fastPathRouter.speakLocal(msg) }
        )
        callerGuardian = CallerGuardianMonitor(this)
        smartTriggerMonitor = SmartTriggerMonitor(this) { msg -> fastPathRouter.speakLocal(msg) }
        cameraVision = CameraVisionController(this) { jpeg ->
            JarvisRuntimeState.latestScreenFrameJpeg = jpeg
            JarvisRuntimeState.latestScreenFrameTimeMs = System.currentTimeMillis()
            if (geminiClient.isConnected) {
                geminiClient.sendScreenFrame(jpeg)
            }
        }
        toolExecutor = JarvisToolExecutor(this, app.prefs, app.memoryDb) {
            enterStandbyMode()
        }
        geminiClient = GeminiLiveClient(app.prefs, app.memoryDb, geminiListener)

        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "JARVIS::ConversationLock")

        // Pre-warm offline Vosk & Speaker models
        scope.launch {
            VoskModelManager.ensureInitialized(applicationContext)
        }
        try {
            registerReceiver(batteryGuardianReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        } catch (_: Exception) {
        }
        sensorGuardian.startOrRefresh()
        callerGuardian.start()
        smartTriggerMonitor.start()
        if (app.prefs.telemetryHudEnabled) {
            mainHandler.post { telemetryHud.show() }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_START_CONVERSATION
        startForegroundSafe(withProjection = action == ACTION_START_SCREEN_SHARE || mediaProjection != null)

        when (action) {
            ACTION_START_CONVERSATION -> startLiveConversation()
            ACTION_ENTER_STANDBY -> enterStandbyMode()
            ACTION_STOP_ALL -> stopEverything()
            ACTION_TOGGLE_MUTE -> {
                val next = !JarvisRuntimeState.isMicMuted.value
                JarvisRuntimeState.setMicMuted(next)
            }
            ACTION_SEND_TEXT -> {
                val text = intent?.getStringExtra(EXTRA_TEXT).orEmpty().trim()
                if (text.isNotEmpty()) handleTextInput(text)
            }
            ACTION_START_SCREEN_SHARE -> {
                val resCode = intent?.getIntExtra(EXTRA_PROJECTION_CODE, Activity.RESULT_CANCELED)
                    ?: Activity.RESULT_CANCELED
                @Suppress("DEPRECATION")
                val data = intent?.getParcelableExtra<Intent>(EXTRA_PROJECTION_DATA)
                if (resCode == Activity.RESULT_OK && data != null) {
                    startScreenShare(resCode, data)
                }
            }
            ACTION_STOP_SCREEN_SHARE -> stopScreenShare()
            ACTION_START_CAMERA_VISION -> {
                val front = intent?.getBooleanExtra(EXTRA_CAMERA_FRONT, false) ?: false
                startForegroundSafe(withProjection = mediaProjection != null, withCamera = true)
                cameraVision.start(front = front)
                JarvisRuntimeState.setStatusBanner("Camera Vision is LIVE (${if (front) "Front" else "Rear"} camera).")
            }
            ACTION_FLIP_CAMERA_VISION -> cameraVision.flipCamera()
            ACTION_STOP_CAMERA_VISION -> {
                cameraVision.stop()
                JarvisRuntimeState.setStatusBanner(null)
            }
            ACTION_REFRESH_OVERLAY -> mainHandler.post {
                if (JarvisApp.instance.prefs.overlayEnabled) overlayManager.show() else overlayManager.hide()
            }
            ACTION_REFRESH_TELEMETRY_HUD -> mainHandler.post {
                if (JarvisApp.instance.prefs.telemetryHudEnabled) telemetryHud.show() else telemetryHud.hide()
            }
            ACTION_REFRESH_SENSORS -> {
                sensorGuardian.startOrRefresh()
            }
        }
        return START_STICKY
    }

    private fun startForegroundSafe(withProjection: Boolean, withCamera: Boolean = false) {
        val notif = buildNotification(JarvisRuntimeState.state.value.badgeText)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            var types = ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            if (withProjection) {
                types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            }
            if (withCamera && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
            }
            try {
                startForeground(NOTIF_ID, notif, types)
            } catch (e: Exception) {
                Log.w(TAG, "Fallback foreground start", e)
                startForeground(NOTIF_ID, notif)
            }
        } else {
            startForeground(NOTIF_ID, notif)
        }
    }

    private fun startLiveConversation() {
        VoskModelManager.stopWakeWordListening()
        acquireWakeLock()
        updateState(ConversationState.CONNECTING)
        JarvisRuntimeState.setStatusBanner(null)
        mainHandler.post { if (JarvisApp.instance.prefs.overlayEnabled) overlayManager.show() }
        geminiClient.connect()
    }

    private fun enterStandbyMode() {
        stopMicStreaming()
        geminiClient.disconnect()
        stopAudioTrack()
        updateState(ConversationState.STANDBY)
        JarvisRuntimeState.setJarvisText("Standby active. Say \"Hey Jarvis\" to wake me up.")
        mainHandler.post { if (JarvisApp.instance.prefs.overlayEnabled) overlayManager.show() }

        val prefs = JarvisApp.instance.prefs
        if (prefs.wakeWordEnabled) {
            VoskModelManager.startWakeWordListening(applicationContext, prefs) { phrase, _ ->
                Log.i(TAG, "Woken by offline phrase: $phrase")
                JarvisRuntimeState.setUserText(phrase)
                startLiveConversation()
            }
        }
    }

    private fun handleTextInput(text: String) {
        JarvisRuntimeState.setUserText(text)
        JarvisApp.instance.memoryDb.addChatTurn("user", text)
        JarvisApp.instance.memoryDb.extractAndSaveFromUtterance(text)?.let {
            JarvisRuntimeState.setStatusBanner(it)
        }
        // Instant 0.2s Offline Fast-Path check!
        fastPathRouter.tryExecuteLocally(text)?.let { localReply ->
            JarvisRuntimeState.setJarvisText(localReply)
            JarvisApp.instance.memoryDb.addChatTurn("jarvis", localReply)
            fastPathRouter.speakLocal(localReply)
            return
        }
        if (!geminiClient.isConnected) {
            startLiveConversation()
            scope.launch {
                repeat(80) {
                    if (geminiClient.isConnected) {
                        geminiClient.sendTextTurn(text)
                        updateState(ConversationState.THINKING)
                        return@launch
                    }
                    delay(50)
                }
            }
        } else {
            geminiClient.sendTextTurn(text)
            updateState(ConversationState.THINKING)
        }
    }

    private fun stopEverything() {
        VoskModelManager.stopWakeWordListening()
        stopMicStreaming()
        stopScreenShare()
        cameraVision.stop()
        geminiClient.disconnect()
        stopAudioTrack()
        releaseWakeLock()
        mainHandler.post { overlayManager.hide() }
        JarvisRuntimeState.clearTask()
        updateState(ConversationState.OFF)
        JarvisRuntimeState.setJarvisText("JARVIS powered off. Tap the Orb to start.")
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private val geminiListener = object : GeminiLiveClient.Listener {
        override fun onSetupComplete() {
            toolCallsThisTurn = 0
            updateState(ConversationState.LISTENING)
            JarvisRuntimeState.setJarvisText("Connected. Say your request or \"Hey Jarvis\".")
            initAudioTrack()
            startMicStreaming()
        }

        override fun onAudioChunk(pcm24kBytes: ByteArray) {
            if (JarvisApp.instance.prefs.silentExecutionMode &&
                JarvisRuntimeState.state.value == ConversationState.EXECUTING
            ) return
            lastSpeakerAudioMs = System.currentTimeMillis()
            if (JarvisRuntimeState.state.value != ConversationState.SPEAKING) {
                updateState(ConversationState.SPEAKING)
            }
            // Non-blocking enqueue so OkHttp WebSocket thread never stalls
            audioQueue?.trySend(pcm24kBytes)
        }

        override fun onUserTranscript(text: String) {
            userTextBuffer.append(text)
            val combined = userTextBuffer.toString().trim()
            JarvisRuntimeState.setUserText(combined)
            JarvisApp.instance.memoryDb.extractAndSaveFromUtterance(combined)
        }

        override fun onAssistantTranscript(text: String) {
            assistantTextBuffer.append(text)
            JarvisRuntimeState.setJarvisText(assistantTextBuffer.toString().trim())
        }

        override fun onTurnComplete() {
            val u = userTextBuffer.toString().trim()
            if (u.isNotEmpty()) {
                JarvisApp.instance.memoryDb.addChatTurn("user", u)
                userTextBuffer.clear()
            }
            val a = assistantTextBuffer.toString().trim()
            if (a.isNotEmpty()) {
                JarvisApp.instance.memoryDb.addChatTurn("jarvis", a)
                assistantTextBuffer.clear()
            }
            toolCallsThisTurn = 0
            if (geminiClient.isConnected && !isSpeakerPlayingNow) {
                updateState(ConversationState.LISTENING)
            }
        }

        override fun onInterrupted() {
            // Instant barge-in flush without expensive AudioTrack recreate
            while (audioQueue?.tryReceive()?.isSuccess == true) { /* drain pending chunks */ }
            isSpeakerPlayingNow = false
            try {
                audioTrack?.pause()
                audioTrack?.flush()
                audioTrack?.play()
            } catch (_: Exception) {
                initAudioTrack()
            }
            assistantTextBuffer.clear()
            updateState(ConversationState.LISTENING)
        }

        override fun onToolCalls(calls: List<GeminiLiveClient.ToolCallRequest>) {
            scope.launch {
                updateState(ConversationState.EXECUTING)
                val responses = mutableListOf<Pair<GeminiLiveClient.ToolCallRequest, com.google.gson.JsonObject>>()
                for (call in calls) {
                    toolCallsThisTurn++
                    if (toolCallsThisTurn > 15) {
                        val stopObj = com.google.gson.JsonObject().apply {
                            addProperty("success", false)
                            addProperty("message", "STOPPED: safety limit reached for consecutive tool calls.")
                        }
                        responses.add(call to stopObj)
                        break
                    }
                    if (!JarvisRuntimeState.taskProgress.value.active) {
                        JarvisRuntimeState.startTask(call.name)
                    }
                    mainHandler.post { overlayManager.updateState(ConversationState.EXECUTING, "Running ${call.name}...") }
                    val res = toolExecutor.execute(call)
                    responses.add(call to res)
                    JarvisApp.instance.memoryDb.addChatTurn(
                        "tool",
                        "${call.name} → ${res.get("message")?.asString.orEmpty()}"
                    )
                }
                geminiClient.sendToolResponses(responses)
                if (JarvisRuntimeState.state.value == ConversationState.EXECUTING) {
                    updateState(ConversationState.THINKING)
                }
            }
        }

        override fun onError(message: String) {
            stopMicStreaming()
            updateState(ConversationState.ERROR)
            JarvisRuntimeState.setJarvisText(message)
            JarvisRuntimeState.setStatusBanner(message)
        }

        override fun onDisconnected(reason: String) {
            stopMicStreaming()
            if (JarvisRuntimeState.state.value != ConversationState.OFF &&
                JarvisRuntimeState.state.value != ConversationState.STANDBY
            ) {
                updateState(ConversationState.STANDBY)
            }
        }
    }

    private fun startMicStreaming() {
        stopMicStreaming()
        micJob = scope.launch {
            val rate = 16000
            val minBuf = AudioRecord.getMinBufferSize(
                rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(3200)
            var recorder: AudioRecord? = null
            var aec: AcousticEchoCanceler? = null
            try {
                // VOICE_RECOGNITION gives crystal-clear far-field speech on MediaTek/ColorOS
                // (avoids VOICE_COMMUNICATION earpiece attenuation and muffled NoiseSuppressor)
                recorder = AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    rate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf * 2
                )
                if (AcousticEchoCanceler.isAvailable()) {
                    aec = AcousticEchoCanceler.create(recorder.audioSessionId)
                    aec?.enabled = true
                }
                if (recorder.state != AudioRecord.STATE_INITIALIZED) return@launch
                val shorts = ShortArray(640) // 40ms ultra-low-latency chunks
                val bytes = ByteArray(shorts.size * 2)
                val gainBoost = 1.45f
                val preRoll = ArrayDeque<ByteArray>(6) // 200ms pre-roll so first syllable is never clipped
                var noiseFloor = 0.015f
                var userSpeaking = false
                var speechFrames = 0
                var silentFramesAfterSpeech = 0
                recorder.startRecording()

                while (isActive && geminiClient.isConnected) {
                    val read = recorder.read(shorts, 0, shorts.size)
                    if (read <= 0) continue
                    if (JarvisRuntimeState.isMicMuted.value) {
                        JarvisRuntimeState.setAudioLevel(0f)
                        if (userSpeaking) {
                            userSpeaking = false
                            speechFrames = 0
                            silentFramesAfterSpeech = 0
                            geminiClient.sendAudioStreamEnd()
                        }
                        preRoll.clear()
                        continue
                    }

                    var sum = 0.0
                    val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
                    bb.clear()
                    for (i in 0 until read) {
                        val boosted = (shorts[i] * gainBoost).toInt().coerceIn(-32768, 32767).toShort()
                        bb.putShort(boosted)
                        val norm = boosted / 32768.0
                        sum += norm * norm
                    }
                    val rms = sqrt(sum / read).toFloat()
                    val chunk = bytes.copyOf(read * 2)

                    // Smart Echo Gate: while AudioTrack is ACTUALLY playing (plus 380ms room reverb tail),
                    // block loudspeaker echo unless user speaks loudly close to mic for intentional barge-in.
                    val isSpeakingNow = isSpeakerPlayingNow ||
                        (System.currentTimeMillis() - lastSpeakerAudioMs) < 380L
                    if (isSpeakingNow) {
                        if (rms < 0.28f) {
                            userSpeaking = false
                            speechFrames = 0
                            silentFramesAfterSpeech = 0
                            preRoll.clear()
                            continue
                        }
                    }

                    val startThresh = maxOf(noiseFloor * 2.4f, 0.032f)
                    val keepThresh = maxOf(noiseFloor * 1.65f, 0.020f)

                    if (!userSpeaking) {
                        // Track ambient room noise floor smoothly while user is quiet
                        if (rms < startThresh) {
                            noiseFloor = (noiseFloor * 0.92f + rms * 0.08f).coerceIn(0.005f, 0.075f)
                            if (preRoll.size >= 5) preRoll.removeFirst()
                            preRoll.addLast(chunk)
                            JarvisRuntimeState.setAudioLevel((rms * 2.0f).coerceIn(0f, 0.15f))
                            // Do NOT flood Gemini with idle fan/room hiss
                            continue
                        } else {
                            // Speech started! Flush 200ms pre-roll + stream live voice immediately
                            userSpeaking = true
                            speechFrames = 1
                            silentFramesAfterSpeech = 0
                            if (JarvisRuntimeState.state.value != ConversationState.LISTENING && !isSpeakingNow) {
                                updateState(ConversationState.LISTENING)
                            }
                            while (preRoll.isNotEmpty()) {
                                geminiClient.sendPcmAudio(preRoll.removeFirst())
                            }
                            geminiClient.sendPcmAudio(chunk)
                            JarvisRuntimeState.setAudioLevel((rms * 4.5f).coerceIn(0.15f, 1f))
                        }
                    } else {
                        // Actively streaming user speech (and short trailing tail)
                        geminiClient.sendPcmAudio(chunk)
                        if (!isSpeakingNow) {
                            JarvisRuntimeState.setAudioLevel((rms * 4.5f).coerceIn(0.05f, 1f))
                        }
                        if (rms >= keepThresh) {
                            speechFrames++
                            silentFramesAfterSpeech = 0
                        } else {
                            silentFramesAfterSpeech++
                            // 16 frames * 40ms = 640ms clear silence → instant server turn commit!
                            if (silentFramesAfterSpeech >= 16) {
                                val hadRealSpeech = speechFrames >= 3
                                userSpeaking = false
                                speechFrames = 0
                                silentFramesAfterSpeech = 0
                                preRoll.clear()
                                if (hadRealSpeech) {
                                    geminiClient.sendAudioStreamEnd()
                                    if (JarvisRuntimeState.state.value == ConversationState.LISTENING) {
                                        updateState(ConversationState.THINKING)
                                    }
                                }
                            }
                        }
                    }
                }
            } catch (e: SecurityException) {
                Log.e(TAG, "Mic permission missing", e)
            } catch (e: Exception) {
                Log.e(TAG, "Mic streaming error", e)
            } finally {
                try {
                    aec?.release()
                    recorder?.stop()
                } catch (_: Exception) {
                }
                recorder?.release()
            }
        }
    }

    private fun stopMicStreaming() {
        micJob?.cancel()
        micJob = null
    }

    private fun initAudioTrack() {
        stopAudioTrack()
        val rate = 24000
        val minBuf = AudioTrack.getMinBufferSize(
            rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(2400)
        val builder = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(rate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(minBuf)
            .setTransferMode(AudioTrack.MODE_STREAM)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
        }
        audioTrack = builder.build()
        audioTrack?.play()

        val queue = Channel<ByteArray>(Channel.UNLIMITED)
        audioQueue = queue
        audioPlayJob = scope.launch {
            for (chunk in queue) {
                isSpeakerPlayingNow = true
                lastSpeakerAudioMs = System.currentTimeMillis()
                playAudioChunk(chunk)
                lastSpeakerAudioMs = System.currentTimeMillis()
                if (queue.isEmpty) {
                    isSpeakerPlayingNow = false
                    if (geminiClient.isConnected && JarvisRuntimeState.state.value == ConversationState.SPEAKING) {
                        updateState(ConversationState.LISTENING)
                    }
                }
            }
            isSpeakerPlayingNow = false
        }
    }

    private fun playAudioChunk(pcmBytes: ByteArray) {
        val track = audioTrack ?: return
        try {
            track.write(pcmBytes, 0, pcmBytes.size)
            // Compute output RMS for glowing Orb animation
            val bb = ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN)
            val count = pcmBytes.size / 2
            var sum = 0.0
            for (i in 0 until count step 4) {
                val s = bb.getShort(i * 2) / 32768.0
                sum += s * s
            }
            val rms = sqrt(sum / (count / 4).coerceAtLeast(1)).toFloat()
            JarvisRuntimeState.setAudioLevel((rms * 4.2f).coerceIn(0.08f, 1f))
        } catch (_: Exception) {
        }
    }

    private fun stopAudioTrack() {
        isSpeakerPlayingNow = false
        audioPlayJob?.cancel()
        audioPlayJob = null
        audioQueue?.close()
        audioQueue = null
        try {
            audioTrack?.pause()
            audioTrack?.flush()
            audioTrack?.release()
        } catch (_: Exception) {
        }
        audioTrack = null
    }

    private fun startScreenShare(resultCode: Int, data: Intent) {
        stopScreenShare()
        try {
            val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val projection = mpm.getMediaProjection(resultCode, data) ?: return
            mediaProjection = projection
            val dm = resources.displayMetrics
            val width = (dm.widthPixels / 2).coerceAtLeast(360)
            val height = (dm.heightPixels / 2).coerceAtLeast(640)

            captureThread = HandlerThread("JarvisScreenCaptureThread").apply { start() }
            val handler = Handler(captureThread!!.looper)
            imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
            virtualDisplay = projection.createVirtualDisplay(
                "JarvisScreenMirror",
                width, height, dm.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                imageReader!!.surface, null, handler
            )
            JarvisRuntimeState.setScreenShareActive(true)
            JarvisRuntimeState.setStatusBanner("Screen sharing is live. JARVIS is receiving screen frames.")

            screenLoopJob = scope.launch {
                while (isActive && JarvisRuntimeState.screenShareActive.value) {
                    delay(1250)
                    if (JarvisRuntimeState.privacyPausedPackage.value != null) continue
                    val img = imageReader?.acquireLatestImage() ?: continue
                    try {
                        val plane = img.planes[0]
                        val buf = plane.buffer
                        val pixelStride = plane.pixelStride
                        val rowStride = plane.rowStride
                        val rowPadding = rowStride - pixelStride * width
                        val bmp = Bitmap.createBitmap(
                            width + rowPadding / pixelStride, height, Bitmap.Config.ARGB_8888
                        )
                        bmp.copyPixelsFromBuffer(buf)
                        val cropped = Bitmap.createBitmap(bmp, 0, 0, width, height)
                        val baos = ByteArrayOutputStream()
                        cropped.compress(Bitmap.CompressFormat.JPEG, 65, baos)
                        val jpeg = baos.toByteArray()
                        bmp.recycle()
                        cropped.recycle()
                        JarvisRuntimeState.latestScreenFrameJpeg = jpeg
                        JarvisRuntimeState.latestScreenFrameTimeMs = System.currentTimeMillis()
                        if (geminiClient.isConnected) {
                            geminiClient.sendScreenFrame(jpeg)
                        }
                    } catch (_: Exception) {
                    } finally {
                        img.close()
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed starting screen share", e)
            JarvisRuntimeState.setStatusBanner("Screen Share failed: ${e.message}")
            stopScreenShare()
        }
    }

    private fun stopScreenShare() {
        screenLoopJob?.cancel()
        screenLoopJob = null
        try {
            virtualDisplay?.release()
            imageReader?.close()
            mediaProjection?.stop()
            captureThread?.quitSafely()
        } catch (_: Exception) {
        }
        virtualDisplay = null
        imageReader = null
        mediaProjection = null
        captureThread = null
        JarvisRuntimeState.setScreenShareActive(false)
    }

    private fun updateState(newState: ConversationState) {
        JarvisRuntimeState.setState(newState)
        mainHandler.post { overlayManager.updateState(newState) }
        val nm = getSystemService(android.app.NotificationManager::class.java)
        nm.notify(NOTIF_ID, buildNotification(newState.badgeText))
    }

    private fun buildNotification(statusText: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this, 1,
            Intent(this, JarvisConversationService::class.java).setAction(ACTION_STOP_ALL),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, JarvisApp.CHANNEL_CONVERSATION)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("JARVIS")
            .setContentText(statusText)
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(0, "Power Off", stopIntent)
            .build()
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == false) {
            wakeLock?.acquire(60 * 60 * 1000L)
        }
    }

    private fun releaseWakeLock() {
        if (wakeLock?.isHeld == true) {
            wakeLock?.release()
        }
    }

    override fun onDestroy() {
        try { unregisterReceiver(batteryGuardianReceiver) } catch (_: Exception) {}
        try { sensorGuardian.stop() } catch (_: Exception) {}
        try { callerGuardian.stop() } catch (_: Exception) {}
        try { smartTriggerMonitor.stop() } catch (_: Exception) {}
        try { mainHandler.post { telemetryHud.hide() } } catch (_: Exception) {}
        stopEverything()
        fastPathRouter.shutdown()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val TAG = "JarvisService"
        private const val NOTIF_ID = 1042

        const val ACTION_START_CONVERSATION = "com.myjarvis.assistant.START_CONVERSATION"
        const val ACTION_ENTER_STANDBY = "com.myjarvis.assistant.ENTER_STANDBY"
        const val ACTION_STOP_ALL = "com.myjarvis.assistant.STOP_ALL"
        const val ACTION_TOGGLE_MUTE = "com.myjarvis.assistant.TOGGLE_MUTE"
        const val ACTION_SEND_TEXT = "com.myjarvis.assistant.SEND_TEXT"
        const val ACTION_START_SCREEN_SHARE = "com.myjarvis.assistant.START_SCREEN_SHARE"
        const val ACTION_STOP_SCREEN_SHARE = "com.myjarvis.assistant.STOP_SCREEN_SHARE"
        const val ACTION_START_CAMERA_VISION = "com.myjarvis.assistant.START_CAMERA_VISION"
        const val ACTION_FLIP_CAMERA_VISION = "com.myjarvis.assistant.FLIP_CAMERA_VISION"
        const val ACTION_STOP_CAMERA_VISION = "com.myjarvis.assistant.STOP_CAMERA_VISION"
        const val ACTION_REFRESH_OVERLAY = "com.myjarvis.assistant.REFRESH_OVERLAY"
        const val ACTION_REFRESH_TELEMETRY_HUD = "com.myjarvis.assistant.REFRESH_TELEMETRY_HUD"
        const val ACTION_REFRESH_SENSORS = "com.myjarvis.assistant.REFRESH_SENSORS"

        const val EXTRA_TEXT = "extra_text"
        const val EXTRA_PROJECTION_CODE = "extra_proj_code"
        const val EXTRA_PROJECTION_DATA = "extra_proj_data"
        const val EXTRA_CAMERA_FRONT = "extra_camera_front"

        fun sendAction(context: Context, action: String, extras: (Intent.() -> Unit)? = null) {
            val i = Intent(context, JarvisConversationService::class.java).setAction(action)
            extras?.invoke(i)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(i)
            } else {
                context.startService(i)
            }
        }
    }
}
