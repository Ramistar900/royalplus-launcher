package com.royalplus.launcher

import android.content.ComponentName
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.core.content.ContextCompat

internal enum class RoyalRadioGenre(val arLabel: String, val enLabel: String) {
    ALL("الكل", "All"),
    MUSIC_ARABIC("موسيقى عربية", "Arabic music"),
    MUSIC_FOREIGN("موسيقى أجنبية", "Foreign music"),
    MUSIC_TURKISH("موسيقى تركية", "Turkish music"),
    MUSIC_EUROPEAN("موسيقى أوروبية", "European music"),
    NEWS_ARABIC("أخبار عربية", "Arabic news"),
    SYRIAN("سورية", "Syrian"),
    ARABIC("عربية", "Arabic"),
    QURAN("القرآن الكريم", "Holy Quran");

    fun label(arabic: Boolean) = if (arabic) arLabel else enLabel
}

/** One station. Names are placeholders until the list is confirmed; streamUrl stays blank until a verified link is added. */
internal data class RoyalRadioStation(
    val name: String,
    val genre: RoyalRadioGenre,
    val streamUrl: String = ""
)

internal val royalRadioStations = listOf(
    RoyalRadioStation("إذاعة دمشق", RoyalRadioGenre.SYRIAN),
    RoyalRadioStation("شام إف إم", RoyalRadioGenre.SYRIAN),
    RoyalRadioStation("ميلودي إف إم", RoyalRadioGenre.SYRIAN),
    RoyalRadioStation("إذاعة سوريانا", RoyalRadioGenre.SYRIAN),
    RoyalRadioStation("نينار إف إم", RoyalRadioGenre.SYRIAN),
    RoyalRadioStation("صوت دمشق", RoyalRadioGenre.SYRIAN),
    RoyalRadioStation("المدينة إف إم", RoyalRadioGenre.SYRIAN),
    RoyalRadioStation("آرتا إف إم", RoyalRadioGenre.SYRIAN),
    RoyalRadioStation("أخبار عربية 1", RoyalRadioGenre.NEWS_ARABIC),
    RoyalRadioStation("أخبار عربية 2", RoyalRadioGenre.NEWS_ARABIC),
    RoyalRadioStation("عربية 1", RoyalRadioGenre.ARABIC),
    RoyalRadioStation("عربية 2", RoyalRadioGenre.ARABIC),
    RoyalRadioStation("نجوم إف إم (Nogoum FM)", RoyalRadioGenre.MUSIC_ARABIC, "https://nrpstream.com"),
    RoyalRadioStation("رحاب إف إم (Rehab FM)", RoyalRadioGenre.MUSIC_ARABIC, "http://209.239.114.182:8000/;stream.mp3"),
    RoyalRadioStation("كـرال بوب (Kral Pop)", RoyalRadioGenre.MUSIC_TURKISH, "https://radyotvonline.net"),
    RoyalRadioStation("باور ترك (Power Türk)", RoyalRadioGenre.MUSIC_TURKISH, "https://powerapp.com.tr"),
    RoyalRadioStation("سلو ترك (Slow Türk)", RoyalRadioGenre.MUSIC_TURKISH, "https://r3.rocketcdn.com/slowturk/abr/playlist.m3u8"),
    RoyalRadioStation("تي آر تي إف إم (TRT FM)", RoyalRadioGenre.MUSIC_TURKISH, "https://mediatriple.net"),
    RoyalRadioStation("كـرال إف إم (Kral FM)", RoyalRadioGenre.MUSIC_TURKISH, "http://46.20.3.204:80/"),
    RoyalRadioStation("أليم إف إم (Alem FM)", RoyalRadioGenre.MUSIC_TURKISH, "https://turkmedya.radyotvonline.com/turkmedya/alemfm.stream/playlist.m3u8"),
    RoyalRadioStation("باور إف إم (Power FM)", RoyalRadioGenre.MUSIC_FOREIGN, "http://powerfm.listenpowerapp.com/powerfm/mpeg/icecast.audio"),
    RoyalRadioStation("راديو فينومين (Radyo Fenomen)", RoyalRadioGenre.MUSIC_EUROPEAN, "http://fenomen.listenfenomen.com/fenomen/128/icecast.audio"),
    RoyalRadioStation("فيرجن راديو (Virgin Radio)", RoyalRadioGenre.MUSIC_EUROPEAN, "http://19983.live.streamtheworld.com/VIRGIN_RADIO_SC"),
    RoyalRadioStation("إذاعة القرآن الكريم - القاهرة", RoyalRadioGenre.QURAN, "http://66.45.232.131:9994/;stream.mp3"),
    RoyalRadioStation("إذاعة تلاوات خاشعة (بث مستمر)", RoyalRadioGenre.QURAN, "https://quran.aymane.xyz/quranicaudio.m3u8")
)

