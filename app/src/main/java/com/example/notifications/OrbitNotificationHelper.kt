package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

object OrbitNotificationHelper {
    const val CHANNEL_REMINDERS = "orbit_reminders"
    const val CHANNEL_FOCUS = "orbit_focus"
    const val CHANNEL_MEDIA = "orbit_media"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val reminderChannel = NotificationChannel(
            CHANNEL_REMINDERS,
            "Pengingat Tugas AI",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Notifikasi pengingat tugas harian dan briefing dari Orbit AI"
        }

        val focusChannel = NotificationChannel(
            CHANNEL_FOCUS,
            "Timer Fokus",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Pembaruan sesi Pomodoro dan timer fokus"
        }

        val mediaChannel = NotificationChannel(
            CHANNEL_MEDIA,
            "Pemutar Musik Fokus",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Kontrol audio fokus Orbit AI"
        }

        manager.createNotificationChannels(listOf(reminderChannel, focusChannel, mediaChannel))
    }

    fun hasPostNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun isNotificationListenerEnabled(context: Context): Boolean {
        val enabledPackages = NotificationManagerCompat.getEnabledListenerPackages(context)
        return enabledPackages.contains(context.packageName)
    }

    fun openNotificationListenerSettings(context: Context) {
        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun postReminderNotification(
        context: Context,
        title: String,
        body: String,
        channelId: String = CHANNEL_REMINDERS
    ) {
        if (!hasPostNotificationPermission(context)) return
        ensureChannels(context)

        val tapIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(tapIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context)
                .notify((System.currentTimeMillis() % 100_000).toInt(), notification)
        }
    }
}
