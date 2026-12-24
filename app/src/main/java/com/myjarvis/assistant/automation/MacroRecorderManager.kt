package com.myjarvis.assistant.automation

import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.view.accessibility.AccessibilityEvent
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.myjarvis.assistant.JarvisApp
import com.myjarvis.assistant.automation.accessibility.JarvisAccessibilityService
import com.myjarvis.assistant.core.JarvisRuntimeState
import com.myjarvis.assistant.data.memory.MacroRecord
import com.myjarvis.assistant.data.model.GeminiConstants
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

data class MacroStep(
    val type: String, // "open_app", "click", "scroll"
    val packageName: String = "",
    val label: String = "",
    val xNorm: Int = 500,
    val yNorm: Int = 500,
    val direction: String = "down",
    val delayMs: Long = 1100L
)

object MacroRecorderManager {
    private val gson = Gson()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _isReplaying = MutableStateFlow(false)
    val isReplaying: StateFlow<Boolean> = _isReplaying.asStateFlow()

    private val _recordedSteps = MutableStateFlow<List<MacroStep>>(emptyList())
    val recordedSteps: StateFlow<List<MacroStep>> = _recordedSteps.asStateFlow()

    private val _statusText = MutableStateFlow("Idle")
    val statusText: StateFlow<String> = _statusText.asStateFlow()

    private var lastEventMs = 0L
    private var lastPackage = ""
    private var replayJob: Job? = null

    fun startRecording(): String {
        stopReplay()
        _recordedSteps.value = emptyList()
        lastEventMs = System.currentTimeMillis()
        lastPackage = ""
        _isRecording.value = true
        _statusText.value = "Recording taps, scrolls & app opens..."
        JarvisRuntimeState.setStatusBanner("Macro Recorder ACTIVE — perform your steps, then tap Stop.")
        return "Macro recording started! Perform your steps on screen, then say 'stop recording macro'."
    }

    fun stopRecording(saveName: String? = null): String {
        _isRecording.value = false
        val steps = _recordedSteps.value
        JarvisRuntimeState.setStatusBanner(null)
        if (steps.isEmpty()) {
            _statusText.value = "No steps captured"
            return "Macro recording stopped (0 steps captured)."
        }
        val name = saveName?.trim().orEmpty()
        return if (name.isNotEmpty()) {
            val json = gson.toJson(steps)
            JarvisApp.instance.memoryDb.saveMacro(name, json)
            _statusText.value = "Saved '$name' (${steps.size} steps)"
            "Saved macro '$name' with ${steps.size} steps!"
        } else {
            _statusText.value = "Captured ${steps.size} steps — ready to save"
            "Captured ${steps.size} steps. Give it a name in Macro Studio to save."
        }
    }

    fun saveCurrentDraft(name: String): Boolean {
        val steps = _recordedSteps.value
        if (steps.isEmpty() || name.isBlank()) return false
        JarvisApp.instance.memoryDb.saveMacro(name.trim(), gson.toJson(steps))
        _statusText.value = "Saved '$name' (${steps.size} steps)"
        return true
    }

