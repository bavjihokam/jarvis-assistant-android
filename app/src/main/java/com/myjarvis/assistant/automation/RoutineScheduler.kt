package com.myjarvis.assistant.automation

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.myjarvis.assistant.JarvisApp
import com.myjarvis.assistant.data.routines.RoutineRepository
import java.util.Calendar

object RoutineScheduler {
    fun rescheduleAll(context: Context) {
        val prefs = JarvisApp.instance.prefs
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val routines = RoutineRepository.getRoutines(prefs)

        routines.forEachIndexed { idx, r ->
            val pi = PendingIntent.getBroadcast(
                context,
                3000 + idx,
                Intent(context, RoutineTriggerReceiver::class.java).apply {
                    action = RoutineTriggerReceiver.ACTION_RUN_SCHEDULED
                    putExtra(RoutineTriggerReceiver.EXTRA_ROUTINE_ID, r.id)
                },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            am.cancel(pi)
            val timeStr = r.scheduleTime?.trim()
            if (r.enabled && !timeStr.isNullOrBlank() && timeStr.contains(":")) {
                val parts = timeStr.split(":")
                val hr = parts.getOrNull(0)?.toIntOrNull() ?: return@forEachIndexed
                val min = parts.getOrNull(1)?.toIntOrNull() ?: 0
                val cal = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, hr.coerceIn(0, 23))
                    set(Calendar.MINUTE, min.coerceIn(0, 59))
                    set(Calendar.SECOND, 0)
                    if (timeInMillis <= System.currentTimeMillis()) {
                        add(Calendar.DAY_OF_YEAR, 1)
                    }
                }
                try {
                    am.setRepeating(AlarmManager.RTC_WAKEUP, cal.timeInMillis, AlarmManager.INTERVAL_DAY, pi)
                } catch (e: Exception) {
                    Log.w("RoutineScheduler", "Failed scheduling ${r.name}", e)
                }
            }
        }
    }
}

class RoutineTriggerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val prefs = JarvisApp.instance.prefs
        val routines = RoutineRepository.getRoutines(prefs)
        when (intent.action) {
            ACTION_RUN_SCHEDULED -> {
                val id = intent.getStringExtra(EXTRA_ROUTINE_ID) ?: return
                val match = routines.firstOrNull { it.id == id && it.enabled } ?: return
                RoutineRepository.executeRoutine(context, prefs, match)
            }
            Intent.ACTION_BATTERY_LOW -> {
                routines.filter { it.enabled && it.triggerOnLowBattery }.forEach { r ->
                    RoutineRepository.executeRoutine(context, prefs, r)
                }
            }
            Intent.ACTION_BOOT_COMPLETED -> {
                RoutineScheduler.rescheduleAll(context)
            }
        }
    }

    companion object {
        const val ACTION_RUN_SCHEDULED = "com.myjarvis.assistant.RUN_SCHEDULED_ROUTINE"
        const val EXTRA_ROUTINE_ID = "routine_id"
    }
}
