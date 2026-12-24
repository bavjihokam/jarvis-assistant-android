package com.myjarvis.assistant.automation.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.myjarvis.assistant.JarvisApp
import com.myjarvis.assistant.automation.MacroRecorderManager
import com.myjarvis.assistant.core.JarvisRuntimeState
import com.myjarvis.assistant.data.model.GeminiConstants
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume

class JarvisAccessibilityService : AccessibilityService() {

    data class UiNodeSummary(
        val id: Int,
        val text: String,
        val contentDesc: String,
        val viewId: String,
        val className: String,
        val clickable: Boolean,
        val editable: Boolean,
        val bounds: Rect
    )

    private val otpRegex = Regex(
        """(?i)\b(?:OTP|code|verification|passcode|is|pin|password)[^\d]{0,16}(\d{4,8})\b"""
    )

    @Volatile
    private var lastNodes: List<UiNodeSummary> = emptyList()
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var autoScrollJob: Job? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        JarvisRuntimeState.setAccessibilityActive(true)
        Log.i(TAG, "JarvisAccessibilityService connected and active")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString().orEmpty()
        val prefs = JarvisApp.instance.prefs

        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && pkg.isNotBlank()) {
            if (prefs.privacyShieldEnabled && prefs.pauseScreenShareOnBanking &&
                pkg in GeminiConstants.SENSITIVE_PACKAGES
            ) {
                JarvisRuntimeState.setPrivacyPausedPackage(pkg)
            } else if (pkg != packageName && JarvisRuntimeState.privacyPausedPackage.value != null) {
                JarvisRuntimeState.setPrivacyPausedPackage(null)
            }
        }

        if (event.eventType == AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED &&
            prefs.otpAutoDetectEnabled
        ) {
            val joined = event.text.joinToString(" ")
            otpRegex.find(joined)?.groupValues?.getOrNull(1)?.let { code ->
                JarvisRuntimeState.setDetectedOtp(code)
                Log.i(TAG, "Auto-detected incoming OTP code")
            }
        }

        // v6.0 Teach-By-Demo Macro Recorder hook
        MacroRecorderManager.onAccessibilityEvent(applicationContext, event)
    }

    /**
     * Resolves the TRUE foreground application window root, ignoring JARVIS floating overlays,
     * keyboards (IME), and SystemUI — fixing ColorOS / Android 14-16 rootInActiveWindow traps!
     */
    fun getActiveAppRoot(preferNonJarvis: Boolean = true): AccessibilityNodeInfo? {
        try {
            val allWindows = windows
            if (!allWindows.isNullOrEmpty()) {
                val appWindows = allWindows.filter { w ->
                    w.type == AccessibilityWindowInfo.TYPE_APPLICATION && w.root != null
                }
                // 1. Prefer focused/active non-JARVIS app window
                val focusedExternal = appWindows.firstOrNull { w ->
                    val p = w.root?.packageName?.toString().orEmpty()
                    (w.isFocused || w.isActive) && p.isNotBlank() &&
                        p != "com.android.systemui" && (!preferNonJarvis || p != packageName)
                }
                if (focusedExternal?.root != null) return focusedExternal.root

                // 2. Otherwise pick top-layer non-JARVIS application window (highest layer)
                val topExternal = appWindows
                    .filter { w ->
                        val p = w.root?.packageName?.toString().orEmpty()
                        p.isNotBlank() && p != "com.android.systemui" && (!preferNonJarvis || p != packageName)
                    }
                    .maxByOrNull { it.layer }
                if (topExternal?.root != null) return topExternal.root

                // 3. Fallback to any application window (including JARVIS itself if user is inside JARVIS)
                val anyApp = appWindows.maxByOrNull { it.layer }
                if (anyApp?.root != null) return anyApp.root
            }
        } catch (_: Exception) {
        }
        return rootInActiveWindow
    }

    /**
     * Launches an app Intent from the privileged AccessibilityService context so Android 14/15/16
     * Background Activity Launch (BAL) restrictions on ColorOS do not block opening apps.
     */
    fun launchAppIntent(intent: Intent): Boolean {
        return try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            startActivity(intent)
            true
        } catch (e: Exception) {
            Log.w(TAG, "Accessibility launchAppIntent failed: ${e.message}")
            false
        }
    }

    fun currentForegroundPackage(): String =
        getActiveAppRoot(preferNonJarvis = true)?.packageName?.toString()
            ?: rootInActiveWindow?.packageName?.toString().orEmpty()

    /**
     * v6.0 Live Screen Eye — captures current phone screen as JPEG via Android 11+ Accessibility takeScreenshot
     * with ZERO system prompt, strictly blocking sensitive banking/UPI apps via Privacy Shield.
     */
    suspend fun captureScreenJpegSuspend(): ByteArray? {
        val fg = currentForegroundPackage()
        if (JarvisApp.instance.prefs.privacyShieldEnabled && fg in GeminiConstants.SENSITIVE_PACKAGES) {
            return null
        }
        // If live MediaProjection frame is fresh (< 4s old), reuse it immediately
        val cached = JarvisRuntimeState.latestScreenFrameJpeg
        if (cached != null && System.currentTimeMillis() - JarvisRuntimeState.latestScreenFrameTimeMs < 4000L) {
            return cached
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return cached
        return suspendCancellableCoroutine { cont ->
            try {
                takeScreenshot(
                    Display.DEFAULT_DISPLAY,
                    mainExecutor,
                    object : TakeScreenshotCallback {
                        override fun onSuccess(screenshot: ScreenshotResult) {
                            try {
                                val hwBmp = Bitmap.wrapHardwareBuffer(screenshot.hardwareBuffer, screenshot.colorSpace)
                                screenshot.hardwareBuffer.close()
                                if (hwBmp == null) {
                                    if (cont.isActive) cont.resume(null)
                                    return
                                }
                                val swBmp = hwBmp.copy(Bitmap.Config.ARGB_8888, false)
                                hwBmp.recycle()
                                val scale = minOf(1f, 960f / maxOf(swBmp.width, swBmp.height).coerceAtLeast(1))
                                val scaled = if (scale < 1f) {
                                    Bitmap.createScaledBitmap(
                                        swBmp,
                                        (swBmp.width * scale).toInt().coerceAtLeast(1),
                                        (swBmp.height * scale).toInt().coerceAtLeast(1),
                                        true
                                    )
                                } else swBmp
                                val baos = ByteArrayOutputStream()
                                scaled.compress(Bitmap.CompressFormat.JPEG, 72, baos)
                                if (scaled !== swBmp) scaled.recycle()
                                swBmp.recycle()
                                val bytes = baos.toByteArray()
                                JarvisRuntimeState.latestScreenFrameJpeg = bytes
                                JarvisRuntimeState.latestScreenFrameTimeMs = System.currentTimeMillis()
                                if (cont.isActive) cont.resume(bytes)
                            } catch (e: Exception) {
                                Log.e(TAG, "Screenshot wrap error", e)
                                if (cont.isActive) cont.resume(null)
                            }
                        }

                        override fun onFailure(errorCode: Int) {
                            Log.w(TAG, "Accessibility takeScreenshot failed code=$errorCode")
                            if (cont.isActive) cont.resume(cached)
                        }
                    }
                )
            } catch (e: Exception) {
                Log.e(TAG, "takeScreenshot exception", e)
                if (cont.isActive) cont.resume(cached)
            }
        }
    }

    override fun onInterrupt() {
        Log.w(TAG, "JarvisAccessibilityService interrupted")
    }

    override fun onDestroy() {
        super.onDestroy()
        stopAutoScroll()
        if (instance === this) instance = null
        JarvisRuntimeState.setAccessibilityActive(false)
    }

    fun startAutoScroll(intervalSeconds: Int = 12, direction: String = "down"): String {
        stopAutoScroll()
        val secs = intervalSeconds.coerceIn(4, 90)
        autoScrollJob = serviceScope.launch {
            while (isActive) {
                delay(secs * 1000L)
                scrollScreen(direction)
            }
        }
        return "Auto-scroll started (every ${secs}s, scrolling $direction). Say 'stop auto scroll' anytime."
    }

    fun stopAutoScroll(): Boolean {
        val wasRunning = autoScrollJob?.isActive == true
        autoScrollJob?.cancel()
        autoScrollJob = null
        return wasRunning
    }

    fun extractAllVisibleText(maxChars: Int = 3500): Pair<Boolean, String> {
        val root = getActiveAppRoot(preferNonJarvis = true) ?: return false to "No active screen window available."
        val pkg = root.packageName?.toString().orEmpty()
        if (JarvisApp.instance.prefs.privacyShieldEnabled && pkg in GeminiConstants.SENSITIVE_PACKAGES) {
            return false to "Privacy Shield blocked reading sensitive banking/payment app ($pkg)."
        }
        val lines = LinkedHashSet<String>()
        fun walk(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > 30 || lines.size >= 160) return
            val t = node.text?.toString()?.trim().orEmpty()
            val d = node.contentDescription?.toString()?.trim().orEmpty()
            if (t.length >= 2) lines.add(t)
            else if (d.length >= 3) lines.add(d)
            for (i in 0 until node.childCount) {
                walk(node.getChild(i), depth + 1)
            }
        }
        walk(root, 0)
        if (lines.isEmpty()) return false to "No readable text found on the current screen."
        val joined = lines.joinToString("\n").take(maxChars)
        return true to "Screen text ($pkg):\n$joined"
    }

    fun tryAnswerOrEndCall(answer: Boolean): Boolean {
        val root = getActiveAppRoot(preferNonJarvis = true) ?: return false
        val labels = if (answer) listOf("Answer", "Accept", "Pick up") else listOf("End call", "Decline", "Reject", "Hang up")
        for (l in labels) {
            val n = findNodeByLabel(root, l)
            if (n != null) {
                val ok = performClickUpTree(n) || run {
                    val r = Rect(); n.getBoundsInScreen(r)
                    tapCoordinates(r.centerX().toFloat(), r.centerY().toFloat())
                }
                if (ok) return true
            }
        }
        return false
    }

    private fun collectDescendantLabel(node: AccessibilityNodeInfo, maxDepth: Int = 5): String {
        val parts = LinkedHashSet<String>()
        fun walk(cur: AccessibilityNodeInfo?, depth: Int) {
            if (cur == null || depth > maxDepth || parts.size >= 4) return
            val t = cur.text?.toString()?.trim().orEmpty()
            val d = cur.contentDescription?.toString()?.trim().orEmpty()
            if (t.length >= 2) parts.add(t.take(50))
            else if (d.length >= 2) parts.add(d.take(50))
            for (i in 0 until cur.childCount) {
                walk(cur.getChild(i), depth + 1)
            }
        }
        walk(node, 0)
        return parts.joinToString(" • ").take(110)
    }

    /**
     * Universal First-Content-Item Tapper (YouTube first video, Instagram first reel/post,
     * Spotify first track, Chrome first result, Play Store first app, etc.).
     * Explicitly skips header logos, nav icons, and filter chips!
     */
    fun tapFirstContentItem(appHint: String = ""): Pair<Boolean, String> {
        val root = getActiveAppRoot(preferNonJarvis = true)
            ?: return false to "No active app window available."
        val fg = root.packageName?.toString().orEmpty()
        if (JarvisApp.instance.prefs.privacyShieldEnabled && fg in GeminiConstants.SENSITIVE_PACKAGES) {
            return false to "Privacy Shield blocked tapping inside sensitive app ($fg)."
        }

        val dm = resources.displayMetrics
        val sw = dm.widthPixels.coerceAtLeast(1)
        val sh = dm.heightPixels.coerceAtLeast(1)
        val minY = (sh * 0.16f).toInt()  // below top toolbar & category chips
        val maxY = (sh * 0.86f).toInt()  // above bottom nav bar

        val skipTokens = setOf(
            "youtube", "search", "cast", "notifications", "notification", "account", "profile",
            "home", "shorts", "subscriptions", "library", "you", "explore", "create",
            "all", "new to you", "music", "gaming", "live", "podcasts", "mixes", "recently uploaded",
            "watched", "posts", "filter", "more options", "action menu", "close", "dismiss", "back",
            "navigate up", "skip", "ad", "sponsored"
        )

        data class CardCandidate(val rect: Rect, val label: String, val score: Int)
        val candidates = mutableListOf<CardCandidate>()

        fun walk(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > 34 || candidates.size >= 60) return
            if (!node.isVisibleToUser) return

            val r = Rect()
            node.getBoundsInScreen(r)
            val w = r.width()
            val h = r.height()
            val cy = r.centerY()

            if (w >= (sw * 0.35f).toInt() && h >= 130 && h <= (sh * 0.65f).toInt() &&
                cy in minY..maxY && r.left >= -20 && r.right <= sw + 20
            ) {
                val ownText = node.text?.toString()?.trim().orEmpty()
                val ownDesc = node.contentDescription?.toString()?.trim().orEmpty()
                val vid = node.viewIdResourceName?.substringAfterLast("/")?.lowercase().orEmpty()
                val label = ownDesc.ifBlank { ownText }.ifBlank { collectDescendantLabel(node, 4) }
                val low = label.lowercase()

                val isHeaderOrChip = low in skipTokens ||
                    (h < 155 && low.length <= 20) ||
                    low.startsWith("sponsored") ||
                    low.contains("ad •") ||
                    vid.contains("chip") ||
                    vid.contains("toolbar") ||
                    vid.contains("pivot_bar") ||
                    vid.contains("bottom")

                if (!isHeaderOrChip && (node.isClickable || ownDesc.length >= 16 || vid.contains("thumbnail") || vid.contains("video") || vid.contains("player"))) {
                    var score = 0
                    if (w >= (sw * 0.72f).toInt() && h >= 220) score += 40 // Full-width video/media card!
                    if (low.contains("views") || low.contains("ago") || low.contains("minute") || low.contains("second") || low.contains("hour") || low.contains("play video")) score += 50
                    if (vid.contains("thumbnail") || vid.contains("video")) score += 35
                    if (node.isClickable) score += 20
                    if (label.length >= 12) score += 15
                    // Strongly prefer higher-up (first!) items in the feed
                    score -= ((cy - minY) / 35)
                    candidates.add(CardCandidate(r, label.ifBlank { "First item" }, score))
                }
            }
            for (i in 0 until node.childCount) {
                walk(node.getChild(i), depth + 1)
            }
        }
        walk(root, 0)

        val best = candidates.maxByOrNull { it.score }
        if (best != null) {
            // Tap slightly above center of full video cards so we hit the video thumbnail rather than a channel/3-dot button!
            val tapX = (best.rect.left + best.rect.width() * 0.45f).coerceIn(sw * 0.12f, sw * 0.82f)
            val tapY = (best.rect.top + best.rect.height() * 0.40f).coerceIn(sh * 0.18f, sh * 0.82f)
            val ok = tapCoordinates(tapX, tapY)
            return ok to if (ok) "Tapped first item: ${best.label.take(70)}" else "Tap gesture failed"
        }

        // Visual fallback for custom-rendered YouTube / feed screens where Litho hides node bounds
        val fbX = sw * 0.48f
        val fbY = if (appHint.contains("youtube", ignoreCase = true) || fg.contains("youtube")) sh * 0.34f else sh * 0.36f
        val ok = tapCoordinates(fbX, fbY)
        return ok to if (ok) "Tapped first visible video/item on screen ($fg)." else "Could not tap first item."
    }

    fun inspectScreen(maxItems: Int = 100): Pair<String, List<UiNodeSummary>> {
        val root = getActiveAppRoot(preferNonJarvis = true) ?: return "No active window available" to emptyList()
        val pkg = root.packageName?.toString() ?: "unknown"
        if (JarvisApp.instance.prefs.privacyShieldEnabled && pkg in GeminiConstants.SENSITIVE_PACKAGES) {
            return "Privacy Shield protected app ($pkg) — screen inspection blocked." to emptyList()
        }
        val dm = resources.displayMetrics
        val sw = dm.widthPixels.coerceAtLeast(1)
        val sh = dm.heightPixels.coerceAtLeast(1)
        val items = mutableListOf<UiNodeSummary>()
        var idx = 1

        fun traverse(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > 34 || items.size >= maxItems) return
            if (!node.isVisibleToUser) return
            val text = node.text?.toString()?.trim().orEmpty()
            val desc = node.contentDescription?.toString()?.trim().orEmpty()
            val hint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) node.hintText?.toString()?.trim().orEmpty() else ""
            val vid = node.viewIdResourceName?.substringAfterLast("/") ?: ""
            val cls = node.className?.toString()?.substringAfterLast(".") ?: ""
            val clickable = node.isClickable
            val editable = node.isEditable
            val rect = Rect()
            node.getBoundsInScreen(rect)

            val visibleOnScreen = rect.width() > 6 && rect.height() > 6 &&
                rect.right > 0 && rect.bottom > 0 && rect.left < sw && rect.top < sh

            if (visibleOnScreen) {
                val isLargeClickableCard = clickable && rect.width() >= (sw * 0.32f).toInt() && rect.height() >= 120 && rect.height() <= (sh * 0.70f).toInt()
                var combinedText = text.ifBlank { hint }
                if (combinedText.isBlank() && desc.isBlank() && isLargeClickableCard) {
                    combinedText = collectDescendantLabel(node, 4)
                }
                val hasMeaningfulInfo = combinedText.isNotEmpty() || desc.isNotEmpty() || editable ||
                    isLargeClickableCard ||
                    (clickable && vid.isNotEmpty() && !vid.equals("content", ignoreCase = true))
                if (hasMeaningfulInfo) {
                    val tagCls = if (isLargeClickableCard) "Card" else cls
                    items.add(
                        UiNodeSummary(idx++, combinedText.take(90), desc.take(90), vid.take(40), tagCls, clickable, editable, rect)
                    )
                }
            }
            for (i in 0 until node.childCount) {
                traverse(node.getChild(i), depth + 1)
            }
        }
        traverse(root, 0)
        lastNodes = items
        val summary = buildString {
            appendLine("Foreground package: $pkg")
            appendLine("Visible interactive elements (${items.size}):")
            items.forEach { n ->
                val label = listOf(n.text, n.contentDesc, if (n.text.isBlank() && n.contentDesc.isBlank()) n.viewId else "")
                    .filter { it.isNotBlank() }
                    .distinct()
                    .joinToString(" | ")
                val flags = buildList {
                    if (n.clickable) add("clickable")
                    if (n.editable) add("editable")
                }.joinToString(",")
                val nx = ((n.bounds.centerX().toFloat() / sw) * 1000).toInt().coerceIn(0, 1000)
                val ny = ((n.bounds.centerY().toFloat() / sh) * 1000).toInt().coerceIn(0, 1000)
                val idTag = if (n.viewId.isNotBlank()) " id=${n.viewId}" else ""
                appendLine("#${n.id} [${n.className}${if (flags.isNotEmpty()) ":$flags" else ""}$idTag] $label @($nx,$ny)")
            }
        }
        return summary to items
    }

    fun clickElement(
        elementId: Int? = null,
        targetName: String? = null,
        xNorm: Int? = null,
        yNorm: Int? = null
    ): Pair<Boolean, String> {
        val root = getActiveAppRoot(preferNonJarvis = true) ?: return false to "No active screen window"
        val fg = root.packageName?.toString().orEmpty()
        if (JarvisApp.instance.prefs.privacyShieldEnabled && fg in GeminiConstants.SENSITIVE_PACKAGES) {
            return false to "Privacy Shield blocked clicking inside sensitive app ($fg)."
        }

        if (elementId != null && elementId > 0) {
            val match = lastNodes.firstOrNull { it.id == elementId }
            if (match != null) {
                val labelKey = match.text.ifBlank { match.contentDesc }.ifBlank { match.viewId }
                // For large cards (YouTube/Instagram/Spotify) physical finger tap is far more reliable than ACTION_CLICK!
                if (match.className == "Card" || match.bounds.height() >= 140) {
                    val tx = match.bounds.left + match.bounds.width() * 0.45f
                    val ty = match.bounds.top + match.bounds.height() * 0.42f
                    val ok = tapCoordinates(tx, ty)
                    return ok to if (ok) "Tapped card #$elementId ($labelKey)" else "Gesture failed"
                }
                if (labelKey.isNotBlank()) {
                    val liveNode = findNodeByLabel(root, labelKey)
                    if (liveNode != null) {
                        val r = Rect(); liveNode.getBoundsInScreen(r)
                        val ok = performClickUpTree(liveNode) || tapCoordinates(r.centerX().toFloat(), r.centerY().toFloat())
                        if (ok) return true to "Clicked #$elementId ($labelKey)"
                    }
                }
                val ok = tapCoordinates(match.bounds.centerX().toFloat(), match.bounds.centerY().toFloat())
                return ok to if (ok) "Tapped #$elementId ($labelKey)" else "Gesture failed"
            }
        }
        if (!targetName.isNullOrBlank()) {
            var node = findNodeByLabel(root, targetName)
            if (node == null) {
                scrollScreen("down")
                Thread.sleep(450)
                val refreshedRoot = getActiveAppRoot(preferNonJarvis = true)
                if (refreshedRoot != null) node = findNodeByLabel(refreshedRoot, targetName)
            }
            if (node != null) {
                val rect = Rect()
                node.getBoundsInScreen(rect)
                if (rect.height() >= 140 && rect.width() >= 260) {
                    val tapped = tapCoordinates(rect.left + rect.width() * 0.45f, rect.top + rect.height() * 0.42f)
                    if (tapped) return true to "Tapped card '$targetName'"
                }
                val clicked = performClickUpTree(node)
                if (clicked) return true to "Clicked '$targetName'"
                val tapped = tapCoordinates(rect.centerX().toFloat(), rect.centerY().toFloat())
                return tapped to if (tapped) "Tapped '$targetName'" else "Failed tapping '$targetName'"
            }
        }
        if (xNorm != null && yNorm != null) {
            val dm = resources.displayMetrics
            val px = (xNorm.coerceIn(0, 1000) / 1000f) * dm.widthPixels
            val py = (yNorm.coerceIn(0, 1000) / 1000f) * dm.heightPixels
            val ok = tapCoordinates(px, py)
            return ok to if (ok) "Tapped coordinates ($xNorm, $yNorm)" else "Coordinate tap failed"
        }
        return false to "Target element '${targetName ?: elementId ?: ""}' not found on screen ($fg)"
    }

    fun typeText(
        text: String,
        targetName: String? = null,
        xNorm: Int? = null,
        yNorm: Int? = null,
        submit: Boolean = true
    ): Pair<Boolean, String> {
        var root = getActiveAppRoot(preferNonJarvis = true) ?: return false to "No active window"
        val fg = root.packageName?.toString().orEmpty()
        if (JarvisApp.instance.prefs.privacyShieldEnabled && fg in GeminiConstants.SENSITIVE_PACKAGES) {
            return false to "Privacy Shield blocked typing inside sensitive app ($fg)."
        }

        var target: AccessibilityNodeInfo? = null
        if (!targetName.isNullOrBlank()) {
            target = findEditableByHint(root, targetName)
        }
        if (target == null) {
            target = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.takeIf { it.isEditable }
        }
        if (target == null) {
            target = findFirstEditable(root)
        }
        // If no EditText is open yet (e.g., YouTube/Instagram/Play Store search bar is a clickable button first), tap it to reveal EditText!
        if (target == null) {
            val triggerLabels = buildList {
                if (!targetName.isNullOrBlank()) add(targetName)
                addAll(listOf("Search", "Message", "Type a message", "Ask", "Write"))
            }
            for (lbl in triggerLabels) {
                val trig = findNodeByLabel(root, lbl)
                if (trig != null) {
                    val r = Rect(); trig.getBoundsInScreen(r)
                    performClickUpTree(trig) || tapCoordinates(r.centerX().toFloat(), r.centerY().toFloat())
                    Thread.sleep(450)
                    root = getActiveAppRoot(preferNonJarvis = true) ?: root
                    target = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.takeIf { it.isEditable }
                        ?: findFirstEditable(root)
                    if (target != null) break
                }
            }
        }
        if (target == null && xNorm != null && yNorm != null) {
            val dm = resources.displayMetrics
            tapCoordinates((xNorm / 1000f) * dm.widthPixels, (yNorm / 1000f) * dm.heightPixels)
            Thread.sleep(350)
            root = getActiveAppRoot(preferNonJarvis = true) ?: root
            target = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.takeIf { it.isEditable }
                ?: findFirstEditable(root)
        }
        if (target == null) return false to "No editable text input found on screen ($fg)"

        // Tap & focus field cleanly before setting text
        val r = Rect(); target.getBoundsInScreen(r)
        if (!r.isEmpty) {
            target.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        }
        target.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        var ok = target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        if (!ok) {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("jarvis_input", text))
            ok = target.performAction(AccessibilityNodeInfo.ACTION_PASTE)
        }
        if (ok && submit) {
            Thread.sleep(220)
            var submitted = false
            // 1. Trigger native Android 11+ IME Enter / Search / Go / Send action directly on the EditText!
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                try {
                    submitted = target.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
                } catch (_: Exception) {
                }
            }
            // 2. Fallback: find visible Send / Search / Go / Post button
            if (!submitted) {
                val curRoot = getActiveAppRoot(preferNonJarvis = true) ?: root
                val submitLabels = listOf("Send", "Search", "Go", "Submit", "Post", "Done")
                for (sl in submitLabels) {
                    val btn = findNodeByLabel(curRoot, sl)
                    if (btn != null && !btn.isEditable) {
                        val br = Rect(); btn.getBoundsInScreen(br)
                        if (performClickUpTree(btn) || (!br.isEmpty && tapCoordinates(br.centerX().toFloat(), br.centerY().toFloat()))) {
                            submitted = true
                            break
                        }
                    }
                }
            }
        }
        return ok to if (ok) "Typed '$text'${if (submit) " and submitted" else ""}" else "Failed entering text"
    }

    fun scrollScreen(direction: String): Boolean {
        val dm = resources.displayMetrics
        val cx = dm.widthPixels * 0.5f
        val cy = dm.heightPixels * 0.5f
        val (x1, y1, x2, y2) = when (direction.lowercase()) {
            "down" -> listOf(cx, dm.heightPixels * 0.72f, cx, dm.heightPixels * 0.28f)
            "up" -> listOf(cx, dm.heightPixels * 0.28f, cx, dm.heightPixels * 0.72f)
            "left" -> listOf(dm.widthPixels * 0.8f, cy, dm.widthPixels * 0.2f, cy)
            "right" -> listOf(dm.widthPixels * 0.2f, cy, dm.widthPixels * 0.8f, cy)
            else -> listOf(cx, dm.heightPixels * 0.72f, cx, dm.heightPixels * 0.28f)
        }
        val path = Path().apply {
            moveTo(x1, y1)
            lineTo(x2, y2)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0, 280)
        return dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    fun scrollExtreme(toTop: Boolean): Boolean {
        val dir = if (toTop) "up" else "down"
        var ok = false
        for (i in 0 until 3) {
            ok = scrollScreen(dir) || ok
            Thread.sleep(240)
        }
        return ok
    }

    fun pressGlobalKey(key: String): Boolean {
        val action = when (key.lowercase()) {
            "back" -> GLOBAL_ACTION_BACK
            "home" -> GLOBAL_ACTION_HOME
            "recents" -> GLOBAL_ACTION_RECENTS
            "notifications" -> GLOBAL_ACTION_NOTIFICATIONS
            "quick_settings" -> GLOBAL_ACTION_QUICK_SETTINGS
            "power_dialog", "power_menu" -> GLOBAL_ACTION_POWER_DIALOG
            "split_screen" -> GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN
            "lock_screen", "lock" -> if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) GLOBAL_ACTION_LOCK_SCREEN else return false
            "screenshot" -> if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) GLOBAL_ACTION_TAKE_SCREENSHOT else return false
            "dismiss_shade" -> if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE else GLOBAL_ACTION_BACK
            else -> return false
        }
        return performGlobalAction(action)
    }

    fun takeScreenshotAction(): Boolean {
        return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)
        } else false
    }

    fun lockScreenAction(): Boolean {
        return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
        } else false
    }

    fun longPressElement(
        elementId: Int? = null,
        targetName: String? = null,
        xNorm: Int? = null,
        yNorm: Int? = null
    ): Pair<Boolean, String> {
        val dm = resources.displayMetrics
        var px: Float? = null
        var py: Float? = null
        if (elementId != null) {
            lastNodes.firstOrNull { it.id == elementId }?.let {
                px = it.bounds.centerX().toFloat()
                py = it.bounds.centerY().toFloat()
            }
        }
        if (px == null && !targetName.isNullOrBlank()) {
            val root = getActiveAppRoot(preferNonJarvis = true)
            val node = if (root != null) findNodeByLabel(root, targetName) else null
            if (node != null) {
                val r = Rect()
                node.getBoundsInScreen(r)
                px = r.centerX().toFloat()
                py = r.centerY().toFloat()
            }
        }
        if (px == null && xNorm != null && yNorm != null) {
            px = (xNorm.coerceIn(0, 1000) / 1000f) * dm.widthPixels
            py = (yNorm.coerceIn(0, 1000) / 1000f) * dm.heightPixels
        }
        val finalX = px ?: return false to "Could not locate element to long-press"
        val finalY = py ?: return false to "Could not locate element to long-press"
        val path = Path().apply { moveTo(finalX, finalY) }
        val stroke = GestureDescription.StrokeDescription(path, 0, 720)
        val ok = dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
        return ok to if (ok) "Long-pressed target" else "Long-press gesture failed"
    }

    fun doubleTapCoordinates(xNorm: Int, yNorm: Int): Boolean {
        val dm = resources.displayMetrics
        val px = (xNorm.coerceIn(0, 1000) / 1000f) * dm.widthPixels
        val py = (yNorm.coerceIn(0, 1000) / 1000f) * dm.heightPixels
        tapCoordinates(px, py)
        Thread.sleep(90)
        return tapCoordinates(px, py)
    }

    fun swipeNormalized(x1: Int, y1: Int, x2: Int, y2: Int, durationMs: Long = 300L): Boolean {
        val dm = resources.displayMetrics
        val path = Path().apply {
            moveTo((x1.coerceIn(0, 1000) / 1000f) * dm.widthPixels, (y1.coerceIn(0, 1000) / 1000f) * dm.heightPixels)
            lineTo((x2.coerceIn(0, 1000) / 1000f) * dm.widthPixels, (y2.coerceIn(0, 1000) / 1000f) * dm.heightPixels)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0, durationMs.coerceIn(80L, 1200L))
        return dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    fun clearRecentsApps(): Pair<Boolean, String> {
        performGlobalAction(GLOBAL_ACTION_RECENTS)
        Thread.sleep(650)
        val root = rootInActiveWindow ?: return false to "Recents screen not accessible"
        val labels = listOf("Close all", "Clear all", "Close", "Clear", "Dismiss all")
        for (lbl in labels) {
            val node = findNodeByLabel(root, lbl)
            if (node != null) {
                val ok = performClickUpTree(node) || run {
                    val r = Rect(); node.getBoundsInScreen(r)
                    tapCoordinates(r.centerX().toFloat(), r.centerY().toFloat())
                }
                if (ok) return true to "Closed all background apps."
            }
        }
        return false to "Opened Recents, but 'Close all' button was not found."
    }

    fun clearNotificationsViaShade(): Pair<Boolean, String> {
        performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
        Thread.sleep(600)
        val root = rootInActiveWindow ?: return false to "Notification shade not accessible"
        val labels = listOf("Clear all", "Clear notifications", "Dismiss all", "Clear")
        for (lbl in labels) {
            val node = findNodeByLabel(root, lbl)
            if (node != null) {
                val ok = performClickUpTree(node) || run {
                    val r = Rect(); node.getBoundsInScreen(r)
                    tapCoordinates(r.centerX().toFloat(), r.centerY().toFloat())
                }
                if (ok) {
                    Thread.sleep(250)
                    pressGlobalKey("dismiss_shade")
                    return true to "Cleared all notifications from notification shade."
                }
            }
        }
        pressGlobalKey("dismiss_shade")
        return false to "No clearable notifications found."
    }

    fun toggleQuickSettingTile(tileKey: String): Pair<Boolean, String> {
        val candidates = when (tileKey.lowercase()) {
            "wifi", "wi-fi" -> listOf("Wi-Fi", "WiFi", "Internet", "WLAN")
            "bluetooth" -> listOf("Bluetooth")
            "mobile_data", "data" -> listOf("Mobile data", "Cellular data", "Data")
            "hotspot" -> listOf("Personal hotspot", "Hotspot", "Wi-Fi hotspot")
            "airplane", "flight" -> listOf("Airplane mode", "Aeroplane mode", "Flight mode")
            "location", "gps" -> listOf("Location", "GPS")
            "auto_rotate", "rotate" -> listOf("Auto-rotate", "Auto rotate", "Rotation", "Portrait")
            "dark_mode", "dark" -> listOf("Dark mode", "Dark theme")
            "battery_saver", "power_saving" -> listOf("Power saving", "Battery saver", "Power saving mode")
            "eye_comfort", "night_light" -> listOf("Eye comfort", "Night light", "Reading mode")
            "screen_record", "record_screen" -> listOf("Screen recording", "Screen record")
            "nfc" -> listOf("NFC")
            "mute", "silent" -> listOf("Mute", "Silent", "Ring", "Vibrate")
            else -> listOf(tileKey)
        }
        performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
        Thread.sleep(650)
        var root = rootInActiveWindow
        for (attempt in 0..1) {
            if (root != null) {
                for (name in candidates) {
                    val node = findNodeByLabel(root, name)
                    if (node != null) {
                        val clicked = performClickUpTree(node) || run {
                            val r = Rect(); node.getBoundsInScreen(r)
                            tapCoordinates(r.centerX().toFloat(), r.centerY().toFloat())
                        }
                        if (clicked) {
                            Thread.sleep(350)
                            pressGlobalKey("dismiss_shade")
                            return true to "Toggled Quick Setting '$name'."
                        }
                    }
                }
            }
            if (attempt == 0) {
                // Swipe to second page of Quick Settings tiles
                swipeNormalized(820, 420, 180, 420, 260)
                Thread.sleep(450)
                root = rootInActiveWindow
            }
        }
        pressGlobalKey("dismiss_shade")
        return false to "Quick Settings tile '$tileKey' was not found on the control panel."
    }

    fun triggerCameraCapture(wantFront: Boolean, isVideo: Boolean = false): Pair<Boolean, String> {
        Thread.sleep(1350)
        var root = rootInActiveWindow
        // If user asked for selfie and camera opened on rear lens, try switching to front lens
        if (wantFront && root != null) {
            val switchLabels = listOf("Switch to front", "Front camera", "Switch camera", "Flip camera")
            val rearHint = findNodeByLabel(root, "Switch to front") ?: findNodeByLabel(root, "Front camera")
            if (rearHint != null) {
                performClickUpTree(rearHint)
                Thread.sleep(1000)
                root = rootInActiveWindow
            } else {
                // Check if camera already mentions rear vs front; if "Switch to rear" is present, we're already on front!
                val alreadyFront = findNodeByLabel(root, "Switch to rear") != null ||
                    findNodeByLabel(root, "Back camera") != null
                if (!alreadyFront) {
                    for (lbl in switchLabels) {
                        val sw = findNodeByLabel(root, lbl)
                        if (sw != null) {
                            performClickUpTree(sw)
                            Thread.sleep(1000)
                            root = rootInActiveWindow
                            break
                        }
                    }
                }
            }
        }

        // Now tap the Shutter / Record button
        if (root != null) {
            val shutterLabels = if (isVideo) {
                listOf("Start recording", "Record video", "Shutter", "Record", "Capture")
            } else {
                listOf("Shutter", "Take photo", "Capture", "Photo", "Camera button")
            }
            for (lbl in shutterLabels) {
                val btn = findNodeByLabel(root, lbl)
                if (btn != null) {
                    val ok = performClickUpTree(btn) || run {
                        val r = Rect(); btn.getBoundsInScreen(r)
                        tapCoordinates(r.centerX().toFloat(), r.centerY().toFloat())
                    }
                    if (ok) {
                        return true to if (isVideo) "Started video recording!" else if (wantFront) "Selfie captured and saved to Gallery!" else "Photo captured and saved to Gallery!"
                    }
                }
            }
        }

        // Fallback: tap standard bottom-center shutter button coordinates
        val dm = resources.displayMetrics
        val ok = tapCoordinates(dm.widthPixels * 0.5f, dm.heightPixels * 0.84f)
        return ok to if (ok) {
            if (isVideo) "Triggered video capture!" else if (wantFront) "Selfie clicked!" else "Photo clicked!"
        } else {
            "Camera opened, tap shutter to capture."
        }
    }

    fun youtubeAction(action: String): Pair<Boolean, String> {
        val labels = when (action.lowercase()) {
            "skip_ad" -> listOf("Skip", "Skip Ad", "Skip ads")
            "like" -> listOf("like this video", "Like")
            "subscribe" -> listOf("Subscribe")
            "open_channel" -> listOf("Go to channel")
            "fullscreen" -> listOf("Enter full screen", "Exit full screen", "Full screen")
            else -> return false to "Unknown YouTube action: $action"
        }
        val root = getActiveAppRoot(preferNonJarvis = true) ?: return false to "YouTube screen not active"
        for (l in labels) {
            val node = findNodeByLabel(root, l)
            if (node != null) {
                val r = Rect(); node.getBoundsInScreen(r)
                if (performClickUpTree(node) || tapCoordinates(r.centerX().toFloat(), r.centerY().toFloat())) {
                    return true to "YouTube action '$action' performed"
                }
            }
        }
        return false to "Could not find YouTube control for '$action'"
    }

    fun tryClickSendInWhatsApp(): Boolean {
        repeat(4) {
            val root = getActiveAppRoot(preferNonJarvis = true)
            if (root != null) {
                val sendNode = findNodeByLabel(root, "Send")
                if (sendNode != null) {
                    val r = Rect(); sendNode.getBoundsInScreen(r)
                    if (performClickUpTree(sendNode) || tapCoordinates(r.centerX().toFloat(), r.centerY().toFloat())) {
                        return true
                    }
                }
            }
            Thread.sleep(450)
        }
        return false
    }

    fun tryTapWhatsAppCall(video: Boolean): Boolean {
        val label = if (video) "Video call" else "Voice call"
        repeat(3) {
            val root = getActiveAppRoot(preferNonJarvis = true)
            if (root != null) {
                val node = findNodeByLabel(root, label)
                if (node != null) {
                    val r = Rect(); node.getBoundsInScreen(r)
                    if (performClickUpTree(node) || tapCoordinates(r.centerX().toFloat(), r.centerY().toFloat())) {
                        return true
                    }
                }
            }
            Thread.sleep(450)
        }
        return false
    }

    fun tapCoordinates(x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0, 65)
        return dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    private fun performClickUpTree(node: AccessibilityNodeInfo): Boolean {
        var cur: AccessibilityNodeInfo? = node
        var hops = 0
        while (cur != null && hops < 6) {
            if (cur.isClickable) {
                return cur.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }
            cur = cur.parent
            hops++
        }
        return false
    }

    private fun findNodeByLabel(root: AccessibilityNodeInfo, query: String): AccessibilityNodeInfo? {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return null
        val qNoSpace = q.replace(" ", "")
        var partialMatch: AccessibilityNodeInfo? = null
        var viewIdMatch: AccessibilityNodeInfo? = null

        val stack = ArrayDeque<AccessibilityNodeInfo>()
        stack.add(root)
        while (stack.isNotEmpty()) {
            val n = stack.removeFirst()
            if (!n.isVisibleToUser) continue
            val t = n.text?.toString()?.trim()?.lowercase().orEmpty()
            val d = n.contentDescription?.toString()?.trim()?.lowercase().orEmpty()
            val vid = n.viewIdResourceName?.substringAfterLast("/")?.lowercase().orEmpty()

            if (t == q || d == q) return n
            if (partialMatch == null && (t.contains(q) || d.contains(q) || (qNoSpace.length >= 3 && (t.replace(" ", "").contains(qNoSpace) || d.replace(" ", "").contains(qNoSpace))))) {
                partialMatch = n
            }
            if (viewIdMatch == null && vid.isNotEmpty() && (vid == q || vid.contains(qNoSpace))) {
                viewIdMatch = n
            }
            for (i in 0 until n.childCount) {
                n.getChild(i)?.let { stack.add(it) }
            }
        }
        return partialMatch ?: viewIdMatch
    }

    private fun findEditableByHint(root: AccessibilityNodeInfo, hint: String): AccessibilityNodeInfo? {
        val q = hint.lowercase()
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        stack.add(root)
        while (stack.isNotEmpty()) {
            val n = stack.removeFirst()
            if (n.isEditable) {
                val h = n.hintText?.toString()?.lowercase().orEmpty()
                val t = n.text?.toString()?.lowercase().orEmpty()
                val d = n.contentDescription?.toString()?.lowercase().orEmpty()
                if (h.contains(q) || t.contains(q) || d.contains(q)) return n
            }
            for (i in 0 until n.childCount) {
                n.getChild(i)?.let { stack.add(it) }
            }
        }
        return null
    }

    private fun findFirstEditable(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        stack.add(root)
        while (stack.isNotEmpty()) {
            val n = stack.removeFirst()
            if (n.isEditable) return n
            for (i in 0 until n.childCount) {
                n.getChild(i)?.let { stack.add(it) }
            }
        }
        return null
    }

    companion object {
        private const val TAG = "JarvisAccessibility"
        @Volatile
        var instance: JarvisAccessibilityService? = null
            private set
    }
}
