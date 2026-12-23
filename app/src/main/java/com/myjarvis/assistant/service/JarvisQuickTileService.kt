package com.myjarvis.assistant.service

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.myjarvis.assistant.JarvisApp
import com.myjarvis.assistant.background.JarvisConversationService
import com.myjarvis.assistant.core.JarvisRuntimeState
import com.myjarvis.assistant.data.model.ConversationState
import com.myjarvis.assistant.ui.home.MainActivity

class JarvisQuickTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        val state = JarvisRuntimeState.state.value
        val hasKey = JarvisApp.instance.prefs.geminiApiKey.isNotBlank()
        if (!hasKey) {
            openMainActivity()
            return
        }
        if (state == ConversationState.OFF || state == ConversationState.ERROR || state == ConversationState.STANDBY) {
            JarvisConversationService.sendAction(this, JarvisConversationService.ACTION_START_CONVERSATION)
        } else {
            JarvisConversationService.sendAction(this, JarvisConversationService.ACTION_ENTER_STANDBY)
        }
        refreshTile()
    }

    private fun openMainActivity() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pi = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE)
            startActivityAndCollapse(pi)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val st = JarvisRuntimeState.state.value
        tile.label = "JARVIS"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = when (st) {
                ConversationState.OFF -> "Off • Tap to Wake"
                ConversationState.STANDBY -> "Standby"
                ConversationState.LISTENING -> "Listening"
                ConversationState.SPEAKING -> "Speaking"
                else -> st.name
            }
        }
        tile.state = if (st == ConversationState.OFF || st == ConversationState.ERROR) {
            Tile.STATE_INACTIVE
        } else {
            Tile.STATE_ACTIVE
        }
        tile.updateTile()
    }
}
