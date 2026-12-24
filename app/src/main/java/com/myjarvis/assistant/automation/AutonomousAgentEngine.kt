package com.myjarvis.assistant.automation

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import com.google.gson.JsonParser
import com.myjarvis.assistant.JarvisApp
import com.myjarvis.assistant.automation.accessibility.JarvisAccessibilityService
import com.myjarvis.assistant.core.JarvisRuntimeState
import com.myjarvis.assistant.data.model.GeminiConstants
import com.myjarvis.assistant.gemini.GeminiRestChatClient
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
 * JARVIS v6.0 Autonomous Visual Agent ("Auto-Pilot / God Mode").
 * Plan -> Inspect UI Tree (+ Screen Eye) -> Gemini Next-Action JSON -> Execute -> Verify loop.
 * Strictly respects Privacy Shield: NEVER automates banking/UPI/payment apps.
 */
object AutonomousAgentEngine {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _currentGoal = MutableStateFlow("")
    val currentGoal: StateFlow<String> = _currentGoal.asStateFlow()

    private val _stepLogs = MutableStateFlow<List<String>>(emptyList())
    val stepLogs: StateFlow<List<String>> = _stepLogs.asStateFlow()

    private var agentJob: Job? = null

    fun startGoal(context: Context, goal: String, useVisualEyes: Boolean = true): String {
        val cleanGoal = goal.trim()
        if (cleanGoal.isEmpty()) return "Please provide a goal for Auto-Pilot."
        val acc = JarvisAccessibilityService.instance
            ?: return "Enable JARVIS Accessibility Service first for Auto-Pilot."
        val prefs = JarvisApp.instance.prefs
        if (prefs.geminiApiKey.isBlank()) {
            return "Configure your Gemini API Key in Settings first."
        }
        // Guard against payment/UPI goals explicitly
        val lower = cleanGoal.lowercase()
        if (Regex("\\b(pay|upi|gpay|phonepe|paytm|bhim|bank transfer|send money|netbanking|pin)\\b").containsMatchIn(lower)) {
            return "Privacy Shield blocked: Auto-Pilot never automates banking, UPI, or payment apps."
        }

        stop()
        _isRunning.value = true
        _currentGoal.value = cleanGoal
        _stepLogs.value = listOf("🚀 Mission started: $cleanGoal")
        JarvisRuntimeState.startTask("Auto-Pilot: $cleanGoal")
        JarvisRuntimeState.setStatusBanner("Auto-Pilot ACTIVE: $cleanGoal")

        agentJob = scope.launch {
            val history = mutableListOf<String>()
            try {
                for (stepNum in 1..14) {
                    if (!isActive) break

                    val fgPkg = acc.currentForegroundPackage()
                    if (fgPkg in GeminiConstants.SENSITIVE_PACKAGES) {
                        log("🛡️ Privacy Shield aborted on sensitive app ($fgPkg).")
                        break
                    }

                    val (uiTree, _) = acc.inspectScreen(maxItems = 85)
                    // Capture live Screen Eye JPEG on EVERY step so Omni-Agent truly SEES the screen!
                    val screenJpeg = if (useVisualEyes) acc.captureScreenJpegSuspend() else null

                    JarvisRuntimeState.updateTaskStep("Step $stepNum: Analyzing screen...")
                    val (ok, raw) = GeminiRestChatClient.decideAutopilotStep(
                        prefs = prefs,
                        goal = cleanGoal,
                        uiSummary = uiTree,
                        previousSteps = history,
                        screenJpeg = screenJpeg
                    )
                    if (!ok) {
                        log("⚠️ Gemini error: $raw")
                        break
                    }

                    val cleanJson = raw.trim()
                        .removePrefix("```json")
                        .removePrefix("```")
                        .removeSuffix("```")
                        .trim()
                    val obj = try {
                        JsonParser.parseString(cleanJson).asJsonObject
                    } catch (_: Exception) {
                        log("⚠️ Could not parse step JSON: ${cleanJson.take(90)}")
                        break
                    }

                    val action = obj.get("action")?.asString?.lowercase().orEmpty()
                    val reason = obj.get("reason")?.asString.orEmpty()
                    val stepDesc = "Step $stepNum [$action]: $reason"
                    log("⚡ $stepDesc")
                    history.add(stepDesc)
                    JarvisRuntimeState.updateTaskStep(stepDesc)

                    when (action) {
                        "done" -> {
                            log("✅ Mission accomplished: $reason")
                            break
                        }
                        "abort" -> {
                            log("🛑 Aborted safely: $reason")
                            break
                        }
                        "open_app" -> {
                            val appName = obj.get("app_name")?.asString.orEmpty()
                            if (openInstalledAppByName(context, appName)) {
                                delay(1600)
                            } else {
                                log("⚠️ App '$appName' not found.")
                            }
                        }
                        "click" -> {
                            val eid = obj.get("element_id")?.asInt?.takeIf { it > 0 }
                            val tName = obj.get("target_name")?.asString?.takeIf { it.isNotBlank() }
                            val xVal = obj.get("x")?.asInt?.takeIf { it in 1..999 }
                            val yVal = obj.get("y")?.asInt?.takeIf { it in 1..999 }
                            val (clicked, msg) = acc.clickElement(elementId = eid, targetName = tName, xNorm = xVal, yNorm = yVal)
                            log("   → $msg (${if (clicked) "OK" else "MISS"})")
                            delay(1300)
                        }
                        "tap_xy" -> {
                            val xVal = obj.get("x")?.asInt ?: 500
                            val yVal = obj.get("y")?.asInt ?: 500
                            val (tapped, msg) = acc.clickElement(xNorm = xVal, yNorm = yVal)
                            log("   → $msg (${if (tapped) "OK" else "MISS"})")
                            delay(1300)
                        }
                        "tap_first_item" -> {
                            val hint = obj.get("app_name")?.asString.orEmpty()
                            val (tapped, msg) = acc.tapFirstContentItem(hint)
                            log("   → $msg (${if (tapped) "OK" else "MISS"})")
                            delay(1500)
                        }
                        "long_press" -> {
                            val eid = obj.get("element_id")?.asInt?.takeIf { it > 0 }
                            val tName = obj.get("target_name")?.asString?.takeIf { it.isNotBlank() }
                            val xVal = obj.get("x")?.asInt?.takeIf { it in 1..999 }
                            val yVal = obj.get("y")?.asInt?.takeIf { it in 1..999 }
                            val (okLp, msg) = acc.longPressElement(eid, tName, xVal, yVal)
                            log("   → $msg (${if (okLp) "OK" else "MISS"})")
                            delay(1000)
                        }
                        "swipe" -> {
                            val dir = obj.get("direction")?.asString?.ifBlank { "down" } ?: "down"
                            acc.scrollScreen(dir)
                            delay(900)
                        }
                        "type" -> {
                            val eid = obj.get("element_id")?.asInt?.takeIf { it > 0 }
                            val tName = obj.get("target_name")?.asString?.takeIf { it.isNotBlank() }
                            val txt = obj.get("text")?.asString.orEmpty()
                            if (eid != null) {
                                acc.clickElement(elementId = eid)
                                delay(300)
                            }
                            val (typed, msg) = acc.typeText(txt, targetName = tName, submit = true)
                            log("   → $msg (${if (typed) "OK" else "MISS"})")
                            delay(1300)
                        }
                        "scroll" -> {
                            val dir = obj.get("direction")?.asString?.ifBlank { "down" } ?: "down"
                            acc.scrollScreen(dir)
                            delay(900)
                        }
                        "back" -> {
                            acc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
                            delay(800)
                        }
                        "home" -> {
                            acc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
                            delay(800)
                        }
                        "wait" -> delay(1500)
                        else -> delay(800)
                    }
                }
            } finally {
                _isRunning.value = false
                JarvisRuntimeState.setStatusBanner(null)
                JarvisRuntimeState.finishTask("Auto-Pilot finished")
            }
        }
        return "Auto-Pilot launched for: $cleanGoal. Say 'stop autopilot' anytime to abort."
    }

