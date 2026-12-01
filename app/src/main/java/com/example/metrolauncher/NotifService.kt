package com.example.metrolauncher

import android.app.Notification
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/** Uygulama başına aktif bildirim sayısını tutar; kutucuk rozetleri bunu okur. */
class NotifService : NotificationListenerService() {

    companion object {
        @Volatile
        var counts: Map<String, Int> = emptyMap()
        var onChange: (() -> Unit)? = null
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        refresh()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        refresh()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        refresh()
    }

    private fun refresh() {
        val m = HashMap<String, Int>()
        try {
            activeNotifications?.forEach {
                val summary = (it.notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0
                if (!it.isOngoing && !summary) {
                    m[it.packageName] = (m[it.packageName] ?: 0) + 1
                }
            }
        } catch (e: Exception) {
            // servis henüz hazır değil
        }
        counts = m
        Handler(Looper.getMainLooper()).post { onChange?.invoke() }
    }
}
