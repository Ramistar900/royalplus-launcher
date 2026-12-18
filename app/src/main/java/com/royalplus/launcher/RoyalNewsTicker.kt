package com.royalplus.launcher

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/** One shared physical scrolling speed for every ticker, independent of headline length. */
private const val TICKER_SPEED_DP_PER_SECOND = 72f
private const val TICKER_ICON_ID = "sectionTickerLogo"

/**
 * Shared, single-channel ticker. Each destination receives only its own category stream.
 * Source credits remain attached to the underlying story; the ticker itself shows headlines only.
 * Separators reuse the exact section icon family used by the news/economy/sports navigation.
 */
@Composable
internal fun RoyalNewsTicker(
    items: List<NewsItem>,
    channel: NewsTickerChannel,
    label: String,
    emptyText: String
) {
    val sectionIcon: ImageVector = when (channel) {
        NewsTickerChannel.NEWS -> Icons.Rounded.Public
        NewsTickerChannel.ECONOMY -> Icons.Rounded.BarChart
        NewsTickerChannel.SPORTS -> Icons.Rounded.SportsSoccer
    }
    val sectionTint = when (channel) {
        NewsTickerChannel.NEWS -> Color(0xFF4E8CFF)
        NewsTickerChannel.ECONOMY -> Color(0xFFE2B45A)
        NewsTickerChannel.SPORTS -> Color(0xFF50C878)
    }
    val message = remember(items, channel, label, emptyText) {
        val routedItems = items.forTicker(channel)
        buildAnnotatedString {
            if (routedItems.isEmpty()) {
                append(emptyText)
            } else {
                append(label)
                append("   ")
                appendInlineContent(TICKER_ICON_ID, " ")
                append("   ")
                routedItems.forEachIndexed { index, item ->
                    if (index > 0) {
                        append("   ")
                        appendInlineContent(TICKER_ICON_ID, " ")
                        append("   ")
                    }
                    append(item.title)
                }
            }
        }
    }
    val inlineContent = remember(channel, sectionIcon, sectionTint) {
        mapOf(
            TICKER_ICON_ID to InlineTextContent(
                Placeholder(
                    width = 22.sp,
                    height = 22.sp,
                    placeholderVerticalAlign = PlaceholderVerticalAlign.Center
                )
            ) {
                Icon(
                    imageVector = sectionIcon,
                    contentDescription = null,
                    tint = sectionTint,
                    modifier = Modifier.fillMaxSize()
                )
            }
        )
    }
    val progress = remember { Animatable(0f) }
    val density = LocalDensity.current.density
    var boxPx by remember(message) { mutableStateOf(0) }
    var textPx by remember(message) { mutableStateOf(0) }

    LaunchedEffect(message, boxPx, textPx, density) {
        if (boxPx <= 0 || textPx <= 0) return@LaunchedEffect
        progress.snapTo(0f)
        val distancePx = boxPx + textPx
        val speedPxPerSecond = TICKER_SPEED_DP_PER_SECOND * density
        val durationMs = (distancePx / speedPxPerSecond * 1_000f)
            .roundToInt()
            .coerceAtLeast(1_000)
        while (true) {
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = durationMs, easing = LinearEasing)
            )
            progress.snapTo(0f)
        }
    }

    Box(modifier = Modifier.fillMaxWidth().height(64.dp).clipToBounds()) {
        Image(
            painter = painterResource(R.drawable.royal_news_strip_bar),
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp).clipToBounds()
                .onSizeChanged { boxPx = it.width },
            contentAlignment = Alignment.CenterStart
        ) {
            Text(
                text = message,
                inlineContent = inlineContent,
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .wrapContentWidth(align = Alignment.Start, unbounded = true)
                    .onSizeChanged { textPx = it.width }
                    .offset { IntOffset((boxPx - progress.value * (boxPx + textPx)).roundToInt(), 0) }
            )
        }
    }
}
