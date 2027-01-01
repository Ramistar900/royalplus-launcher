package com.royalplus.launcher

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal data class RoyalScreensaverNotification(
    val packageName: String,
    val appLabel: String,
    val title: String,
    val postedAt: Long
)

/**
 * Keeps a short in-memory feed of notifications for the smart screensaver.
 * Only the app name and title are kept; notification body text is never stored.
 */
internal object RoyalNotificationFeed {
    private const val MAX_ITEMS = 20
    private val _items = MutableStateFlow<List<RoyalScreensaverNotification>>(emptyList())
    val items: StateFlow<List<RoyalScreensaverNotification>> = _items.asStateFlow()

    fun add(item: RoyalScreensaverNotification) {
        _items.value = (listOf(item) + _items.value).take(MAX_ITEMS)
    }

    fun seenPackages(): List<Pair<String, String>> =
        _items.value.map { it.packageName to it.appLabel }.distinctBy { it.first }
}

class RoyalNotificationListenerService : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val notification = sbn ?: return
        if (notification.packageName == packageName) return
        if (notification.isOngoing) return
        val extras = notification.notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.takeIf { it.isNotBlank() } ?: return
        val label = runCatching {
            val info = packageManager.getApplicationInfo(notification.packageName, 0)
            packageManager.getApplicationLabel(info).toString()
        }.getOrElse { notification.packageName }
        RoyalNotificationFeed.add(
            RoyalScreensaverNotification(
                packageName = notification.packageName,
                appLabel = label,
                title = title,
                postedAt = notification.postTime
            )
        )
    }
}
