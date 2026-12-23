package com.myjarvis.assistant

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.myjarvis.assistant.data.memory.MemoryDatabase
import com.myjarvis.assistant.data.prefs.JarvisPreferences

class JarvisApp : Application() {
    lateinit var prefs: JarvisPreferences
        private set
    lateinit var memoryDb: MemoryDatabase
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        prefs = JarvisPreferences(this)
        memoryDb = MemoryDatabase(this)
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val serviceChannel = NotificationChannel(
                CHANNEL_CONVERSATION,
                "JARVIS Live & Standby",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps JARVIS voice wake-word standby, Gemini Live audio, and Screen Share active."
                setShowBadge(false)
            }
            nm.createNotificationChannel(serviceChannel)
        }
    }

    companion object {
        const val CHANNEL_CONVERSATION = "jarvis_conversation_channel"
        lateinit var instance: JarvisApp
            private set
    }
}
