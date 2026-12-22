package com.example.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.LocalAlarmStore
import com.example.data.TriggerSource

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_ALARM_TRIGGERED) return

        val alarmId = intent.getStringExtra(AlarmPlaybackService.EXTRA_ALARM_ID)
        val label = intent.getStringExtra(AlarmPlaybackService.EXTRA_LABEL)?.ifBlank { "منبّه" } ?: "منبّه"
        val tone = intent.getStringExtra(AlarmPlaybackService.EXTRA_TONE) ?: "default"
        val source = TriggerSource.fromKey(intent.getStringExtra(AlarmPlaybackService.EXTRA_SOURCE))

        AlarmPlaybackService.startAlarm(
            context = context,
            label = label,
            toneId = tone,
            source = source
        )

        // Reschedule recurring local alarm for its next occurrence
        if (source == TriggerSource.LOCAL && !alarmId.isNullOrBlank() && alarmId != "snooze") {
            val cached = LocalAlarmStore(context).getCachedAlarms()
            val match = cached.firstOrNull { it.id == alarmId && it.enabled }
            if (match != null) {
                AlarmScheduler.scheduleAlarm(context, match)
            }
        }
    }

    companion object {
        const val ACTION_ALARM_TRIGGERED = "com.example.alarm.ACTION_ALARM_TRIGGERED"
    }
}
