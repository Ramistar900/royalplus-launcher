package com.royalplus.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sinjartv.rstv.RSTVChannel

private enum class SinjarChannelCategory(val arKey: String) {
    ALL("الكل"),
    NEWS("إخبارية"),
    SPORTS("رياضية"),
    ENTERTAINMENT("ترفيهية"),
    DOCUMENTARY("وثائقية"),
    DRAMA("دراما ومسلسلات"),
    LOCAL("قنوات محلية")
}

/** Maps a channel to a category from its group and name. Heuristic: the catalog does not provide categories. */
private fun sinjarCategoryOf(channel: RSTVChannel): SinjarChannelCategory {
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

/**
 * Windowed-mode channel panel for Sinjar TV: category chips, the channel list,
 * and an info card for the playing channel. Fullscreen keeps the overlay list.
 */
@Composable
internal fun SinjarChannelSidePanel(
    modifier: Modifier,
    channels: List<RSTVChannel>,
    selectedChannel: RSTVChannel?,
    favoriteUrls: Set<String>,
    arabic: Boolean,
    gold: Color,
    muted: Color,
    onPlayChannel: (RSTVChannel) -> Unit,
    onToggleFavorite: (RSTVChannel) -> Unit
) {
    var category by remember { mutableStateOf(SinjarChannelCategory.ALL) }
    val categoryLabels = SinjarChannelCategory.values().associateWith { entry ->
        if (arabic) entry.arKey else when (entry) {
            SinjarChannelCategory.ALL -> "All"
            SinjarChannelCategory.NEWS -> "News"
            SinjarChannelCategory.SPORTS -> "Sports"
            SinjarChannelCategory.ENTERTAINMENT -> "Entertainment"
            SinjarChannelCategory.DOCUMENTARY -> "Documentary"
            SinjarChannelCategory.DRAMA -> "Drama"
            SinjarChannelCategory.LOCAL -> "Local"
        }
    }
    val filtered = remember(channels, category) {
        if (category == SinjarChannelCategory.ALL) channels
        else channels.filter { sinjarCategoryOf(it) == category }
    }

    Column(
        modifier = modifier
            .background(Color(0xFF151923), RoundedCornerShape(12.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(SinjarChannelCategory.values().toList()) { item ->
                val selected = item == category
                Box(
                    modifier = Modifier
                        .background(
                            if (selected) gold.copy(alpha = 0.22f) else Color.Transparent,
                            RoundedCornerShape(16.dp)
                        )
                        .border(1.dp, if (selected) gold else Color.White.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
                        .clickable { category = item }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        categoryLabels[item].orEmpty(),
                        color = if (selected) gold else Color.White,
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            items(filtered, key = { it.streamUrl }) { channel ->
                val isPlaying = channel.streamUrl == selectedChannel?.streamUrl
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .background(
                            if (isPlaying) Color(0x6653D7CE) else Color.Transparent,
                            RoundedCornerShape(6.dp)
                        )
                        .clickable { onPlayChannel(channel) }
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        channel.name,
                        color = gold,
                        fontSize = 12.sp,
                        fontWeight = if (isPlaying) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        val info = selectedChannel
        if (info != null) {
            Column(
                modifier = Modifier.fillMaxWidth()
                    .border(1.dp, Color(0xFF46CFC5), RoundedCornerShape(12.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (isSyriaCountry(info.country)) {
                        SyrianFlag(Modifier.size(width = 36.dp, height = 24.dp).clip(RoundedCornerShape(3.dp)))
                    } else {
                        Text(countryFlag(info.country), fontSize = 20.sp)
                    }
                    Text(
                        info.name,
                        color = gold,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    val isFavorite = info.streamUrl in favoriteUrls
                    Icon(
                        imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = if (arabic) "المفضلة" else "Favourite",
                        tint = gold,
                        modifier = Modifier.size(22.dp).clickable { onToggleFavorite(info) }
                    )
                }
                Text(
                    "${if (arabic) "الفئة" else "Category"}: ${categoryLabels[sinjarCategoryOf(info)].orEmpty()}",
                    color = Color.White.copy(alpha = 0.9f),
                    fontSize = 11.sp
                )
                info.country?.takeIf { it.isNotBlank() }?.let {
                    Text(
                        "${if (arabic) "الدولة" else "Country"}: $it",
                        color = Color.White.copy(alpha = 0.9f),
                        fontSize = 11.sp
                    )
                }
                val source = info.sourceProviders.joinToString(" + ")
                if (source.isNotBlank()) {
                    Text(
                        "${if (arabic) "المصدر" else "Source"}: $source",
                        color = muted,
                        fontSize = 10.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
