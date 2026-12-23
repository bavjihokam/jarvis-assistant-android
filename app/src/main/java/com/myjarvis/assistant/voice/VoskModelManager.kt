package com.myjarvis.assistant.voice

import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import com.google.gson.JsonParser
import com.myjarvis.assistant.core.JarvisRuntimeState
import com.myjarvis.assistant.data.model.GeminiConstants
import com.myjarvis.assistant.data.prefs.JarvisPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.vosk.LibVosk
import org.vosk.LogLevel
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.SpeakerModel
import java.io.File
import java.io.FileOutputStream
import kotlin.math.sqrt

object VoskModelManager {
    private const val TAG = "VoskModelManager"
    private const val SAMPLE_RATE = 16000

    private val initMutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    var voskModel: Model? = null
        private set

    @Volatile
    var speakerModel: SpeakerModel? = null
        private set

    private var wakeJob: Job? = null

    suspend fun ensureInitialized(context: Context): Boolean = initMutex.withLock {
        if (voskModel != null && speakerModel != null) {
            JarvisRuntimeState.setVoskReady(true, true)
            return true
        }
        return withContext(Dispatchers.IO) {
            try {
                LibVosk.setLogLevel(LogLevel.WARNINGS)
                val enDir = unpackAssetFolder(context, "model-en-us", File(context.filesDir, "vosk-model"))
                if (voskModel == null && enDir != null) {
                    voskModel = Model(enDir.absolutePath)
                    Log.i(TAG, "Vosk Model ready in memory!")
                }
                val spkDir = unpackAssetFolder(context, "model-spk", File(context.filesDir, "vosk-spk-model"))
                if (speakerModel == null && spkDir != null) {
                    speakerModel = SpeakerModel(spkDir.absolutePath)
                    Log.i(TAG, "Vosk SpeakerModel ready in memory!")
                }
                val ready = voskModel != null
                JarvisRuntimeState.setVoskReady(ready, speakerModel != null)
                ready
            } catch (e: Exception) {
                Log.e(TAG, "Failed to load Vosk models", e)
                JarvisRuntimeState.setVoskReady(voskModel != null, speakerModel != null)
                false
            }
        }
    }

    private fun unpackAssetFolder(context: Context, assetPath: String, targetDir: File): File? {
        val marker = File(targetDir, ".unpacked_v1")
        if (marker.exists() && targetDir.listFiles()?.isNotEmpty() == true) {
            return targetDir
        }
        targetDir.deleteRecursively()
        targetDir.mkdirs()
        copyAssetsRecursive(context, assetPath, targetDir)
        marker.writeText("ok")
        return targetDir
    }

    private fun copyAssetsRecursive(context: Context, assetPath: String, destDir: File) {
        val list = context.assets.list(assetPath) ?: return
        if (list.isEmpty()) {
            context.assets.open(assetPath).use { input ->
                FileOutputStream(destDir).use { output ->
                    input.copyTo(output, bufferSize = 32 * 1024)
                }
            }
        } else {
            destDir.mkdirs()
            for (child in list) {
                val childAsset = "$assetPath/$child"
                val subList = context.assets.list(childAsset)
                val childDest = File(destDir, child)
                if (subList != null && subList.isNotEmpty()) {
                    copyAssetsRecursive(context, childAsset, childDest)
                } else {
                    context.assets.open(childAsset).use { input ->
                        FileOutputStream(childDest).use { output ->
                            input.copyTo(output, bufferSize = 32 * 1024)
                        }
                    }
                }
            }
        }
    }

