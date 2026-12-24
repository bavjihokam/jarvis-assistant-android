package com.myjarvis.assistant.automation.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.myjarvis.assistant.JarvisApp
import com.myjarvis.assistant.core.JarvisRuntimeState
import com.myjarvis.assistant.data.model.GeminiConstants
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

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
        val root = rootInActiveWindow ?: return false to "No active screen window available."
        val pkg = root.packageName?.toString().orEmpty()
        if (JarvisApp.instance.prefs.privacyShieldEnabled && pkg in GeminiConstants.SENSITIVE_PACKAGES) {
            return false to "Privacy Shield blocked reading sensitive banking/payment app ($pkg)."
        }
        val lines = LinkedHashSet<String>()
        fun walk(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > 24 || lines.size >= 140) return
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
        val root = rootInActiveWindow ?: return false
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

    fun inspectScreen(): Pair<String, List<UiNodeSummary>> {
        val root = rootInActiveWindow ?: return "No active window available" to emptyList()
        val pkg = root.packageName?.toString() ?: "unknown"
        val items = mutableListOf<UiNodeSummary>()
        var idx = 1

        fun traverse(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > 22 || items.size >= 70) return
            val text = node.text?.toString()?.trim().orEmpty()
            val desc = node.contentDescription?.toString()?.trim().orEmpty()
            val vid = node.viewIdResourceName?.substringAfterLast("/") ?: ""
            val cls = node.className?.toString()?.substringAfterLast(".") ?: ""
            val clickable = node.isClickable
            val editable = node.isEditable
            val rect = Rect()
            node.getBoundsInScreen(rect)

            if ((text.isNotEmpty() || desc.isNotEmpty() || editable || clickable) &&
                rect.width() > 0 && rect.height() > 0
            ) {
                if (text.isNotEmpty() || desc.isNotEmpty() || editable) {
                    items.add(
                        UiNodeSummary(idx++, text.take(80), desc.take(80), vid, cls, clickable, editable, rect)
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
                val label = listOf(n.text, n.contentDesc).filter { it.isNotBlank() }.joinToString(" | ")
                val flags = buildList {
                    if (n.clickable) add("clickable")
                    if (n.editable) add("editable")
                }.joinToString(",")
                appendLine("#${n.id} [${n.className}${if (flags.isNotEmpty()) ":$flags" else ""}] $label")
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
        val root = rootInActiveWindow ?: return false to "No active screen window"
        if (elementId != null) {
            val match = lastNodes.firstOrNull { it.id == elementId }
            if (match != null) {
                val ok = tapCoordinates(match.bounds.centerX().toFloat(), match.bounds.centerY().toFloat())
                return ok to if (ok) "Clicked element #$elementId (${match.text.ifBlank { match.contentDesc }})" else "Gesture failed"
            }
        }
        if (!targetName.isNullOrBlank()) {
            val node = findNodeByLabel(root, targetName)
            if (node != null) {
                val clicked = performClickUpTree(node)
                if (clicked) return true to "Clicked '$targetName'"
                val rect = Rect()
                node.getBoundsInScreen(rect)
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
        return false to "Target element not found on current screen"
    }

    fun typeText(
        text: String,
        targetName: String? = null,
        xNorm: Int? = null,
        yNorm: Int? = null,
        submit: Boolean = false
    ): Pair<Boolean, String> {
        val root = rootInActiveWindow ?: return false to "No active window"
        var target: AccessibilityNodeInfo? = null
        if (!targetName.isNullOrBlank()) {
            target = findEditableByHint(root, targetName)
        }
        if (target == null) {
            target = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        }
        if (target == null || !target.isEditable) {
            target = findFirstEditable(root)
        }
        if (target == null && xNorm != null && yNorm != null) {
            val dm = resources.displayMetrics
            tapCoordinates((xNorm / 1000f) * dm.widthPixels, (yNorm / 1000f) * dm.heightPixels)
            Thread.sleep(250)
            target = rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        }
        if (target == null) return false to "No editable text input found on screen"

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
        if (submit) {
            Thread.sleep(150)
            val sendBtn = findNodeByLabel(rootInActiveWindow ?: root, "Send")
                ?: findNodeByLabel(rootInActiveWindow ?: root, "Search")
            sendBtn?.let { performClickUpTree(it) }
        }
        return ok to if (ok) "Typed text successfully" else "Failed entering text"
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
            val root = rootInActiveWindow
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
        if (px == null || py == null) return false to "Could not locate element to long-press"
        val path = Path().apply { moveTo(px!!, py!!) }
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
        val root = rootInActiveWindow ?: return false to "YouTube screen not active"
        for (l in labels) {
            val node = findNodeByLabel(root, l)
            if (node != null && performClickUpTree(node)) {
                return true to "YouTube action '$action' performed"
            }
        }
        return false to "Could not find YouTube control for '$action'"
    }

    fun tryClickSendInWhatsApp(): Boolean {
        val root = rootInActiveWindow ?: return false
        val sendNode = findNodeByLabel(root, "Send") ?: return false
        return performClickUpTree(sendNode)
    }

    fun tryTapWhatsAppCall(video: Boolean): Boolean {
        val root = rootInActiveWindow ?: return false
        val label = if (video) "Video call" else "Voice call"
        val node = findNodeByLabel(root, label) ?: return false
        return performClickUpTree(node)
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
        val q = query.lowercase()
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        stack.add(root)
        while (stack.isNotEmpty()) {
            val n = stack.removeFirst()
            val t = n.text?.toString()?.lowercase().orEmpty()
            val d = n.contentDescription?.toString()?.lowercase().orEmpty()
            if (t == q || d == q || t.contains(q) || d.contains(q)) {
                return n
            }
            for (i in 0 until n.childCount) {
                n.getChild(i)?.let { stack.add(it) }
            }
        }
        return null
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
