package com.example.notifications

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.model.LiveSystemNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

object LiveNotificationBus {
    private val _notifications = MutableStateFlow<List<LiveSystemNotification>>(emptyList())
    val notifications: StateFlow<List<LiveSystemNotification>> = _notifications.asStateFlow()

    fun pushOrUpdate(item: LiveSystemNotification) {
        _notifications.update { current ->
            val filtered = current.filterNot { it.key == item.key }
            (listOf(item) + filtered).take(20)
        }
    }

    fun updateAiSummary(key: String, summary: String) {
        _notifications.update { current ->
            current.map { if (it.key == key) it.copy(aiSummary = summary) else it }
        }
    }

    fun removeByKey(key: String) {
        _notifications.update { current -> current.filterNot { it.key == key } }
    }

    fun clearAll() {
        _notifications.value = emptyList()
    }
}

class OrbitNotificationListenerService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        runCatching {
            activeNotifications?.forEach { sbn -> handleSbn(sbn) }
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        handleSbn(sbn)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        sbn ?: return
        LiveNotificationBus.removeByKey(sbn.key)
    }

    private fun handleSbn(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return
        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        if (title.isBlank() && text.isBlank()) return

        val appLabel = runCatching {
            val appInfo = packageManager.getApplicationInfo(sbn.packageName, 0)
            packageManager.getApplicationLabel(appInfo).toString()
        }.getOrElse { sbn.packageName.substringAfterLast('.') }

        LiveNotificationBus.pushOrUpdate(
            LiveSystemNotification(
                key = sbn.key,
                packageName = sbn.packageName,
                appName = appLabel,
                title = title.ifBlank { appLabel },
                text = text,
                timestampMs = sbn.postTime
            )
        )
    }
}
