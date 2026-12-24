package com.myjarvis.assistant.automation

import android.app.Notification
import android.app.RemoteInput
import android.content.Intent
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.speech.tts.TextToSpeech
import android.util.Log
import com.myjarvis.assistant.JarvisApp
import com.myjarvis.assistant.core.JarvisRuntimeState
import java.util.Locale

class JarvisNotificationListenerService : NotificationListenerService() {

    data class IncomingNotification(
        val appLabel: String,
        val sender: String,
        val text: String,
        val replyAction: Notification.Action?,
        val timestamp: Long
    )

    private var tts: TextToSpeech? = null
    @Volatile
    private var ttsReady = false

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
        JarvisRuntimeState.setNotificationListenerActive(true)
        try {
            tts = TextToSpeech(applicationContext) { st ->
                if (st == TextToSpeech.SUCCESS) {
                    tts?.language = Locale.getDefault()
                    ttsReady = true
                }
            }
        } catch (_: Exception) {
        }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        if (instance === this) instance = null
        JarvisRuntimeState.setNotificationListenerActive(false)
        try {
            tts?.shutdown()
        } catch (_: Exception) {
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val pkg = sbn.packageName ?: return
        if (pkg == packageName) return

        val appLabel = SUPPORTED_APPS[pkg] ?: return
        val notif = sbn.notification ?: return
        val extras = notif.extras ?: return
        val sender = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        if (sender.isBlank() || text.isBlank()) return
        if (text.contains("Checking for new messages", ignoreCase = true)) return

        val replyAction = notif.actions?.firstOrNull { act ->
            act.remoteInputs?.isNotEmpty() == true
        }
        val incoming = IncomingNotification(appLabel, sender, text, replyAction, System.currentTimeMillis())
        lastIncoming = incoming
        JarvisRuntimeState.setLastNotificationSummary("$appLabel • $sender: $text")

        val prefs = JarvisApp.instance.prefs
        if (prefs.notificationReaderEnabled && !prefs.silentExecutionMode && ttsReady) {
            val announcement = "Message from $sender on $appLabel: ${text.take(140)}."
            try {
                tts?.speak(announcement, TextToSpeech.QUEUE_ADD, null, "jarvis_notif_${System.currentTimeMillis()}")
            } catch (e: Exception) {
                Log.w(TAG, "TTS announce error", e)
            }
        }
    }

    companion object {
        private const val TAG = "JarvisNotifListener"

        private val SUPPORTED_APPS = mapOf(
            "com.whatsapp" to "WhatsApp",
            "com.whatsapp.w4b" to "WhatsApp Business",
            "com.google.android.apps.messaging" to "Messages",
            "com.android.mms" to "SMS",
            "org.telegram.messenger" to "Telegram",
            "com.instagram.android" to "Instagram"
        )

        @Volatile
        var instance: JarvisNotificationListenerService? = null
            private set

        @Volatile
        var lastIncoming: IncomingNotification? = null
            private set

        fun replyToLast(message: String): Pair<Boolean, String> {
            val inc = lastIncoming ?: return false to "No recent incoming message to reply to."
            val action = inc.replyAction ?: return false to "Quick reply is not available for ${inc.sender}'s notification."
            val remoteInputs = action.remoteInputs ?: return false to "No reply input found."
            return try {
                val fillIn = Intent()
                val bundle = Bundle()
                for (ri in remoteInputs) {
                    bundle.putCharSequence(ri.resultKey, message)
                }
                RemoteInput.addResultsToIntent(remoteInputs, fillIn, bundle)
                action.actionIntent.send(JarvisApp.instance, 0, fillIn)
                true to "Replied to ${inc.sender} on ${inc.appLabel}: \"$message\""
            } catch (e: Exception) {
                false to "Quick reply failed: ${e.message}"
            }
        }

        fun clearAllNotifications(): Pair<Boolean, String> {
            val svc = instance
            if (svc != null) {
                return try {
                    val count = svc.activeNotifications?.count { it.isClearable } ?: 0
                    svc.cancelAllNotifications()
                    true to if (count > 0) "Cleared $count notification(s)." else "All clearable notifications cleared."
                } catch (e: Exception) {
                    false to "Failed clearing notifications: ${e.message}"
                }
            }
            // Fallback via Accessibility Service notification shade
            val acc = com.myjarvis.assistant.automation.accessibility.JarvisAccessibilityService.instance
            if (acc != null) {
                return acc.clearNotificationsViaShade()
            }
            return false to "Enable Notification Access or Accessibility Service in Permissions to clear notifications."
        }

        fun clearNotificationsForApp(appQuery: String): Pair<Boolean, String> {
            val svc = instance ?: return clearAllNotifications()
            val q = appQuery.trim().lowercase()
            return try {
                var cleared = 0
                svc.activeNotifications?.forEach { sbn ->
                    val pkg = sbn.packageName.lowercase()
                    val title = sbn.notification?.extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.lowercase().orEmpty()
                    if (sbn.isClearable && (pkg.contains(q) || title.contains(q))) {
                        svc.cancelNotification(sbn.key)
                        cleared++
                    }
                }
                true to if (cleared > 0) "Cleared $cleared notification(s) for '$appQuery'." else "No active notifications matched '$appQuery'."
            } catch (e: Exception) {
                false to "Error clearing app notifications: ${e.message}"
            }
        }

        fun getActiveNotificationsSummary(limit: Int = 8): String {
            val svc = instance ?: return "Notification Listener is not active. Enable Notification Access in Permissions to read notifications."
            val list = try {
                svc.activeNotifications?.filter { it.packageName != svc.packageName } ?: emptyList()
            } catch (_: Exception) {
                emptyList()
            }
            if (list.isEmpty()) return "You have no active notifications right now."
            val pm = svc.packageManager
            val lines = list.take(limit).mapNotNull { sbn ->
                val extras = sbn.notification?.extras ?: return@mapNotNull null
                val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
                val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
                if (title.isBlank() && text.isBlank()) return@mapNotNull null
                val appLabel = try {
                    pm.getApplicationLabel(pm.getApplicationInfo(sbn.packageName, 0)).toString()
                } catch (_: Exception) {
                    sbn.packageName.substringAfterLast(".")
                }
                "$appLabel — $title: ${text.take(90)}"
            }
            return if (lines.isEmpty()) "No readable notifications right now."
            else "You have ${lines.size} notification(s):\n" + lines.joinToString("\n• ", prefix = "• ")
        }
    }
}
