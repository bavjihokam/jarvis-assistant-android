package com.myjarvis.assistant.automation

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.provider.Settings
import android.telephony.TelephonyManager
import android.util.TypedValue
import android.view.Gravity
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.myjarvis.assistant.JarvisApp
import com.myjarvis.assistant.ui.memos.VoiceMemoActivity

/**
 * JARVIS v6.0 Smart Caller Intelligence & Post-Call Assistant.
 * - Incoming Ring: Shows Caller Name/Alias + matching Memory Core notes in floating glass card.
 * - Post-Call End: Offers 1-tap "+15m Follow-up Reminder" or "Save Voice Note".
 */
class CallerGuardianMonitor(private val context: Context) {

    private val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private var cardView: LinearLayout? = null
    private var registered = false
    private var lastState = TelephonyManager.EXTRA_STATE_IDLE
    private var lastCallerName = "Caller"
    private var lastCallerNumber = ""

    private val phoneReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            if (!JarvisApp.instance.prefs.callerGuardianEnabled) return
            if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return
            val stateStr = intent.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return
            @Suppress("DEPRECATION")
            val number = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER).orEmpty()
            if (number.isNotBlank()) {
                lastCallerNumber = number
                lastCallerName = resolveCallerDisplayName(number)
            }

            when (stateStr) {
                TelephonyManager.EXTRA_STATE_RINGING -> {
                    val notes = findMemoryNotesForCaller(lastCallerName, lastCallerNumber)
                    mainHandler.post {
                        showOverlayCard(
                            badge = "📞 JARVIS CALLER BRIEF",
                            title = lastCallerName.ifBlank { "Incoming Call" },
                            body = notes.ifBlank { "No saved memories for this caller yet." },
                            postCallMode = false
                        )
                    }
                }
                TelephonyManager.EXTRA_STATE_IDLE -> {
                    if (lastState == TelephonyManager.EXTRA_STATE_OFFHOOK || lastState == TelephonyManager.EXTRA_STATE_RINGING) {
                        val nameSnapshot = lastCallerName.ifBlank { lastCallerNumber.ifBlank { "Recent Call" } }
                        mainHandler.post {
                            showOverlayCard(
                                badge = "✨ POST-CALL ASSISTANT",
                                title = "Call ended: $nameSnapshot",
                                body = "Tap below to set a quick follow-up reminder or save call notes.",
                                postCallMode = true
                            )
                        }
                    }
                }
            }
            lastState = stateStr
        }
    }

    fun start() {
        if (registered) return
        try {
            context.registerReceiver(phoneReceiver, IntentFilter(TelephonyManager.ACTION_PHONE_STATE_CHANGED))
            registered = true
        } catch (_: Exception) {}
    }

    fun stop() {
        if (registered) {
            try { context.unregisterReceiver(phoneReceiver) } catch (_: Exception) {}
            registered = false
        }
        dismissCard()
    }

    private fun resolveCallerDisplayName(rawNumber: String): String {
        val digits = rawNumber.filter { it.isDigit() }.takeLast(10)
        val db = JarvisApp.instance.memoryDb
        db.getContactAliases().firstOrNull {
            it.phoneNumber.filter { c -> c.isDigit() }.takeLast(10) == digits && digits.length >= 7
        }?.let { return "${it.alias} (${it.contactName})" }

        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) {
            try {
                val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(rawNumber))
                context.contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) return c.getString(0) ?: rawNumber
                }
            } catch (_: Exception) {}
        }
        return rawNumber
    }

    private fun findMemoryNotesForCaller(name: String, number: String): String {
        val tokens = name.lowercase().split(Regex("[^a-z0-9]+")).filter { it.length >= 3 }
        val db = JarvisApp.instance.memoryDb
        val mems = db.getAllMemories().filter { m ->
            val low = m.content.lowercase()
            tokens.any { low.contains(it) } || (number.length >= 7 && low.contains(number.takeLast(7)))
        }.take(2)
        val rems = db.getReminders().filter { r ->
            !r.done && tokens.any { r.title.lowercase().contains(it) }
        }.take(1)

        return buildString {
            mems.forEach { appendLine("• ${it.content}") }
            rems.forEach { appendLine("⏰ Pending: ${it.title}") }
        }.trim()
    }

    private fun showOverlayCard(badge: String, title: String, body: String, postCallMode: Boolean) {
        dismissCard()
        if (!Settings.canDrawOverlays(context)) return

        val bg = GradientDrawable().apply {
            setColor(Color.parseColor("#EB0B1222"))
            cornerRadius = dp(20).toFloat()
            setStroke(dp(1), Color.parseColor("#8800E5FF"))
        }

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = bg
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }

        container.addView(TextView(context).apply {
            text = badge
            setTextColor(Color.parseColor("#00E5FF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = Typeface.DEFAULT_BOLD
        })
        container.addView(TextView(context).apply {
            text = title
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(4), 0, dp(4))
        })
        container.addView(TextView(context).apply {
            text = body
            setTextColor(Color.parseColor("#CBD5E1"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            maxLines = 3
        })

        val btnRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(10), 0, 0)
        }

        if (postCallMode) {
            btnRow.addView(makeChip("+15m Follow-Up", "#0EA5E9") {
                val triggerAt = System.currentTimeMillis() + 15 * 60_000L
                val id = JarvisApp.instance.memoryDb.addReminder("Follow up with $lastCallerName", triggerAt)
                ReminderReceiver.schedule(context, id, "Follow up with $lastCallerName", triggerAt)
                Toast.makeText(context, "Reminder set in 15 min!", Toast.LENGTH_SHORT).show()
                dismissCard()
            })
            btnRow.addView(makeChip("Voice Note", "#7C3AED") {
                dismissCard()
                context.startActivity(
                    Intent(context, VoiceMemoActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            })
        }
        btnRow.addView(makeChip("Dismiss", "#334155") { dismissCard() })
        container.addView(btnRow)

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val lp = WindowManager.LayoutParams(
            (context.resources.displayMetrics.widthPixels * 0.90f).toInt(),
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(76)
        }

        try {
            wm.addView(container, lp)
            cardView = container
            mainHandler.postDelayed({ dismissCard() }, if (postCallMode) 14_000L else 18_000L)
        } catch (_: Exception) {}
    }

    private fun makeChip(label: String, colorHex: String, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            text = label
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply {
                setColor(Color.parseColor(colorHex))
                cornerRadius = dp(12).toFloat()
            }
            setPadding(dp(12), dp(7), dp(12), dp(7))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(8) }
            setOnClickListener { onClick() }
        }
    }

    fun dismissCard() {
        mainHandler.post {
            cardView?.let {
                try { wm.removeView(it) } catch (_: Exception) {}
            }
            cardView = null
        }
    }

    private fun dp(v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), context.resources.displayMetrics).toInt()
}
