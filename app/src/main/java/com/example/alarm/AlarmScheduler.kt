package com.example.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.MainActivity
import com.example.data.AlarmItem
import com.example.data.TriggerSource
import java.util.Calendar

object AlarmScheduler {
    private const val SNOOZE_REQUEST_CODE = 77001
    private const val TIMER_REQUEST_CODE = 77002

    fun syncAllAlarms(context: Context, alarms: List<AlarmItem>) {
        alarms.forEach { alarm ->
            if (alarm.enabled) {
                scheduleAlarm(context, alarm)
            } else {
                cancelAlarm(context, alarm.id)
            }
        }
    }

    fun scheduleAlarm(context: Context, alarm: AlarmItem) {
        if (!alarm.enabled || alarm.id.isBlank()) {
            cancelAlarm(context, alarm.id)
            return
        }
        val triggerAt = computeNextTriggerMillis(alarm) ?: return
        val pendingIntent = buildAlarmPendingIntent(
            context = context,
            requestCode = alarm.id.hashCode(),
            alarmId = alarm.id,
            label = alarm.label.ifBlank { "منبّه" },
            toneId = alarm.tone,
            source = TriggerSource.LOCAL
        )
        scheduleExactClock(context, triggerAt, pendingIntent)
    }

    fun cancelAlarm(context: Context, alarmId: String) {
        if (alarmId.isBlank()) return
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pendingIntent = buildAlarmPendingIntent(
            context = context,
            requestCode = alarmId.hashCode(),
            alarmId = alarmId,
            label = "منبّه",
            toneId = "default",
            source = TriggerSource.LOCAL
        )
        am.cancel(pendingIntent)
        pendingIntent.cancel()
    }

    fun scheduleSnooze(context: Context, minutes: Int = 5, toneId: String = "default") {
        val triggerAt = System.currentTimeMillis() + minutes * 60_000L
        val pendingIntent = buildAlarmPendingIntent(
            context = context,
            requestCode = SNOOZE_REQUEST_CODE,
            alarmId = "snooze",
            label = "غفوة",
            toneId = toneId,
            source = TriggerSource.LOCAL
        )
        scheduleExactClock(context, triggerAt, pendingIntent)
    }

    fun scheduleTimerExpiry(context: Context, triggerAtMillis: Long, toneId: String = "default") {
        val pendingIntent = buildAlarmPendingIntent(
            context = context,
            requestCode = TIMER_REQUEST_CODE,
            alarmId = "timer",
            label = "المؤقت",
            toneId = toneId,
            source = TriggerSource.TIMER
        )
        scheduleExactClock(context, triggerAtMillis, pendingIntent)
    }

    fun cancelTimerExpiry(context: Context) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pendingIntent = buildAlarmPendingIntent(
            context = context,
            requestCode = TIMER_REQUEST_CODE,
            alarmId = "timer",
            label = "المؤقت",
            toneId = "default",
            source = TriggerSource.TIMER
        )
        am.cancel(pendingIntent)
        pendingIntent.cancel()
    }

    private fun scheduleExactClock(
        context: Context,
        triggerAtMillis: Long,
        operation: PendingIntent
    ) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val showIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, operation)
            } else {
                val clockInfo = AlarmManager.AlarmClockInfo(triggerAtMillis, showIntent)
                am.setAlarmClock(clockInfo, operation)
            }
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, operation)
        }
    }

    private fun buildAlarmPendingIntent(
        context: Context,
        requestCode: Int,
        alarmId: String,
        label: String,
        toneId: String,
        source: TriggerSource
    ): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_ALARM_TRIGGERED
            putExtra(AlarmPlaybackService.EXTRA_ALARM_ID, alarmId)
            putExtra(AlarmPlaybackService.EXTRA_LABEL, label)
            putExtra(AlarmPlaybackService.EXTRA_TONE, toneId)
            putExtra(AlarmPlaybackService.EXTRA_SOURCE, source.key)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun computeNextTriggerMillis(alarm: AlarmItem, nowMillis: Long = System.currentTimeMillis()): Long? {
        if (!alarm.enabled) return null
        val allowedDays = alarm.dayIndices().ifEmpty { listOf(0, 1, 2, 3, 4, 5, 6) }
        val hour = alarm.hour()
        val minute = alarm.minute()

        val nowCal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        for (offset in 0..7) {
            val candidate = Calendar.getInstance().apply {
                timeInMillis = nowMillis
                add(Calendar.DAY_OF_YEAR, offset)
                set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            // Calendar.SUNDAY == 1 -> index 0 .. Calendar.SATURDAY == 7 -> index 6
            val dayIndex = candidate.get(Calendar.DAY_OF_WEEK) - 1
            if (dayIndex in allowedDays && candidate.timeInMillis > nowCal.timeInMillis) {
                return candidate.timeInMillis
            }
        }
        return null
    }

    fun formatNextAlarmCountdownAr(alarms: List<AlarmItem>, nowMillis: Long = System.currentTimeMillis()): String {
        val enabled = alarms.filter { it.enabled }
        if (enabled.isEmpty()) return "لا يوجد منبّه مفعّل"

        val minTrigger = enabled.mapNotNull { computeNextTriggerMillis(it, nowMillis) }.minOrNull()
            ?: return "لا يوجد منبّه مفعّل"

        val diffMs = (minTrigger - nowMillis).coerceAtLeast(0L)
        val totalMinutes = (diffMs / 60_000L).toInt()
        val days = totalMinutes / (24 * 60)
        val hours = (totalMinutes % (24 * 60)) / 60
        val mins = totalMinutes % 60

        return when {
            days > 0 -> "المنبّه القادم بعد $days يوم و $hours ساعة"
            hours > 0 -> "المنبّه القادم بعد $hours ساعة و $mins دقيقة"
            mins > 0 -> "المنبّه القادم بعد $mins دقيقة"
            else -> "المنبّه القادم بعد أقل من دقيقة"
        }
    }
}
