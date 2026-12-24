package com.myjarvis.assistant.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.webkit.WebSettings
import android.webkit.WebView
import android.widget.LinearLayout
import android.widget.TextView
import com.myjarvis.assistant.background.JarvisConversationService
import com.myjarvis.assistant.core.JarvisRuntimeState
import com.myjarvis.assistant.data.model.ConversationState
import com.myjarvis.assistant.data.prefs.JarvisPreferences
import com.myjarvis.assistant.ui.home.MainActivity
import kotlin.math.abs

class FloatingOverlayManager(
    private val context: Context,
    private val prefs: JarvisPreferences
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var rootLayout: LinearLayout? = null
    private var avatarWebView: WebView? = null
    private var progressCard: LinearLayout? = null
    private var progressTitle: TextView? = null
    private var progressStep: TextView? = null
    private var params: WindowManager.LayoutParams? = null
    private var showProgressCard = false
    private var lastTapTime = 0L

    val isShowing: Boolean get() = rootLayout != null

    @SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
    fun show() {
        if (rootLayout != null) {
            updateAvatar(prefs.overlayAvatarId)
            return
        }
        if (!prefs.overlayEnabled || !Settings.canDrawOverlays(context)) return

        val dm = context.resources.displayMetrics
        val avatarSizePx = dp(64)

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            alpha = prefs.overlayOpacity
        }

        val wv = WebView(context).apply {
            layoutParams = LinearLayout.LayoutParams(avatarSizePx, avatarSizePx)
            setBackgroundColor(Color.TRANSPARENT)
            setLayerType(View.LAYER_TYPE_HARDWARE, null)
            settings.javaScriptEnabled = true
            settings.cacheMode = WebSettings.LOAD_NO_CACHE
            isVerticalScrollBarEnabled = false
            isHorizontalScrollBarEnabled = false
            loadUrl("file:///android_asset/overlay-toys/avatar.html?shape=${prefs.overlayAvatarId}&state=${JarvisRuntimeState.state.value.orbKey}")
        }

        val cardBg = GradientDrawable().apply {
            setColor(Color.parseColor("#E60A1324"))
            cornerRadius = dp(14).toFloat()
            setStroke(dp(1), Color.parseColor("#5500E5FF"))
        }

        val titleTv = TextView(context).apply {
            text = "JARVIS • ACTIVE"
            setTextColor(Color.parseColor("#00E5FF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setPadding(0, 0, 0, dp(2))
        }
        val stepTv = TextView(context).apply {
            text = JarvisRuntimeState.taskProgress.value.currentStep.ifBlank { "Double-tap to hide" }
            setTextColor(Color.parseColor("#E2E8F0"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            maxLines = 2
        }
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = cardBg
            setPadding(dp(12), dp(8), dp(12), dp(8))
            layoutParams = LinearLayout.LayoutParams(dp(190), LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                marginStart = dp(6)
            }
            visibility = View.GONE
            addView(titleTv)
            addView(stepTv)
        }

        container.addView(wv)
        container.addView(card)

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val initialX = if (prefs.overlayDockEdge == "left") dp(8) else dm.widthPixels - avatarSizePx - dp(8)
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = initialX
            y = (dm.heightPixels * 0.32f).toInt()
        }

        var downRawX = 0f
        var downRawY = 0f
        var startX = 0
        var startY = 0
        var moved = false

        wv.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startX = lp.x
                    startY = lp.y
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downRawX).toInt()
                    val dy = (event.rawY - downRawY).toInt()
                    if (abs(dx) > 10 || abs(dy) > 10) moved = true
                    lp.x = (startX + dx).coerceIn(0, dm.widthPixels - avatarSizePx)
                    lp.y = (startY + dy).coerceIn(dp(24), dm.heightPixels - avatarSizePx - dp(48))
                    try {
                        windowManager.updateViewLayout(container, lp)
                    } catch (_: Exception) {
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        val now = System.currentTimeMillis()
                        if (now - lastTapTime < 360L) {
                            // Double-tap opens JARVIS MainActivity
                            val open = Intent(context, MainActivity::class.java).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                            }
                            context.startActivity(open)
                        } else {
                            // Single-tap wakes/toggles JARVIS Live Voice RIGHT OVER your current app (zero app switch!)
                            val st = JarvisRuntimeState.state.value
                            if (st == ConversationState.OFF || st == ConversationState.STANDBY || st == ConversationState.ERROR) {
                                JarvisConversationService.sendAction(context, JarvisConversationService.ACTION_START_CONVERSATION)
                                progressTitle?.text = "JARVIS • LISTENING"
                                progressStep?.text = "Speak in any language (double-tap to open app)"
                                card.visibility = View.VISIBLE
                                showProgressCard = true
                            } else {
                                JarvisConversationService.sendAction(context, JarvisConversationService.ACTION_ENTER_STANDBY)
                                card.visibility = View.GONE
                                showProgressCard = false
                            }
                        }
                        lastTapTime = now
                    } else if (prefs.overlayDockEdge != "free") {
                        lp.x = if (lp.x + avatarSizePx / 2 < dm.widthPixels / 2) dp(8)
                        else dm.widthPixels - avatarSizePx - dp(8)
                        try {
                            windowManager.updateViewLayout(container, lp)
                        } catch (_: Exception) {
                        }
                    }
                    true
                }
                else -> false
            }
        }

        try {
            windowManager.addView(container, lp)
            rootLayout = container
            avatarWebView = wv
            progressCard = card
            progressTitle = titleTv
            progressStep = stepTv
            params = lp
        } catch (_: Exception) {
        }
    }

    fun updateState(state: ConversationState, stepText: String? = null) {
        avatarWebView?.post {
            avatarWebView?.evaluateJavascript("window.setAvatarState && window.setAvatarState('${state.orbKey}')", null)
            progressTitle?.text = "JARVIS • ${state.name}"
            if (!stepText.isNullOrBlank()) {
                progressStep?.text = stepText
            }
            if (state == ConversationState.EXECUTING) {
                progressCard?.visibility = View.VISIBLE
                showProgressCard = true
            }
        }
    }

    fun updateAvatar(avatarId: String) {
        avatarWebView?.post {
            avatarWebView?.evaluateJavascript("window.setAvatarShape && window.setAvatarShape('$avatarId')", null)
            rootLayout?.alpha = prefs.overlayOpacity
        }
    }

    fun hide() {
        rootLayout?.let { v ->
            try {
                windowManager.removeView(v)
            } catch (_: Exception) {
            }
        }
        avatarWebView?.destroy()
        rootLayout = null
        avatarWebView = null
        progressCard = null
        params = null
    }

    private fun dp(v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), context.resources.displayMetrics).toInt()
}
