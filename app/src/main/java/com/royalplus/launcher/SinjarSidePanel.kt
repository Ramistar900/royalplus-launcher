package com.royalplus.launcher

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sinjartv.rstv.RSTVChannel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

internal enum class SinjarChannelCategory(val arKey: String) {
    ALL("الكل"),
    NEWS("إخبارية"),
    SPORTS("رياضية"),
    ENTERTAINMENT("ترفيهية"),
    DOCUMENTARY("وثائقية"),
    DRAMA("دراما ومسلسلات"),
    LOCAL("قنوات محلية");

    fun label(arabic: Boolean): String = if (arabic) arKey else when (this) {
        ALL -> "All"
        NEWS -> "News"
        SPORTS -> "Sports"
        ENTERTAINMENT -> "Entertainment"
        DOCUMENTARY -> "Documentary"
        DRAMA -> "Drama"
        LOCAL -> "Local"
    }
}

/** Maps a channel to a category from its group and name. Heuristic: the catalog does not provide categories. */
internal fun sinjarCategoryOf(channel: RSTVChannel): SinjarChannelCategory {
    val text = "${channel.group} ${channel.name}".lowercase()
    fun has(vararg words: String) = words.any { text.contains(it) }
    return when {
        has("news", "اخبار", "إخبار", "أخبار") -> SinjarChannelCategory.NEWS
        has("sport", "رياض", "كرة", "الكرة") -> SinjarChannelCategory.SPORTS
        has("doc", "وثائق") -> SinjarChannelCategory.DOCUMENTARY
        has("drama", "series", "مسلسل", "دراما") -> SinjarChannelCategory.DRAMA
        has("local", "محل", "syria", "سوريا", "sinjar", "سنجار", "kurdistan", "كردستان") -> SinjarChannelCategory.LOCAL
        else -> SinjarChannelCategory.ENTERTAINMENT
    }
}

/** Category pills shown above the windowed Sinjar board. */
@Composable
internal fun SinjarCategoryPills(
    selected: SinjarChannelCategory,
    arabic: Boolean,
    gold: Color,
    onSelect: (SinjarChannelCategory) -> Unit
) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(SinjarChannelCategory.values().toList()) { item ->
            val isSelected = item == selected
            Box(
                modifier = Modifier
                    .background(
                        if (isSelected) Color(0xFF1B3A44) else Color(0xFF151B27),
                        RoundedCornerShape(18.dp)
                    )
                    .border(
                        1.dp,
                        if (isSelected) Color(0xFF46CFC5) else Color.White.copy(alpha = 0.18f),
                        RoundedCornerShape(18.dp)
                    )
                    .clickable { onSelect(item) }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    item.label(arabic),
                    color = if (isSelected) Color.White else gold,
                    fontSize = 12.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
    }
}

/** Channel logos from the catalog, cached in memory. Falls back to the channel's initials. */
private object SinjarLogoCache {
    val bitmaps = ConcurrentHashMap<String, android.graphics.Bitmap>()
}

@Composable
internal fun SinjarChannelLogo(url: String?, fallback: String, gold: Color, modifier: Modifier) {
    var bitmap by remember(url) { mutableStateOf(url?.let { SinjarLogoCache.bitmaps[it] }) }
    LaunchedEffect(url) {
        if (url.isNullOrBlank() || !url.startsWith("https://") || bitmap != null) return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                (java.net.URL(url).openConnection() as java.net.HttpURLConnection).run {
                    connectTimeout = 5000
                    readTimeout = 5000
                    inputStream.use { BitmapFactory.decodeStream(it) }
                }
            }.getOrNull()
        }
        if (loaded != null) {
            SinjarLogoCache.bitmaps[url] = loaded
            bitmap = loaded
        }
    }
    Box(
        modifier = modifier.background(Color(0x14FFFFFF), RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center
    ) {
        val current = bitmap
        if (current != null) {
            Image(
                bitmap = current.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().padding(5.dp)
            )
        } else {
            Text(fallback, color = gold, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

/** Right-hand list of channels for the current category. */
@Composable
internal fun SinjarChannelSidePanel(
    modifier: Modifier,
    channels: List<RSTVChannel>,
    selectedChannel: RSTVChannel?,
    arabic: Boolean,
    gold: Color,
    muted: Color,
    onPlayChannel: (RSTVChannel) -> Unit
) {
    Column(
        modifier = modifier
            .background(Color(0xFF151923), RoundedCornerShape(14.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            if (arabic) "قائمة القنوات (${channels.size})" else "Channels (${channels.size})",
            color = gold,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            itemsIndexed(channels, key = { _, channel -> channel.streamUrl }) { index, channel ->
                val isPlaying = channel.streamUrl == selectedChannel?.streamUrl
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .background(
                            if (isPlaying) Color(0x3346CFC5) else Color(0xFF1B2130),
                            RoundedCornerShape(10.dp)
                        )
                        .border(
                            1.dp,
                            if (isPlaying) Color(0xFF46CFC5) else Color.White.copy(alpha = 0.08f),
                            RoundedCornerShape(10.dp)
                        )
                        .clickable { onPlayChannel(channel) }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        (index + 1).toString().padStart(2, '0'),
                        color = if (isPlaying) gold else muted,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.size(width = 30.dp, height = 24.dp)
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            channel.name,
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = if (isPlaying) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            channel.country?.takeIf { it.isNotBlank() } ?: sinjarCategoryOf(channel).label(arabic),
                            color = muted,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    SinjarChannelLogo(
                        url = channel.logoUrl,
                        fallback = channel.name.take(3),
                        gold = gold,
                        modifier = Modifier.size(width = 56.dp, height = 34.dp)
                    )
                }
            }
        }
    }
}

/**
 * Channel information card under the player: country, specialty (category) and source,
 * with a favourite button. Missing values are shown as unavailable rather than guessed.
 */
@Composable
internal fun SinjarProgramCard(
    channel: RSTVChannel?,
    isFavorite: Boolean,
    arabic: Boolean,
    gold: Color,
    muted: Color,
    onToggleFavorite: (RSTVChannel) -> Unit,
    modifier: Modifier
) {
    val unavailable = if (arabic) "غير متوفر" else "Not available"
    Column(
        modifier = modifier
            .background(Color(0xFF151923), RoundedCornerShape(14.dp))
            .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            if (arabic) "معلومات القناة" else "Channel info",
            color = gold,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            channel?.name ?: if (arabic) "اختر قناة لعرضها" else "Choose a channel to watch",
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (channel != null) {
            val country = channel.country?.takeIf { it.isNotBlank() } ?: unavailable
            val specialty = sinjarCategoryOf(channel).label(arabic)
            val source = channel.sourceProviders.joinToString(" + ").ifBlank { unavailable }
            Text(
                "${if (arabic) "الدولة" else "Country"}: $country",
                color = Color.White.copy(alpha = 0.9f),
                fontSize = 11.sp
            )
            Text(
                "${if (arabic) "التخصص" else "Specialty"}: $specialty",
                color = Color.White.copy(alpha = 0.9f),
                fontSize = 11.sp
            )
            Text(
                "${if (arabic) "المصدر" else "Source"}: $source",
                color = muted,
                fontSize = 11.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                modifier = Modifier
                    .background(Color(0xFF1B2130), RoundedCornerShape(10.dp))
                    .border(1.dp, gold.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                    .clickable { onToggleFavorite(channel) }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = null,
                    tint = gold,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    if (isFavorite) (if (arabic) "في المفضلة" else "Favourited")
                    else (if (arabic) "أضف للمفضلة" else "Add to favourites"),
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}
