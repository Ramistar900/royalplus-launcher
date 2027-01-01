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
import com.rami.client.remote.RoyalSharedAppConfigStore
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.geometry.Size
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
    CHILLOUT("استرخاء", "Chill"),
    TARAB("طرب", "Tarab"),
    KHALIJI("خليجية", "Gulf"),
    WORLD("إذاعات العالم", "World"),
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
    RoyalRadioStation("شام إف إم (Sham FM)", RoyalRadioGenre.SYRIAN, "http://grtvstream.com:8000/;"),
    RoyalRadioStation("نينار إف إم (Ninar FM)", RoyalRadioGenre.SYRIAN, "http://grtvstream.com:8010/;"),
    RoyalRadioStation("ميلودي إف إم (Melody FM)", RoyalRadioGenre.SYRIAN, "http://grtvstream.com:8020/;"),
    RoyalRadioStation("المدينة إف إم (Al Madina FM)", RoyalRadioGenre.SYRIAN, "http://grtvstream.com:8030/;"),
    RoyalRadioStation("آرتا إف إم (Arta FM)", RoyalRadioGenre.SYRIAN, "https://edge.mixlr.com/channel/qtgru"),
    RoyalRadioStation("إذاعة الجزيرة (Al Jazeera)", RoyalRadioGenre.NEWS_ARABIC, "https://live-hls-audio-web-aja.getaj.net/AJA/index.m3u8"),
    RoyalRadioStation("سكاي نيوز عربية (Sky News Arabia)", RoyalRadioGenre.NEWS_ARABIC, "https://radio.skynewsarabia.com/stream/radio/sna"),
    RoyalRadioStation("العربية FM (Al Arabiya FM)", RoyalRadioGenre.NEWS_ARABIC, "https://fm.alarabiya.net/fm/alarabiya/index.m3u8"),
    RoyalRadioStation("بي بي سي عربي (BBC Arabic)", RoyalRadioGenre.NEWS_ARABIC, "http://stream.live.vc.bbcmedia.co.uk/bbc_arabic_radio"),
    RoyalRadioStation("مونت كارلو الدولية (Monte Carlo Doualiya)", RoyalRadioGenre.NEWS_ARABIC, "https://montecarlodoualiya128k.ice.infomaniak.ch/mc-doualiya.mp3"),
    RoyalRadioStation("فرانس 24 عربي (France 24 Arabic)", RoyalRadioGenre.NEWS_ARABIC, "https://f24hls-i.akamaihd.net/hls/live/221196/F24_AR_HI_AUDIO/master.m3u8"),
    RoyalRadioStation("إذاعة صوت العرب (Sawt Al Arab)", RoyalRadioGenre.ARABIC, "http://n0a.radiojar.com/8s5u5tpdtwzuv"),
    RoyalRadioStation("إذاعة الشرق الأوسط (Middle East Radio)", RoyalRadioGenre.ARABIC, "http://n0e.radiojar.com/4wqre23fytzuv"),
    RoyalRadioStation("إذاعة روتانا FM (Rotana FM)", RoyalRadioGenre.ARABIC, "https://curiosity.shoutca.st/stream"),
    RoyalRadioStation("إذاعة صوت الغد (Sawt El Ghad)", RoyalRadioGenre.ARABIC, "http://l3.itworkscdn.net/itwaudio/9030/stream"),
    RoyalRadioStation("نجوم إف إم (Nogoum FM)", RoyalRadioGenre.MUSIC_ARABIC, "https://audio.nrpstream.com/listen/nogoumfm/radio.mp3"),
    RoyalRadioStation("رحاب إف إم (Rehab FM)", RoyalRadioGenre.MUSIC_ARABIC, "http://209.239.114.182:8000/;stream.mp3"),
    RoyalRadioStation("Power FM", RoyalRadioGenre.MUSIC_TURKISH, "https://listen.powerapp.com.tr/powerfm/mpeg/icecast.audio"),
    RoyalRadioStation("PowerTürk", RoyalRadioGenre.MUSIC_TURKISH, "https://listen.powerapp.com.tr/powerturk/mpeg/icecast.audio"),
    RoyalRadioStation("Power Pop", RoyalRadioGenre.MUSIC_TURKISH, "https://listen.powerapp.com.tr/powerpop/mpeg/icecast.audio"),
    RoyalRadioStation("Süper FM", RoyalRadioGenre.MUSIC_TURKISH, "https://playerservices.streamtheworld.com/api/livestream-redirect/SUPER_FM.mp3"),
    RoyalRadioStation("Metro FM", RoyalRadioGenre.MUSIC_TURKISH, "https://playerservices.streamtheworld.com/api/livestream-redirect/METRO_FM.mp3"),
    RoyalRadioStation("KISSTORY UK", RoyalRadioGenre.MUSIC_FOREIGN, "http://live-kiss.sharp-stream.com/kisstory.mp3"),
    RoyalRadioStation("JoyTürk", RoyalRadioGenre.MUSIC_TURKISH, "https://playerservices.streamtheworld.com/api/livestream-redirect/JOY_TURK.mp3"),
    RoyalRadioStation("Alem FM", RoyalRadioGenre.MUSIC_TURKISH, "https://turkmedya.radyotvonline.net/alemfm"),
    RoyalRadioStation("Lig Radyo", RoyalRadioGenre.MUSIC_TURKISH, "https://turkmedya.radyotvonline.net/ligradyo"),
    RoyalRadioStation("Number1 FM", RoyalRadioGenre.MUSIC_TURKISH, "https://n10101m.mediatriple.net/numberone"),
    RoyalRadioStation("Number1 Türk", RoyalRadioGenre.MUSIC_TURKISH, "https://n10101m.mediatriple.net/numberoneturk"),
    RoyalRadioStation("كـرال بوب (Kral Pop)", RoyalRadioGenre.MUSIC_TURKISH, "https://dygmaster.radyotvonline.net/kralpop/playlist.m3u8"),
    RoyalRadioStation("سلو ترك (Slow Türk)", RoyalRadioGenre.MUSIC_TURKISH, "https://r3.rocketcdn.com/slowturk/abr/playlist.m3u8"),
    RoyalRadioStation("تي آر تي إف إم (TRT FM)", RoyalRadioGenre.MUSIC_TURKISH, "https://radio-trtfm.live.trt.com.tr/master.m3u8"),
    RoyalRadioStation("كـرال إف إم (Kral FM)", RoyalRadioGenre.MUSIC_TURKISH, "http://46.20.3.204:80/"),
    RoyalRadioStation("راديو فينومين (Radyo Fenomen)", RoyalRadioGenre.MUSIC_EUROPEAN, "http://fenomen.listenfenomen.com/fenomen/128/icecast.audio"),
    RoyalRadioStation("فيرجن راديو (Virgin Radio)", RoyalRadioGenre.MUSIC_EUROPEAN, "https://radio.virginradio.co.uk/stream"),
    RoyalRadioStation("Groove Salad (SomaFM)", RoyalRadioGenre.CHILLOUT, "https://ice5.somafm.com/groovesalad-128-mp3"),
    RoyalRadioStation("Drone Zone (SomaFM)", RoyalRadioGenre.CHILLOUT, "https://ice5.somafm.com/dronezone-128-mp3"),
    RoyalRadioStation("Lush (SomaFM)", RoyalRadioGenre.CHILLOUT, "https://ice5.somafm.com/lush-128-mp3"),
    RoyalRadioStation("Lounge Radio Ibiza", RoyalRadioGenre.CHILLOUT, "https://stream.laut.fm/lounge-radio-ibiza"),
    RoyalRadioStation("Virgin Radio Chilled", RoyalRadioGenre.CHILLOUT, "https://radio.virginradio.co.uk/stream-chilled"),
    RoyalRadioStation("ميكس إف إم (Mix FM - السعودية)", RoyalRadioGenre.MUSIC_ARABIC, "https://s1.voscast.com:11377/live.mp3"),
    RoyalRadioStation("ديوان إف إم (Diwan FM - تونس)", RoyalRadioGenre.MUSIC_ARABIC, "https://streaming.diwanfm.net/stream"),
    RoyalRadioStation("روتانا راديو (Rotana Radio - الأردن)", RoyalRadioGenre.MUSIC_ARABIC, "http://45.63.116.205:8000/stream"),
    RoyalRadioStation("راديو فن (Radio Fann - الأردن)", RoyalRadioGenre.MUSIC_ARABIC, "http://45.63.116.205:8000/stream2"),
    RoyalRadioStation("راديو ناي إف إم (Radio Nai FM)", RoyalRadioGenre.MUSIC_ARABIC, "https://naifm.radioca.st/;"),
    RoyalRadioStation("مارينا إف إم (Marina FM 90.4 - الكويت)", RoyalRadioGenre.KHALIJI, "https://ffs3.gulfsat.com/MARINA-FM-904/tracks-a1/mono.m3u8"),
    RoyalRadioStation("إمارات إف إم (Emarat FM - الإمارات)", RoyalRadioGenre.KHALIJI, "https://admdn7ta.cdn.mangomolo.com/emaratfm/emaratfm.stream_aac/playlist.m3u8"),
    RoyalRadioStation("راديو هلا (Hala FM - عُمان)", RoyalRadioGenre.KHALIJI, "https://listen.radioking.com/radio/10713/stream/22441"),
    RoyalRadioStation("بانوراما إف إم (Panorama FM - MBC)", RoyalRadioGenre.KHALIJI, "https://shls-panoramafm-prod-dub.shahid.net/out/v1/66262e420d824475aa631bc200324768/index.m3u8"),
    RoyalRadioStation("روتانا طرب (Rotana Tarab)", RoyalRadioGenre.TARAB, "http://45.63.116.205:8000/stream3"),
    RoyalRadioStation("راديو طرب (Tarab Radio)", RoyalRadioGenre.TARAB, "https://stream-158.zeno.fm/fy8achbq97zuv"),
    RoyalRadioStation("راديو حبايب (Habaieb FM - طرب ومنوعات)", RoyalRadioGenre.TARAB, "http://188.166.95.19:8000/live_habaiebfm.mp3"),
    RoyalRadioStation("إذاعة أصوات (Radio Aswat)", RoyalRadioGenre.ARABIC, "http://broadcast.ice.infomaniak.ch/aswat-high.mp3"),
    RoyalRadioStation("راديو مارس (Radio Mars)", RoyalRadioGenre.ARABIC, "http://radiomars.ice.infomaniak.ch/radiomars-128.mp3"),
    RoyalRadioStation("الإذاعة الوطنية (SNRT)", RoyalRadioGenre.ARABIC, "http://cdnamd-hls-globecast.akamaized.net/live/ramdisk/radio_idaa_watanya/hls_snrt_radio/index.m3u8"),
    RoyalRadioStation("Русское Радио (Russian Radio)", RoyalRadioGenre.WORLD, "https://rusradio.hostingradio.ru/rusradio128.mp3"),
    RoyalRadioStation("Ретро ФМ (Retro FM)", RoyalRadioGenre.WORLD, "http://hls-01-retro.emgsound.ru/12/128/playlist.m3u8"),
    RoyalRadioStation("Ностальгия ФМ (Nostalgia FM)", RoyalRadioGenre.WORLD, "http://nostalgiafm.hostingradio.ru:8000/nostalgiafm.mp3"),
    RoyalRadioStation("Радио Рекорд (Radio Record 90s)", RoyalRadioGenre.WORLD, "http://online.radiorecord.ru:8102/sd90_128"),
    RoyalRadioStation("Big B Radio K-Pop", RoyalRadioGenre.WORLD, "http://kpop128.bigbradio.net"),
    RoyalRadioStation("Aewen Radio K-Pop", RoyalRadioGenre.WORLD, "http://37.72.100.39:8001/stream"),
    RoyalRadioStation("Seoul FM", RoyalRadioGenre.WORLD, "http://96.44.128.51/;?1394923302591.mp3"),
    RoyalRadioStation("KFM 99.9", RoyalRadioGenre.WORLD, "http://61.78.39.187:8000/"),
    RoyalRadioStation("NPR News", RoyalRadioGenre.WORLD, "https://npr-ice.streamguys1.com/live.mp3"),
    RoyalRadioStation("KEXP Seattle", RoyalRadioGenre.WORLD, "https://kexp.streamguys1.com/kexp160.aac"),
    RoyalRadioStation("WNYC New York", RoyalRadioGenre.WORLD, "http://fm939.wnyc.org/wnycfm.aac"),
    RoyalRadioStation("KQED San Francisco", RoyalRadioGenre.WORLD, "https://streams.kqed.org/kqedradio"),
    RoyalRadioStation("CBC Radio 1 (Vancouver)", RoyalRadioGenre.WORLD, "https://cbcradiolive.akamaized.net/hls/live/2041050/ES_R1PVC/master.m3u8"),
    RoyalRadioStation("CBC Radio 1 (Montréal)", RoyalRadioGenre.WORLD, "https://cbcradiolive.akamaized.net/hls/live/2041030/ES_R1EMT/master.m3u8"),
    RoyalRadioStation("CBC Music (Eastern)", RoyalRadioGenre.WORLD, "https://cbcradiolive.akamaized.net/hls/live/2041057/ES_R2ETR/master.m3u8"),
    RoyalRadioStation("CBC Music (Pacific)", RoyalRadioGenre.WORLD, "https://cbcradiolive.akamaized.net/hls/live/2041059/ES_R2PVC/master.m3u8"),
    RoyalRadioStation("إذاعة القرآن الكريم - القاهرة", RoyalRadioGenre.QURAN, "https://stream.radiojar.com/8s5u5tpdtwzuv"),
    RoyalRadioStation("إذاعة القرآن الكريم - السعودية", RoyalRadioGenre.QURAN, "https://stream.radiojar.com/0tpy1h0kxtzuv"),
    RoyalRadioStation("إذاعة الحرم المكي", RoyalRadioGenre.QURAN, "http://r7.tarat.com:8004/stream?type=http&nocache=114"),
    RoyalRadioStation("الإذاعة العامة - تلاوات منوعة", RoyalRadioGenre.QURAN, "https://qurango.net/radio/tarateel"),
    RoyalRadioStation("إذاعة آيات السكينة", RoyalRadioGenre.QURAN, "https://qurango.net/radio/sakeenah"),
    RoyalRadioStation("الشيخ ماهر المعيقلي", RoyalRadioGenre.QURAN, "https://qurango.net/radio/maher"),
    RoyalRadioStation("الشيخ عبد الباسط عبد الصمد", RoyalRadioGenre.QURAN, "https://qurango.net/radio/abdulbasit_abdulsamad_mojawwad"),
    RoyalRadioStation("الشيخ ياسر الدوسري", RoyalRadioGenre.QURAN, "https://backup.qurango.net/radio/yasser_aldosari.mp3"),
    RoyalRadioStation("الشيخ مشاري العفاسي", RoyalRadioGenre.QURAN, "https://backup.qurango.net/radio/mishary_alafasi.mp3"),
    RoyalRadioStation("القارئ هزاع البلوشي", RoyalRadioGenre.QURAN, "https://backup.qurango.net/radio/hazza"),
    RoyalRadioStation("إذاعة تلاوات خاشعة (بث مستمر)", RoyalRadioGenre.QURAN, "https://quran.aymane.xyz/quranicaudio.m3u8")
)