/** Animated frequency arcs around the radio icon. */
@Composable
private fun RoyalRadioWaves(modifier: Modifier, active: Boolean, gold: Color) {
    val transition = rememberInfiniteTransition(label = "radio-waves")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 2400, easing = LinearEasing), RepeatMode.Restart),
        label = "radio-phase"
    )
    Canvas(modifier = modifier) {
        if (!active) return@Canvas
        val center = Offset(size.width / 2f, size.height * 0.18f)
        for (i in 0 until 3) {
            val progress = (phase + i / 3f) % 1f
            val radius = size.minDimension * (0.12f + progress * 0.38f)
            drawCircle(
                color = gold.copy(alpha = (1f - progress) * 0.7f),
                radius = radius,
                center = center,
                style = Stroke(width = 2.dp.toPx())
            )
        }
    }
}

@Composable
internal fun RoyalRadioScreen(language: String, gold: Color = Color(0xFFD5B878)) {
    val arabic = language != "en"
    val context = LocalContext.current
    var controller by remember { mutableStateOf<MediaController?>(null) }
    var nowTitle by remember { mutableStateOf("") }
    var isPlaying by remember { mutableStateOf(false) }
    var selectedGenre by remember { mutableStateOf(RoyalRadioGenre.ALL) }
    var selectedStation by remember { mutableStateOf<RoyalRadioStation?>(null) }
    var statusText by remember { mutableStateOf("") }

    DisposableEffect(Unit) {
        val token = SessionToken(context, ComponentName(context, RoyalMusicPlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener({
            runCatching { future.get() }.getOrNull()?.let { built ->
                built.addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(playing: Boolean) { isPlaying = playing }
                    override fun onMediaMetadataChanged(metadata: MediaMetadata) {
                        nowTitle = metadata.title?.toString().orEmpty()
                    }
                })
                controller = built
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            controller?.release()
            controller = null
        }
    }

    fun playStation(station: RoyalRadioStation) {
        selectedStation = station
        if (station.streamUrl.isBlank()) {
            statusText = if (arabic) "رابط البث لهذه المحطة لم يُضف بعد" else "This station's stream is not added yet"
            return
        }
        statusText = ""
        val built = controller ?: return
        built.setMediaItem(
            MediaItem.Builder()
                .setUri(station.streamUrl)
                .setMediaMetadata(MediaMetadata.Builder().setTitle(station.name).build())
                .build()
        )
        built.prepare()
        built.play()
    }

    val visible = royalRadioStations.filter { selectedGenre == RoyalRadioGenre.ALL || it.genre == selectedGenre }
    val current = selectedStation

    Row(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Player card
        Column(
            modifier = Modifier.weight(0.34f).fillMaxSize()
                .background(Color(0xFF151B27), RoundedCornerShape(22.dp))
                .border(1.dp, gold.copy(alpha = 0.6f), RoundedCornerShape(22.dp))
                .padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(modifier = Modifier.size(180.dp), contentAlignment = Alignment.Center) {
                RoyalRadioWaves(modifier = Modifier.fillMaxSize(), active = isPlaying, gold = gold)
                Image(
                    painter = painterResource(R.drawable.royal_radio_icon),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(150.dp).clip(CircleShape)
                )
            }
            Text(if (arabic) "يعمل الآن" else "Now playing", color = gold, fontSize = 12.sp)
            Text(
                nowTitle.ifBlank { current?.name ?: (if (arabic) "اختر محطة" else "Choose a station") },
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (statusText.isNotBlank()) {
                Text(statusText, color = gold.copy(alpha = 0.9f), fontSize = 12.sp)
            }
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.size(64.dp).clip(CircleShape)
                        .background(gold, CircleShape)
                        .clickable {
                            val built = controller ?: return@clickable
                            if (built.isPlaying) built.pause() else if (built.mediaItemCount > 0) built.play()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(if (isPlaying) "II" else "▶", color = Color(0xFF151B27), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Stations
        Column(modifier = Modifier.weight(0.66f).fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                if (arabic) "المحطات" else "Stations",
                color = gold,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(RoyalRadioGenre.values().toList()) { genre ->
                    val isSelected = genre == selectedGenre
                    Box(
                        modifier = Modifier
                            .background(if (isSelected) gold.copy(alpha = 0.25f) else Color(0xFF151B27), RoundedCornerShape(18.dp))
                            .border(1.dp, if (isSelected) gold else Color.White.copy(alpha = 0.18f), RoundedCornerShape(18.dp))
                            .clickable { selectedGenre = genre }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(genre.label(arabic), color = if (isSelected) gold else Color.White, fontSize = 12.sp, maxLines = 1)
                    }
                }
            }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 170.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                gridItems(visible, key = { it.name }) { station ->
                    val playingNow = current?.name == station.name
                    Column(
                        modifier = Modifier
                            .background(Color(0xFF151B27), RoundedCornerShape(16.dp))
                            .border(
                                1.dp,
                                if (playingNow) gold else Color.White.copy(alpha = 0.1f),
                                RoundedCornerShape(16.dp)
                            )
                            .clickable { playStation(station) }
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(station.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(station.genre.label(arabic), color = gold.copy(alpha = 0.85f), fontSize = 11.sp, maxLines = 1)
                    }
                }
            }
        }
    }
}
