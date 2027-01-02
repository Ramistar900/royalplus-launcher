package com.royalplus.notificationaddon

import android.app.Notification
import android.content.ComponentName
import android.content.Intent
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class RoyalNotificationListenerService : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val posted = sbn ?: return
        if (posted.packageName == packageName || posted.isOngoing) return
        val title = posted.notification.extras
            ?.getCharSequence(Notification.EXTRA_TITLE)
            ?.toString()
            ?.trim()
            ?.take(180)
            ?.takeIf { it.isNotBlank() } ?: return

        val appLabel = runCatching {
            val info = packageManager.getApplicationInfo(posted.packageName, 0)
            packageManager.getApplicationLabel(info).toString().take(100)
        }.getOrDefault(posted.packageName)

        val targetPackage = BuildConfig.LAUNCHER_PACKAGE
        val bridge = Intent("com.royalplus.launcher.action.NOTIFICATION_FEED").apply {
            component = ComponentName(targetPackage, "com.royalplus.launcher.RoyalNotificationFeedReceiver")
            putExtra("package_name", posted.packageName.take(255))
            putExtra("app_label", appLabel)
            putExtra("title", title)
            putExtra("posted_at", posted.postTime)
        }
        runCatching { sendBroadcast(bridge, "com.royalplus.launcher.permission.RECEIVE_NOTIFICATION_FEED") }
    }
}
