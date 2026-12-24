package com.myjarvis.assistant.overlay

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.TrafficStats
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.myjarvis.assistant.automation.AutonomousAgentEngine
import com.myjarvis.assistant.automation.MacroRecorderManager
import com.myjarvis.assistant.core.JarvisRuntimeState
import kotlin.math.abs

/**
 * JARVIS v6.0 Iron-Man Sci-Fi Floating Telemetry HUD.
 * Displays real-time Net Speed (KB/s / MB/s), RAM %, Battery Temp, Audio Waveform & Agent Stop pill.
 */
class TelemetryHudOverlay(private val context: Context) {

    private val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val handler = Handler(Looper.getMainLooper())
    private var rootView: LinearLayout? = null
    private var headerTv: TextView? = null
    private var metricsTv: TextView? = null
    private var waveTv: TextView? = null
    private var stopBtn: TextView? = null
    private var compactMode = false
    private var lastTapMs = 0L

    private var prevRx = TrafficStats.getTotalRxBytes().coerceAtLeast(0L)
    private var prevTx = TrafficStats.getTotalTxBytes().coerceAtLeast(0L)
    private var prevTs = System.currentTimeMillis()

    val isShowing: Boolean get() = rootView != null

    private val tickRunnable = object : Runnable {
        override fun run() {
            if (rootView == null) return
            updateTelemetry()
            handler.postDelayed(this, 1000L)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    fun show() {
        if (rootView != null) return
        if (!Settings.canDrawOverlays(context)) return

        val bg = GradientDrawable().apply {
            setColor(Color.parseColor("#D9060D1A"))
            cornerRadius = dp(16).toFloat()
            setStroke(dp(1), Color.parseColor("#8800E5FF"))
        }

        val hTv = TextView(context).apply {
            text = "◈ JARVIS HUD • STANDBY"
            setTextColor(Color.parseColor("#00E5FF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = Typeface.MONOSPACE
        }
        val mTv = TextView(context).apply {
            text = "↓ 0 KB/s  ↑ 0 KB/s  • RAM --%  • --°C"
            setTextColor(Color.parseColor("#E2E8F0"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = Typeface.MONOSPACE
            setPadding(0, dp(2), 0, 0)
        }
        val wTv = TextView(context).apply {
            text = "▁▂▁▂▁▂▁▂"
            setTextColor(Color.parseColor("#38BDF8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f)
            typeface = Typeface.MONOSPACE
            setPadding(0, dp(2), 0, 0)
        }
        val sBtn = TextView(context).apply {
            text = "■ EMERGENCY STOP"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#DC2626"))
                cornerRadius = dp(10).toFloat()
            }
            setPadding(dp(10), dp(4), dp(10), dp(4))
            visibility = View.GONE
            setOnClickListener {
                AutonomousAgentEngine.stop()
                MacroRecorderManager.stopReplay()
                if (MacroRecorderManager.isRecording.value) MacroRecorderManager.stopRecording()
            }
        }

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = bg
            setPadding(dp(12), dp(7), dp(12), dp(7))
            addView(hTv)
            addView(mTv)
            addView(wTv)
            addView(sBtn)
        }

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(12)
            y = dp(48)
        }

        var dX = 0f; var dY = 0f; var sX = 0; var sY = 0; var moved = false
        container.setOnTouchListener { _, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    dX = ev.rawX; dY = ev.rawY; sX = lp.x; sY = lp.y; moved = false; true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (ev.rawX - dX).toInt()
                    val dy = (ev.rawY - dY).toInt()
                    if (abs(dx) > 8 || abs(dy) > 8) moved = true
                    lp.x = sX + dx
                    lp.y = sY + dy
                    try { wm.updateViewLayout(container, lp) } catch (_: Exception) {}
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        val now = System.currentTimeMillis()
                        if (now - lastTapMs < 350L) {
                            compactMode = !compactMode
                            mTv.visibility = if (compactMode) View.GONE else View.VISIBLE
                            wTv.visibility = if (compactMode) View.GONE else View.VISIBLE
                        }
                        lastTapMs = now
                    }
                    true
                }
                else -> false
            }
        }

        try {
            wm.addView(container, lp)
            rootView = container
            headerTv = hTv
            metricsTv = mTv
            waveTv = wTv
            stopBtn = sBtn
            prevRx = TrafficStats.getTotalRxBytes().coerceAtLeast(0L)
            prevTx = TrafficStats.getTotalTxBytes().coerceAtLeast(0L)
            prevTs = System.currentTimeMillis()
            handler.post(tickRunnable)
        } catch (_: Exception) {
        }
    }

    private fun updateTelemetry() {
        val now = System.currentTimeMillis()
        val dtSec = ((now - prevTs).coerceAtLeast(250L)) / 1000.0
        val rx = TrafficStats.getTotalRxBytes().coerceAtLeast(0L)
        val tx = TrafficStats.getTotalTxBytes().coerceAtLeast(0L)
        val rxRate = ((rx - prevRx).coerceAtLeast(0L) / dtSec).toLong()
        val txRate = ((tx - prevTx).coerceAtLeast(0L) / dtSec).toLong()
        prevRx = rx; prevTx = tx; prevTs = now

        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mi)
        val ramPct = if (mi.totalMem > 0) (((mi.totalMem - mi.availMem) * 100) / mi.totalMem).toInt() else 0

        val batt = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val lvl = batt?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val tempC = (batt?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10.0

        val stateName = JarvisRuntimeState.state.value.name
        val agentBusy = AutonomousAgentEngine.isRunning.value || MacroRecorderManager.isReplaying.value || MacroRecorderManager.isRecording.value
        val activeTag = when {
            AutonomousAgentEngine.isRunning.value -> "AUTOPILOT"
            MacroRecorderManager.isRecording.value -> "REC MACRO"
            MacroRecorderManager.isReplaying.value -> "MACRO"
            else -> stateName
        }

        headerTv?.text = "◈ JARVIS HUD • $activeTag"
        metricsTv?.text = "↓${fmtRate(rxRate)} ↑${fmtRate(txRate)} • RAM ${ramPct}% • ${lvl}% ${"%.1f".format(tempC)}°C"

        val amp = JarvisRuntimeState.audioLevel.value
        val bars = listOf('▁', '▂', '▃', '▄', '▅', '▆', '▇', '█')
        val wave = buildString {
            for (i in 0 until 14) {
                val v = ((amp * 7f) + ((now / 150 + i * 3) % 3) * (if (amp > 0.05f) 1.2f else 0.3f))
                    .toInt().coerceIn(0, bars.lastIndex)
                append(bars[v])
            }
        }
        waveTv?.text = "VOICE $wave"
        stopBtn?.visibility = if (agentBusy) View.VISIBLE else View.GONE
    }

    private fun fmtRate(bytesPerSec: Long): String = when {
        bytesPerSec >= 1_048_576 -> "${"%.1f".format(bytesPerSec / 1_048_576.0)}M"
        bytesPerSec >= 1024 -> "${bytesPerSec / 1024}K"
        else -> "${bytesPerSec}B"
    }

    fun hide() {
        handler.removeCallbacks(tickRunnable)
        rootView?.let {
            try { wm.removeView(it) } catch (_: Exception) {}
        }
        rootView = null
        headerTv = null
        metricsTv = null
        waveTv = null
        stopBtn = null
    }

    private fun dp(v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), context.resources.displayMetrics).toInt()
}
