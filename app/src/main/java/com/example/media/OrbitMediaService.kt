package com.example.media

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.notifications.OrbitNotificationHelper

class OrbitMediaService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        OrbitNotificationHelper.ensureChannels(this)
        when (intent?.action) {
            ACTION_TOGGLE -> {
                MediaPlaybackCoordinator.playOrToggle(this)
                updateNotification()
            }
            ACTION_NEXT -> {
                MediaPlaybackCoordinator.nextTrack(this)
                updateNotification()
            }
            ACTION_PAUSE -> {
                updateNotification()
            }
            ACTION_STOP -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            else -> {
                val notification = buildNotification()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    startForeground(
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                    )
                } else {
                    startForeground(NOTIFICATION_ID, notification)
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun updateNotification() {
        val manager = getSystemService(NOTIFICATION_SERVICE) as android.app.NotificationManager
        manager.notify(NOTIFICATION_ID, buildNotification())
    }

    private fun buildNotification(): Notification {
        val state = MediaPlaybackCoordinator.state.value
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val toggleIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, OrbitMediaService::class.java).apply { action = ACTION_TOGGLE },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val nextIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, OrbitMediaService::class.java).apply { action = ACTION_NEXT },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val stopIntent = PendingIntent.getService(
            this,
            3,
            Intent(this, OrbitMediaService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val playPauseLabel = if (state.isPlaying) "Jeda" else "Putar"
        return NotificationCompat.Builder(this, OrbitNotificationHelper.CHANNEL_MEDIA)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(state.currentTrack.title)
            .setContentText("${state.currentTrack.artist} • ${state.currentTrack.bpmLabel}")
            .setContentIntent(openAppIntent)
            .setOngoing(state.isPlaying)
            .setOnlyAlertOnce(true)
            .addAction(0, playPauseLabel, toggleIntent)
            .addAction(0, "Berikutnya", nextIntent)
            .addAction(0, "Tutup", stopIntent)
            .build()
    }

    companion object {
        const val NOTIFICATION_ID = 4102
        const val ACTION_START = "com.example.media.START"
        const val ACTION_PAUSE = "com.example.media.PAUSE"
        const val ACTION_TOGGLE = "com.example.media.TOGGLE"
        const val ACTION_NEXT = "com.example.media.NEXT"
        const val ACTION_STOP = "com.example.media.STOP"
    }
}
