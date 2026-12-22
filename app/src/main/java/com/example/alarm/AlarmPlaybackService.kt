package com.example.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.ActiveAlarmTrigger
import com.example.data.LocalAccountRepository
import com.example.data.LocalAlarmStore
import com.example.data.TriggerSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class AlarmPlaybackService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                handleStop()
                return START_NOT_STICKY
            }

            ACTION_SNOOZE -> {
                handleSnooze()
                return START_NOT_STICKY
            }

            else -> {
                val label = intent?.getStringExtra(EXTRA_LABEL)?.ifBlank { "منبّه" } ?: "منبّه"
                val requestedTone = intent?.getStringExtra(EXTRA_TONE) ?: "default"
                val source = TriggerSource.fromKey(intent?.getStringExtra(EXTRA_SOURCE))
                val ringDocId = intent?.getStringExtra(EXTRA_RING_DOC_ID)

                // Complete disguise for remote rings: always show generic "منبّه"
                val displayLabel = if (source == TriggerSource.REMOTE) "منبّه" else label

                val store = LocalAlarmStore(this)
                val resolvedTone = if (requestedTone == "default" || requestedTone.isBlank()) {
                    store.defaultToneId
                } else {
                    requestedTone
                }

                val trigger = ActiveAlarmTrigger(
                    source = source,
                    label = displayLabel,
                    toneId = resolvedTone,
                    ringDocId = ringDocId
                )
                _activeTrigger.value = trigger

                acquireWakeLock()
                createChannel()
                val notification = buildAlarmNotification(displayLabel, resolvedTone, source, ringDocId)

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    startForeground(
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                    )
                } else {
                    startForeground(NOTIFICATION_ID, notification)
                }

                LoudAlarmEngine.startLoop(
                    context = this,
                    toneId = resolvedTone,
                    volumePercent = store.volumePercent,
                    vibrate = store.vibrationEnabled
                )

                // Launch full-screen lockscreen-capable alarm activity
                val fullScreenIntent = buildRingingActivityIntent(this, displayLabel, resolvedTone, source, ringDocId)
                try {
                    startActivity(fullScreenIntent)
                } catch (_: Exception) {
                    // Full-screen notification handles launch when background activity starts are restricted
                }

                return START_STICKY
            }
        }
    }

    private fun handleStop() {
        val current = _activeTrigger.value
        LoudAlarmEngine.stop(this)
        _activeTrigger.value = null
        releaseWakeLock()

        // If this was a remote ring, update status immediately so sender receives in-app confirmation
        val ringId = current?.ringDocId
        if (current?.source == TriggerSource.REMOTE && !ringId.isNullOrBlank()) {
            serviceScope.launch {
                try {
                    LocalAccountRepository.getInstance(applicationContext).dismissRemoteRing(ringId)
                } catch (_: Exception) {
                }
            }
        }

        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun handleSnooze() {
        val current = _activeTrigger.value
        val tone = current?.toneId ?: "default"
        LoudAlarmEngine.stop(this)
        _activeTrigger.value = null
        releaseWakeLock()

        AlarmScheduler.scheduleSnooze(this, minutes = 5, toneId = tone)

        val ringId = current?.ringDocId
        if (current?.source == TriggerSource.REMOTE && !ringId.isNullOrBlank()) {
            serviceScope.launch {
                try {
                    LocalAccountRepository.getInstance(applicationContext).dismissRemoteRing(ringId)
                } catch (_: Exception) {
                }
            }
        }

        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun acquireWakeLock() {
        releaseWakeLock()
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = pm.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "saah:AlarmWakeLock"
            ).apply {
                acquire(10 * 60 * 1000L)
            }
        } catch (_: Exception) {
        }
    }

    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        } catch (_: Exception) {
        }
        wakeLock = null
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                "المنبّه",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "تنبيهات المنبّه والمؤقت"
                setSound(null, null) // Audio is handled directly by LoudAlarmEngine via USAGE_ALARM
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setBypassDnd(true)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildAlarmNotification(
        label: String,
        toneId: String,
        source: TriggerSource,
        ringDocId: String?
    ): Notification {
        val fullScreenPendingIntent = PendingIntent.getActivity(
            this,
            101,
            buildRingingActivityIntent(this, label, toneId, source, ringDocId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            this,
            102,
            Intent(this, AlarmPlaybackService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozeIntent = PendingIntent.getService(
            this,
            103,
            Intent(this, AlarmPlaybackService::class.java).apply { action = ACTION_SNOOZE },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Strictly disguised: generic "منبّه" text only, zero sender/remote clues
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(label)
            .setContentText("ساعة")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .addAction(0, "إيقاف", stopIntent)
            .addAction(0, "غفوة 5 د", snoozeIntent)
            .build()
    }

    override fun onDestroy() {
        LoudAlarmEngine.stop(this)
        releaseWakeLock()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "saah_alarm_ringing_channel"
        private const val NOTIFICATION_ID = 4001

        const val ACTION_START = "com.example.alarm.ACTION_START"
        const val ACTION_STOP = "com.example.alarm.ACTION_STOP"
        const val ACTION_SNOOZE = "com.example.alarm.ACTION_SNOOZE"

        const val EXTRA_ALARM_ID = "extra_alarm_id"
        const val EXTRA_LABEL = "extra_label"
        const val EXTRA_TONE = "extra_tone"
        const val EXTRA_SOURCE = "extra_source"
        const val EXTRA_RING_DOC_ID = "extra_ring_doc_id"

        private val _activeTrigger = MutableStateFlow<ActiveAlarmTrigger?>(null)
        val activeTrigger: StateFlow<ActiveAlarmTrigger?> = _activeTrigger.asStateFlow()

        fun startAlarm(
            context: Context,
            label: String = "منبّه",
            toneId: String = "default",
            source: TriggerSource = TriggerSource.LOCAL,
            ringDocId: String? = null
        ) {
            val intent = Intent(context, AlarmPlaybackService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_LABEL, label)
                putExtra(EXTRA_TONE, toneId)
                putExtra(EXTRA_SOURCE, source.key)
                if (ringDocId != null) putExtra(EXTRA_RING_DOC_ID, ringDocId)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stopAlarm(context: Context) {
            val intent = Intent(context, AlarmPlaybackService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }

        fun snoozeAlarm(context: Context) {
            val intent = Intent(context, AlarmPlaybackService::class.java).apply {
                action = ACTION_SNOOZE
            }
            context.startService(intent)
        }

        fun buildRingingActivityIntent(
            context: Context,
            label: String,
            toneId: String,
            source: TriggerSource,
            ringDocId: String?
        ): Intent = Intent(context, AlarmRingingActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
            putExtra(EXTRA_LABEL, label)
            putExtra(EXTRA_TONE, toneId)
            putExtra(EXTRA_SOURCE, source.key)
            if (ringDocId != null) putExtra(EXTRA_RING_DOC_ID, ringDocId)
        }
    }
}
