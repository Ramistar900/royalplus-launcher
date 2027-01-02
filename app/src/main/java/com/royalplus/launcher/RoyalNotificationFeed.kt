package com.royalplus.launcher

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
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
 * Receives notification metadata only from the separately signed ROYAL+ Notification Add-on.
 * The signature-level permission prevents unrelated apps from injecting notification content.
 */
internal object RoyalNotificationFeed {
    private const val MAX_ITEMS = 20
    private val _items = MutableStateFlow<List<RoyalScreensaverNotification>>(emptyList())
    val items: StateFlow<List<RoyalScreensaverNotification>> = _items.asStateFlow()

    fun add(item: RoyalScreensaverNotification) {
        _items.value = (listOf(item) + _items.value).take(MAX_ITEMS)
    }
}

class RoyalNotificationFeedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != "com.royalplus.launcher.action.NOTIFICATION_FEED") return
        val packageName = intent.getStringExtra("package_name")?.take(255)?.takeIf { it.isNotBlank() } ?: return
        val appLabel = intent.getStringExtra("app_label")?.take(100)?.takeIf { it.isNotBlank() } ?: packageName
        val title = intent.getStringExtra("title")?.take(180)?.takeIf { it.isNotBlank() } ?: return
        val postedAt = intent.getLongExtra("posted_at", System.currentTimeMillis())
        RoyalNotificationFeed.add(RoyalScreensaverNotification(packageName, appLabel, title, postedAt))
    }
}