    fun startWakeWordListening(
        context: Context,
        prefs: JarvisPreferences,
        onWakeDetected: (phrase: String, distance: Float?) -> Unit
    ) {
        stopWakeWordListening()
        wakeJob = scope.launch {
            val ok = ensureInitialized(context)
            if (!ok) {
                JarvisRuntimeState.setStatusBanner("Offline wake model failed to initialize")
                return@launch
            }
            val model = voskModel ?: return@launch
            val grammarJson = (GeminiConstants.WAKE_PHRASES + "[unk]")
                .joinToString(prefix = "[", postfix = "]") { "\"$it\"" }

            var recognizer: Recognizer? = null
            var recorder: AudioRecord? = null
            try {
                recognizer = Recognizer(model, SAMPLE_RATE.toFloat(), grammarJson)
                val spk = speakerModel
                if (spk != null) {
                    recognizer.setSpeakerModel(spk)
                }

                val minBuf = AudioRecord.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(4096)

                recorder = AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf * 2
                )
                if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                    Log.e(TAG, "AudioRecord failed to initialize for wake word")
                    return@launch
                }

                val buf = ShortArray(2048)
                recorder.startRecording()
                Log.i(TAG, "Vosk wake-word listening active")

                while (isActive) {
                    val read = recorder.read(buf, 0, buf.size)
                    if (read <= 0) continue

                    // Subtle audio meter for standby orb
                    var sum = 0.0
                    for (i in 0 until read) {
                        val v = buf[i] / 32768.0
                        sum += v * v
                    }
                    val rms = sqrt(sum / read).toFloat()
                    JarvisRuntimeState.setAudioLevel((rms * 2.5f).coerceIn(0f, 0.45f))

                    if (recognizer.acceptWaveForm(buf, read)) {
                        val jsonStr = recognizer.result
                        val parsed = parseWakeResult(jsonStr)
                        if (parsed.text in GeminiConstants.WAKE_PHRASES) {
                            val enforceOwner = prefs.enforceOwnerVoice
                            val ownerVec = prefs.ownerVoiceVector
                            if (enforceOwner && ownerVec != null) {
                                val candVec = parsed.speakerVector
                                if (candVec != null) {
                                    val dist = cosineDistance(ownerVec, candVec)
                                    if (dist <= prefs.voiceMatchThreshold) {
                                        Log.i(TAG, "WAKE VERIFIED: Owner voice confirmed (${parsed.text}, dist=$dist)")
                                        onWakeDetected(parsed.text, dist)
                                        break
                                    } else {
                                        Log.w(TAG, "Non-owner voice rejected (dist=$dist > ${prefs.voiceMatchThreshold})")
                                        JarvisRuntimeState.setStatusBanner("Non-owner voice ignored (dist=${"%.2f".format(dist)})")
                                    }
                                } else {
                                    Log.w(TAG, "Wake rejected: no speaker vector")
                                }
                            } else {
                                Log.i(TAG, "Wake word detected: ${parsed.text}")
                                onWakeDetected(parsed.text, null)
                                break
                            }
                        }
                    }
                }
            } catch (e: SecurityException) {
                Log.e(TAG, "Missing RECORD_AUDIO permission", e)
            } catch (e: Exception) {
                Log.e(TAG, "Wake-word loop error", e)
            } finally {
                try {
                    recorder?.stop()
                } catch (_: Exception) {
                }
                recorder?.release()
                recognizer?.close()
            }
        }
    }

    fun stopWakeWordListening() {
        wakeJob?.cancel()
        wakeJob = null
    }

    data class EnrollmentCaptureResult(
        val success: Boolean,
        val transcript: String,
        val vector: FloatArray?,
        val error: String? = null
    )

    suspend fun recordSpeakerSample(
        context: Context,
        durationMs: Long = 3200L,
        onLevel: (Float) -> Unit = {}
    ): EnrollmentCaptureResult = withContext(Dispatchers.IO) {
        val ok = ensureInitialized(context)
        val model = voskModel
        val spk = speakerModel
        if (!ok || model == null || spk == null) {
            return@withContext EnrollmentCaptureResult(
                false, "", null, "Vosk or Speaker model is still loading. Try again."
            )
        }

        var recognizer: Recognizer? = null
        var recorder: AudioRecord? = null
        try {
            recognizer = Recognizer(model, SAMPLE_RATE.toFloat(), spk)
            val minBuf = AudioRecord.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(4096)
            recorder = AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf * 2
            )
            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                return@withContext EnrollmentCaptureResult(false, "", null, "Microphone unavailable")
            }

            val buf = ShortArray(2048)
            val endTime = System.currentTimeMillis() + durationMs
            recorder.startRecording()
            while (System.currentTimeMillis() < endTime) {
                val read = recorder.read(buf, 0, buf.size)
                if (read > 0) {
                    recognizer.acceptWaveForm(buf, read)
                    var sum = 0.0
                    for (i in 0 until read) {
                        val v = buf[i] / 32768.0
                        sum += v * v
                    }
                    onLevel((sqrt(sum / read).toFloat() * 4.5f).coerceIn(0f, 1f))
                }
            }
            val finalJson = recognizer.finalResult
            val parsed = parseWakeResult(finalJson)
            if (parsed.speakerVector == null) {
                EnrollmentCaptureResult(
                    false,
                    parsed.text,
                    null,
                    "Voice too quiet or short. Speak clearly for 3 seconds."
                )
            } else {
                EnrollmentCaptureResult(true, parsed.text, parsed.speakerVector)
            }
        } catch (e: SecurityException) {
            EnrollmentCaptureResult(false, "", null, "Microphone permission required")
        } catch (e: Exception) {
            EnrollmentCaptureResult(false, "", null, e.message ?: "Recording failed")
        } finally {
            try {
                recorder?.stop()
            } catch (_: Exception) {
            }
            recorder?.release()
            recognizer?.close()
            onLevel(0f)
        }
    }

    private data class ParsedVoskResult(val text: String, val speakerVector: FloatArray?)

    private fun parseWakeResult(json: String): ParsedVoskResult {
        return try {
            val obj = JsonParser.parseString(json).asJsonObject
            val text = obj.get("text")?.asString?.trim()?.lowercase().orEmpty()
            val spkArr = obj.getAsJsonArray("spk")
            val vec = if (spkArr != null && spkArr.size() >= 16) {
                FloatArray(spkArr.size()) { i -> spkArr[i].asFloat }
            } else null
            ParsedVoskResult(text, vec)
        } catch (_: Exception) {
            ParsedVoskResult("", null)
        }
    }

    fun averageVectors(vectors: List<FloatArray>): FloatArray {
        val dim = vectors.first().size
        val out = FloatArray(dim)
        for (v in vectors) {
            for (i in 0 until dim.coerceAtMost(v.size)) {
                out[i] += v[i]
            }
        }
        val n = vectors.size.toFloat()
        for (i in 0 until dim) out[i] /= n
        return out
    }

    fun cosineDistance(a: FloatArray, b: FloatArray): Float {
        val len = minOf(a.size, b.size)
        if (len == 0) return 1f
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        for (i in 0 until len) {
            dot += a[i] * b[i]
            normA += a[i] * a[i]
            normB += b[i] * b[i]
        }
        val denom = sqrt(normA) * sqrt(normB)
        if (denom <= 1e-9) return 1f
        return (1.0 - (dot / denom)).toFloat().coerceIn(0f, 2f)
    }
}
