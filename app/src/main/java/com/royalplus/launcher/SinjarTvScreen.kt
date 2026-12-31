package com.royalplus.launcher

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.paint
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Schedule
import android.net.TrafficStats
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.Canvas
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.sinjartv.rstv.AdultContentPolicy
import com.sinjartv.rstv.LocalLibraryStore
import com.sinjartv.rstv.M3uPlaylistParser
import com.sinjartv.rstv.RemotePlaylistDownloader
import com.sinjartv.rstv.RemotePlaylistMerger
import com.sinjartv.rstv.RemotePlaylistPackage
import com.sinjartv.rstv.RemotePlaylistSource
import com.sinjartv.rstv.RemotePlaylistSources
import com.sinjartv.rstv.RemoteSourceSnapshot
import com.sinjartv.rstv.RSTVChannel
import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private enum class SinjarSection { LIVE, RAMI, SOURCES, FAVORITES }

@androidx.annotation.OptIn(markerClass = [UnstableApi::class])
@Composable
internal fun SinjarTvScreen(language: String, onFullscreenChange: (Boolean) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val player = remember(context) { ExoPlayer.Builder(context).build() }
    LaunchedEffect(player, RoyalInterfaceQualitySettings.current) {
        applyRoyalInterfaceVideoQuality(player, context)
    }
    val favoriteWriteMutex = remember { Mutex() }
    var section by remember { mutableStateOf(SinjarSection.LIVE) }
    var channels by remember { mutableStateOf<List<RSTVChannel>>(emptyList()) }
    var remoteCatalogSources by remember { mutableStateOf<List<RemotePlaylistSource>>(emptyList()) }
    var remoteCatalogChannels by remember { mutableStateOf<List<RSTVChannel>>(emptyList()) }
    var cloudRamiChannels by remember { mutableStateOf<List<RSTVChannel>>(emptyList()) }
    var remoteCatalogRefreshMinutes by remember { mutableStateOf(15) }
    var favoriteUrls by remember { mutableStateOf<Set<String>>(emptySet()) }
    var savedSourceCount by remember { mutableStateOf(0) }
    var status by remember { mutableStateOf("جارٍ استعادة مكتبة Sinjar TV...") }
    var busyPackageId by remember { mutableStateOf<String?>(null) }
    var selectedChannel by remember { mutableStateOf<RSTVChannel?>(null) }
    var isFullscreen by remember { mutableStateOf(false) }
    var channelCategory by remember { mutableStateOf(SinjarChannelCategory.ALL) }

    val baseSourceEntries = remember {
        val douboCountries = RemotePlaylistSources.douboCountryPackages()
        val countryCodes = douboCountries.mapNotNull { source ->
            source.id.removePrefix("doubo-country-").uppercase()
                .takeIf { it.matches(Regex("[A-Z]{2}")) }
        }.distinct()
        RemotePlaylistSources.playlists +
            RemotePlaylistSources.countryPackages(countryCodes) +
            douboCountries
    }
    val sourceEntries = remember(baseSourceEntries, remoteCatalogSources) {
        val byId = linkedMapOf<String, RemotePlaylistSource>()
        (baseSourceEntries + remoteCatalogSources).forEach { byId[it.id] = it }
        byId.values.toList()
    }
    val packages = remember(sourceEntries) { RemotePlaylistSources.displayPackages(sourceEntries) }

    suspend fun reloadLibrary() {
        val saved = withContext(Dispatchers.IO) { LocalLibraryStore.loadRemoteSources(context) }
        channels = withContext(Dispatchers.Default) {
            RemotePlaylistMerger.merge(saved).filterNot(AdultContentPolicy::isAdult)
        }
        savedSourceCount = saved.size
        favoriteUrls = withContext(Dispatchers.IO) { LocalLibraryStore.favoriteStreams(context) }
        status = "تم تحميل ${channels.size} قناة من ${saved.size} مصدر محفوظ"
    }

    suspend fun refreshRemoteCatalog() {
        val catalog = withContext(Dispatchers.IO) { SinjarRemoteCatalog.loadOrCached(context) }
        remoteCatalogSources = catalog.sources.map { it.source }
        remoteCatalogChannels = catalog.channels.filterNot(AdultContentPolicy::isAdult)
        remoteCatalogRefreshMinutes = catalog.refreshMinutes

        val savedSources = withContext(Dispatchers.IO) { LocalLibraryStore.loadRemoteSources(context) }
        val definitions = (baseSourceEntries + catalog.sources.map { it.source }).associateBy { it.id }
        val catalogDefinitions = catalog.sources.associateBy { it.source.id }
        val candidates = linkedMapOf<String, Pair<RemotePlaylistSource, Int>>()
        savedSources.forEach { saved ->
            definitions[saved.id]?.let { source ->
                candidates[source.id] = source to (catalogDefinitions[source.id]?.refreshIntervalMinutes ?: 360)
            }
        }
        catalog.sources.filter { it.autoSync }.forEach { definition ->
            candidates[definition.source.id] = definition.source to definition.refreshIntervalMinutes
        }

        SinjarIptvSyncCoordinator.mutex.withLock {
            val syncPreferences = context.getSharedPreferences("sinjar_remote_iptv_sync", android.content.Context.MODE_PRIVATE)
            val now = System.currentTimeMillis()
            var refreshed = 0
            candidates.values.forEach { (source, intervalMinutes) ->
                val lastRefresh = syncPreferences.getLong("last_refresh_${source.id}", 0L)
                if (now - lastRefresh < intervalMinutes * 60_000L) return@forEach
                runCatching {
                    val content = withContext(Dispatchers.IO) { RemotePlaylistDownloader.download(source) }
                    val parsed = withContext(Dispatchers.Default) { M3uPlaylistParser.parse(content) }
                    require(parsed.isValidPlaylist && parsed.channels.isNotEmpty()) {
                        "لم يُرجع المصدر قائمة قنوات صالحة"
                    }
                    val snapshot = RemoteSourceSnapshot(
                        id = source.id,
                        name = source.name,
                        provider = source.provider,
                        attribution = source.attribution,
                        content = content
                    )
                    withContext(Dispatchers.IO) { LocalLibraryStore.saveRemoteSource(context, snapshot) }
                    syncPreferences.edit().putLong("last_refresh_${source.id}", System.currentTimeMillis()).apply()
                }.onSuccess { refreshed++ }
            }
            if (refreshed > 0) reloadLibrary()
        }
        if (selectedChannel == null) {
            status = "الكتالوج ${catalog.revision} • قنوات RAMİ TV Worker: ${cloudRamiChannels.size} • قنوات IPTV المباشرة: ${remoteCatalogChannels.size}"
        }
    }

    LaunchedEffect(Unit) {
        runCatching { reloadLibrary() }
            .onFailure { status = "تعذر استعادة المكتبة: ${it.message ?: "خطأ غير معروف"}" }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                status = when (playbackState) {
                    Player.STATE_BUFFERING -> "جارٍ تحميل البث..."
                    Player.STATE_READY -> "البث يعمل الآن"
                    Player.STATE_ENDED -> "انتهى البث"
                    else -> status
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                status = "تعذّر تشغيل البث: ${error.message ?: error.errorCodeName}"
            }

        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    LaunchedEffect(Unit) {
        suspend fun refreshCloudRamiChannels() {
            cloudRamiChannels = withContext(Dispatchers.IO) {
                RamiTvCloudCatalog.loadChannels()
            }
        }
        runCatching { refreshCloudRamiChannels() }
            .onFailure { if (cloudRamiChannels.isEmpty()) status = "تعذر تحميل قنوات RAMİ TV المشتركة" }
        // Keep polling low to stay within the free Worker request allowance.
        while (true) {
            delay(15 * 60 * 1000L)
            runCatching { refreshCloudRamiChannels() }
                .onFailure { /* Preserve the last successful catalog snapshot. */ }
        }
    }

    LaunchedEffect(Unit) {
        runCatching { refreshRemoteCatalog() }
            .onFailure { if (selectedChannel == null) status = "تعذر تحديث الكتالوج المركزي" }
        while (true) {
            delay(remoteCatalogRefreshMinutes * 60_000L)
            runCatching { refreshRemoteCatalog() }
                .onFailure { if (selectedChannel == null) status = "تعذر تحديث الكتالوج المركزي" }
        }
    }

    LaunchedEffect(isFullscreen) { onFullscreenChange(isFullscreen) }

    BackHandler(enabled = isFullscreen) {
        isFullscreen = false
    }

    fun playChannel(channel: RSTVChannel) {
        if ("rami-cloud-tv" in channel.sourceIds) {
            val channelId = channel.tvgId?.removePrefix("rami-cloud-")
                ?.toIntOrNull()?.toString()
            if (channelId == null) {
                status = "معرّف قناة RAMİ TV المشتركة غير صالح."
                return
            }
            selectedChannel = channel
            status = "جارٍ مزامنة ${channel.name}..."
            scope.launch {
                runCatching {
                    val playback = withContext(Dispatchers.IO) {
                        RamiTvCloudCatalog.loadPlayback(channelId)
                    }
                    val orderedUrls = (playback.videos.drop(playback.itemIndex) +
                        playback.videos.take(playback.itemIndex)).map { it.url }
                    player.repeatMode = Player.REPEAT_MODE_ALL
                    player.setMediaItems(
                        orderedUrls.map { MediaItem.fromUri(it) },
                        0,
                        (playback.offsetSeconds * 1000.0).toLong()
                    )
                    player.prepare()
                    player.playWhenReady = true
                    status = "متصل بقناة ${channel.name} • التوقيت الموحد UTC"
                }.onFailure {
                    status = "تعذر تشغيل ${channel.name}: ${it.message ?: "خطأ اتصال"}"
                }
            }
            return
        }
        if (AdultContentPolicy.isAdult(channel)) {
            status = "هذه القناة مصنّفة كمحتوى مقيّد ولا تظهر ضمن البث العام"
            return
        }
        selectedChannel = channel
        player.repeatMode = Player.REPEAT_MODE_OFF
        status = "جارٍ تشغيل ${channel.name}..."
        val httpFactory = DefaultHttpDataSource.Factory()
            .setDefaultRequestProperties(channel.httpHeaders)
        val mediaSource = DefaultMediaSourceFactory(DefaultDataSource.Factory(context, httpFactory))
            .createMediaSource(MediaItem.fromUri(channel.streamUrl))
        player.setMediaSource(mediaSource)
        player.prepare()
        player.playWhenReady = true
    }

    fun toggleFavorite(channel: RSTVChannel) {
        scope.launch {
            favoriteWriteMutex.withLock {
                val isNowFavorite = withContext(Dispatchers.IO) {
                    LocalLibraryStore.toggleFavorite(context, channel.streamUrl)
                }
                favoriteUrls = if (isNowFavorite) favoriteUrls + channel.streamUrl
                    else favoriteUrls - channel.streamUrl
            }
        }
    }

    fun downloadPackage(playlistPackage: RemotePlaylistPackage) {
        if (busyPackageId != null) return
        busyPackageId = playlistPackage.id
        status = "جارٍ تحديث ${playlistPackage.name}..."
        scope.launch {
            var downloaded = 0
            var importedChannels = 0
            val failures = mutableListOf<String>()
            playlistPackage.sources.distinctBy { it.playlistUrl }.forEach { source ->
                runCatching {
                    val content = withContext(Dispatchers.IO) { RemotePlaylistDownloader.download(source) }
                    val parsed = withContext(Dispatchers.Default) { M3uPlaylistParser.parse(content) }
                    require(parsed.isValidPlaylist) { "القائمة التي أعادها المصدر غير صالحة" }
                    require(parsed.channels.isNotEmpty()) { "لم يتم العثور على قنوات HTTPS صالحة" }
                    val snapshot = RemoteSourceSnapshot(
                        id = source.id,
                        name = source.name,
                        provider = source.provider,
                        attribution = source.attribution,
                        content = content
                    )
                    withContext(Dispatchers.IO) { LocalLibraryStore.saveRemoteSource(context, snapshot) }
                    parsed.channels.size
                }.onSuccess { count ->
                    downloaded++
                    importedChannels += count
                }.onFailure { error ->
                    failures += "${source.provider}: ${error.message ?: "فشل التنزيل"}"
                }
            }
            runCatching { reloadLibrary() }
                .onFailure { error -> status = "تم تنزيل بعض المصادر، لكن تعذّر تحديث المكتبة: ${error.message}" }
            if (downloaded > 0) {
                status = "تم تحديث ${downloaded} من ${playlistPackage.sources.size} مصادر؛ ${importedChannels} قناة قبل إزالة التكرار"
                if (failures.isNotEmpty()) status += " • تعذّر: ${failures.joinToString("؛ ")}"
            } else {
                status = "لم ينجح تنزيل هذه الباقة: ${failures.joinToString("؛ ")}"
            }
            busyPackageId = null
        }
    }


    val visibleChannels = when (section) {
        SinjarSection.LIVE -> (channels + remoteCatalogChannels + cloudRamiChannels).distinctBy { it.streamUrl }
        SinjarSection.RAMI -> cloudRamiChannels.distinctBy { it.streamUrl }
        SinjarSection.FAVORITES -> (channels + remoteCatalogChannels + cloudRamiChannels)
            .distinctBy { it.streamUrl }
            .filter { it.streamUrl in favoriteUrls }
        SinjarSection.SOURCES -> emptyList()
    }

    val gold = Color(0xFFD7B45A)
    val panel = Color(0xFF151923)
    val muted = Color(0xFFA7AAB3)
    val arabic = language != "en" && language != "tr"
    val liveLabel = if (arabic) "البث المباشر" else if (language == "tr") "Canlı yayın" else "Live TV"
    val ramiLabel = if (arabic) "قنوات RAMİ" else if (language == "tr") "RAMİ TV" else "RAMİ TV"
    val sourcesLabel = if (arabic) "المصادر" else if (language == "tr") "Kaynaklar" else "Sources"
    val favoritesLabel = if (arabic) "المفضلة" else if (language == "tr") "Favoriler" else "Favorites"

    var clockText by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        while (true) {
            clockText = java.text.SimpleDateFormat("HH:mm", java.util.Locale.ENGLISH).format(java.util.Date())
            delay(15_000L)
        }
    }
    Column(
        modifier = Modifier.fillMaxSize()
            .background(Color(0xFF0B0A07))
            .paint(
                rememberRoyalBitmapPainter(R.drawable.sinjar_tv_background, maxEdgePx = 2048),
                contentScale = ContentScale.Crop
            )
            .then(if (isFullscreen) Modifier else Modifier.padding(14.dp)),
        verticalArrangement = Arrangement.spacedBy(if (isFullscreen) 0.dp else 8.dp)
    ) {
        if (!isFullscreen) {
            Row(
                modifier = Modifier.fillMaxWidth().height(64.dp)
                    .background(Color(0xFF1A1812).copy(alpha = 0.92f), RoundedCornerShape(16.dp))
                    .border(1.dp, gold.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column {
                    Text(if (arabic) "الوقت" else "Time", color = gold, fontSize = 11.sp)
                    Text(clockText, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                SinjarRotatingLogo(
                    modifier = Modifier.width(96.dp).height(52.dp),
                    contentDescription = if (arabic) "شعار سنجار" else "Sinjar TV logo"
                )
                Spacer(Modifier.weight(1f))
                Row(
                    modifier = Modifier.weight(1.4f).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SinjarTabButton(liveLabel, section == SinjarSection.LIVE, gold) { section = SinjarSection.LIVE }
                    SinjarTabButton(ramiLabel, section == SinjarSection.RAMI, gold) { section = SinjarSection.RAMI }
                    SinjarTabButton(sourcesLabel, section == SinjarSection.SOURCES, gold) { section = SinjarSection.SOURCES }
                    SinjarTabButton(favoritesLabel, section == SinjarSection.FAVORITES, gold) { section = SinjarSection.FAVORITES }
                }
                IconButton(
                    onClick = {
                        scope.launch {
                            runCatching { refreshRemoteCatalog() }
                                .onFailure { status = "تعذّر تحديث الكتالوج المركزي" }
                        }
                    }
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = gold)
                }
            }
        }

        Box(
            modifier = Modifier.fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(if (isFullscreen) 0.dp else 15.dp))
                .background(if (section == SinjarSection.SOURCES || isFullscreen) panel else Color.Transparent)
        ) {
            if (section == SinjarSection.SOURCES) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    Text(
                        if (arabic) "مكتبة المصادر • محفوظ: $savedSourceCount" else "$sourcesLabel • Saved: $savedSourceCount",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(packages, key = { it.id }) { item ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = Color(0xFF1B202B)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text(item.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    Text(item.description, color = muted, fontSize = 10.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        item.sources.map { it.provider }.distinct().joinToString(" + "),
                                        color = gold, fontSize = 10.sp, maxLines = 2, overflow = TextOverflow.Ellipsis
                                    )
                                    item.sources.mapNotNull { it.attribution }.distinct().forEach { attribution ->
                                        Text(attribution, color = muted, fontSize = 9.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                    }
                                    Button(
                                        onClick = { downloadPackage(item) },
                                        enabled = busyPackageId == null,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = gold,
                                            contentColor = Color(0xFF111318)
                                        ),
                                        modifier = Modifier.align(Alignment.End)
                                    ) {
                                        Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(5.dp))
                                        Text(
                                            if (busyPackageId == item.id) "جارٍ التحديث..." else if (arabic) "تنزيل / تحديث" else "Download / Update",
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else if (!isFullscreen) {
                val boardChannels = remember(visibleChannels, channelCategory) {
                    if (channelCategory == SinjarChannelCategory.ALL) visibleChannels
                    else visibleChannels.filter { sinjarCategoryOf(it) == channelCategory }
                }
                val frameShape = RoundedCornerShape(16.dp)
                Row(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(0.66f).fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SinjarPlayerPane(
                            modifier = Modifier.weight(1f).fillMaxWidth()
                                .clip(frameShape)
                                .border(1.5.dp, gold, frameShape),
                            player = player,
                            selectedChannel = selectedChannel,
                            visibleChannels = visibleChannels,
                            favoriteUrls = favoriteUrls,
                            status = status,
                            arabic = arabic,
                            gold = gold,
                            muted = muted,
                            favoritesLabel = favoritesLabel,
                            isFullscreen = false,
                            onPlayChannel = ::playChannel,
                            onToggleFavorite = ::toggleFavorite,
                            onToggleFullscreen = { isFullscreen = !isFullscreen },
                            onStopPlayback = {
                                player.stop()
                                player.clearMediaItems()
                                selectedChannel = null
                            }
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().height(46.dp)
                                .background(Color(0xFF1A1812).copy(alpha = 0.92f), RoundedCornerShape(12.dp))
                                .border(1.dp, gold.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.Campaign, contentDescription = null, tint = gold, modifier = Modifier.size(20.dp))
                            Text(
                                status,
                                color = Color.White.copy(alpha = 0.85f),
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Column(
                        modifier = Modifier.weight(0.34f).fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SinjarChannelSidePanel(
                            modifier = Modifier.weight(0.5f).fillMaxWidth(),
                            channels = boardChannels,
                            selectedChannel = selectedChannel,
                            arabic = arabic,
                            gold = gold,
                            muted = muted,
                            onPlayChannel = ::playChannel
                        )
                        SinjarProgramCard(
                            channel = selectedChannel,
                            isFavorite = selectedChannel?.let { it.streamUrl in favoriteUrls } ?: false,
                            arabic = arabic,
                            gold = gold,
                            muted = muted,
                            onToggleFavorite = ::toggleFavorite,
                            modifier = Modifier.weight(0.22f).fillMaxWidth()
                        )
                        Column(
                            modifier = Modifier.weight(0.28f).fillMaxWidth()
                                .background(Color(0xFF151923), RoundedCornerShape(14.dp))
                                .border(2.dp, gold, RoundedCornerShape(14.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (section == SinjarSection.LIVE) {
                                SinjarCategoryPills(
                                    selected = channelCategory,
                                    arabic = arabic,
                                    gold = gold,
                                    onSelect = { channelCategory = it }
                                )
                            }
                        }
                    }
                }
            } else {
                SinjarPlayerPane(
                    modifier = Modifier.fillMaxSize(),
                    player = player,
                    selectedChannel = selectedChannel,
                    visibleChannels = visibleChannels,
                    favoriteUrls = favoriteUrls,
                    status = status,
                    arabic = arabic,
                    gold = gold,
                    muted = muted,
                    favoritesLabel = favoritesLabel,
                    isFullscreen = isFullscreen,
                    onPlayChannel = ::playChannel,
                    onToggleFavorite = ::toggleFavorite,
                    onToggleFullscreen = { isFullscreen = !isFullscreen },
                    onStopPlayback = {
                        player.stop()
                        player.clearMediaItems()
                        selectedChannel = null
                    }
                )
            }
        }
    }
}

@androidx.annotation.OptIn(markerClass = [UnstableApi::class])
@Composable
private fun SinjarPlayerPane(
    modifier: Modifier,
    player: ExoPlayer,
    selectedChannel: RSTVChannel?,
    visibleChannels: List<RSTVChannel>,
    favoriteUrls: Set<String>,
    status: String,
    arabic: Boolean,
    gold: Color,
    muted: Color,
    favoritesLabel: String,
    isFullscreen: Boolean,
    onPlayChannel: (RSTVChannel) -> Unit,
    onToggleFavorite: (RSTVChannel) -> Unit,
    onToggleFullscreen: () -> Unit,
    onStopPlayback: () -> Unit
) {
    var channelMenuVisible by remember { mutableStateOf(false) }
    var favoritePromptChannel by remember { mutableStateOf<RSTVChannel?>(null) }
    var highlightedIndex by remember { mutableStateOf(0) }
    var infoChannel by remember { mutableStateOf<RSTVChannel?>(null) }
    var lastConfirmedUrl by remember { mutableStateOf<String?>(null) }
    var lastConfirmedAt by remember { mutableStateOf(0L) }
    var controlsVisible by remember { mutableStateOf(true) }
    var controlsTimerKey by remember { mutableStateOf(0) }
    var settingsVisible by remember { mutableStateOf(false) }
    val speedMbps = rememberInternetSpeedMbps()
    val focusRequester = remember { FocusRequester() }
    val channelListState = rememberLazyListState()

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }
    LaunchedEffect(infoChannel?.streamUrl) {
        if (infoChannel != null) {
            delay(3600)
            infoChannel = null
        }
    }
    LaunchedEffect(controlsTimerKey, channelMenuVisible, favoritePromptChannel, settingsVisible) {
        controlsVisible = true
        delay(5000)
        if (!channelMenuVisible && !settingsVisible && favoritePromptChannel == null && SinjarPlayerPrefs.infoBarAutoHide) controlsVisible = false
    }
    LaunchedEffect(visibleChannels.size) {
        highlightedIndex = visibleChannels.indexOfFirst { it.streamUrl == selectedChannel?.streamUrl }
            .let { if (it >= 0) it else 0 }
    }
    LaunchedEffect(highlightedIndex, channelMenuVisible, visibleChannels.size) {
        if (channelMenuVisible && visibleChannels.isNotEmpty()) {
            channelListState.animateScrollToItem(highlightedIndex.coerceIn(0, visibleChannels.lastIndex))
        }
    }



    fun handleOk() {
        val now = SystemClock.uptimeMillis()
        val promptChannel = favoritePromptChannel
        if (promptChannel != null) {
            onToggleFavorite(promptChannel)
            favoritePromptChannel = null
            infoChannel = null
            return
        }

        if (channelMenuVisible) {
            val channel = visibleChannels.getOrNull(highlightedIndex) ?: return
            val isSecondOkForSameChannel =
                lastConfirmedUrl == channel.streamUrl && now - lastConfirmedAt in 0..650
            if (isSecondOkForSameChannel) {
                favoritePromptChannel = channel
                channelMenuVisible = false
            } else {
                onPlayChannel(channel)
                infoChannel = channel
                channelMenuVisible = false
                lastConfirmedUrl = channel.streamUrl
                lastConfirmedAt = now
            }
            return
        }

        val current = selectedChannel
        val isDoubleOkOnCurrentChannel =
            current != null && lastConfirmedUrl == current.streamUrl &&
                now - lastConfirmedAt in 0..650
        if (isDoubleOkOnCurrentChannel) {
            favoritePromptChannel = current
            lastConfirmedUrl = null
        } else {
            channelMenuVisible = visibleChannels.isNotEmpty()
            highlightedIndex = visibleChannels.indexOfFirst { it.streamUrl == current?.streamUrl }
                .let { if (it >= 0) it else 0 }
        }
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(if (isFullscreen) 0.dp else 12.dp))
            .background(Color.Black)
            .focusRequester(focusRequester)
            .onPreviewKeyEvent { event ->
                val key = event.key
                if (event.type == KeyEventType.KeyDown) {
                    controlsTimerKey++
                    when (key) {
                        androidx.compose.ui.input.key.Key.DirectionUp -> {
                            if (channelMenuVisible && visibleChannels.isNotEmpty()) {
                                highlightedIndex = (highlightedIndex - 1).coerceAtLeast(0)
                            }
                            true
                        }
                        androidx.compose.ui.input.key.Key.DirectionDown -> {
                            if (channelMenuVisible && visibleChannels.isNotEmpty()) {
                                highlightedIndex = (highlightedIndex + 1).coerceAtMost(visibleChannels.lastIndex)
                            }
                            true
                        }
                        androidx.compose.ui.input.key.Key.DirectionCenter,
                        androidx.compose.ui.input.key.Key.Enter -> {
                            handleOk()
                            true
                        }
                        androidx.compose.ui.input.key.Key.Back,
                        androidx.compose.ui.input.key.Key.Escape -> {
                            when {
                                favoritePromptChannel != null -> {
                                    favoritePromptChannel = null
                                    true
                                }
                                settingsVisible -> {
                                    settingsVisible = false
                                    true
                                }
                                channelMenuVisible -> {
                                    channelMenuVisible = false
                                    true
                                }
                                isFullscreen -> {
                                    onToggleFullscreen()
                                    true
                                }
                                // Let the parent section handler close Sinjar when no
                                // player-local layer remains to dismiss.
                                else -> false
                            }
                        }
                        else -> false
                    }
                } else {
                    false
                }
            }
            .focusable()
            // Any touch interaction reveals the overlay and restarts its five-second timeout.
            // Observe pointer events without consuming them so channel swipe gestures still work.
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type == PointerEventType.Press ||
                            event.type == PointerEventType.Release ||
                            event.changes.any { it.pressed }
                        ) {
                            controlsTimerKey++
                        }
                    }
                }
            }
            .pointerInput(visibleChannels, selectedChannel, channelMenuVisible) {
                var horizontalDrag = 0f
                detectHorizontalDragGestures(
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        horizontalDrag += dragAmount
                    },
                    onDragEnd = {
                        val threshold = 72.dp.toPx()
                        if (!channelMenuVisible && visibleChannels.size > 1 && abs(horizontalDrag) >= threshold) {
                            val currentIndex = visibleChannels.indexOfFirst {
                                it.streamUrl == selectedChannel?.streamUrl
                            }.let { if (it >= 0) it else 0 }
                            val nextIndex = if (horizontalDrag < 0f) {
                                (currentIndex + 1).coerceAtMost(visibleChannels.lastIndex)
                            } else {
                                (currentIndex - 1).coerceAtLeast(0)
                            }
                            visibleChannels.getOrNull(nextIndex)?.let { channel ->
                                onPlayChannel(channel)
                                infoChannel = channel
                                controlsTimerKey++
                            }
                        }
                        horizontalDrag = 0f
                    },
                    onDragCancel = { horizontalDrag = 0f }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { viewContext ->
                PlayerView(viewContext).apply {
                    this.player = player
                    useController = false
                    resizeMode = if (isFullscreen) SinjarPlayerPrefs.videoMode.resizeMode else AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                    keepScreenOn = true
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                }
            },
            update = { view ->
                view.player = player
                view.resizeMode = if (isFullscreen) SinjarPlayerPrefs.videoMode.resizeMode else AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                view.keepScreenOn = true
            }
        )

        Image(
            painter = rememberRoyalBitmapPainter(R.drawable.sinjar_show_logo, maxEdgePx = 512, maxPixels = 262_144L),
            contentDescription = if (arabic) "شعار سنجار" else "Sinjar TV",
            contentScale = ContentScale.Fit,
            modifier = Modifier.align(Alignment.TopEnd)
                .padding(12.dp)
                .width(72.dp)
                .height(30.dp)
                .background(Color.Black.copy(alpha = 0.12f), RoundedCornerShape(5.dp))
        )

        if (selectedChannel == null && isFullscreen) {
            Column(
                modifier = Modifier.align(Alignment.Center)
                    .background(Color(0xA6121822), RoundedCornerShape(14.dp))
                    .clickable {
                        if (visibleChannels.isNotEmpty()) {
                            channelMenuVisible = true
                            highlightedIndex = visibleChannels.indexOfFirst {
                                it.streamUrl == selectedChannel?.streamUrl
                            }.let { if (it >= 0) it else 0 }
                            controlsTimerKey++
                        }
                    }
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Rounded.Tv, contentDescription = null, tint = gold, modifier = Modifier.size(42.dp))
                Text(
                    if (arabic) "المس هنا أو اضغط OK لعرض القنوات" else "Tap here or press OK to open channels",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Transparent controls are layered over the video; they never reserve a top strip.
        if (isFullscreen && (controlsVisible || settingsVisible)) {
            IconButton(
                onClick = {
                    controlsTimerKey++
                    channelMenuVisible = false
                    settingsVisible = !settingsVisible
                },
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 56.dp).size(42.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = "Settings",
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        if (controlsVisible || !isFullscreen) {
            IconButton(
                onClick = {
                    controlsTimerKey++
                    onToggleFullscreen()
                },
                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).size(42.dp)
            ) {
                Icon(
                    imageVector = if (isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                    contentDescription = if (isFullscreen) "Exit fullscreen" else "Fullscreen",
                    tint = Color.White.copy(alpha = 0.78f),
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        Text(
            status,
            color = Color.White.copy(alpha = 0.9f),
            fontSize = 9.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.BottomStart)
                .padding(10.dp)
                .background(Color(0x8810151D), RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp, vertical = 5.dp)
        )

        if (settingsVisible && isFullscreen) {
            SinjarSettingsPanel(
                videoMode = SinjarPlayerPrefs.videoMode,
                infoBarAutoHide = SinjarPlayerPrefs.infoBarAutoHide,
                arabic = arabic,
                gold = gold,
                onCycleMode = {
                    SinjarPlayerPrefs.videoMode = SinjarPlayerPrefs.videoMode.next()
                    controlsTimerKey++
                },
                onToggleAutoHide = {
                    SinjarPlayerPrefs.infoBarAutoHide = !SinjarPlayerPrefs.infoBarAutoHide
                    controlsTimerKey++
                },
                onOpenChannels = {
                    settingsVisible = false
                    channelMenuVisible = visibleChannels.isNotEmpty()
                    highlightedIndex = visibleChannels.indexOfFirst { it.streamUrl == selectedChannel?.streamUrl }
                        .let { if (it >= 0) it else 0 }
                    controlsTimerKey++
                },
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 16.dp)
            )
        }

        if (channelMenuVisible && isFullscreen) {
            Column(
                modifier = Modifier.align(Alignment.CenterEnd)
                    .fillMaxHeight(0.88f)
                    .width(if (isFullscreen) 330.dp else 250.dp)
                    .padding(end = 10.dp)
                    .border(1.5.dp, gold, RoundedCornerShape(18.dp))
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xE6101418))
                    .padding(horizontal = 9.dp, vertical = 8.dp)
            ) {
                Text(
                    if (arabic) "قائمة القنوات" else "CHANNELS",
                    color = gold,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp)
                )
                androidx.compose.foundation.lazy.LazyColumn(
                    state = channelListState,
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    items(visibleChannels.size) { index ->
                        val channel = visibleChannels[index]
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth()
                                    .background(
                                        if (highlightedIndex == index) gold.copy(alpha = 0.28f)
                                        else Color.Transparent,
                                        RoundedCornerShape(5.dp)
                                    )
                                    .clickable {
                                        highlightedIndex = index
                                        onPlayChannel(channel)
                                        infoChannel = channel
                                        channelMenuVisible = false
                                        lastConfirmedUrl = channel.streamUrl
                                        lastConfirmedAt = SystemClock.uptimeMillis()
                                    }
                                    .padding(horizontal = 7.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    (index + 1).toString().padStart(2, '0'),
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.width(25.dp)
                                )
                                Text(
                                    channel.name,
                                    color = gold,
                                    fontSize = 11.sp,
                                    fontWeight = if (highlightedIndex == index) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Box(
                                Modifier.fillMaxWidth().height(1.dp)
                                    .background(Color.White.copy(alpha = 0.72f))
                            )
                        }
                    }
                }
                Text(
                    if (arabic) "↑ ↓ للتنقل  •  OK للاختيار" else "↑ ↓ Navigate  •  OK Select",
                    color = Color.White,
                    fontSize = 9.sp,
                    modifier = Modifier.padding(top = 7.dp)
                )
            }
        }

        val barChannel = infoChannel ?: selectedChannel
        if (isFullscreen && barChannel != null && favoritePromptChannel == null && (controlsVisible || infoChannel != null || !SinjarPlayerPrefs.infoBarAutoHide)) {
            SinjarBottomInfoBar(
                speedMbps = speedMbps,
                channel = barChannel,
                number = visibleChannels.indexOfFirst { it.streamUrl == barChannel.streamUrl } + 1,
                arabic = arabic,
                gold = gold,
                modifier = Modifier.align(Alignment.BottomCenter)
                    .fillMaxWidth(0.82f)
                    .padding(bottom = 22.dp)
            )
        }

        val favoriteTarget = favoritePromptChannel
        if (favoriteTarget != null) {
            Column(
                modifier = Modifier.align(Alignment.Center)
                    .border(1.dp, gold, RoundedCornerShape(14.dp))
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xEF111923))
                    .padding(horizontal = 24.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.FavoriteBorder, contentDescription = null, tint = gold, modifier = Modifier.size(30.dp))
                Text(
                    if (favoriteTarget.streamUrl in favoriteUrls) {
                        if (arabic) "إزالة من المفضلة؟" else "Remove from favourites?"
                    } else {
                        if (arabic) "إضافة إلى المفضلة؟" else "Add to favourites?"
                    },
                    color = gold,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
                Text(favoriteTarget.name, color = Color.White, fontSize = 11.sp, maxLines = 1)
                Text(
                    if (arabic) "اضغط OK للتأكيد أو رجوع للإلغاء" else "Press OK to confirm or Back to cancel",
                    color = muted,
                    fontSize = 10.sp
                )
            }
        }
    }
}

enum class SinjarVideoMode(val resizeMode: Int) {
    FIT(AspectRatioFrameLayout.RESIZE_MODE_FIT),
    FILL(AspectRatioFrameLayout.RESIZE_MODE_ZOOM),
    STRETCH(AspectRatioFrameLayout.RESIZE_MODE_FILL);

    fun next(): SinjarVideoMode = values()[(ordinal + 1) % values().size]
}

/** Fullscreen display choices, kept across fullscreen sessions. */
private object SinjarPlayerPrefs {
    var videoMode by mutableStateOf(SinjarVideoMode.FIT)
    var infoBarAutoHide by mutableStateOf(true)
}

@Composable
private fun rememberSinjarNow(arabic: Boolean): Pair<String, String> {
    var now by remember { mutableStateOf(Pair("", "")) }
    LaunchedEffect(arabic) {
        val locale = if (arabic) java.util.Locale("ar") else java.util.Locale.ENGLISH
        while (true) {
            val date = java.util.Date()
            val clock = java.text.SimpleDateFormat("HH:mm", java.util.Locale.ENGLISH).format(date)
            val day = java.text.SimpleDateFormat("EEEE d MMMM yyyy", locale).format(date)
            now = Pair(clock, day)
            delay(15_000L)
        }
    }
    return now
}

/** Download rate in Mbps, sampled once per second from the device's received-byte counter. */
@Composable
private fun rememberInternetSpeedMbps(): Float? {
    var mbps by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(Unit) {
        var lastBytes = TrafficStats.getTotalRxBytes()
        var lastTime = android.os.SystemClock.elapsedRealtime()
        while (true) {
            delay(1000L)
            val bytes = TrafficStats.getTotalRxBytes()
            val time = android.os.SystemClock.elapsedRealtime()
            mbps = if (bytes < 0 || lastBytes < 0) {
                null
            } else {
                val seconds = ((time - lastTime).coerceAtLeast(1L)) / 1000f
                ((bytes - lastBytes) * 8f / 1_000_000f) / seconds
            }
            lastBytes = bytes
            lastTime = time
        }
    }
    return mbps
}

@Composable
private fun SinjarSpeedGauge(mbps: Float?, gold: Color, modifier: Modifier) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 7.dp.toPx()
            val inset = stroke / 2
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(
                color = Color.White.copy(alpha = 0.15f),
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            val fraction = ((mbps ?: 0f) / 100f).coerceIn(0f, 1f)
            if (fraction > 0f) {
                drawArc(
                    color = gold,
                    startAngle = 135f,
                    sweepAngle = 270f * fraction,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                mbps?.let { String.format(java.util.Locale.ENGLISH, "%.1f", it) } ?: "--",
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold
            )
            Text("Mbps", color = Color.White.copy(alpha = 0.7f), fontSize = 11.sp)
        }
    }
}

@Composable
private fun SinjarBottomInfoBar(
    speedMbps: Float?,
    channel: RSTVChannel,
    number: Int,
    arabic: Boolean,
    gold: Color,
    modifier: Modifier
) {
    val shape = RoundedCornerShape(40.dp)
    val (clock, day) = rememberSinjarNow(arabic)
    val details = listOfNotNull(
        channel.country?.takeIf { it.isNotBlank() }?.let { if (arabic) "الدولة: $it" else it },
        channel.group?.takeIf { it.isNotBlank() }?.let { if (arabic) "التصنيف: $it" else it }
    ).joinToString("  •  ")
    val muted = Color.White.copy(alpha = 0.7f)
    // Children are ordered for RTL: the first child sits at the right edge.
    Row(
        modifier = modifier
            .background(Color(0xD9101418), shape)
            .border(1.dp, Color.White.copy(alpha = 0.25f), shape)
            .padding(horizontal = 22.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Box(
            modifier = Modifier.size(84.dp)
                .background(Color(0xFF1A1F2B), CircleShape)
                .border(1.dp, gold, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            SinjarChannelLogo(
                url = channel.logoUrl,
                fallback = channel.name.take(3),
                gold = gold,
                modifier = Modifier.size(64.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    number.toString().padStart(2, '0'),
                    color = Color.Black,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.background(gold, RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 2.dp)
                )
                Text(
                    channel.name,
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }
            if (details.isNotBlank()) {
                Text(details, color = muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(
                if (arabic) "مباشر • LIVE" else "LIVE",
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .padding(top = 4.dp)
                    .background(Color(0xFFD32F2F), RoundedCornerShape(50))
                    .padding(horizontal = 10.dp, vertical = 3.dp)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(clock, color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.Light)
            Text(day, color = muted, fontSize = 12.sp, maxLines = 1)
        }
        SinjarSpeedGauge(mbps = speedMbps, gold = gold, modifier = Modifier.size(96.dp))
    }
}

@Composable
private fun SinjarSettingsPanel(
    videoMode: SinjarVideoMode,
    infoBarAutoHide: Boolean,
    arabic: Boolean,
    gold: Color,
    onCycleMode: () -> Unit,
    onToggleAutoHide: () -> Unit,
    onOpenChannels: () -> Unit,
    modifier: Modifier
) {
    val shape = RoundedCornerShape(26.dp)
    val modeLabel = when (videoMode) {
        SinjarVideoMode.FIT -> if (arabic) "كاملة" else "Full frame"
        SinjarVideoMode.FILL -> if (arabic) "ملء الإطار" else "Fill"
        SinjarVideoMode.STRETCH -> if (arabic) "تمديد" else "Stretch"
    }
    Column(
        modifier = modifier
            .width(360.dp)
            .border(1.5.dp, Color.White.copy(alpha = 0.7f), shape)
            .clip(shape)
            .background(Color(0xE6161B3A))
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            if (arabic) "إعدادات العرض" else "Display settings",
            color = gold,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 8.dp)
        )
        SinjarSettingRow(
            label = if (arabic) "شكل الصورة" else "Picture shape",
            value = modeLabel,
            onClick = onCycleMode
        )
        SinjarSettingRow(
            label = if (arabic) "شريط المعلومات" else "Info bar",
            value = if (infoBarAutoHide) (if (arabic) "إخفاء تلقائي" else "Auto-hide")
            else (if (arabic) "ثابت" else "Always on"),
            onClick = onToggleAutoHide
        )
        SinjarSettingRow(
            label = if (arabic) "قائمة القنوات" else "Channel list",
            value = "›",
            onClick = onOpenChannels
        )
    }
}

@Composable
private fun SinjarSettingRow(label: String, value: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .background(Color(0x406E4FD6), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        Text(value, color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp)
    }
}

@Composable
private fun SinjarBottomInfoBar(
    channel: RSTVChannel,
    number: Int,
    arabic: Boolean,
    gold: Color,
    modifier: Modifier
) {
    val shape = RoundedCornerShape(24.dp)
    val clock = rememberSinjarClock()
    val details = listOfNotNull(
        channel.country?.takeIf { it.isNotBlank() }?.let { if (arabic) "الدولة: $it" else it },
        channel.group?.takeIf { it.isNotBlank() }?.let { if (arabic) "التصنيف: $it" else it }
    ).joinToString("  •  ")
    Row(
        modifier = modifier
            .background(Color(0xE0121212), shape)
            .border(1.5.dp, gold, shape)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Children are ordered for RTL: the first child sits at the right edge.
        Text(
            number.toString().padStart(2, '0'),
            color = gold,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold
        )
        SinjarChannelLogo(
            url = channel.logoUrl,
            fallback = channel.name.take(3),
            gold = gold,
            modifier = Modifier.size(width = 64.dp, height = 40.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                channel.name,
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (details.isNotBlank()) {
                Text(
                    details,
                    color = Color.White.copy(alpha = 0.75f),
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Box(Modifier.width(1.dp).height(44.dp).background(Color.White.copy(alpha = 0.2f)))
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                if (arabic) "مباشر • LIVE" else "LIVE",
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .background(Color(0xFFD32F2F), RoundedCornerShape(50))
                    .padding(horizontal = 10.dp, vertical = 3.dp)
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Icon(Icons.Rounded.Schedule, contentDescription = null, tint = gold, modifier = Modifier.size(14.dp))
                Text(clock, color = Color.White, fontSize = 12.sp)
            }
        }
    }
}

internal fun countryFlag(country: String?): String {
    val value = country?.trim().orEmpty()
    if (value.length == 2 && value.all { it.isLetter() }) {
        return value.uppercase().map { char ->
            String(Character.toChars(0x1F1E6 + (char.code - 'A'.code)))
        }.joinToString("")
    }
    return when (value.lowercase()) {
        "iraq", "العراق" -> "🇮🇶"
        "syria", "سوريا" -> "🇸🇾"
        "turkey", "türkiye", "تركيا" -> "🇹🇷"
        "saudi arabia", "السعودية" -> "🇸🇦"
        "united arab emirates", "uae", "الإمارات" -> "🇦🇪"
        "lebanon", "لبنان" -> "🇱🇧"
        "jordan", "الأردن" -> "🇯🇴"
        "egypt", "مصر" -> "🇪🇬"
        "kuwait", "الكويت" -> "🇰🇼"
        "qatar", "قطر" -> "🇶🇦"
        "united kingdom", "uk", "المملكة المتحدة" -> "🇬🇧"
        "united states", "usa", "us", "الولايات المتحدة" -> "🇺🇸"
        else -> "🌐"
    }
}


@Composable
private fun SinjarTabButton(label: String, selected: Boolean, gold: Color, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.height(36.dp).border(
            width = if (selected) 1.dp else 0.5.dp,
            color = if (selected) gold else Color.White.copy(alpha = 0.12f),
            shape = RoundedCornerShape(10.dp)
        ),
        colors = ButtonDefaults.textButtonColors(contentColor = if (selected) gold else Color.LightGray)
    ) {
        Text(label, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, fontSize = 10.sp)
    }
}

/**
 * Sinjar logo: one 3D turn around its vertical axis, then it stands still for 15 seconds, then turns again.
 */
@Composable
private fun SinjarRotatingLogo(modifier: Modifier, contentDescription: String) {
    val turn = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        while (true) {
            turn.snapTo(0f)
            turn.animateTo(360f, animationSpec = tween(durationMillis = 1600, easing = FastOutSlowInEasing))
            delay(15_000L)
        }
    }
    Image(
        painter = rememberRoyalBitmapPainter(R.drawable.royal_sinjar_rami_logo, maxEdgePx = 512, maxPixels = 262_144L),
        contentDescription = contentDescription,
        contentScale = ContentScale.Fit,
        modifier = modifier.graphicsLayer {
            rotationY = turn.value
            cameraDistance = 16f * density
        }
    )
}
