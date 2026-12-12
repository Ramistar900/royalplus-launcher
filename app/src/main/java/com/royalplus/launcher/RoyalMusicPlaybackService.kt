package com.royalplus.launcher

import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

/** Owns music independently from Compose navigation and keeps playback alive in the background. */
internal class RoyalMusicPlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null
    private var exoPlayer: ExoPlayer? = null

    override fun onCreate() {
        super.onCreate()

        // A started foreground service must promote itself immediately. Do this before
        // constructing ExoPlayer or MediaSession so slow device initialization cannot
        // trigger ForegroundServiceDidNotStartInTimeException on Android 8+.
        createBootstrapNotificationChannel()
        startForeground(
            BOOTSTRAP_NOTIFICATION_ID,
            NotificationCompat.Builder(this, BOOTSTRAP_NOTIFICATION_CHANNEL)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("ROYAL AUDIO")
                .setContentText("مشغل الموسيقى")
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .build()
        )

        val player = ExoPlayer.Builder(this)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .setHandleAudioBecomingNoisy(true)
            .build()
            .apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(C.USAGE_MEDIA)
                        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                        .build(),
                    true
                )
                repeatMode = androidx.media3.common.Player.REPEAT_MODE_OFF
            }
        exoPlayer = player
        mediaSession = MediaSession.Builder(this, player).build()
    }

    private fun createBootstrapNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                BOOTSTRAP_NOTIFICATION_CHANNEL,
                "ROYAL AUDIO",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "إشعار بدء خدمة تشغيل الموسيقى"
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    override fun onUpdateNotification(
        session: MediaSession,
        startInForegroundRequired: Boolean
    ) {
        // Keep Media3's normal media notification and foreground/background policy.
        super.onUpdateNotification(session, startInForegroundRequired)
        // Remove only our temporary startup notification; Media3 owns its own ID.
        getSystemService(NotificationManager::class.java)
            ?.cancel(BOOTSTRAP_NOTIFICATION_ID)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onDestroy() {
        getSystemService(NotificationManager::class.java)
            ?.cancel(BOOTSTRAP_NOTIFICATION_ID)
        mediaSession?.release()
        mediaSession = null
        exoPlayer?.release()
        exoPlayer = null
        super.onDestroy()
    }

    private companion object {
        const val BOOTSTRAP_NOTIFICATION_CHANNEL = "royal_audio_service_startup"
        const val BOOTSTRAP_NOTIFICATION_ID = 73104
    }
}
