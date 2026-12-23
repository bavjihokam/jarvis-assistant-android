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
        if (instance === this) instance = null
        JarvisRuntimeState.setAccessibilityActive(false)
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

    fun pressGlobalKey(key: String): Boolean {
        val action = when (key.lowercase()) {
            "back" -> GLOBAL_ACTION_BACK
            "home" -> GLOBAL_ACTION_HOME
            "recents" -> GLOBAL_ACTION_RECENTS
            "notifications" -> GLOBAL_ACTION_NOTIFICATIONS
            "quick_settings" -> GLOBAL_ACTION_QUICK_SETTINGS
            "screenshot" -> if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) GLOBAL_ACTION_TAKE_SCREENSHOT else return false
            else -> return false
        }
        return performGlobalAction(action)
    }

    fun takeScreenshotAction(): Boolean {
        return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)
        } else false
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
