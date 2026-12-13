package com.royalplus.launcher

import com.royal.adaptive.LocalRoyalAdaptiveProfile

import com.royalplus.launcher.royalsounds.RoyalUiSound

import android.content.ComponentName
import android.os.Handler
import android.os.Looper
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import java.util.concurrent.Executor
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

@Composable
internal fun QuranMossadSelectionsScreen(onClose: () -> Unit) {
    val adaptiveProfile = LocalRoyalAdaptiveProfile.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var downloaded by remember {
        mutableStateOf(QuranMossadSelectionsRepository.downloadedIds(context.applicationContext))
    }
    var downloadingId by remember { mutableStateOf<String?>(null) }
    var playingId by remember { mutableStateOf<String?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var isPreparing by remember { mutableStateOf(false) }
    var controller by remember { mutableStateOf<MediaController?>(null) }
    var status by remember { mutableStateOf("نزّل التلاوة أولاً لتصبح متاحة للتشغيل دون إنترنت") }

    // Use the same app-wide MediaSession as ROYAL MUSIC. Releasing this screen's
    // controller must never stop or release the service-owned player.
    DisposableEffect(context.applicationContext) {
        val token = SessionToken(context.applicationContext, ComponentName(context, RoyalMusicPlaybackService::class.java))
        val future = MediaController.Builder(context.applicationContext, token).buildAsync()
        val executor = Executor { command -> Handler(Looper.getMainLooper()).post(command) }
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                if (playing) {
                    isPreparing = false
                    val title = controller?.currentMediaItem?.mediaMetadata?.title?.toString()
                    status = title?.let { "تعمل الآن دون إنترنت • $it" } ?: "تعمل التلاوة الآن"
                }
            }
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val title = mediaItem?.mediaMetadata?.title?.toString()
                playingId = QuranMossadSelectionsRepository.selections.firstOrNull { it.title == title }?.id
            }
            override fun onPlaybackStateChanged(playbackState: Int) {
                isPreparing = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_ENDED) {
                    isPlaying = false
                    isPreparing = false
                    playingId = null
                    status = "انتهت التلاوة"
                }
            }
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                isPlaying = false
                isPreparing = false
                status = "تعذر تشغيل الملف الصوتي"
            }
        }
        future.addListener({
            runCatching {
                val connected = future.get()
                controller = connected
                connected.addListener(listener)
                isPlaying = connected.isPlaying
                isPreparing = connected.playbackState == Player.STATE_BUFFERING
                val title = connected.currentMediaItem?.mediaMetadata?.title?.toString()
                if (title != null) {
                    playingId = QuranMossadSelectionsRepository.selections.firstOrNull { it.title == title }?.id
                }
            }.onFailure {
                status = "تعذر الاتصال بمشغّل ROYAL AUDIO"
            }
        }, executor)
        onDispose {
            controller?.removeListener(listener)
            MediaController.releaseFuture(future)
            controller = null
        }
    }

    Box(
        Modifier.fillMaxSize()
            .background(Color(0xF00A111B))
            .padding(horizontal = adaptiveProfile.pageHorizontalPadding, vertical = adaptiveProfile.pageVerticalPadding)
    ) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.size(42.dp).clip(CircleShape)
                        .background(Color(0xFF1C2937))
                        .border(1.dp, RoyalColors.Gold.copy(alpha = 0.65f), CircleShape)
                        .clickable(onClick = {
                            playLauncherUiSound(context, RoyalUiSound.NAV_BACK)
                            onClose()
                        })
                        .focusable(),
                    contentAlignment = Alignment.Center
                ) {
                    Text("‹", color = RoyalColors.Gold, fontSize = 27.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("مختارات عبد الرحمن مسعد", color = RoyalColors.Gold, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                    Text("${QuranMossadSelectionsRepository.selections.size} تلاوة • 7 سور كاملة • حفص عن عاصم", color = RoyalColors.Pearl, fontSize = 11.sp)
                }
                Text("${downloaded.size}/${QuranMossadSelectionsRepository.selections.size}", color = RoyalColors.Gold, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }

            Text(
                status,
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF172536))
                    .border(1.dp, RoyalColors.Gold.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                    .padding(10.dp),
                color = RoyalColors.Pearl,
                fontSize = 11.sp
            )

            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                items(QuranMossadSelectionsRepository.selections, key = { it.id }) { selection ->
                    val isDownloaded = selection.id in downloaded
                    val isCurrent = selection.id == playingId
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                            .background(if (isCurrent) Color(0xFF24413F) else Color(0xFF172332))
                            .border(
                                1.dp,
                                if (isCurrent) RoyalColors.Gold else Color.White.copy(alpha = 0.09f),
                                RoundedCornerShape(12.dp)
                            )
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(selection.title, color = RoyalColors.Pearl, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text(selection.category, color = RoyalColors.Muted, fontSize = 10.sp)
                        }
                        Box(
                            Modifier.width(if (adaptiveProfile.isTelevision) 104.dp else 82.dp).clip(RoundedCornerShape(9.dp))
                                .background(Color(0xFF203B3A))
                                .border(1.dp, RoyalColors.Gold.copy(alpha = 0.55f), RoundedCornerShape(9.dp))
                                .clickable(enabled = downloadingId == null) {
                                    playLauncherUiSound(
                                        context,
                                        if (!isDownloaded) RoyalUiSound.ACTION_DOWNLOAD
                                        else if (isPlaying) RoyalUiSound.MEDIA_PAUSE
                                        else RoyalUiSound.MEDIA_PLAY
                                    )
                                    if (!isDownloaded) {
                                        downloadingId = selection.id
                                        status = "جارٍ تنزيل ${selection.title}…"
                                        scope.launch {
                                            val file = QuranMossadSelectionsRepository.download(context.applicationContext, selection)
                                            if (file != null) {
                                                playLauncherUiSound(context, RoyalUiSound.ACTION_SUCCESS)
                                                downloaded = downloaded + selection.id
                                                status = "اكتمل التنزيل • أصبحت التلاوة متاحة دون إنترنت"
                                            } else {
                                                playLauncherUiSound(context, RoyalUiSound.ACTION_ERROR)
                                                status = "تعذر تنزيل التلاوة. تحقق من الاتصال ثم أعد المحاولة"
                                            }
                                            downloadingId = null
                                        }
                                    } else {
                                        if (isCurrent && isPreparing) {
                                            status = "جارٍ تجهيز التلاوة…"
                                        } else if (isCurrent && isPlaying) {
                                            runCatching {
                                                controller?.pause()
                                                isPlaying = false
                                                status = "متوقفة مؤقتاً • ${selection.title}"
                                            }.onFailure {
                                                isPlaying = false
                                                status = "تعذر إيقاف التلاوة مؤقتاً"
                                            }
                                        } else if (isCurrent && !isPlaying && !isPreparing) {
                                            runCatching {
                                                controller?.play()
                                                isPlaying = true
                                                status = "تعمل الآن دون إنترنت • ${selection.title}"
                                            }.onFailure {
                                                isPlaying = false
                                                status = "تعذر استئناف التلاوة"
                                            }
                                        } else {
                                            val file = QuranMossadSelectionsRepository.fileFor(context.applicationContext, selection)
                                            if (!file.isFile || file.length() <= 1_024) {
                                                downloaded = QuranMossadSelectionsRepository.downloadedIds(context.applicationContext)
                                                status = "الملف غير مكتمل؛ أعد تنزيل التلاوة"
                                            } else {
                                                runCatching {
                                                    val active = controller ?: error("audio_controller_not_connected")
                                                    val item = MediaItem.Builder()
                                                        .setMediaId("mossad:" + selection.id)
                                                        .setUri(Uri.fromFile(file))
                                                        .setMediaMetadata(
                                                            MediaMetadata.Builder().setTitle(selection.title).build()
                                                        )
                                                        .build()
                                                    active.setMediaItem(item)
                                                    playingId = selection.id
                                                    isPlaying = false
                                                    isPreparing = true
                                                    active.prepare()
                                                    active.play()
                                                    status = "جارٍ تجهيز التلاوة…"
                                                }.onFailure {
                                                    isPreparing = false
                                                    isPlaying = false
                                                    playingId = null
                                                    status = "تعذر فتح ملف التلاوة"
                                                }
                                            }
                                        }
                                    }
                                }
                                .focusable(enabled = downloadingId == null)
                                .padding(horizontal = 7.dp, vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                when {
                                    downloadingId == selection.id -> "…"
                                    isDownloaded && isCurrent && isPlaying -> "تعمل ▶"
                                    isDownloaded -> "تشغيل ▶"
                                    else -> "تنزيل ↓"
                                },
                                color = RoyalColors.Gold,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Box(
                    Modifier.clip(RoundedCornerShape(9.dp))
                        .background(Color(0xFF1C2937))
                        .border(1.dp, RoyalColors.Gold.copy(alpha = 0.55f), RoundedCornerShape(9.dp))
                        .clickable(onClick = onClose)
                        .focusable()
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("إغلاق", color = RoyalColors.Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
