package com.example.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.R
import com.example.data.FirestoreRepository
import com.example.data.LocalAlarmStore
import com.example.data.TriggerSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class RemoteRingListenerService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        createChannel()
        startForeground(NOTIFICATION_ID, buildNotification())

        startListening()

        return START_STICKY
    }

    private fun startListening() {
        job?.cancel()
        job = serviceScope.launch {
            val repo = FirestoreRepository.getInstance(applicationContext)
            val localStore = LocalAlarmStore(applicationContext)

            repo.allRings.collectLatest { rings ->
                val profile = repo.currentProfile.value ?: return@collectLatest
                val uid = profile.uid

                val incoming = rings
                    .filter { it.toUid == uid && it.status == "ringing" && it.id.isNotBlank() }
                    .maxByOrNull { it.createdAtMillis }

                if (incoming != null && !localStore.isRingHandled(incoming.id)) {
                    localStore.markRingHandled(incoming.id)
                    AlarmPlaybackService.startAlarm(
                        context = applicationContext,
                        label = "منبّه",
                        toneId = "default", // or incoming user's chosen tone if implemented
                        source = TriggerSource.REMOTE,
                        ringDocId = incoming.id
                    )
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        job?.cancel()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                "خدمة المزامنة",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "تبقي التطبيق متصلاً لاستقبال التنبيهات عن بعد"
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("ساعة")
            .setContentText("متصل لاستقبال التنبيهات")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "saah_remote_ring_listener"
        private const val NOTIFICATION_ID = 5001

        const val ACTION_START = "com.example.alarm.ACTION_START_LISTENER"
        const val ACTION_STOP = "com.example.alarm.ACTION_STOP_LISTENER"

        fun start(context: Context) {
            val intent = Intent(context, RemoteRingListenerService::class.java).apply {
                action = ACTION_START
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, RemoteRingListenerService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}
