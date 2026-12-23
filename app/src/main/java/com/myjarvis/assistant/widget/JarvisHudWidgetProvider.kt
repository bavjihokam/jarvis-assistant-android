package com.myjarvis.assistant.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.widget.RemoteViews
import com.myjarvis.assistant.R
import com.myjarvis.assistant.ui.home.MainActivity

class JarvisHudWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) {
            updateWidget(context, manager, id)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_TOGGLE_TORCH) {
            try {
                torchOn = !torchOn
                val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
                val camId = cm.cameraIdList.firstOrNull {
                    cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                }
                if (camId != null) cm.setTorchMode(camId, torchOn)
            } catch (_: Exception) {
            }
        }
    }

    companion object {
        private const val ACTION_TOGGLE_TORCH = "com.myjarvis.assistant.WIDGET_TORCH"
        @Volatile
        private var torchOn = false

        private fun updateWidget(context: Context, manager: AppWidgetManager, widgetId: Int) {
            val views = RemoteViews(context.packageName, R.layout.widget_jarvis_hud)

            val wakePi = PendingIntent.getActivity(
                context, 101,
                Intent(context, MainActivity::class.java).apply {
                    action = Intent.ACTION_ASSIST
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val chatPi = PendingIntent.getActivity(
                context, 102,
                Intent(context, MainActivity::class.java).apply {
                    putExtra(MainActivity.EXTRA_OPEN_TAB, 1)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val torchPi = PendingIntent.getBroadcast(
                context, 103,
                Intent(context, JarvisHudWidgetProvider::class.java).setAction(ACTION_TOGGLE_TORCH),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )

            views.setOnClickPendingIntent(R.id.widget_btn_mic, wakePi)
            views.setOnClickPendingIntent(R.id.widget_btn_chat, chatPi)
            views.setOnClickPendingIntent(R.id.widget_btn_torch, torchPi)
            manager.updateAppWidget(widgetId, views)
        }
    }
}

class JarvisMiniOrbWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) {
            val views = RemoteViews(context.packageName, R.layout.widget_jarvis_mini)
            val wakePi = PendingIntent.getActivity(
                context, 201,
                Intent(context, MainActivity::class.java).apply {
                    action = Intent.ACTION_ASSIST
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            views.setOnClickPendingIntent(R.id.widget_mini_root, wakePi)
            manager.updateAppWidget(id, views)
        }
    }
}