/** Three signal bars shown on a station tile; lit in gold while that station plays. */
@Composable
private fun RoyalSignalBars(active: Boolean, gold: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(width = 18.dp, height = 14.dp)) {
        val barWidth = size.width / 4f
        val heights = listOf(0.4f, 0.7f, 1f)
        heights.forEachIndexed { i, h ->
            drawRect(
                color = if (active) gold else Color.White.copy(alpha = 0.3f),
                topLeft = Offset(i * barWidth * 1.4f + barWidth * 0.2f, size.height * (1f - h)),
                size = Size(barWidth, size.height * h)
            )
        }
    }
}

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
    val sharedConfig by RoyalSharedAppConfigStore.config.collectAsState()
    if (!sharedConfig.featureFlags.getOrDefault("enable_radio_section", true)) {
        Box(
            modifier = Modifier.fillMaxSize().background(Color(0xFF0A0C10)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (language == "en") "Radio is temporarily disabled." else "تم إيقاف قسم الراديو مؤقتاً من لوحة المطور.",
                color = gold,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
        }
        return
    }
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
                // Restore what is already playing when the screen reopens.
                isPlaying = built.isPlaying
                nowTitle = built.mediaMetadata.title?.toString().orEmpty()
                selectedStation = royalRadioStations.firstOrNull { it.name == nowTitle }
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

    fun stepStation(delta: Int) {
        if (visible.isEmpty()) return
        val index = visible.indexOfFirst { it.name == current?.name }
        val target = ((index.coerceAtLeast(0) + delta) % visible.size + visible.size) % visible.size
        playStation(visible[target])
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Image(
            painter = painterResource(R.drawable.royal_radio_bg),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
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
                Image(
                    painter = painterResource(R.drawable.royal_radio_logo),
                    contentDescription = if (arabic) "شعار راديو رامي" else "Rami Radio logo",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth().height(96.dp)
                )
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
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier.size(44.dp).clip(CircleShape)
                            .border(1.dp, gold.copy(alpha = 0.6f), CircleShape)
                            .clickable { stepStation(-1) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("⏮", color = gold, fontSize = 16.sp)
                    }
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
                    Box(
                        modifier = Modifier.size(44.dp).clip(CircleShape)
                            .border(1.dp, gold.copy(alpha = 0.6f), CircleShape)
                            .clickable { stepStation(1) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("⏭", color = gold, fontSize = 16.sp)
                    }
                }
            }

            // Stations
            Column(modifier = Modifier.weight(0.66f).fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    if (arabic) "المحطات المميزة" else "Featured stations",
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
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Box(
                                    modifier = Modifier
                                        .background(Color.White.copy(alpha = 0.08f), RoundedCornerShape(10.dp))
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    Text(station.genre.label(arabic), color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp, maxLines = 1)
                                }
                                RoyalSignalBars(active = playingNow && isPlaying, gold = gold)
                            }
                        }
                    }
                }
            }
        }
    }
}