    fun stop(): String {
        val was = _isRunning.value
        agentJob?.cancel()
        agentJob = null
        _isRunning.value = false
        JarvisRuntimeState.setStatusBanner(null)
        JarvisRuntimeState.finishTask("Auto-Pilot stopped")
        if (was) log("🛑 Stopped by user.")
        return if (was) "Auto-Pilot emergency stop executed." else "Auto-Pilot is not running."
    }

    private fun log(line: String) {
        _stepLogs.value = (_stepLogs.value + line).takeLast(30)
    }

    private fun openInstalledAppByName(context: Context, rawName: String): Boolean {
        val q = rawName.trim().lowercase()
        val compact = q.replace(Regex("[^a-z0-9]"), "")
        if (q.isEmpty()) return false
        val aliasPkg = mapOf(
            "insta" to "com.instagram.android", "instagram" to "com.instagram.android",
            "yt" to "com.google.android.youtube", "youtube" to "com.google.android.youtube",
            "wp" to "com.whatsapp", "wa" to "com.whatsapp", "whatsapp" to "com.whatsapp",
            "chrome" to "com.android.chrome", "playstore" to "com.android.vending",
            "settings" to "com.android.settings", "spotify" to "com.spotify.music",
            "telegram" to "org.telegram.messenger", "facebook" to "com.facebook.katana",
            "fb" to "com.facebook.katana", "gmail" to "com.google.android.gm",
            "maps" to "com.google.android.apps.maps"
        )
        val pm = context.packageManager
        aliasPkg[compact]?.let { pkg ->
            if (pkg !in GeminiConstants.SENSITIVE_PACKAGES) {
                pm.getLaunchIntentForPackage(pkg)?.let { li ->
                    if (JarvisAccessibilityService.instance?.launchAppIntent(li) == true) return true
                    li.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(li)
                    return true
                }
            }
        }
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(mainIntent, 0)
        val match = apps.firstOrNull {
            val label = it.loadLabel(pm).toString().lowercase()
            val lblCompact = label.replace(Regex("[^a-z0-9]"), "")
            val pkg = it.activityInfo.packageName.lowercase()
            pkg !in GeminiConstants.SENSITIVE_PACKAGES && (label == q || lblCompact == compact || label.contains(q) || lblCompact.contains(compact) || pkg.contains(compact))
        } ?: return false
        val launch = pm.getLaunchIntentForPackage(match.activityInfo.packageName) ?: return false
        if (JarvisAccessibilityService.instance?.launchAppIntent(launch) == true) return true
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(launch)
        return true
    }
}