    fun onAccessibilityEvent(context: Context, event: AccessibilityEvent) {
        if (!_isRecording.value) return
        val pkg = event.packageName?.toString().orEmpty()
        if (pkg.isBlank() || pkg == context.packageName || pkg == "com.android.systemui") return
        // Strict Privacy Shield: NEVER record banking/UPI/payment apps!
        if (pkg in GeminiConstants.SENSITIVE_PACKAGES) return

        val now = System.currentTimeMillis()
        if (now - lastEventMs < 350L) return

        val dm = context.resources.displayMetrics
        val w = dm.widthPixels.coerceAtLeast(1)
        val h = dm.heightPixels.coerceAtLeast(1)

        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                if (pkg != lastPackage && !pkg.contains("launcher", ignoreCase = true)) {
                    lastPackage = pkg
                    lastEventMs = now
                    val appLabel = try {
                        val pm = context.packageManager
                        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
                    } catch (_: Exception) { pkg.substringAfterLast('.') }
                    appendStep(MacroStep(type = "open_app", packageName = pkg, label = appLabel, delayMs = 1500L))
                }
            }
            AccessibilityEvent.TYPE_VIEW_CLICKED -> {
                val src = event.source
                val text = src?.text?.toString()?.trim().orEmpty()
                    .ifBlank { src?.contentDescription?.toString()?.trim().orEmpty() }
                    .ifBlank { event.text.joinToString(" ").trim() }
                    .take(48)
                val rect = Rect()
                src?.getBoundsInScreen(rect)
                val xNorm = if (!rect.isEmpty) ((rect.centerX().toFloat() / w) * 1000).toInt().coerceIn(20, 980) else 500
                val yNorm = if (!rect.isEmpty) ((rect.centerY().toFloat() / h) * 1000).toInt().coerceIn(20, 980) else 500
                lastEventMs = now
                appendStep(MacroStep(type = "click", packageName = pkg, label = text.ifBlank { "Tap ($xNorm,$yNorm)" }, xNorm = xNorm, yNorm = yNorm))
            }
            AccessibilityEvent.TYPE_VIEW_SCROLLED -> {
                if (now - lastEventMs > 1200L) {
                    lastEventMs = now
                    appendStep(MacroStep(type = "scroll", packageName = pkg, label = "Scroll down", direction = "down"))
                }
            }
        }
    }

    private fun appendStep(step: MacroStep) {
        val current = _recordedSteps.value
        if (current.size >= 40) return
        _recordedSteps.value = current + step
        _statusText.value = "Recorded ${current.size + 1} steps: ${step.type} (${step.label})"
    }

    fun parseSteps(json: String): List<MacroStep> = try {
        val type = object : TypeToken<List<MacroStep>>() {}.type
        gson.fromJson(json, type) ?: emptyList()
    } catch (_: Exception) {
        emptyList()
    }

    fun replayMacro(context: Context, macro: MacroRecord): String {
        val acc = JarvisAccessibilityService.instance
            ?: return "Enable JARVIS Accessibility Service first to replay macros."
        val steps = parseSteps(macro.stepsJson)
        if (steps.isEmpty()) return "Macro '${macro.name}' has no steps."
        stopReplay()
        _isReplaying.value = true
        JarvisRuntimeState.startTask("Macro: ${macro.name}")
        _statusText.value = "Replaying '${macro.name}' (${steps.size} steps)..."

        replayJob = scope.launch {
            try {
                for ((idx, step) in steps.withIndex()) {
                    if (!isActive) break
                    if (step.packageName in GeminiConstants.SENSITIVE_PACKAGES ||
                        acc.currentForegroundPackage() in GeminiConstants.SENSITIVE_PACKAGES
                    ) {
                        _statusText.value = "Aborted: Privacy Shield protected app detected."
                        break
                    }
                    val desc = "Step ${idx + 1}/${steps.size}: ${step.type} ${step.label}"
                    _statusText.value = desc
                    JarvisRuntimeState.updateTaskStep(desc)
                    when (step.type) {
                        "open_app" -> {
                            val launch = context.packageManager.getLaunchIntentForPackage(step.packageName)
                            if (launch != null) {
                                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                context.startActivity(launch)
                            }
                        }
                        "click" -> {
                            val res = if (step.label.isNotBlank() && !step.label.startsWith("Tap (")) {
                                acc.clickElement(targetName = step.label)
                            } else {
                                false to ""
                            }
                            if (!res.first) {
                                acc.clickElement(xNorm = step.xNorm, yNorm = step.yNorm)
                            }
                        }
                        "scroll" -> acc.scrollScreen(step.direction.ifBlank { "down" })
                    }
                    delay(step.delayMs.coerceIn(700L, 3000L))
                }
                _statusText.value = "Macro '${macro.name}' completed!"
                JarvisRuntimeState.finishTask("Macro '${macro.name}' finished")
            } finally {
                _isReplaying.value = false
            }
        }
        return "Replaying macro '${macro.name}' (${steps.size} steps)."
    }

    fun stopReplay() {
        replayJob?.cancel()
        replayJob = null
        _isReplaying.value = false
        JarvisRuntimeState.finishTask("Macro stopped")
    }
}
